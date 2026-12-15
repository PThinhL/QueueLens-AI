import env from '../config/env.js';
import { AppError } from '../utils/AppError.js';
import {
  cosineSimilarity,
  parseEmbeddingVector,
} from '../utils/mathUtils.js';
import {
  findLocationById,
  findLocationsWithinRadiusMeters,
  findNearbyLocationsWithLatestReport,
  updateLocationEmbeddingIfEmpty,
} from '../repositories/locationRepository.js';
import {
  createReport,
  findReportById,
  reassignReportLocation,
} from '../repositories/reportRepository.js';
import { resolveColdStartLocation } from './coldStartService.js';
import { checkReportSpamCooldown } from './antiSpamService.js';
import { calculateWaitEstimate } from './waitEstimator.js';

//Định danh quầy 2 tầng (GPS 150m -> Cosine Similarity) & tạo lượt dự đoán thời gian chờ:
//Nếu có quầy trong bán kính 150m: trả về Top 3 quầy lân cận để người dùng xác nhận
//Nếu không có quầy nào trong 150m: chạy thẳng luồng Cold Start tạo quầy mới
export async function resolveLocationAndEstimate({
  userId,
  lat,
  lng,
  aiCount,
  confirmedCount,
  detectorModel,
  embeddingVector,
  embedderVersion,
  suggestedCategory,
  locationName,
}) {
  const radiusMeters = env.AI_CONFIG.GPS_RADIUS_M;
  const similarityThreshold = env.AI_CONFIG.SIMILARITY_THRESHOLD;
  const activeEmbedderVersion = embedderVersion || env.AI_CONFIG.EMBEDDER_VERSION;

  const candidates = await findLocationsWithinRadiusMeters(lat, lng, radiusMeters);

  //Trường hợp 1: Có ít nhất 1 quầy trong bán kính 150m -> Trả Top 3 để user chọn
  if (candidates.length > 0) {
    const scoredCandidates = candidates.map((item) => {
      const storedVector = parseEmbeddingVector(item.embedding_vector);
      const isSameModel =
        !item.embedder_version || item.embedder_version === activeEmbedderVersion;

      const similarity =
        embeddingVector && storedVector && isSameModel
          ? cosineSimilarity(embeddingVector, storedVector)
          : null;

      return {
        id: item.id,
        name: item.name,
        category_id: item.category_id,
        category_name: item.category_name,
        distance_m: Math.round(Number(item.distance_m) * 10) / 10,
        similarity: similarity !== null ? Math.round(similarity * 10000) / 10000 : null,
        avg_service_sec: Number(item.avg_service_sec),
        active_counters: Number(item.active_counters),
        low_max: Number(item.low_max),
        medium_max: Number(item.medium_max),
        sample_count: Number(item.sample_count),
      };
    });

    //Ưu tiên quầy có độ tương đồng ảnh cao hơn, nếu chưa có embedding thì xếp theo khoảng cách GPS gần nhất
    scoredCandidates.sort((a, b) => {
      if (a.similarity !== null && b.similarity !== null) {
        if (Math.abs(b.similarity - a.similarity) > 0.02) {
          return b.similarity - a.similarity;
        }
      }
      return a.distance_m - b.distance_m;
    });

    const top3Candidates = scoredCandidates.slice(0, 3);
    const primaryCandidate = top3Candidates[0];
    const isStrongEmbeddingMatch =
      primaryCandidate.similarity !== null &&
      primaryCandidate.similarity >= similarityThreshold;

    //Kiểm tra chống spam báo cáo trên quầy được chọn mặc định
    await checkReportSpamCooldown(userId, primaryCandidate.id);

    //Nếu quầy mẫu khởi tạo chưa có vector embedding và client có gửi lên -> bổ sung tự động
    if (embeddingVector) {
      await updateLocationEmbeddingIfEmpty(
        primaryCandidate.id,
        embeddingVector,
        activeEmbedderVersion
      );
    }

    const estimation = calculateWaitEstimate({
      confirmedCount,
      avgServiceSec: primaryCandidate.avg_service_sec,
      activeCounters: primaryCandidate.active_counters,
      lowMax: primaryCandidate.low_max,
      mediumMax: primaryCandidate.medium_max,
    });

    const reportId = await createReport({
      locationId: primaryCandidate.id,
      userId,
      aiCount,
      confirmedCount,
      detectorModel,
      predictedWaitSec: estimation.predictedWaitSec,
      crowdLevel: estimation.crowdLevel,
    });

    return {
      report_id: reportId,
      location: {
        id: primaryCandidate.id,
        name: primaryCandidate.name,
        category_id: primaryCandidate.category_id,
        category_name: primaryCandidate.category_name,
        distance_m: primaryCandidate.distance_m,
        avg_service_sec: primaryCandidate.avg_service_sec,
        active_counters: primaryCandidate.active_counters,
        sample_count: primaryCandidate.sample_count,
        is_new_location: false,
        inheritance_source: null,
      },
      estimation: {
        ai_count: aiCount,
        confirmed_count: confirmedCount,
        predicted_wait_sec: estimation.predictedWaitSec,
        crowd_level: estimation.crowdLevel,
      },
      matching: {
        match_mode: isStrongEmbeddingMatch ? 'GPS_AND_EMBEDDING' : 'GPS_TOP3_SELECTION',
        requires_user_confirmation: true,
        top_candidates: top3Candidates,
      },
    };
  }

  //Trường hợp 2: Không có quầy nào trong bán kính 150m -> Chạy thẳng Cold Start
  const coldStartResult = await resolveColdStartLocation({
    userId,
    lat,
    lng,
    suggestedCategory,
    locationName,
    embeddingVector,
    embedderVersion: activeEmbedderVersion,
  });

  const { location: createdLocation, inheritanceSource } = coldStartResult;

  const estimation = calculateWaitEstimate({
    confirmedCount,
    avgServiceSec: createdLocation.avg_service_sec,
    activeCounters: createdLocation.active_counters,
    lowMax: createdLocation.low_max,
    mediumMax: createdLocation.medium_max,
  });

  const reportId = await createReport({
    locationId: createdLocation.id,
    userId,
    aiCount,
    confirmedCount,
    detectorModel,
    predictedWaitSec: estimation.predictedWaitSec,
    crowdLevel: estimation.crowdLevel,
  });

  return {
    report_id: reportId,
    location: {
      id: createdLocation.id,
      name: createdLocation.name,
      category_id: createdLocation.category_id,
      category_name: createdLocation.category_name,
      distance_m: 0,
      avg_service_sec: Number(createdLocation.avg_service_sec),
      active_counters: Number(createdLocation.active_counters),
      sample_count: Number(createdLocation.sample_count),
      is_new_location: true,
      inheritance_source: inheritanceSource,
    },
    estimation: {
      ai_count: aiCount,
      confirmed_count: confirmedCount,
      predicted_wait_sec: estimation.predictedWaitSec,
      crowd_level: estimation.crowdLevel,
    },
    matching: {
      match_mode: 'COLD_START_DIRECT',
      requires_user_confirmation: false,
      top_candidates: [],
    },
  };
}

