# Tổng quan dự án Spring Boot MongoDB Base

Đây là **Base Project Backend** xây dựng trên **Spring Boot 3.2.2** + **Java 17** + **MongoDB**, tích hợp sẵn các thành phần nền tảng cho một hệ thống API hiện đại (REST API, JWT + HttpOnly Cookie, Redis, S3/RustFS, WebSocket, Async Mail, i18n).

---

## 1. Công nghệ sử dụng

- **Core**: Java 17, Spring Boot `3.2.2`, Maven
- **Database chính**: MongoDB (`spring-boot-starter-data-mongodb`), hỗ trợ `@Transactional` qua `MongoTransactionManager` (chạy chế độ Replica Set `rs0` trong `docker-compose.yml`)
- **Cache & Store tạm**: Redis (`spring-boot-starter-data-redis`) cho OTP, Refresh Token, Access Token Blacklist, đếm sai mật khẩu và Spring Cache (`RedisCacheManager`)
- **Bảo mật**: Spring Security 6 (Stateless), JWT (`jjwt 0.12.5`, HS256), Refresh Token lưu `HttpOnly` Cookie (`RefreshCookieManager`), Google OAuth2 (`google-api-client`)
- **Lưu trữ file**: AWS SDK S3 `2.25.16` cấu hình `pathStyleAccessEnabled(true)` tương thích AWS S3, RustFS, MinIO
- **Realtime**: WebSocket thuần (`spring-boot-starter-websocket`), xác thực qua JWT khi handshake
- **Mail**: `spring-boot-starter-mail` + Thymeleaf template + `@Async` (`AsyncConfiguration`)
- **Tài liệu API & Giám sát**: Springdoc OpenAPI / Swagger UI `2.3.0`, Spring Boot Actuator (`/actuator/health`, `/info`, `/metrics`)
- **Đa ngôn ngữ (i18n)**: Tiếng Việt (`vi`, mặc định) và Tiếng Anh (`en`) qua header `Accept-Language`

---

## 2. Cấu trúc package chính (`src/main/java/org/oplearn/project`)

- `configuration`: Cấu hình MongoDB Transaction (`MongoTransactionConfig`), Auditing (`AuditAwareConfiguration`), Repository (`RepositoryConfiguration`), Redis Cache (`CacheConfiguration`), S3/RustFS (`S3Config`), WebSocket (`WebSocketConfig`), Async, OpenAPI, MessageSource, AOP.
- `constants`: Hằng số dùng chung, danh sách route public/admin, cache names (`OpLearnConstants`).
- `controller`: Tiếp nhận request HTTP và trả về định dạng thống nhất `ResponseGeneral<T>`:
  - `AuthController`: `/api/v1/auth/**` (đăng nhập, đăng ký + OTP, quên/đặt lại mật khẩu, đổi mật khẩu, refresh, logout, Google login)
  - `UserController`: `/api/v1/users/**` (CRUD user, phân trang & tìm kiếm)
  - `FileController`: `/api/v1/files/**` (upload 1/nhiều file, xoá file trên S3)
  - `controller/advice/ExceptionHandlerAdvice`: Bắt toàn bộ exception và trả về `ResponseGeneral<Error>` theo ngôn ngữ `vi`/`en`.
- `dto`: Tách riêng `dto/request` và `dto/response` (dùng `SNAKE_CASE` khi serialize/deserialize JSON).
- `entity`: Document MongoDB (`User` implement `Persistable<String>` trực tiếp để tránh lỗi insert nhầm document cũ thiếu `created_at`).
- `enums`: `AuthProvider`, `UserRole`, `UserStatus`.
- `event` & `listener`: Cơ chế Spring ApplicationEvent (`UserRegisteredEvent` gửi mail chào mừng bất đồng bộ).
- `exception`: Các custom exception cụ thể kế thừa `BaseException` (`BadRequestException`, `ConflictException`, `ForbiddenException`, `NotFoundException`, `UnauthorizedException`, `TooManyAttemptsException` HTTP 429, `FileStorageException` HTTP 500...).
- `repository`:
  - `UserRepository`: kế thừa `MongoRepository<User, String>` và `UserRepositoryCustom`
  - `repository/custom`: `UserRepositoryCustom` + `UserRepositoryCustomImpl` đóng gói `MongoTemplate` (cho partial update `softDeleteById`, `updateLastSeenAt`, sẵn khung để viết query động/aggregation)
  - `repository/redis`: `OtpRedisRepository`, `TokenRedisRepository`, `PasswordAttemptRedisRepository` dùng `StringRedisTemplate`.
