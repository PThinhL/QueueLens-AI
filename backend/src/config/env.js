import dotenv from 'dotenv';

dotenv.config();

export const DEFAULT_JWT_SECRET = 'queuelens_dev_secret_key_change_in_production';

const env = {
  PORT: Number(process.env.PORT) || 3000,
  NODE_ENV: process.env.NODE_ENV || 'development',
  FIREBASE_PROJECT_ID: process.env.FIREBASE_PROJECT_ID?.trim() || '',
  TLS_CERT_FILE: process.env.TLS_CERT_FILE || '',
  TLS_KEY_FILE: process.env.TLS_KEY_FILE || '',

DB: {
    HOST: process.env.DB_HOST || '127.0.0.1',
    PORT: Number(process.env.DB_PORT || 3306),
    USER: process.env.DB_USER || 'root',
    PASSWORD: process.env.DB_PASSWORD ?? '',
    NAME: process.env.DB_NAME || 'queuelens',
},

ADMIN: {
    ENABLED: process.env.ADMIN_ENABLED === 'true',
    HOST: process.env.ADMIN_HOST || '127.0.0.1',
    PORT: Number(process.env.ADMIN_PORT) || 3001,
    USERNAME: (process.env.ADMIN_USERNAME || '').trim(),
    PASSWORD_HASH: (process.env.ADMIN_PASSWORD_HASH || '').trim(),
    JWT_SECRET: (process.env.ADMIN_JWT_SECRET || '').trim(),
    JWT_EXPIRES_IN: process.env.ADMIN_JWT_EXPIRES_IN || '2h',
    COOKIE_SECURE: process.env.ADMIN_COOKIE_SECURE === 'true',
  },

  JWT: {
    SECRET: process.env.JWT_SECRET || DEFAULT_JWT_SECRET,
    EXPIRES_IN: process.env.JWT_EXPIRES_IN || '7d',
  },

  PASSWORD_RESET: {
    OTP_SECRET: process.env.PASSWORD_RESET_OTP_SECRET || '',
    SMTP_HOST: process.env.SMTP_HOST || '',
    SMTP_PORT: Number(process.env.SMTP_PORT || 587),
    SMTP_USER: process.env.SMTP_USER || '',
    SMTP_PASS: process.env.SMTP_PASS || '',
    SMTP_FROM: process.env.SMTP_FROM || '',
  },

  AI_CONFIG: {
    EMBEDDER_VERSION: process.env.EMBEDDER_VERSION || 'mobilenet_v3_large_1280',
    EMBEDDING_DIM: Number(process.env.EMBEDDING_DIM) || 1280,
    GPS_RADIUS_M: Number(process.env.GPS_RADIUS_M) || 150,
    COLD_START_RADIUS_KM: Number(process.env.COLD_START_RADIUS_KM) || 5.0,
    SIMILARITY_THRESHOLD: Number(process.env.SIMILARITY_THRESHOLD) || 0.75,
  },

  QUEUE_CONFIG: {
    EMA_ALPHA: Number(process.env.EMA_ALPHA) || 0.2,
    SPAM_COOLDOWN_SEC: Number(process.env.SPAM_COOLDOWN_SEC) || 180,
    STALE_REPORT_MIN: Number(process.env.STALE_REPORT_MIN) || 15,
    FEEDBACK_MIN_SEC: Number(process.env.FEEDBACK_MIN_SEC) || 10,
    FEEDBACK_BUFFER_SEC: {
      LOW: Number(process.env.FEEDBACK_BUFFER_LOW_SEC) || 900,       // +15 phút
      MEDIUM: Number(process.env.FEEDBACK_BUFFER_MEDIUM_SEC) || 1800, // +30 phút
      HIGH: Number(process.env.FEEDBACK_BUFFER_HIGH_SEC) || 2700,     // +45 phút
    },
  },
};

export default env;
