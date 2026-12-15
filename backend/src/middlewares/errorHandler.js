import env from '../config/env.js';
import { AppError } from '../utils/AppError.js';

export function notFoundHandler(req, res, next) {
  next(
    new AppError(
      `Không tìm thấy đường dẫn ${req.method} ${req.originalUrl}`,
      404,
      'ROUTE_NOT_FOUND'
    )
  );
}

//eslint-disable-next-line no-unused-vars
export function errorHandler(err, req, res, next) {
  const isAuthRequest = /^\/api\/auth(?:\/|$)/i.test(req.path);
  if (env.NODE_ENV !== 'production') {
    // Raw errors can contain request bodies, SQL parameters or authentication credentials.
    console.error('[Error] Request failed', req.method, err.statusCode || err.status || 500);
  }

  //Lỗi cú pháp JSON khi client gửi body sai định dạng
  if (err instanceof SyntaxError && err.status === 400 && 'body' in err) {
    return res.status(400).json({
      success: false,
      code: 'INVALID_JSON',
      message: 'Dữ liệu JSON gửi lên không đúng cú pháp',
      details: null,
    });
  }

  //Lỗi trùng khóa duy nhất từ MariaDB/MySQL
  if (err.code === 'ER_DUP_ENTRY') {
    return res.status(409).json({
      success: false,
      code: 'DUPLICATE_ENTRY',
      message: 'Dữ liệu đã tồn tại trong hệ thống',
      details: null,
    });
  }

  //Lỗi nghiệp vụ chủ động (AppError)
  if (err.isOperational) {
    return res.status(err.statusCode).json({
      success: false,
      code: err.code,
      message: err.message,
      details: err.details || null,
    });
  }

  //Lỗi hệ thống không xác định
  return res.status(500).json({
    success: false,
    code: 'INTERNAL_SERVER_ERROR',
    message: 'Lỗi hệ thống nội bộ. Vui lòng thử lại sau.',
    details: env.NODE_ENV === 'development' && !isAuthRequest ? err.message : null,
  });
}
