import { Router } from 'express';
import { requireAdmin, requireCsrfHeader } from '../middlewares/adminMiddleware.js';
import {
  createRow,
  deleteRow,
  getTableRows,
  listTables,
  login,
  logout,
  me,
  updateRow,
} from '../controllers/adminController.js';

const router = Router();

router.use(requireCsrfHeader);

router.post('/auth/login', login);
router.post('/auth/logout', logout);
router.get('/auth/me', requireAdmin, me);

router.get('/tables', requireAdmin, listTables);
router.get('/tables/:table', requireAdmin, getTableRows);
router.post('/tables/:table', requireAdmin, createRow);
router.patch('/tables/:table/:id', requireAdmin, updateRow);
router.delete('/tables/:table/:id', requireAdmin, deleteRow);

export default router;