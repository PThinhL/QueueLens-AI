import { Router } from 'express';
import { authenticate } from '../middlewares/authMiddleware.js';
import { validate } from '../middlewares/validateMiddleware.js';
import {
  confirmOverrideSchema,
  historyQuerySchema,
  locationIdParamSchema,
  nearbyQuerySchema,
  resolveAndEstimateSchema,
} from '../validators/locationValidator.js';
import {
  confirmOverride,
  getHistory,
  getNearby,
  resolveAndEstimate,
} from '../controllers/locationController.js';

const router = Router();

router.use(authenticate);

router.post(
  '/resolve-and-estimate',
  validate(resolveAndEstimateSchema, 'body'),
  resolveAndEstimate
);

router.post(
  '/confirm-override',
  validate(confirmOverrideSchema, 'body'),
  confirmOverride
);

router.get(
  '/nearby',
  validate(nearbyQuerySchema, 'query'),
  getNearby
);

router.get(
  '/:id/history',
  validate(locationIdParamSchema, 'params'),
  validate(historyQuerySchema, 'query'),
  getHistory
);

export default router;