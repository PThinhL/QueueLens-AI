const EARTH_RADIUS_M = 6371000;

function toRadians(degrees) {
  return (degrees * Math.PI) / 180;
}

//Tính khoảng cách giữa 2 tọa độ GPS theo công thức Haversine (mét)
export function calculateHaversineMeters(lat1, lng1, lat2, lng2) {
  const dLat = toRadians(Number(lat2) - Number(lat1));
  const dLng = toRadians(Number(lng2) - Number(lng1));

  const rLat1 = toRadians(Number(lat1));
  const rLat2 = toRadians(Number(lat2));

  const a =
    Math.sin(dLat / 2) * Math.sin(dLat / 2) +
    Math.cos(rLat1) * Math.cos(rLat2) * Math.sin(dLng / 2) * Math.sin(dLng / 2);

  const c = 2 * Math.atan2(Math.sqrt(a), Math.sqrt(1 - a));
  return EARTH_RADIUS_M * c;
}

//Tính khoảng cách giữa 2 tọa độ GPS (đơn vị: kilomet)
export function calculateHaversineKm(lat1, lng1, lat2, lng2) {
  return calculateHaversineMeters(lat1, lng1, lat2, lng2) / 1000;
}

//Chuẩn hóa cột JSON embedding_vector từ MariaDB về mảng số thực
export function parseEmbeddingVector(rawVector) {
  if (!rawVector) return null;

  if (Array.isArray(rawVector)) {
    return rawVector;
  }

  if (typeof rawVector === 'string') {
    try {
      const parsed = JSON.parse(rawVector);
      return Array.isArray(parsed) ? parsed : null;
    } catch {
      return null;
    }
  }

  return null;
}

//Tính độ tương đồng Cosine Similarity giữa 2 vector đặc trưng (hỗ trợ mọi số chiều, VD: 1280)
//Trả về giá trị trong đoạn [-1, 1], hoặc null nếu không hợp lệ / lệch chiều
export function cosineSimilarity(vecA, vecB) {
  if (!Array.isArray(vecA) || !Array.isArray(vecB)) return null;
  if (vecA.length === 0 || vecA.length !== vecB.length) return null;

  let dotProduct = 0;
  let normA = 0;
  let normB = 0;

  for (let i = 0; i < vecA.length; i += 1) {
    const a = vecA[i];
    const b = vecB[i];
    if (!Number.isFinite(a) || !Number.isFinite(b)) return null;
    dotProduct += a * b;
    normA += a * a;
    normB += b * b;
  }

  const product = Math.sqrt(normA) * Math.sqrt(normB);
  if (!Number.isFinite(product) || product === 0 || !Number.isFinite(dotProduct)) return null;
  const similarity = dotProduct / product;
  return Math.max(-1, Math.min(1, similarity));
}
