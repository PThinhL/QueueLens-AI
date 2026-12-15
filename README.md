# QueueLens AI

**Ứng dụng Android sử dụng AI on-device để đếm số người trong hàng chờ và ước lượng thời gian phục vụ tại các quầy dịch vụ.**

## 1. Giới thiệu

QueueLens AI giúp người dùng quan sát tình trạng hàng chờ tại các quầy như căn tin, quầy nước, phòng công tác sinh viên và các điểm phục vụ khác.

Ứng dụng sử dụng CameraX kết hợp TensorFlow Lite để phát hiện người trực tiếp trên điện thoại, sau đó kết hợp dữ liệu vị trí và thông tin quầy để ước lượng thời gian chờ.

## 2. Công nghệ sử dụng

| Thành phần | Công nghệ |
|---|---|
| Android | Kotlin, XML, CameraX |
| AI đếm người | EfficientDet-Lite2 INT8 |
| AI nhận diện quầy | MobileNetV3-Small Float32 |
| AI Runtime | TensorFlow Lite |
| API Client | Retrofit, OkHttp |
| Backend | Node.js, Express |
| Database | MySQL/MariaDB |
| Authentication | JWT, Firebase Authentication |
| Đăng nhập | Email/Password, Google |
| Quên mật khẩu | OTP qua Gmail SMTP |

## 3. Cấu trúc repository

- `android/`: Ứng dụng Android, UI, CameraX, AI models, API client và unit tests.
- `backend/`: REST API, xử lý xác thực, logic dự đoán, MySQL schema, migrations và tests.

## 4. Luồng hoạt động chính

1. Người dùng đăng nhập vào ứng dụng.
2. Mở camera và quét hàng chờ.
3. EfficientDet-Lite2 nhận diện và đếm người.
4. Người dùng điều chỉnh số người nếu cần.
5. Ứng dụng lấy vị trí GPS và hỗ trợ xác định quầy.
6. Backend tính toán thời gian chờ dự kiến.
7. Người dùng xem kết quả và gửi báo cáo.
8. Dữ liệu được lưu vào MySQL để phục vụ lịch sử và phản hồi.

## 5. Tiến độ hiện tại (15/12/2026)

**Đã hoạt động và kiểm thử:**
- Đăng ký và đăng nhập bằng email/mật khẩu.
- Khôi phục mật khẩu qua OTP gửi bằng Gmail.
- Google Sign-In qua Firebase và Backend.
- Đăng nhập Google nhiều lần không tạo user trùng.
- CameraX và EfficientDet-Lite2 chạy trên Emulator.

**Đã sửa code, cần kiểm thử tích hợp:**
- Đồng bộ request/response giữa Android và Backend.
- API gửi kết quả quét, xác nhận quầy và hiển thị thời gian chờ.
- Kiểm thử toàn bộ luồng Camera → AI → Backend → MySQL.

**Chưa hoàn thiện:**
- Tích hợp MobileNetV3-Small vào luồng scanner.
- Dữ liệu embedding tham chiếu để nhận diện quầy.
- Hoàn thiện lifecycle báo cáo và xử lý hủy quét.
- Facebook Login.
- Regression test và kiểm thử trên thiết bị thật.

## 6. Hướng dẫn chạy dự án

**Android:**
1. Clone repository.
2. Mở thư mục `android/` bằng Android Studio.
3. Cấu hình Firebase Android app phù hợp.
4. Chạy Gradle Sync.
5. Khởi động Android Emulator hoặc kết nối thiết bị thật.
6. Cấu hình Backend URL dành cho môi trường phát triển.
7. Build và chạy ứng dụng.

**Backend:**
1. Cài Node.js và MariaDB.
2. Mở thư mục `backend/`.
3. Chạy `npm ci`.
4. Tạo file `.env` từ `.env.example` và nhập thông tin môi trường của riêng bạn.
5. Tạo database bằng schema, seed và các migrations cần thiết.
6. Cấu hình Firebase Admin, SMTP và HTTPS nếu muốn kiểm thử đầy đủ các chức năng xác thực.
7. Chạy `npm run dev` hoặc script được cấu hình trong `package.json`.

**Lưu ý:** Repo không chứa mật khẩu, private key, `.env` hoặc Firebase Admin credentials. Người chạy dự án cần tự cấu hình các thông tin này.

## 7. Quy trình làm việc nhóm

- `main`: Nhánh ổn định.
- `feature/facebook-login`: Phát triển Facebook Login.
- `feature/scanner-ai`: Phát triển và sửa lỗi AI scanner.
- `fix/...`: Sửa lỗi riêng biệt.
- Mỗi thành viên làm việc trên branch riêng, sau đó tạo Pull Request.
- Không tự ý chỉnh sửa hoặc commit credentials.
- Không merge Pull Request khi chưa review và kiểm tra build.

## 8. Kiểm thử

Android:

`./gradlew testDebugUnitTest`

Backend:

`npm test` (nếu đã cấu hình test script) hoặc chạy các test trong thư mục `backend/test/` bằng Node.js test runner.

## 9. Repository

https://github.com/PThinhL/QueueLens-AI

**University Android Final Project – 2026**

Hạn nộp dự kiến: 23/12/2026.
