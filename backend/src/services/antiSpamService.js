import env from '../config/env.js';
import { AppError } from '../utils/AppError.js';
import { findRecentReportByUserAndLocation } from '../repositories/reportRepository.js';

//Chặn cùng một user_id gửi báo cáo liên tiếp tại cùng một quầy trong khoảng thời gian cooldown (180s)
export async function checkReportSpamCooldown(userId, locationId, db) {
  const cooldownSec = env.QUEUE_CONFIG.SPAM_COOLDOWN_SEC;
  const recentReport = await findRecentReportByUserAndLocation(
    userId,
    locationId,
    cooldownSec,
    db
  );

  if (recentReport) {
    const elapsedSec = Math.max(0, Number(recentReport.elapsed_sec) || 0);
    const retryAfterSec = Math.max(1, cooldownSec - elapsedSec);

    throw new AppError(
      `Bạn vừa gửi báo cáo cho quầy này. Vui lòng thử lại sau ${retryAfterSec} giây.`,
      429,
      'RATE_LIMIT_EXCEEDED',
      {
        retry_after_sec: retryAfterSec,
        cooldown_sec: cooldownSec,
      }
    );
  }
}
