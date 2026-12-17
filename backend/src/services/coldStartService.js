import env from '../config/env.js';
import { AppError } from '../utils/AppError.js';
import {
  createLocation,
  findLocationById,
  findNearestLocationByCategoryKm,
  getCategoryById,
} from '../repositories/locationRepository.js';

const MIN_RELIABLE_SAMPLES = 3;

//Xử lý địa điểm mới (Cold Start 2 tầng dự phòng):
//1. Tìm quầy cùng nhóm gần nhất trong bán kính 5km (đã có >= 3 lượt feedback) để kế thừa tốc độ phục vụ
//2. Nếu là vùng trắng (> 5km), dùng tốc độ phục vụ mặc định của nhóm quầy đó
export async function resolveColdStartLocation({
  userId,
  lat,
  lng,
  suggestedCategory,
  locationName,
  embeddingVector = null,
  embedderVersion = env.AI_CONFIG.EMBEDDER_VERSION,
}, db) {
  const category = await getCategoryById(suggestedCategory, db);
  if (!category) {
    throw new AppError('Nhóm quầy không hợp lệ', 400, 'INVALID_CATEGORY');
  }

  const maxRadiusKm = env.AI_CONFIG.COLD_START_RADIUS_KM;
  const nearestPeer = await findNearestLocationByCategoryKm(
    category.id,
    lat,
    lng,
    maxRadiusKm,
    MIN_RELIABLE_SAMPLES,
    db
  );

  let initialAvgServiceSec = Number(category.default_service_sec);
  let inheritanceSource = null;

  if (nearestPeer) {
    initialAvgServiceSec = Number(nearestPeer.avg_service_sec);
    inheritanceSource = {
      type: 'NEARBY_CATEGORY_PEER',
      source_location_id: nearestPeer.id,
      source_location_name: nearestPeer.name,
      distance_km: Math.round(Number(nearestPeer.distance_km) * 100) / 100,
      inherited_avg_service_sec: initialAvgServiceSec,
    };
  } else {
    inheritanceSource = {
      type: 'CATEGORY_DEFAULT',
      category_id: category.id,
      category_name: category.name,
      inherited_avg_service_sec: initialAvgServiceSec,
    };
  }

  const resolvedName =
    locationName && locationName.trim().length > 0
      ? locationName.trim()
      : `Quầy ${category.name} (${Number(lat).toFixed(4)}, ${Number(lng).toFixed(4)})`;

  const newLocationId = await createLocation({
    name: resolvedName,
    categoryId: category.id,
    lat,
    lng,
    embeddingVector,
    embedderVersion,
    activeCounters: 1,
    avgServiceSec: initialAvgServiceSec,
    sampleCount: 0,
    createdBy: userId,
  }, db);

  const createdLocation = await findLocationById(newLocationId, db);

  return {
    location: createdLocation,
    inheritanceSource,
  };
}
