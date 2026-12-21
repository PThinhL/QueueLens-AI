import crypto from 'node:crypto';
import bcrypt from 'bcryptjs';
import jwt from 'jsonwebtoken';
import { pool } from '../config/db.js';
import env from '../config/env.js';
import {
  ADMIN_COOKIE_NAME,
  checkLoginLimit,
  clearLoginLimit,
  getAdminCookieOptions,
  isAdminConfigured,
  recordLoginFailure,
} from '../middlewares/adminMiddleware.js';

// Chỉ cho phép truy cập đúng các bảng nằm trong danh sách này
const ALLOWED_TABLES = [
  'counter_categories',
  'locations',
  'queue_reports',
  'wait_feedbacks',
  'users',
  'user_social_identities',
];

const READ_ONLY_TABLES = new Set(['user_social_identities']);
const NO_CREATE_TABLES = new Set(['users', 'user_social_identities']);

// Các cột nhạy cảm hoặc dữ liệu vector rất nặng — không trả ra web, không cho sửa qua form chung
const HIDDEN_COLUMNS = new Set([
  'password_hash',
  'embedding_vector',
  'otp_hash',
  'token_hash',
  'refresh_token',
  'reset_token',
]);

const TEXT_TYPES = new Set([
  'char',
  'varchar',
  'text',
  'tinytext',
  'mediumtext',
  'longtext',
  'enum',
]);

const BINARY_TYPES = new Set(['binary', 'varbinary', 'blob', 'tinyblob', 'mediumblob', 'longblob']);

function isSecretEqual(a, b) {
  const hashA = crypto.createHash('sha256').update(String(a)).digest();
  const hashB = crypto.createHash('sha256').update(String(b)).digest();
  return crypto.timingSafeEqual(hashA, hashB);
}

function parseMaxAgeMs(expiresIn) {
  const match = /^(\d+)([smhd]?)$/i.exec(String(expiresIn).trim());
  if (!match) return 2 * 60 * 60 * 1000;
  const value = Number(match[1]);
  const unit = match[2].toLowerCase();
  const multiplier = { '': 1000, s: 1000, m: 60_000, h: 3_600_000, d: 86_400_000 }[unit];
  return value * multiplier;
}

function quoteId(identifier) {
  return `\`${String(identifier).replace(/`/g, '``')}\``;
}

function formatDateTime(date) {
  const pad = (n) => String(n).padStart(2, '0');
  return (
    `${date.getFullYear()}-${pad(date.getMonth() + 1)}-${pad(date.getDate())} ` +
    `${pad(date.getHours())}:${pad(date.getMinutes())}:${pad(date.getSeconds())}`
  );
}

function serializeValue(val) {
  if (val === null || val === undefined) return null;
  if (Buffer.isBuffer(val)) return `[binary ${val.length} bytes]`;
  if (val instanceof Date) return formatDateTime(val);
  if (typeof val === 'object') return JSON.stringify(val);
  return val;
}

async function getExistingAllowedTables() {
  const [rows] = await pool.query(
    `SELECT TABLE_NAME AS table_name
     FROM INFORMATION_SCHEMA.TABLES
     WHERE TABLE_SCHEMA = DATABASE() AND TABLE_TYPE = 'BASE TABLE'`
  );
  const existing = new Set(rows.map((r) => r.table_name));
  return ALLOWED_TABLES.filter((t) => existing.has(t));
}

