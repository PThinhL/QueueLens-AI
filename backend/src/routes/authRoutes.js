import { Router } from 'express';
import { rateLimit } from 'express-rate-limit';
import { authenticate } from '../middlewares/authMiddleware.js';
import { validate } from '../middlewares/validateMiddleware.js';
import {
  forgotPasswordSchema, loginSchema, registerSchema, resetPasswordSchema, socialExchangeSchema,
} from '../validators/authValidator.js';
import {
  forgotPassword, getMe, login, register, resetPassword, socialExchange,
} from '../controllers/authController.js';
import { AppError } from '../utils/AppError.js';

const router = Router();

router.post(
  '/social/exchange',
  (req, res, next) => {
    res.set('Cache-Control', 'no-store');
    const isEncrypted =
      req.socket.encrypted ||
      req.get('x-forwarded-proto')?.toLowerCase() === 'https' ||
      Boolean(req.get('cf-ray'));
    if (!isEncrypted) {
      return next(new AppError('Đăng nhập bằng tài khoản liên kết cần HTTPS.', 426, 'HTTPS_REQUIRED'));
    }
    return next();
  },

  rateLimit({
    windowMs: 15 * 60_000,
    limit: 30,
    standardHeaders: 'draft-8',
    legacyHeaders: false,
    handler: (_req, _res, next) => next(new AppError(
      'Bạn đã thử đăng nhập quá nhiều lần. Vui lòng thử lại sau.', 429, 'SOCIAL_RATE_LIMIT',
    )),
  }),
  validate(socialExchangeSchema, 'body'),
  socialExchange
);

function recoveryLimiter(windowMs, limit, options = {}) {
  return rateLimit({
    windowMs,
    limit,
    standardHeaders: 'draft-8',
    legacyHeaders: false,
    handler: (_req, _res, next) => next(new AppError(
      'Bạn đã thử quá nhiều lần. Vui lòng thử lại sau.', 429, 'RECOVERY_RATE_LIMIT',
    )),
    ...options,
  });
}

const recoveryWindowMs = 15 * 60_000;

router.post(
  '/forgot-password',
  recoveryLimiter(recoveryWindowMs, 10),
  recoveryLimiter(60_000, 60, { keyGenerator: () => 'all' }),
  validate(forgotPasswordSchema, 'body'),
  forgotPassword
);

router.post(
  '/reset-password',
  recoveryLimiter(recoveryWindowMs, 30),
  validate(resetPasswordSchema, 'body'),
  resetPassword
);

router.post(
  '/register',
  validate(registerSchema, 'body'),
  register
);

router.post(
  '/login',
  validate(loginSchema, 'body'),
  login
);

router.get(
  '/me',
  authenticate,
  getMe
);

export default router;
