import express from 'express';
import cors from 'cors';
import routes from './routes/index.js';
import { errorHandler, notFoundHandler } from './middlewares/errorHandler.js';

const app = express();

//Cho phép kết nối từ thiết bị Android qua adb reverse hoặc mạng cục bộ
app.use(cors());

//Hỗ trợ payload chứa mảng vector đặc trưng 1280 chiều
app.use(express.json({ limit: '1mb' }));
app.use(express.urlencoded({ extended: true }));

//Gắn toàn bộ định tuyến API dưới tiền tố /api
app.use('/api', routes);

//Xử lý đường dẫn không tồn tại và bắt lỗi tập trung
app.use(notFoundHandler);
app.use(errorHandler);

export default app;