async function getTableMeta(tableName) {
  const allowed = await getExistingAllowedTables();
  if (!allowed.includes(tableName)) {
    return null;
  }

  const [cols] = await pool.query(
    `SELECT
       COLUMN_NAME AS name,
       DATA_TYPE AS data_type,
       COLUMN_TYPE AS column_type,
       IS_NULLABLE AS is_nullable,
       COLUMN_KEY AS column_key,
       EXTRA AS extra,
       COLUMN_DEFAULT AS column_default
     FROM INFORMATION_SCHEMA.COLUMNS
     WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = ?
     ORDER BY ORDINAL_POSITION`,
    [tableName]
  );

  const pkColumns = cols.filter((c) => c.column_key === 'PRI').map((c) => c.name);
  const primaryKey = pkColumns.length === 1 ? pkColumns[0] : null;
  const readOnly = READ_ONLY_TABLES.has(tableName);
  const canCreate = !readOnly && !NO_CREATE_TABLES.has(tableName);

  const visibleColumns = cols
    .filter((c) => !HIDDEN_COLUMNS.has(c.name.toLowerCase()))
    .map((c) => {
      const extra = String(c.extra || '').toLowerCase();
      const isAuto = extra.includes('auto_increment');
      const isGenerated = extra.includes('generated');
      const isBinary = BINARY_TYPES.has(String(c.data_type || '').toLowerCase());
      return {
        name: c.name,
        dataType: String(c.data_type || '').toLowerCase(),
        columnType: c.column_type,
        nullable: c.is_nullable === 'YES',
        isPrimary: c.name === primaryKey,
        hasDefault: c.column_default !== null || isAuto,
        editable: !readOnly && !isAuto && !isGenerated && !isBinary,
        creatable: canCreate && !isAuto && !isGenerated && !isBinary,
      };
    });

  return {
    table: tableName,
    primaryKey,
    readOnly,
    canCreate,
    columns: visibleColumns,
  };
}

function mapDbError(error, res, next) {
  switch (error?.code) {
    case 'ER_DUP_ENTRY':
      return res.status(409).json({ success: false, message: 'Giá trị bị trùng khóa duy nhất' });
    case 'ER_ROW_IS_REFERENCED_2':
      return res.status(409).json({
        success: false,
        message: 'Không thể xóa vì bản ghi đang được bảng khác tham chiếu',
      });
    case 'ER_NO_REFERENCED_ROW_2':
      return res.status(400).json({
        success: false,
        message: 'Giá trị khóa ngoại không tồn tại ở bảng tham chiếu',
      });
    case 'ER_BAD_NULL_ERROR':
      return res.status(400).json({ success: false, message: 'Thiếu giá trị cho trường bắt buộc' });
    case 'ER_TRUNCATED_WRONG_VALUE':
    case 'ER_TRUNCATED_WRONG_VALUE_FOR_FIELD':
    case 'ER_DATA_TOO_LONG':
    case 'WARN_DATA_TRUNCATED':
      return res.status(400).json({ success: false, message: 'Dữ liệu không đúng kiểu hoặc vượt độ dài' });
    default:
      return next(error);
  }
}

export async function login(req, res, next) {
  try {
    if (!isAdminConfigured()) {
      return res.status(503).json({
        success: false,
        message: 'Chưa cấu hình đầy đủ ADMIN_USERNAME, ADMIN_PASSWORD_HASH (bcrypt) và ADMIN_JWT_SECRET (>= 32 ký tự)',
      });
    }

    const clientKey = req.ip || req.socket.remoteAddress || 'unknown';
    const limit = checkLoginLimit(clientKey);
    if (!limit.allowed) {
      res.set('Retry-After', String(limit.retryAfterSec));
      return res.status(429).json({
        success: false,
        message: `Thử sai quá nhiều lần. Vui lòng chờ ${limit.retryAfterSec} giây.`,
      });
    }

    const { username, password } = req.body ?? {};
    if (
      typeof username !== 'string' ||
      typeof password !== 'string' ||
      username.length === 0 ||
      password.length === 0 ||
      password.length > 200
    ) {
      return res.status(400).json({
        success: false,
        message: 'Vui lòng nhập tên đăng nhập và mật khẩu',
      });
    }

    const userMatch = isSecretEqual(username.trim(), env.ADMIN.USERNAME);
    const passMatch = await bcrypt.compare(password, env.ADMIN.PASSWORD_HASH);
    if (!userMatch || !passMatch) {
      recordLoginFailure(clientKey);
      return res.status(401).json({
        success: false,
        message: 'Tài khoản hoặc mật khẩu quản trị không đúng',
      });
    }

    clearLoginLimit(clientKey);
    const token = jwt.sign(
      { sub: env.ADMIN.USERNAME, role: 'ADMIN', scope: 'admin' },
      env.ADMIN.JWT_SECRET,
      { algorithm: 'HS256', expiresIn: env.ADMIN.JWT_EXPIRES_IN }
    );

    res.cookie(ADMIN_COOKIE_NAME, token, {
      ...getAdminCookieOptions(),
      maxAge: parseMaxAgeMs(env.ADMIN.JWT_EXPIRES_IN),
    });

    return res.json({
      success: true,
      message: 'Đăng nhập quản trị thành công',
      data: { username: env.ADMIN.USERNAME },
    });
  } catch (error) {
    return next(error);
  }
}