//Xử lý khi người dùng chọn lại 1 trong Top 3 quầy lân cận hoặc tạo quầy mới tại điểm đang đứng
export async function confirmOrOverrideLocation({
  userId,
  reportId,
  selectedLocationId,
  newLocationName,
  categoryId,
  embeddingVector,
}) {
  const report = await findReportById(reportId);
  if (!report) {
    throw new AppError('Không tìm thấy lượt quét cần cập nhật', 404, 'REPORT_NOT_FOUND');
  }

  if (report.user_id !== userId) {
    throw new AppError(
      'Bạn không có quyền chỉnh sửa địa điểm của lượt quét này',
      403,
      'FORBIDDEN_REPORT_ACCESS'
    );
  }

  if (report.status !== 'WAITING') {
    throw new AppError(
      'Lượt quét này đã kết thúc, không thể thay đổi địa điểm',
      409,
      'REPORT_ALREADY_CLOSED'
    );
  }

  let targetLocation = null;
  let isNewLocation = false;
  let inheritanceSource = null;

  if (selectedLocationId) {
    targetLocation = await findLocationById(selectedLocationId);
    if (!targetLocation) {
      throw new AppError('Địa điểm được chọn không tồn tại', 404, 'LOCATION_NOT_FOUND');
    }

    if (targetLocation.id !== report.location_id) {
      await checkReportSpamCooldown(userId, targetLocation.id);
    }

    if (embeddingVector) {
      await updateLocationEmbeddingIfEmpty(
        targetLocation.id,
        embeddingVector,
        env.AI_CONFIG.EMBEDDER_VERSION
      );
    }
  } else {
    const currentLocation = await findLocationById(report.location_id);
    const coldStartResult = await resolveColdStartLocation({
      userId,
      lat: currentLocation.lat,
      lng: currentLocation.lng,
      suggestedCategory: categoryId,
      locationName: newLocationName,
      embeddingVector: embeddingVector || null,
      embedderVersion: env.AI_CONFIG.EMBEDDER_VERSION,
    });

    targetLocation = coldStartResult.location;
    inheritanceSource = coldStartResult.inheritanceSource;
    isNewLocation = true;
  }

  const estimation = calculateWaitEstimate({
    confirmedCount: report.confirmed_count,
    avgServiceSec: targetLocation.avg_service_sec,
    activeCounters: targetLocation.active_counters,
    lowMax: targetLocation.low_max,
    mediumMax: targetLocation.medium_max,
  });

  await reassignReportLocation({
    reportId: report.id,
    newLocationId: targetLocation.id,
    predictedWaitSec: estimation.predictedWaitSec,
    crowdLevel: estimation.crowdLevel,
  });

  return {
    report_id: report.id,
    location: {
      id: targetLocation.id,
      name: targetLocation.name,
      category_id: targetLocation.category_id,
      category_name: targetLocation.category_name,
      avg_service_sec: Number(targetLocation.avg_service_sec),
      active_counters: Number(targetLocation.active_counters),
      sample_count: Number(targetLocation.sample_count),
      is_new_location: isNewLocation,
      inheritance_source: inheritanceSource,
    },
    estimation: {
      ai_count: report.ai_count,
      confirmed_count: report.confirmed_count,
      predicted_wait_sec: estimation.predictedWaitSec,
      crowd_level: estimation.crowdLevel,
    },
  };
}

