import { readFileSync } from 'node:fs';
import { createServer as createHttpServer } from 'node:http';
import { createServer as createHttpsServer } from 'node:https';
import app from './app.js';
import env from './config/env.js';
import { pool, testConnection } from './config/db.js';
import adminApp from './adminApp.js';

let server;

async function startServer() {
  try {
    const useTls = Boolean(env.TLS_CERT_FILE && env.TLS_KEY_FILE);
    if (Boolean(env.TLS_CERT_FILE) !== Boolean(env.TLS_KEY_FILE)) {
      throw new Error('Configure both TLS_CERT_FILE and TLS_KEY_FILE to enable HTTPS');
    }
    server = useTls
      ? createHttpsServer({
          cert: readFileSync(env.TLS_CERT_FILE),
          key: readFileSync(env.TLS_KEY_FILE),
          minVersion: 'TLSv1.2',
        }, app)
      : createHttpServer(app);

    await testConnection();
    console.log(
      `[Database] Kết nối MariaDB thành công (${env.DB.HOST}:${env.DB.PORT}/${env.DB.NAME})`
    );

    server.listen(env.PORT, '0.0.0.0', () => {
      const protocol = useTls ? 'https' : 'http';
      console.log(`[Server] QueueLens AI Backend: ${protocol}://localhost:${env.PORT} (${env.NODE_ENV})`);
    });
  } catch (error) {
    console.error('[Startup Error] Không thể khởi chạy Server:', error.message);
    process.exit(1);
  }
}

let adminServer = null;
if (env.ADMIN.ENABLED) {
  adminServer = createHttpServer(adminApp);
  adminServer.listen(env.ADMIN.PORT, env.ADMIN.HOST, () => {
    console.log(`[Admin] http://${env.ADMIN.HOST}:${env.ADMIN.PORT}/admin/`);
  });
}

async function shutdown(signal) {
  console.log(`\n[Server] Nhận tín hiệu ${signal}, đang đóng kết nối...`);
  try {
    if (server) {
      await new Promise((resolve) => server.close(resolve));
    }
    if (adminServer) {
      adminServer.close();
    }
    await pool.end();
    console.log('[Server] Đã đóng HTTP Server và MariaDB Pool an toàn.');
    process.exit(0);
  } catch (error) {
    console.error('[Shutdown Error] Lỗi khi đóng tài nguyên:', error.message);
    process.exit(1);
  }
}

process.on('SIGINT', () => shutdown('SIGINT'));
process.on('SIGTERM', () => shutdown('SIGTERM'));

startServer();
