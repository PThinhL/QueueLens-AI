import './config/env.js';
import path from 'node:path';
import { fileURLToPath } from 'node:url';
import express from 'express';
import cors from 'cors';
import routes from './routes/index.js';
import adminRoutes from './routes/adminRoutes.js';
import { errorHandler, notFoundHandler } from './middlewares/errorHandler.js';

const app = express();
const __dirname = path.dirname(fileURLToPath(import.meta.url));
const adminPublicDir = path.join(__dirname, '../public/admin');

app.disable('x-powered-by');

// Cấu hình trust proxy trước middleware/router (đi qua Cloudflare Tunnel)
const rawTrustProxy = process.env.TRUST_PROXY?.trim();
if (rawTrustProxy === 'true') {
  app.set('trust proxy', 1);
} else if (rawTrustProxy === 'false' || rawTrustProxy === '0') {
  app.set('trust proxy', false);
} else if (rawTrustProxy) {
  app.set('trust proxy', Number(rawTrustProxy) || 1);
}

// Header bảo mật chỉ áp dụng cho trang và API quản trị
function setAdminSecurityHeaders(_req, res, next) {
  res.setHeader(
    'Content-Security-Policy',
    "default-src 'self'; script-src 'self'; style-src 'self'; img-src 'self' data:; frame-ancestors 'none'"
  );
  res.setHeader('X-Content-Type-Options', 'nosniff');
  res.setHeader('X-Frame-Options', 'DENY');
  res.setHeader('Referrer-Policy', 'no-referrer');
  next();
}

// Cho phép kết nối từ thiết bị Android qua adb reverse hoặc mạng cục bộ
app.use(cors());

// Hỗ trợ payload chứa mảng vector đặc trưng 1280 chiều
app.use(express.json({ limit: '1mb' }));
app.use(express.urlencoded({ extended: true }));

// Gắn trang quản trị & API quản trị TRƯỚC /api và notFoundHandler
app.use('/admin', setAdminSecurityHeaders, express.static(adminPublicDir));
app.use(
  '/api/admin',
  setAdminSecurityHeaders,
  (_req, res, next) => {
    res.setHeader('Cache-Control', 'no-store');
    next();
  },
  adminRoutes
);

// Gắn toàn bộ định tuyến API dưới tiền tố /api
app.use('/api', routes);

// Xử lý đường dẫn không tồn tại và bắt lỗi tập trung (luôn đặt cuối cùng)
app.use(notFoundHandler);
app.use(errorHandler);

export default app;