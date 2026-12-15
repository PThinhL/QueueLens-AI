import { pool } from '../config/db.js';

export async function withPasswordResetAccount(email, operation) {
  const connection = await pool.getConnection();
  try {
    await connection.beginTransaction();

    // Both issuance and consumption lock the same user row first, even before an OTP exists.
    const [[user]] = await connection.execute(
      `SELECT id, email, password_hash FROM users WHERE email = ? LIMIT 1 FOR UPDATE`,
      [email]
    );
    // The database collation can consider accented addresses equivalent.
    if (!user?.password_hash || user.email.toLowerCase() !== email) {
      await connection.commit();
      return null;
    }

    const [[reset]] = await connection.execute(
      `SELECT otp_verifier, failed_attempts, sends_in_window,
              expires_at > UTC_TIMESTAMP(6) AS active,
              resend_after > UTC_TIMESTAMP(6) AS cooling_down,
              send_window_ends_at > UTC_TIMESTAMP(6) AS in_send_window
       FROM password_resets WHERE user_id = ? FOR UPDATE`,
      [user.id]
    );
    const result = await operation(connection, user, reset);
    await connection.commit();
    return result;
  } catch (error) {
    await connection.rollback();
    throw error;
  } finally {
    connection.release();
  }
}

export async function saveResetCode(connection, userId, verifier, inSendWindow, sendCount) {
  await connection.execute(
    `INSERT INTO password_resets
       (user_id, otp_verifier, expires_at, failed_attempts, resend_after,
        send_window_ends_at, sends_in_window)
     VALUES (?, ?, UTC_TIMESTAMP(6) + INTERVAL 10 MINUTE, 0,
             UTC_TIMESTAMP(6) + INTERVAL 60 SECOND, UTC_TIMESTAMP(6) + INTERVAL 1 HOUR, 1)
     ON DUPLICATE KEY UPDATE
       otp_verifier = ?, expires_at = UTC_TIMESTAMP(6) + INTERVAL 10 MINUTE,
       failed_attempts = 0, resend_after = UTC_TIMESTAMP(6) + INTERVAL 60 SECOND,
       send_window_ends_at = IF(?, send_window_ends_at, UTC_TIMESTAMP(6) + INTERVAL 1 HOUR),
       sends_in_window = ?`,
    [userId, verifier, verifier, inSendWindow, sendCount]
  );
}

export async function recordIncorrectCode(connection, userId) {
  await connection.execute(
    'UPDATE password_resets SET failed_attempts = failed_attempts + 1 WHERE user_id = ?',
    [userId]
  );
}

export async function savePasswordAndConsumeCode(connection, userId, passwordHash) {
  await connection.execute('UPDATE users SET password_hash = ? WHERE id = ?', [passwordHash, userId]);
  await connection.execute('UPDATE password_resets SET otp_verifier = NULL WHERE user_id = ?', [userId]);
}
