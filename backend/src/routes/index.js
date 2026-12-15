import { Router } from 'express';
import { testConnection } from '../config/db.js';
import { sendSuccess } from '../utils/responseHelper.js';
import authRoutes from './authRoutes.js';
import locationRoutes from './locationRoutes.js';
import reportRoutes from './reportRoutes.js';

const router = Router();

router.get('/health', async (req, res, next) => {
  try {
    await testConnection();
    return sendSuccess(
      res,
      {
        status: 'OK',
        database: 'CONNECTED',
        timestamp: new Date().toISOString(),
      },
      'QueueLens AI Server đang hoạt động ổn định'
    );
  } catch (error) {
    return next(error);
  }
});

router.use('/auth', authRoutes);
router.use('/locations', locationRoutes);
router.use('/reports', reportRoutes);

export default router;