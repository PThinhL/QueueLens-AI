import jwt from 'jsonwebtoken';
import env from '../config/env.js';
import { AppError } from '../utils/AppError.js';

export function authenticate(req, res, next) {
  const authHeader = req.headers.authorization;

  if (!authHeader || !authHeader.startsWith('Bearer ')) {
    return next(
      new AppError('Thiếu token xác thực. Vui lòng đăng nhập.', 401, 'UNAUTHORIZED')
    );
  }

  const token = authHeader.split(' ')[1];

  try {
    const decoded = jwt.verify(token, env.JWT.SECRET);
    req.user = {
      id: decoded.id,
      email: decoded.email,
    };
    return next();
  } catch (error) {
    if (error.name === 'TokenExpiredError') {
      return next(
        new AppError('Phiên đăng nhập đã hết hạn. Vui lòng đăng nhập lại.', 401, 'TOKEN_EXPIRED')
      );
    }
    return next(
      new AppError('Token xác thực không hợp lệ.', 401, 'INVALID_TOKEN')
    );
  }
}