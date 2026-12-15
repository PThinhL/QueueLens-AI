import { Router } from 'express';
import { authenticate } from '../middlewares/authMiddleware.js';
import { validate } from '../middlewares/validateMiddleware.js';
import {
  feedbackBodySchema,
  reportIdParamSchema,
} from '../validators/reportValidator.js';
import { submitFeedback } from '../controllers/reportController.js';

const router = Router();

router.post(
  '/:reportId/feedback',
  authenticate,
  validate(reportIdParamSchema, 'params'),
  validate(feedbackBodySchema, 'body'),
  submitFeedback
);

export default router;