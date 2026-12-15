import { processWaitFeedback } from '../services/waitEstimator.js';
import { sendCreated } from '../utils/responseHelper.js';

export async function submitFeedback(req, res, next) {
  try {
    const { reportId } = req.params;
    const { actual_wait_sec: actualWaitSec } = req.body;

    const result = await processWaitFeedback({
      userId: req.user.id,
      reportId,
      actualWaitSec,
    });

    return sendCreated(
      res,
      result,
      'Ghi nhận thời gian chờ thực tế và cập nhật tốc độ phục vụ thành công'
    );
  } catch (error) {
    return next(error);
  }
}