//Lấy danh sách các quầy trong bán kính (km) kèm trạng thái báo cáo mới nhất & cảnh báo dữ liệu cũ (>15p)
export async function getNearbyLocations({ lat, lng, radiusKm }) {
  const staleLimitMin = env.QUEUE_CONFIG.STALE_REPORT_MIN;
  const rows = await findNearbyLocationsWithLatestReport(lat, lng, radiusKm);

  return rows.map((row) => {
    const hasReport = row.latest_report_id !== null;
    const minutesAgo = hasReport ? Number(row.minutes_since_report) : null;
    const isStale = hasReport && minutesAgo > staleLimitMin;

    return {
      id: row.id,
      name: row.name,
      category_id: row.category_id,
      category_name: row.category_name,
      lat: Number(row.lat),
      lng: Number(row.lng),
      distance_km: Math.round(Number(row.distance_km) * 100) / 100,
      active_counters: Number(row.active_counters),
      avg_service_sec: Number(row.avg_service_sec),
      sample_count: Number(row.sample_count),
      latest_status: hasReport
        ? {
            report_id: row.latest_report_id,
            confirmed_count: Number(row.latest_confirmed_count),
            predicted_wait_sec: Number(row.latest_predicted_wait_sec),
            crowd_level: row.latest_crowd_level,
            reported_at: row.latest_reported_at,
            minutes_ago: minutesAgo,
            is_stale: isStale,
          }
        : null,
    };
  });
}