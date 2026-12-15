import env from '../config/env.js';
import { AppError } from '../utils/AppError.js';
import {
  findReportById,
  submitFeedbackTransaction,
} from '../repositories/reportRepository.js';

//Phân loại mức độ đông đúc (LOW / MEDIUM / HIGH) dựa trên ngưỡng của nhóm quầy
export function classifyCrowdLevel(confirmedCount, lowMax, mediumMax) {
  const count = Number(confirmedCount);
  if (count <= Number(lowMax)) return 'LOW';
  if (count <= Number(mediumMax)) return 'MEDIUM';
  return 'HIGH';
}

//Tính thời gian chờ dự kiến theo Lý thuyết hàng đợi (M/M/c đơn giản hóa)
export function calculateWaitEstimate({
  confirmedCount,
  avgServiceSec,
  activeCounters,
  lowMax,
  mediumMax,
}) {
  const count = Math.max(0, Number(confirmedCount) || 0);
  const serviceSec = Math.max(1, Number(avgServiceSec) || 45);
  const counters = Math.max(1, Number(activeCounters) || 1);

  const predictedWaitSec = Math.round((count * serviceSec) / counters);
  const crowdLevel = classifyCrowdLevel(count, lowMax, mediumMax);

  return {
    predictedWaitSec,
    crowdLevel,
  };
}

//Kiểm tra ngưỡng sai lệch cho phép của thời gian chờ thực tế theo mức độ đông:
//LOW: tối đa dự đoán + 15 phút (900s)
//MEDIUM: tối đa dự đoán + 30 phút (1800s)
//HIGH: tối đa dự đoán + 45 phút (2700s)
export function validateActualWaitBounds(actualWaitSec, predictedWaitSec, crowdLevel) {
  const minSec = env.QUEUE_CONFIG.FEEDBACK_MIN_SEC;
  if (actualWaitSec < minSec) {
    throw new AppError(
      `Thời gian chờ thực tế quá ngắn (tối thiểu ${minSec} giây) nên không được ghi nhận vào dữ liệu học.`,
      400,
      'FEEDBACK_TOO_SHORT'
    );
  }

  const bufferMap = env.QUEUE_CONFIG.FEEDBACK_BUFFER_SEC;
  const allowedBufferSec = bufferMap[crowdLevel] ?? bufferMap.MEDIUM;
  const maxAllowedSec = Number(predictedWaitSec) + allowedBufferSec;

  if (actualWaitSec > maxAllowedSec) {
    const maxMinutes = Math.round(maxAllowedSec / 60);
    throw new AppError(
      `Thời gian chờ thực tế vượt ngưỡng hợp lệ tối đa (${maxMinutes} phút) cho mức độ đông ${crowdLevel}. Dữ liệu ngoại lai bị loại bỏ để bảo vệ độ chính xác hệ thống.`,
      400,
      'FEEDBACK_OUTLIER_EXCEEDED',
      {
        actual_wait_sec: actualWaitSec,
        predicted_wait_sec: Number(predictedWaitSec),
        max_allowed_sec: maxAllowedSec,
        crowd_level: crowdLevel,
      }
    );
  }
}

//Công thức làm mượt hàm mũ EMA: avg_new = (1 - alpha) * avg_old + alpha * observed_per_person
export function computeUpdatedEma({ currentAvgServiceSec, actualWaitSec, confirmedCount }) {
  const alpha = env.QUEUE_CONFIG.EMA_ALPHA;
  const effectivePeopleCount = Math.max(1, Number(confirmedCount) || 1);
  const observedServiceSecPerPerson = Number(actualWaitSec) / effectivePeopleCount;

  const updatedAvg =
    (1 - alpha) * Number(currentAvgServiceSec) + alpha * observedServiceSecPerPerson;

  return Math.round(updatedAvg * 100) / 100;
}

//Xử lý vòng lặp tự học EMA khi người dùng bấm "Đã đến lượt"
export async function processWaitFeedback({ userId, reportId, actualWaitSec }) {
  const report = await findReportById(reportId);
  if (!report) {
    throw new AppError('Không tìm thấy lượt quét tương ứng', 404, 'REPORT_NOT_FOUND');
  }

  if (report.user_id !== userId) {
    throw new AppError(
      'Chỉ người tạo lượt quét mới có quyền xác nhận thời gian đến lượt',
      403,
      'FORBIDDEN_FEEDBACK'
    );
  }

  if (report.status !== 'WAITING') {
    throw new AppError(
      'Lượt quét này đã được xác nhận hoàn tất trước đó',
      409,
      'FEEDBACK_ALREADY_SUBMITTED'
    );
  }

  validateActualWaitBounds(actualWaitSec, report.predicted_wait_sec, report.crowd_level);

  const previousAvgServiceSec = Number(report.avg_service_sec);
  const newAvgServiceSec = computeUpdatedEma({
    currentAvgServiceSec: previousAvgServiceSec,
    actualWaitSec,
    confirmedCount: report.confirmed_count,
  });

  try {
    const feedbackId = await submitFeedbackTransaction({
      reportId: report.id,
      locationId: report.location_id,
      userId,
      actualWaitSec,
      newAvgServiceSec,
    });

    return {
      feedback_id: feedbackId,
      report_id: report.id,
      location_id: report.location_id,
      location_name: report.location_name,
      actual_wait_sec: actualWaitSec,
      predicted_wait_sec: Number(report.predicted_wait_sec),
      previous_avg_service_sec: previousAvgServiceSec,
      new_avg_service_sec: newAvgServiceSec,
    };
  } catch (error) {
    if (error.message === 'REPORT_ALREADY_COMPLETED') {
      throw new AppError(
        'Lượt quét này đã được xác nhận hoàn tất trước đó',
        409,
        'FEEDBACK_ALREADY_SUBMITTED'
      );
    }
    throw error;
  }
}