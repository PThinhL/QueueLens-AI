import { pool } from '../config/db.js';
//Kiểm tra lượt gửi báo cáo gần nhất của user tại cùng 1 quầy để chống spam
export async function findRecentReportByUserAndLocation(userId, locationId, cooldownSec, db = pool) {
  const [rows] = await db.execute(
    `SELECT
       id,
       created_at,
       TIMESTAMPDIFF(SECOND, created_at, NOW()) AS elapsed_sec
     FROM queue_reports
     WHERE user_id = ?
       AND location_id = ?
       AND created_at >= DATE_SUB(NOW(), INTERVAL ? SECOND)
     ORDER BY created_at DESC, id DESC
     LIMIT 1`,
    [userId, locationId, cooldownSec]
  );
  return rows[0] || null;
}

export async function createReport({
  locationId,
  userId,
  aiCount,
  confirmedCount,
  detectorModel,
  predictedWaitSec,
  crowdLevel,
}) {
  const [result] = await pool.execute(
    `INSERT INTO queue_reports (
       location_id, user_id, ai_count, confirmed_count,
       detector_model, predicted_wait_sec, crowd_level, status
     ) VALUES (?, ?, ?, ?, ?, ?, ?, 'WAITING')`,
    [
      locationId,
      userId,
      aiCount,
      confirmedCount,
      detectorModel,
      predictedWaitSec,
      crowdLevel,
    ]
  );
  return result.insertId;
}

export async function findReportById(reportId) {
  const [rows] = await pool.execute(
    `SELECT
       r.id,
       r.location_id,
       r.user_id,
       r.ai_count,
       r.confirmed_count,
       r.detector_model,
       r.predicted_wait_sec,
       r.crowd_level,
       r.status,
       r.created_at,
       l.name AS location_name,
       l.category_id,
       l.active_counters,
       l.avg_service_sec,
       l.sample_count,
       c.low_max,
       c.medium_max
     FROM queue_reports r
     INNER JOIN locations l ON r.location_id = l.id
     INNER JOIN counter_categories c ON l.category_id = c.id
     WHERE r.id = ?
     LIMIT 1`,
    [reportId]
  );
  return rows[0] || null;
}

export async function lockReportForConfirmation(reportId, connection) {
  const [[report]] = await connection.execute(
    `SELECT id, location_id, user_id, ai_count, confirmed_count, status
     FROM queue_reports WHERE id = ? FOR UPDATE`,
    [reportId]
  );
  return report || null;
}

export async function reassignReportLocation({
  reportId,
  newLocationId,
  predictedWaitSec,
  crowdLevel,
}, db = pool) {
  const [result] = await db.execute(
    `UPDATE queue_reports
     SET location_id = ?, predicted_wait_sec = ?, crowd_level = ?
     WHERE id = ?`,
    [newLocationId, predictedWaitSec, crowdLevel, reportId]
  );
  return result.affectedRows > 0;
}

export async function getLocationHistory(locationId, limit = 10) {
  const safeLimit = Math.max(1, Math.min(50, Number(limit) || 10));
  const [rows] = await pool.execute(
    `SELECT
       r.id,
       r.ai_count,
       r.confirmed_count,
       r.predicted_wait_sec,
       r.crowd_level,
       r.status,
       r.created_at,
       TIMESTAMPDIFF(MINUTE, r.created_at, NOW()) AS minutes_ago,
       u.full_name AS reporter_name,
       wf.actual_wait_sec
     FROM queue_reports r
     INNER JOIN users u ON r.user_id = u.id
     LEFT JOIN wait_feedbacks wf ON wf.report_id = r.id
     WHERE r.location_id = ?
     ORDER BY r.created_at DESC, r.id DESC
     LIMIT ?`,
    [locationId, String(safeLimit)]
  );
  return rows;
}


//Transaction cập nhật vòng lặp tự học EMA khi người dùng bấm "Đã đến lượt":
//1. Đánh dấu report sang COMPLETED (chống gửi trùng lặp đồng thời)
//2. Lưu bản ghi phản hồi vào wait_feedbacks
//3. Cập nhật avg_service_sec mới & tăng sample_count trong locations
export async function submitFeedbackTransaction({
  reportId,
  locationId,
  userId,
  actualWaitSec,
  newAvgServiceSec,
}) {
  const connection = await pool.getConnection();
  try {
    await connection.beginTransaction();

    const [updateReportRes] = await connection.execute(
      `UPDATE queue_reports
       SET status = 'COMPLETED'
       WHERE id = ? AND status = 'WAITING'`,
      [reportId]
    );

    if (updateReportRes.affectedRows === 0) {
      throw new Error('REPORT_ALREADY_COMPLETED');
    }

    const [insertFeedbackRes] = await connection.execute(
      `INSERT INTO wait_feedbacks (report_id, location_id, user_id, actual_wait_sec)
       VALUES (?, ?, ?, ?)`,
      [reportId, locationId, userId, actualWaitSec]
    );

    await connection.execute(
      `UPDATE locations
       SET avg_service_sec = ?, sample_count = sample_count + 1
       WHERE id = ?`,
      [newAvgServiceSec, locationId]
    );

    await connection.commit();
    return insertFeedbackRes.insertId;
  } catch (error) {
    await connection.rollback();
    throw error;
  } finally {
    connection.release();
  }
}
