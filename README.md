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

### Kiểm thử MobileNet và ghép quầy

- Chạy `node --test` trong `backend/` và `.\gradlew.bat :app:testDebugUnitTest :app:connectedDebugAndroidTest` trong `android/` khi có thiết bị.
- Dùng backend và database test. Quét tại một quầy, kiểm tra tên quầy và thời gian chờ, rồi chọn **Bắt đầu bấm giờ** hoặc xác nhận một quầy khác. Kiểm tra `locations.embedding_vector` có 1024 phần tử và `embedder_version` là `mobilenet_v3_small_1024_v1` tại quầy đã xác nhận. Thử đóng kết quả trước khi xác nhận, dùng quầy chưa có mẫu và thử tạo quầy mới tại tọa độ của lượt quét.
- Khi đo trên Android, chạy `adb logcat -s QueueLensEmbedder:D QueueLensScan:D`. `QueueLensEmbedder` ghi số chiều, norm L2 và thời gian tạo vector. `QueueLensScan` ghi thời gian từ lúc bấm Chốt đến khi nhận kết quả và chế độ ghép quầy.

Để so sánh top-1, top-3 và số lần quay về GPS trên ảnh có nhãn, đặt đường dẫn ảnh tương đối với tệp JSON. Mỗi quầy có một ảnh tham chiếu và các ảnh quét riêng, gồm nhiều góc chụp, khoảng cách và điều kiện ánh sáng. Có thể bỏ trường `image` để mô phỏng quầy thiếu mẫu hoặc lượt quét chỉ có GPS.

```json
{
  "references": [{"location_id": 1, "lat": 10.25, "lng": 106.5, "image": "counter-a-reference.jpg"}],
  "scans": [{"location_id": 1, "lat": 10.2501, "lng": 106.5, "image": "counter-a-scan.jpg"}]
}
```

Từ thư mục `backend/`, dùng môi trường Python test có `ai-edge-litert`, `numpy` và `Pillow`:

```powershell
python scripts/extract-counter-fixtures.py manifest.json embeddings.json
node scripts/benchmark-counter-matching.js embeddings.json
```

Benchmark dùng bộ xếp hạng của backend và đo riêng thời gian xếp hạng trên máy chạy test. Dùng Logcat để đo độ trễ trọn luồng trên thiết bị.

#### Lưu ý nghiệm thu cho reviewer

| Mốc | Kết quả đã xác nhận | Còn cần kiểm thử |
|---|---|---|
| 1. MobileNet trên Android | Asset thật chạy qua LiteRT trên máy test, cho vector 1024 phần tử và norm L2 xấp xỉ 1 sau khi dùng code chuẩn hóa Kotlin của app. | Build và chạy bài test Android. Bấm **Chốt** từ camera, kiểm tra Logcat và xác nhận preview tiếp tục chạy qua các lần quét. |
| 2. Ghép quầy và thời gian chờ | Kiểm thử HTTP với MariaDB riêng đã qua cho ghép ảnh/GPS, xác nhận quầy, lưu đúng embedding, gửi lại và phản hồi thời gian chờ. Khi đưa ảnh mẫu qua hai model trên máy test, API nhận AI đếm 7 và số xác nhận 4. Kết quả trả về và bản ghi DB đều là 240 giây với tốc độ 60 giây/người và một quầy phục vụ. | Chạy CameraX → AI → API → màn hình kết quả trên thiết bị. Kiểm tra GPS/quyền camera, chỉnh số người thủ công và tình huống quầy chưa có ảnh tham chiếu. |
| 3. Độ chính xác và độ trễ | Benchmark dùng model thật trên 20 lượt quét tổng hợp. GPS cho Top-1 7/20 và Top-3 17/20. Kết hợp GPS và ảnh cho Top-1 16/20 và Top-3 18/20. | Đo lại bằng ảnh các quầy thật và dùng Logcat đo từ lúc bấm **Chốt** đến lúc có kết quả trên thiết bị. |

Lượt này bỏ qua kiểm thử trên điện thoại/emulator vì ADB chưa có thiết bị kết nối. Các kết quả bằng ảnh mẫu dùng pipeline trên máy test. Ở ảnh mẫu có 4 người nhìn thấy được, EfficientDet trả 7 khi đếm toàn khung ở ngưỡng 0,15. Cần đối chiếu số đếm với ảnh tại quầy và vùng quét khi review. [Ảnh mẫu dùng để kiểm thử](https://github.com/ultralytics/ultralytics/blob/main/ultralytics/assets/bus.jpg).

## 9. Repository

https://github.com/PThinhL/QueueLens-AI

**University Android Final Project – 2026**

Hạn nộp dự kiến: 23/12/2026.
