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
| Đăng nhập | Email/Password, Google, Facebook |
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
- Kiểm thử Facebook Login trên thiết bị với cấu hình Meta/Firebase của nhóm.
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

### Cấu hình Facebook Login

1. Trong Meta for Developers, bật Facebook Login, khai báo Android package `com.example.queuelens.app`, class `com.example.queuelens.app.ui.auth.LoginActivity` và Key Hash của keystore dùng để ký APK. Với app ở Development mode, thêm tài khoản dùng để thử vào vai trò thích hợp trong Meta.
2. Trong Firebase Authentication → Sign-in method, bật Facebook cho cùng Firebase project đang dùng trên Android và backend. Nhập Meta App ID và App Secret tại Firebase Console, rồi thêm OAuth redirect URI mà Firebase cung cấp vào **Valid OAuth Redirect URIs** của Meta.
3. Thêm hai giá trị dưới đây vào `~/.gradle/gradle.properties` trên máy build. **Client Token** và **App Secret** là hai giá trị khác nhau. Giữ App Secret trong Firebase Console.

   ```properties
   QUEUELENS_FACEBOOK_APP_ID=<Meta App ID>
   QUEUELENS_FACEBOOK_CLIENT_TOKEN=<Meta Client Token>
   ```

4. Chạy backend HTTPS với Firebase Admin của cùng project và JWT secret theo `backend/.env.example`. Dùng database đã áp dụng `002_social_auth.sql`. Build Android với API URL HTTPS, ví dụ `./gradlew :app:assembleDebug "-PQUEUELENS_API_BASE_URL=https://10.0.2.2:3443/api/"`, và dùng chứng chỉ mà thiết bị tin cậy. Nút **Tiếp tục với Facebook** xuất hiện khi build có đủ hai giá trị Meta ở bước 3.

Facebook Login dùng `/api/auth/social/exchange` để đổi Firebase ID token lấy JWT QueueLens. Khi tạo tài khoản, Facebook cần cung cấp email hợp lệ. Email đã thuộc tài khoản QueueLens khác sẽ trả về lỗi xung đột. Các lần đăng nhập sau tra cứu theo định danh Facebook để giữ cùng `user_id`.

Khi kiểm thử trên thiết bị, đăng nhập Facebook hai lần và xác nhận chỉ có một bản ghi `facebook.com` cho cùng tài khoản. Thử hủy hộp thoại, mất mạng, tài khoản thiếu email hoặc trùng email và đăng xuất/mở lại app. Chạy lại Google Sign-In, đăng ký/đăng nhập email và khôi phục mật khẩu bằng OTP.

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
