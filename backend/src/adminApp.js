import path from 'node:path';
import { fileURLToPath } from 'node:url';
import express from 'express';
import adminRoutes from './routes/adminRoutes.js';

const __dirname = path.dirname(fileURLToPath(import.meta.url));
const adminApp = express();

adminApp.disable('x-powered-by');

adminApp.use((_req, res, next) => {
  res.setHeader(
    'Content-Security-Policy',
    "default-src 'self'; script-src 'self'; style-src 'self'; img-src 'self' data:; frame-ancestors 'none'"
  );
  res.setHeader('X-Content-Type-Options', 'nosniff');
  res.setHeader('X-Frame-Options', 'DENY');
  res.setHeader('Referrer-Policy', 'no-referrer');
  next();
});

adminApp.use(express.json({ limit: '100kb' }));

adminApp.use('/api/admin', (_req, res, next) => {
  res.setHeader('Cache-Control', 'no-store');
  next();
});

adminApp.get('/', (_req, res) => res.redirect('/admin/'));
adminApp.use('/admin', express.static(path.join(__dirname, '../public/admin')));
adminApp.use('/api/admin', adminRoutes);

adminApp.use((_req, res) => {
  res.status(404).json({ success: false, message: 'Không tìm thấy tài nguyên quản trị' });
});

adminApp.use((err, _req, res, _next) => {
  if (err?.type === 'entity.parse.failed') {
    return res.status(400).json({ success: false, message: 'Dữ liệu JSON không hợp lệ' });
  }
  console.error('[Admin Error]', err);
  return res.status(500).json({ success: false, message: 'Lỗi máy chủ nội bộ' });
});

export default adminApp;