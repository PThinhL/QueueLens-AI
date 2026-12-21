import jwt from 'jsonwebtoken';
import env from '../config/env.js';

export const ADMIN_COOKIE_NAME = 'ql_admin_token';

const MAX_FAILED_ATTEMPTS = 5;
const WINDOW_MS = 15 * 60 * 1000;
const failedAttempts = new Map();

export function isAdminConfigured() {
  return (
    env.ADMIN.USERNAME.length > 0 &&
    env.ADMIN.PASSWORD_HASH.startsWith('$2') &&
    env.ADMIN.JWT_SECRET.length >= 32
  );
}

export function getAdminCookieOptions() {
  return {
    httpOnly: true,
    sameSite: 'strict',
    secure: env.ADMIN.COOKIE_SECURE,
    path: '/api/admin',
  };
}

export function parseCookieToken(cookieHeader, name = ADMIN_COOKIE_NAME) {
  if (!cookieHeader) return null;
  const pairs = cookieHeader.split(';');
  for (const pair of pairs) {
    const idx = pair.indexOf('=');
    if (idx === -1) continue;
    const key = pair.slice(0, idx).trim();
    if (key !== name) continue;
    const raw = pair.slice(idx + 1).trim();
    try {
      return decodeURIComponent(raw);
    } catch {
      return null;
    }
  }
  return null;
}

export function checkLoginLimit(clientKey) {
  const now = Date.now();
  const entry = failedAttempts.get(clientKey);
  if (!entry) return { allowed: true };
  if (now >= entry.resetAt) {
    failedAttempts.delete(clientKey);
    return { allowed: true };
  }
  if (entry.count >= MAX_FAILED_ATTEMPTS) {
    const retryAfterSec = Math.ceil((entry.resetAt - now) / 1000);
    return { allowed: false, retryAfterSec };
  }
  return { allowed: true };
}

export function recordLoginFailure(clientKey) {
  const now = Date.now();
  if (failedAttempts.size > 500) {
    for (const [k, v] of failedAttempts.entries()) {
      if (now >= v.resetAt) failedAttempts.delete(k);
    }
  }
  const entry = failedAttempts.get(clientKey);
  if (!entry || now >= entry.resetAt) {
    failedAttempts.set(clientKey, { count: 1, resetAt: now + WINDOW_MS });
  } else {
    entry.count += 1;
  }
}

export function clearLoginLimit(clientKey) {
  failedAttempts.delete(clientKey);
}

export function requireCsrfHeader(req, res, next) {
  const isMutating = ['POST', 'PUT', 'PATCH', 'DELETE'].includes(req.method);
  if (isMutating && req.get('X-Admin-Request') !== '1') {
    return res.status(403).json({
      success: false,
      message: 'Thiếu header xác thực yêu cầu quản trị (X-Admin-Request)',
    });
  }
  return next();
}

export function requireAdmin(req, res, next) {
  if (!isAdminConfigured()) {
    return res.status(503).json({
      success: false,
      message: 'Admin chưa được cấu hình đủ trong .env',
    });
  }

  const token = parseCookieToken(req.headers.cookie);
  if (!token) {
    return res.status(401).json({
      success: false,
      message: 'Chưa đăng nhập trang quản trị',
    });
  }

  try {
    const payload = jwt.verify(token, env.ADMIN.JWT_SECRET, {
      algorithms: ['HS256'],
    });
    if (
      payload.scope !== 'admin' ||
      payload.role !== 'ADMIN' ||
      payload.sub !== env.ADMIN.USERNAME
    ) {
      return res.status(403).json({
        success: false,
        message: 'Token không có quyền quản trị',
      });
    }
    req.admin = { username: payload.sub };
    return next();
  } catch {
    return res.status(401).json({
      success: false,
      message: 'Phiên quản trị không hợp lệ hoặc đã hết hạn',
    });
  }
}