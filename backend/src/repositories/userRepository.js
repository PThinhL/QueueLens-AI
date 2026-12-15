import { pool } from '../config/db.js';

export async function findUserByEmail(email) {
  const [rows] = await pool.execute(
    `SELECT id, email, password_hash, full_name, created_at
     FROM users
     WHERE email = ?
     LIMIT 1`,
    [email]
  );
  return rows[0] || null;
}

export async function findUserById(id) {
  const [rows] = await pool.execute(
    `SELECT id, email, full_name, created_at
     FROM users
     WHERE id = ?
     LIMIT 1`,
    [id]
  );
  return rows[0] || null;
}

export async function createUser({ email, passwordHash, fullName }) {
  const [result] = await pool.execute(
    `INSERT INTO users (email, password_hash, full_name)
     VALUES (?, ?, ?)`,
    [email, passwordHash, fullName]
  );
  return result.insertId;
}

export async function getUserStats(userId) {
  const [rows] = await pool.execute(
    `SELECT
       (SELECT COUNT(*) FROM queue_reports WHERE user_id = ?) AS total_reports,
       (SELECT COUNT(*) FROM wait_feedbacks WHERE user_id = ?) AS total_feedbacks,
       (SELECT COUNT(*) FROM locations WHERE created_by = ?) AS created_locations`,
    [userId, userId, userId]
  );
  return rows[0] || { total_reports: 0, total_feedbacks: 0, created_locations: 0 };
}