export function logout(_req, res) {
  res.clearCookie(ADMIN_COOKIE_NAME, getAdminCookieOptions());
  return res.json({
    success: true,
    message: 'Đã đăng xuất',
    data: null,
  });
}

export function me(req, res) {
  return res.json({
    success: true,
    message: 'OK',
    data: { username: req.admin.username },
  });
}

export async function listTables(_req, res, next) {
  try {
    const tables = await getExistingAllowedTables();
    const results = [];
    for (const name of tables) {
      const [[countRow]] = await pool.query(`SELECT COUNT(*) AS total FROM ${quoteId(name)}`);
      results.push({
        name,
        rowCount: Number(countRow?.total || 0),
        readOnly: READ_ONLY_TABLES.has(name),
      });
    }
    return res.json({
      success: true,
      message: 'Lấy danh sách bảng thành công',
      data: { tables: results },
    });
  } catch (error) {
    return next(error);
  }
}

export async function getTableRows(req, res, next) {
  try {
    const meta = await getTableMeta(req.params.table);
    if (!meta) {
      return res.status(404).json({ success: false, message: 'Bảng không tồn tại hoặc không được phép truy cập' });
    }

    const page = Math.max(1, Number.parseInt(req.query.page, 10) || 1);
    const limit = Math.min(100, Math.max(1, Number.parseInt(req.query.limit, 10) || 20));
    const offset = (page - 1) * limit;
    const search = typeof req.query.q === 'string' ? req.query.q.trim().slice(0, 100) : '';

    const colNames = meta.columns.map((c) => c.name);
    const selectList = colNames.map(quoteId).join(', ');
    const whereClauses = [];
    const whereParams = [];

    if (search.length > 0) {
      const searchable = meta.columns.filter((c) => TEXT_TYPES.has(c.dataType));
      const orParts = searchable.map((c) => `${quoteId(c.name)} LIKE ?`);
      for (let i = 0; i < searchable.length; i += 1) {
        whereParams.push(`%${search}%`);
      }
      if (meta.primaryKey && /^\d+$/.test(search)) {
        orParts.push(`${quoteId(meta.primaryKey)} = ?`);
        whereParams.push(Number(search));
      }
      if (orParts.length > 0) {
        whereClauses.push(`(${orParts.join(' OR ')})`);
      }
    }

    const whereSql = whereClauses.length > 0 ? ` WHERE ${whereClauses.join(' AND ')}` : '';
    const requestedSort = typeof req.query.sort === 'string' ? req.query.sort : '';
    const sortCol = colNames.includes(requestedSort) ? requestedSort : meta.primaryKey;
    const sortDir = String(req.query.order || 'desc').toLowerCase() === 'asc' ? 'ASC' : 'DESC';
    const orderSql = sortCol ? ` ORDER BY ${quoteId(sortCol)} ${sortDir}` : '';

    const [[countRow]] = await pool.query(
      `SELECT COUNT(*) AS total FROM ${quoteId(meta.table)}${whereSql}`,
      whereParams
    );

    const [rawRows] = await pool.query(
      `SELECT ${selectList} FROM ${quoteId(meta.table)}${whereSql}${orderSql} LIMIT ? OFFSET ?`,
      [...whereParams, limit, offset]
    );

    const rows = rawRows.map((row) => {
      const clean = {};
      for (const name of colNames) {
        clean[name] = serializeValue(row[name]);
      }
      return clean;
    });

    const total = Number(countRow?.total || 0);
    return res.json({
      success: true,
      message: 'OK',
      data: {
        meta,
        rows,
        pagination: {
          page,
          limit,
          total,
          totalPages: Math.max(1, Math.ceil(total / limit)),
        },
      },
    });
  } catch (error) {
    return next(error);
  }
}

