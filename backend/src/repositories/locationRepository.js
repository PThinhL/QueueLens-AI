import { pool } from '../config/db.js';

export async function getCategoryById(categoryId, db = pool) {
  const [rows] = await db.execute(
    `SELECT id, name, default_service_sec, low_max, medium_max
     FROM counter_categories
     WHERE id = ?
     LIMIT 1`,
    [categoryId]
  );
  return rows[0] || null;
}

export async function getAllCategories() {
  const [rows] = await pool.execute(
    `SELECT id, name, default_service_sec, low_max, medium_max
     FROM counter_categories
     ORDER BY id ASC`
  );
  return rows;
}

export async function findLocationById(locationId, db = pool) {
  const [rows] = await db.execute(
    `SELECT
       l.id,
       l.name,
       l.category_id,
       c.name AS category_name,
       c.default_service_sec,
       c.low_max,
       c.medium_max,
       l.lat,
       l.lng,
       l.embedding_vector,
       l.embedder_version,
       l.active_counters,
       l.avg_service_sec,
       l.sample_count,
       l.created_by,
       l.created_at,
       l.updated_at
     FROM locations l
     INNER JOIN counter_categories c ON l.category_id = c.id
     WHERE l.id = ?
     LIMIT 1`,
    [locationId]
  );
  return rows[0] || null;
}

//Tầng 1: Tìm các quầy nằm trong bán kính (mét) bằng công thức Haversine
export async function findLocationsWithinRadiusMeters(lat, lng, radiusMeters) {
  const [rows] = await pool.execute(
    `SELECT * FROM (
       SELECT
         l.id,
         l.name,
         l.category_id,
         c.name AS category_name,
         c.default_service_sec,
         c.low_max,
         c.medium_max,
         l.lat,
         l.lng,
         l.embedding_vector,
         l.embedder_version,
         l.active_counters,
         l.avg_service_sec,
         l.sample_count,
         (6371000 * ACOS(
           LEAST(1.0, GREATEST(-1.0,
             COS(RADIANS(?)) * COS(RADIANS(l.lat)) * COS(RADIANS(l.lng) - RADIANS(?)) +
             SIN(RADIANS(?)) * SIN(RADIANS(l.lat))
           ))
         )) AS distance_m
       FROM locations l
       INNER JOIN counter_categories c ON l.category_id = c.id
     ) AS candidates
     WHERE distance_m <= ?
     ORDER BY distance_m ASC`,
    [lat, lng, lat, radiusMeters]
  );
  return rows;
}

//Cold Start (Tầng 2): Tìm quầy cùng nhóm gần nhất trong bán kính (km) để kế thừa tốc độ phục vụ
export async function findNearestLocationByCategoryKm(
  categoryId,
  lat,
  lng,
  maxRadiusKm,
  minSampleCount = 1,
  db = pool
) {
  const [rows] = await db.execute(
    `SELECT * FROM (
       SELECT
         l.id,
         l.name,
         l.category_id,
         l.avg_service_sec,
         l.sample_count,
         (6371 * ACOS(
           LEAST(1.0, GREATEST(-1.0,
             COS(RADIANS(?)) * COS(RADIANS(l.lat)) * COS(RADIANS(l.lng) - RADIANS(?)) +
             SIN(RADIANS(?)) * SIN(RADIANS(l.lat))
           ))
         )) AS distance_km
       FROM locations l
       WHERE l.category_id = ?
         AND l.sample_count >= ?
     ) AS nearby_same_cat
     WHERE distance_km <= ?
     ORDER BY distance_km ASC
     LIMIT 1`,
    [lat, lng, lat, categoryId, minSampleCount, maxRadiusKm]
  );
  return rows[0] || null;
}

export async function createLocation({
  name,
  categoryId,
  lat,
  lng,
  embeddingVector = null,
  embedderVersion = 'mobilenet_v3_large_1280',
  activeCounters = 1,
  avgServiceSec,
  sampleCount = 0,
  createdBy = null,
}, db = pool) {
  const serializedVector = Array.isArray(embeddingVector)
    ? JSON.stringify(embeddingVector)
    : null;

  const [result] = await db.execute(
    `INSERT INTO locations (
       name, category_id, lat, lng,
       embedding_vector, embedder_version,
       active_counters, avg_service_sec, sample_count, created_by
     ) VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?)`,
    [
      name,
      categoryId,
      lat,
      lng,
      serializedVector,
      embedderVersion,
      activeCounters,
      avgServiceSec,
      sampleCount,
      createdBy,
    ]
  );

  return result.insertId;
}


//Bổ sung vector đặc trưng cho các quầy mẫu khởi tạo ban đầu chưa có embedding
export async function updateLocationEmbeddingIfEmpty(
  locationId,
  embeddingVector,
  embedderVersion,
  db = pool
) {
  if (!Array.isArray(embeddingVector)) return false;

  const [result] = await db.execute(
    `UPDATE locations
     SET embedding_vector = ?, embedder_version = ?
     WHERE id = ? AND embedding_vector IS NULL`,
    [JSON.stringify(embeddingVector), embedderVersion, locationId]
  );

  return result.affectedRows > 0;
}

//Lấy danh sách các quầy lân cận kèm báo cáo trạng thái mới nhất của từng quầy
export async function findNearbyLocationsWithLatestReport(lat, lng, radiusKm) {
  const [rows] = await pool.execute(
    `SELECT * FROM (
       SELECT
         l.id,
         l.name,
         l.category_id,
         c.name AS category_name,
         c.low_max,
         c.medium_max,
         l.lat,
         l.lng,
         l.active_counters,
         l.avg_service_sec,
         l.sample_count,
         (6371 * ACOS(
           LEAST(1.0, GREATEST(-1.0,
             COS(RADIANS(?)) * COS(RADIANS(l.lat)) * COS(RADIANS(l.lng) - RADIANS(?)) +
             SIN(RADIANS(?)) * SIN(RADIANS(l.lat))
           ))
         )) AS distance_km,
         r.id AS latest_report_id,
         r.confirmed_count AS latest_confirmed_count,
         r.predicted_wait_sec AS latest_predicted_wait_sec,
         r.crowd_level AS latest_crowd_level,
         r.created_at AS latest_reported_at,
         TIMESTAMPDIFF(MINUTE, r.created_at, NOW()) AS minutes_since_report
       FROM locations l
       INNER JOIN counter_categories c ON l.category_id = c.id
       LEFT JOIN queue_reports r ON r.id = (
         SELECT qr.id
         FROM queue_reports qr
         WHERE qr.location_id = l.id
         ORDER BY qr.created_at DESC, qr.id DESC
         LIMIT 1
       )
     ) AS nearby_list
     WHERE distance_km <= ?
     ORDER BY distance_km ASC`,
    [lat, lng, lat, radiusKm]
  );
  return rows;
}
