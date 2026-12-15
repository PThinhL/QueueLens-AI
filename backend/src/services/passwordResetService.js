import { createHmac, randomBytes, randomInt, timingSafeEqual } from 'node:crypto';
import nodemailer from 'nodemailer';
import env from '../config/env.js';
import {
  recordIncorrectCode,
  savePasswordAndConsumeCode,
  saveResetCode,
  withPasswordResetAccount,
} from '../repositories/passwordResetRepository.js';
import { AppError } from '../utils/AppError.js';
import { hashPassword } from './authService.js';

const maxAttempts = 5;
const maxSendsPerWindow = 5;
const saltLength = 16;
const config = env.PASSWORD_RESET;
let transporter;

function getOtpKey() {
  if (!/^[0-9a-f]{64}$/i.test(config.OTP_SECRET) || config.OTP_SECRET.length !== 64) {
    throw recoveryUnavailable();
  }
  return Buffer.from(config.OTP_SECRET, 'hex');
}

function recoveryUnavailable() {
  return new AppError('Hiện chưa thể khôi phục mật khẩu. Vui lòng thử lại sau.', 503, 'RECOVERY_UNAVAILABLE');
}

export function requireRecoveryConfig() {
  getOtpKey();
  if (!config.SMTP_HOST || !Number.isInteger(config.SMTP_PORT) || config.SMTP_PORT < 1 ||
      config.SMTP_PORT > 65535 || !config.SMTP_USER || !config.SMTP_PASS || !config.SMTP_FROM) {
    throw recoveryUnavailable();
  }
}

function verifierFor(key, userId, otp, salt) {
  const digest = createHmac('sha256', key).update(salt).update(`:${userId}:${otp}`).digest();
  return Buffer.concat([salt, digest]);
}

function matchesCode(key, userId, otp, verifier) {
  return timingSafeEqual(verifier, verifierFor(key, userId, otp, verifier.subarray(0, saltLength)));
}

export async function issueResetCode(email) {
  const key = getOtpKey();
  const message = await withPasswordResetAccount(email, async (connection, user, reset) => {
    if (reset?.cooling_down || (reset?.in_send_window && reset.sends_in_window >= maxSendsPerWindow)) {
      return null;
    }

    let otp;
    do {
      otp = String(randomInt(1_000_000)).padStart(6, '0');
    } while (reset?.otp_verifier && matchesCode(key, user.id, otp, reset.otp_verifier));

    const verifier = verifierFor(key, user.id, otp, randomBytes(saltLength));
    const inSendWindow = Boolean(reset?.in_send_window);
    const sendCount = inSendWindow ? reset.sends_in_window + 1 : 1;
    await saveResetCode(connection, user.id, verifier, inSendWindow, sendCount);

    return { recipient: user.email, otp };
  });

  if (message) {
    transporter ??= nodemailer.createTransport({
      host: config.SMTP_HOST,
      port: config.SMTP_PORT,
      secure: config.SMTP_PORT === 465,
      requireTLS: config.SMTP_PORT !== 465,
      auth: { user: config.SMTP_USER, pass: config.SMTP_PASS },
      connectionTimeout: 15_000,
      greetingTimeout: 15_000,
      socketTimeout: 15_000,
      dnsTimeout: 15_000,
      logger: false,
      debug: false,
    });

    await transporter.sendMail({
      from: config.SMTP_FROM,
      to: { address: message.recipient, name: '' },
      subject: 'Mã đặt lại mật khẩu QueueLens AI',
      text: `Mã xác minh của bạn là ${message.otp}. Mã có hiệu lực trong 10 phút.\n\nNếu bạn không yêu cầu đặt lại mật khẩu, hãy bỏ qua email này.`,
    });
  }
}

export async function replacePassword({ email, otp, password }) {
  const key = getOtpKey();
  const changed = await withPasswordResetAccount(email, async (connection, user, reset) => {
    if (!reset?.otp_verifier || !reset.active || reset.failed_attempts >= maxAttempts) {
      return false;
    }
    if (!matchesCode(key, user.id, otp, reset.otp_verifier)) {
      // Return instead of throwing so the transaction commits the failed attempt.
      await recordIncorrectCode(connection, user.id);
      return false;
    }

    const passwordHash = await hashPassword(password);
    await savePasswordAndConsumeCode(connection, user.id, passwordHash);
    return true;
  });

  if (!changed) {
    throw new AppError(
      'Mã không hợp lệ, đã hết hạn hoặc hết lượt thử. Hãy kiểm tra mã hoặc yêu cầu mã mới.',
      400,
      'INVALID_RESET_CODE'
    );
  }
}
