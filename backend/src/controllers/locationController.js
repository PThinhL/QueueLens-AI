import env from '../config/env.js';
import { AppError } from '../utils/AppError.js';
import { sendCreated, sendSuccess } from '../utils/responseHelper.js';
import { findLocationById } from '../repositories/locationRepository.js';
import { getLocationHistory } from '../repositories/reportRepository.js';
import {
  confirmOrOverrideLocation,
  getNearbyLocations,
  resolveLocationAndEstimate,
} from '../services/locationMatcher.js';

export async function resolveAndEstimate(req, res, next) {
  try {
    const {
      lat,
      lng,
      ai_count: aiCount,
      confirmed_count: confirmedCount,
      detector_model: detectorModel,
      embedding_vector: embeddingVector,
      embedder_version: embedderVersion,
      suggested_category: suggestedCategory,
      location_name: locationName,
    } = req.body;

    const result = await resolveLocationAndEstimate({
      userId: req.user.id,
      lat,
      lng,
      aiCount,
      confirmedCount,
      detectorModel,
      embeddingVector,
      embedderVersion,
      suggestedCategory,
      locationName,
    });

    return sendCreated(
      res,
      result,
      'Định danh quầy và dự đoán thời gian chờ thành công'
    );
  } catch (error) {
    return next(error);
  }
}

export async function confirmOverride(req, res, next) {
  try {
    const {
      report_id: reportId,
      selected_location_id: selectedLocationId,
      new_location_name: newLocationName,
      category_id: categoryId,
      embedding_vector: embeddingVector,
      embedder_version: embedderVersion,
      lat,
      lng,
    } = req.body;

    const result = await confirmOrOverrideLocation({
      userId: req.user.id,
      reportId,
      selectedLocationId,
      newLocationName,
      categoryId,
      embeddingVector,
      embedderVersion,
      lat,
      lng,
    });

    return sendSuccess(res, result, 'Cập nhật thông tin quầy thành công');
  } catch (error) {
    return next(error);
  }
}

export async function getNearby(req, res, next) {
  try {
    const { lat, lng, radius_km: radiusKm } = req.query;

    const locations = await getNearbyLocations({
      lat,
      lng,
      radiusKm,
    });

    return sendSuccess(
      res,
      {
        total: locations.length,
        locations,
      },
      'Lấy danh sách quầy lân cận thành công'
    );
  } catch (error) {
    return next(error);
  }
}

export async function getHistory(req, res, next) {
  try {
    const { id: locationId } = req.params;
    const { limit } = req.query;

    const location = await findLocationById(locationId);
    if (!location) {
      throw new AppError('Không tìm thấy địa điểm', 404, 'LOCATION_NOT_FOUND');
    }

    const staleLimitMin = env.QUEUE_CONFIG.STALE_REPORT_MIN;
    const rows = await getLocationHistory(locationId, limit);

    const history = rows.map((row) => {
      const minutesAgo = Number(row.minutes_ago);
      return {
        id: row.id,
        ai_count: Number(row.ai_count),
        confirmed_count: Number(row.confirmed_count),
        predicted_wait_sec: Number(row.predicted_wait_sec),
        actual_wait_sec:
          row.actual_wait_sec !== null ? Number(row.actual_wait_sec) : null,
        crowd_level: row.crowd_level,
        status: row.status,
        reporter_name: row.reporter_name,
        created_at: row.created_at,
        minutes_ago: minutesAgo,
        is_stale: minutesAgo > staleLimitMin,
      };
    });

    return sendSuccess(
      res,
      {
        location: {
          id: location.id,
          name: location.name,
          category_id: location.category_id,
          category_name: location.category_name,
          avg_service_sec: Number(location.avg_service_sec),
          active_counters: Number(location.active_counters),
          sample_count: Number(location.sample_count),
        },
        history,
      },
      'Lấy lịch sử quét hàng chờ thành công'
    );
  } catch (error) {
    return next(error);
  }
}
