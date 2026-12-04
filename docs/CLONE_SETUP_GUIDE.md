# Hướng dẫn cấu hình khi clone dự án

Khi clone repo này để khởi tạo một dự án mới, bạn cần kiểm tra và thay đổi các cấu hình dưới đây trước khi chạy hoặc deploy.

---

## 1. Tạo file `.env` từ `.env.example`

Copy `.env.example` thành `.env` (file `.env` đã nằm trong `.gitignore`, tuyệt đối không commit secret lên Git):

```bash
cp .env.example .env
```

---

## 2. Cấu hình MongoDB (Database, URI, Mật khẩu & Replica Set)

Trong `.env` và `src/main/resources/application.yml`, các biến mặc định đang là:
- `MONGODB_URI=mongodb://localhost:27017/base_mongo_db`
- `MONGO_DB=base_mongo_db`
- `MONGO_PORT=27017`

Những thứ cần đổi khi clone:
1. **Đổi tên database**: thay `base_mongo_db` trong cả `MONGODB_URI` và `MONGO_DB` thành tên DB riêng của dự án mới (ví dụ `social_app_db`).
2. **Thêm username / password khi MongoDB bật xác thực (hoặc dùng MongoDB Atlas)**:
   - MongoDB tự host có mật khẩu:
     ```env
     MONGODB_URI=mongodb://my_user:my_password@localhost:27017/social_app_db?authSource=admin
     ```
   - MongoDB Atlas:
     ```env
     MONGODB_URI=mongodb+srv://my_user:my_password@cluster0.xxxxx.mongodb.net/social_app_db?retryWrites=true&w=majority
     ```
3. **Lưu ý về Replica Set cho `@Transactional`**:
   - Dự án đã bật `MongoTransactionManager` (`MongoTransactionConfig.java`). MongoDB chỉ hỗ trợ transaction khi chạy ở chế độ **Replica Set**.
   - Nếu chạy bằng `docker-compose.yml` đi kèm: container `mongo` đã bật sẵn `--replSet rs0`. Khi app chạy ngoài host trỏ vào Docker Mongo, dùng:
     `MONGODB_URI=mongodb://localhost:27017/social_app_db?directConnection=true`
   - Nếu deploy production với `docker-compose.yml`: bổ sung `MONGO_INITDB_ROOT_USERNAME` / `MONGO_INITDB_ROOT_PASSWORD` (hoặc keyFile cho replica set có auth) và cập nhật `MONGODB_URI` tương ứng trong `docker-compose.yml`.
4. **Index trên Production**: `application.yml` đang bật `spring.data.mongodb.auto-index-creation: true` cho tiện dev. Với DB lớn ở production, nên chủ động quản lý index thay vì để app tự quét tạo lúc khởi động.

---

## 3. Cấu hình Redis (Host, Port, Password)

Trong `.env`:
- `REDIS_HOST=localhost` (khi chạy Docker Compose cùng network thì service `app` tự dùng `REDIS_HOST=redis` trong `docker-compose.yml`)
- `REDIS_PORT=6379`
- `REDIS_PASSWORD=` (để trống khi dev local không đặt pass; **bắt buộc điền** nếu Redis server có bật `requirepass`)

Redis được dùng cho: OTP đăng ký/quên mật khẩu, Refresh Token, Access Token Blacklist khi logout, đếm số lần nhập sai mật khẩu (5 lần/15 phút khoá 5 phút), và Spring Cache.

---

## 4. Thay đổi khóa JWT & cấu hình Cookie / CORS

1. **`JWT_SECRET` (BẮT BUỘC đổi trước khi chạy thật)**:
   - Phải là chuỗi **Base64** đại diện cho ít nhất **32 bytes (>= 256-bit)** cho thuật toán HS256.
   - Tạo mới bằng lệnh:
     ```bash
     openssl rand -base64 48
     ```
   - Không được dùng key dev mặc định trong `application.yml` hay `docker-compose.yml` khi deploy production.
2. **Thời gian sống token** (tuỳ chỉnh nếu cần):
   - `JWT_EXPIRATION_MS=86400000` (24 giờ)
   - `JWT_REFRESH_EXPIRATION_MS=604800000` (7 ngày)
3. **Cookie `refresh_token`**:
   - Local HTTP: `AUTH_COOKIE_SECURE=false`, `AUTH_COOKIE_SAME_SITE=Lax`
   - Production HTTPS: **bắt buộc** đặt `AUTH_COOKIE_SECURE=true` (nếu FE và BE khác domain thì dùng `AUTH_COOKIE_SAME_SITE=None` kèm `AUTH_COOKIE_SECURE=true`).