export async function createRow(req, res, next) {
  try {
    const meta = await getTableMeta(req.params.table);
    if (!meta) {
      return res.status(404).json({ success: false, message: 'Bảng không tồn tại hoặc không được phép' });
    }
    if (!meta.canCreate) {
      return res.status(403).json({ success: false, message: 'Bảng này không cho phép thêm mới trực tiếp' });
    }

    const body = req.body ?? {};
    const cols = [];
    const values = [];
    for (const col of meta.columns) {
      if (!col.creatable || !Object.prototype.hasOwnProperty.call(body, col.name)) continue;
      let val = body[col.name];
      if (val === '' && col.nullable) val = null;
      else if (val === '' && col.hasDefault) continue;
      cols.push(quoteId(col.name));
      values.push(val);
    }

    if (cols.length === 0) {
      return res.status(400).json({ success: false, message: 'Không có trường hợp lệ để thêm mới' });
    }

    const placeholders = cols.map(() => '?').join(', ');
    const [result] = await pool.query(
      `INSERT INTO ${quoteId(meta.table)} (${cols.join(', ')}) VALUES (${placeholders})`,
      values
    );

    return res.status(201).json({
      success: true,
      message: 'Đã thêm bản ghi mới',
      data: { insertId: result.insertId },
    });
  } catch (error) {
    return mapDbError(error, res, next);
  }
}

export async function updateRow(req, res, next) {
  try {
    const meta = await getTableMeta(req.params.table);
    if (!meta) {
      return res.status(404).json({ success: false, message: 'Bảng không tồn tại hoặc không được phép' });
    }
    if (meta.readOnly || !meta.primaryKey) {
      return res.status(403).json({ success: false, message: 'Bảng này chỉ cho phép xem' });
    }

    const body = req.body ?? {};
    const assignments = [];
    const values = [];
    for (const col of meta.columns) {
      if (!col.editable || col.isPrimary || !Object.prototype.hasOwnProperty.call(body, col.name)) {
        continue;
      }
      let val = body[col.name];
      if (val === '' && col.nullable) val = null;
      assignments.push(`${quoteId(col.name)} = ?`);
      values.push(val);
    }

    if (assignments.length === 0) {
      return res.status(400).json({ success: false, message: 'Không có trường hợp lệ nào được thay đổi' });
    }

    const [result] = await pool.query(
      `UPDATE ${quoteId(meta.table)} SET ${assignments.join(', ')} WHERE ${quoteId(meta.primaryKey)} = ?`,
      [...values, req.params.id]
    );

    if (result.affectedRows === 0) {
      return res.status(404).json({ success: false, message: 'Không tìm thấy bản ghi cần cập nhật' });
    }

    return res.json({
      success: true,
      message: 'Đã cập nhật bản ghi',
      data: { affectedRows: result.affectedRows },
    });
  } catch (error) {
    return mapDbError(error, res, next);
  }
}

export async function deleteRow(req, res, next) {
  try {
    const meta = await getTableMeta(req.params.table);
    if (!meta) {
      return res.status(404).json({ success: false, message: 'Bảng không tồn tại hoặc không được phép' });
    }
    if (meta.readOnly || !meta.primaryKey) {
      return res.status(403).json({ success: false, message: 'Bảng này chỉ cho phép xem' });
    }

    const [result] = await pool.query(
      `DELETE FROM ${quoteId(meta.table)} WHERE ${quoteId(meta.primaryKey)} = ?`,
      [req.params.id]
    );

    if (result.affectedRows === 0) {
      return res.status(404).json({ success: false, message: 'Không tìm thấy bản ghi cần xóa' });
    }

    return res.json({
      success: true,
      message: 'Đã xóa bản ghi',
      data: { affectedRows: result.affectedRows },
    });
  } catch (error) {
    return mapDbError(error, res, next);
  }
}