- `security`: `SecurityConfiguration`, `JwtAuthenticationFilter`, `JwtTokenProvider`, `RefreshCookieManager`, `SecurityHelper`, `CustomUserDetailsService`, handler 401/403.
- `service` & `service/impl`: `AuthServiceImpl`, `UserServiceImpl`, `S3StorageService`, `EmailServiceImpl`.
- `websocket`: `WebSocketAuthInterceptor` và `EchoWebSocketHandler` quản lý session theo user và cập nhật `last_seen_at` khi đóng phiên cuối.
- `utils`: `EmailUtils` (chuẩn hoá Gmail chống clone), `ClientIpUtils`, `DateUtils`.

---

## 3. Các tính năng nổi bật đã tích hợp sẵn

- **Luồng Auth đầy đủ**: Đăng ký qua OTP (lưu tạm trong Redis 5 phút), đăng nhập JWT + Refresh Token rotation (lưu trong Redis + `HttpOnly` Cookie), Logout đưa Access Token vào blacklist, Google OAuth2 login, Quên/Đặt lại mật khẩu bằng OTP, Đổi mật khẩu (`POST /api/v1/auth/change-password`) tách riêng khỏi API cập nhật hồ sơ.
- **Chống brute-force mật khẩu bằng Redis**: `PasswordAttemptRedisRepository` áp dụng cho cả `login` và `change-password` — trong cửa sổ **15 phút** kể từ lần sai đầu tiên, nếu sai **5 lần** sẽ khoá **5 phút** (HTTP `429` kèm số giây chờ).
- **Quản lý User cho MongoDB**:
  - Partial Unique Index `email_unique_partial` cho phép tài khoản seed để `email = null` mà vẫn đảm bảo duy nhất khi có email.
  - `canonicalEmail` chuẩn hoá biến thể Gmail (dấu `.`, `+tag`, `googlemail.com`) để chống tạo nhiều tài khoản từ 1 hộp thư.
  - Giới hạn đổi họ tên (`fullName`) **1 lần / 7 ngày** cho user thường (qua `nameChangedAt`), kèm bộ đếm `usernameChanges`.
  - Lưu `avatarKey` để tự động xoá ảnh cũ trên S3/RustFS khi user cập nhật avatar mới.
  - Cập nhật `lastSeenAt` qua `MongoTemplate` khi user đóng kết nối WebSocket cuối cùng.
- **Chuẩn hoá phản hồi & lỗi**: Mọi `@RestController` đều trả về `ResponseGeneral<T>`; mọi lỗi nghiệp vụ đều dùng custom exception riêng và tự động dịch sang `vi`/`en` qua `MessageSource`.

---

## 4. Các endpoint chính

- **Swagger UI**: `GET /swagger-ui.html`
- **Health Check**: `GET /actuator/health`
- **Auth (`/api/v1/auth`)**: `POST /login`, `POST /register`, `POST /verify-otp`, `POST /forgot-password`, `POST /reset-password`, `POST /change-password` (cần JWT), `POST /refresh`, `POST /logout`, `POST /login/google`
- **Users (`/api/v1/users`)**: `GET /` (ADMIN), `POST /` (ADMIN), `GET /{id}`, `PUT /{id}`, `DELETE /{id}` (ADMIN)
- **Files (`/api/v1/files`)**: `POST /upload`, `POST /upload-multiple`, `DELETE /` (ADMIN)
- **Cache Stats**: `GET /api/v1/cache/stats`
- **WebSocket**: `/ws`, `/ws/echo`, `/ws/events` (truyền JWT qua `?token=...` hoặc header `Authorization: Bearer ...`)