4. **CORS**:
   - Đổi `CORS_ALLOWED_ORIGINS=*` thành danh sách domain frontend thực tế (ví dụ `https://app.tenmien.vn,http://localhost:3000`).

---

## 5. Cấu hình Mail SMTP (OTP & Email chào mừng)

Trong `.env`:
- `MAIL_HOST=smtp.gmail.com`
- `MAIL_PORT=587`
- `MAIL_USERNAME=your-email@gmail.com`
- `MAIL_PASSWORD=your-app-password`

Nếu dùng Gmail, cần bật xác thực 2 bước và tạo **App Password** (16 ký tự), không dùng mật khẩu đăng nhập Gmail thông thường.

---

## 6. Cấu hình S3 / RustFS / MinIO (Upload File & Avatar)

Trong `.env` và `application.yml`:
- `AWS_S3_ENDPOINT`: **đổi khỏi endpoint mặc định** `https://rustfs.tuvidausotoanthu.vn` sang endpoint S3/RustFS/MinIO của dự án mới (ví dụ `http://localhost:9000` nếu chạy MinIO local).
- `AWS_S3_REGION=us-east-1`
- `AWS_S3_ACCESS_KEY`: access key của bạn
- `AWS_S3_SECRET_KEY`: secret key của bạn
- `AWS_S3_BUCKET_NAME`: đổi `base-mongo-media` sang tên bucket riêng của dự án mới.

*(Lưu ý: `S3Config.java` đã bật `pathStyleAccessEnabled(true)` để tương thích MinIO/RustFS.)*

---

## 7. Cấu hình Google OAuth2 (nếu dùng đăng nhập Google)

- `GOOGLE_CLIENT_ID`: thay `your-google-client-id.apps.googleusercontent.com` bằng Client ID lấy từ Google Cloud Console. Nếu không dùng đăng nhập Google thì có thể để trống hoặc bỏ endpoint `/api/v1/auth/login/google`.

---

## 8. Đổi định danh project & các hằng số nghiệp vụ (tuỳ chọn)

Nếu biến base này thành repo sản phẩm mới hoàn toàn, rà soát thêm các file sau:
- **`pom.xml`**: đổi `<groupId>`, `<artifactId>`, `<name>`, `<description>`.
- **`src/main/resources/application.yml`**: đổi `spring.application.name` (`spring-boot-base-mongodb`), `server.port` (`PORT:8088`), `logging.level`.
- **`docker-compose.yml`**: đổi `container_name` (`mongo-base-app`, `mongo-base-db`, `mongo-base-redis`) để không bị đụng container nếu chạy nhiều project trên cùng máy.
- **`src/main/java/org/oplearn/project/configuration/OpenApiConfiguration.java`**: cập nhật `title`, `description`, `contact` cho Swagger.
- **`src/main/java/org/oplearn/project/service/impl/UserServiceImpl.java`**:
  - Kiểm tra danh sách `PROTECTED_USERNAMES` (`admin`, `superadmin`).
  - Điều chỉnh `NAME_CHANGE_COOLDOWN` (hiện đang là `7 ngày`) nếu muốn đổi chính sách.
- **`src/main/java/org/oplearn/project/repository/redis/PasswordAttemptRedisRepository.java`**: điều chỉnh `MAX_FAILED_ATTEMPTS` (5 lần), `ATTEMPT_WINDOW` (15 phút), `LOCK_DURATION` (5 phút) nếu cần.
- **Nếu refactor đổi tên package `org.oplearn.project`**: nhớ cập nhật lại `basePackages` trong `RepositoryConfiguration.java`, `logging.level` trong `application.yml`, và toàn bộ key bắt đầu bằng `org.oplearn.project.exception.*` trong `src/main/resources/i18n/messages.properties` và `messages_vi.properties` (cùng constructor của các class trong `exception/`).

---

## 9. Kiểm tra nhanh sau khi cấu hình

1. Bật MongoDB + Redis bằng Docker Compose:
   ```bash
   docker compose up -d mongo redis
   ```
2. Chạy kiểm tra build & test:
   ```bash
   mvn clean test
   ```
3. Khởi động app và kiểm tra Swagger tại `http://localhost:8088/swagger-ui.html` hoặc health check tại `http://localhost:8088/actuator/health`.
