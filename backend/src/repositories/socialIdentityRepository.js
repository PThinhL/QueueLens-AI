import { pool } from '../config/db.js';

export async function findSocialUser(provider, subject) {
  const [[user]] = await pool.execute(
    `SELECT u.id, u.email, u.full_name, u.created_at
     FROM user_social_identities AS i
     JOIN users AS u ON u.id = i.user_id
     WHERE i.provider = ? AND i.provider_subject = ?`,
    [provider, subject]
  );
  return user || null;
}

export async function createSocialUser({ provider, subject, email, fullName }) {
  const connection = await pool.getConnection();
  try {
    await connection.beginTransaction();
    const [insert] = await connection.execute(
      'INSERT INTO users (email, full_name, password_hash) VALUES (?, ?, NULL)',
      [email, fullName]
    );
    await connection.execute(
      'INSERT INTO user_social_identities (provider, provider_subject, user_id) VALUES (?, ?, ?)',
      [provider, subject, insert.insertId]
    );
    const [[user]] = await connection.execute(
      'SELECT id, email, full_name, created_at FROM users WHERE id = ?',
      [insert.insertId]
    );
    await connection.commit();
    return user;
  } catch (error) {
    await connection.rollback();
    throw error;
  } finally {
    connection.release();
  }
}
