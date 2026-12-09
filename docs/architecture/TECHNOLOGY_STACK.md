# Nền tảng công nghệ

Tài liệu này ghi nhận các nền tảng và phiên bản công nghệ được khai báo trong cấu hình Backend, Android Native, Flutter và môi trường phát triển. Phiên bản cần được đối chiếu với tệp build, SDK và workflow tương ứng khi nâng cấp.

## Backend

Backend sử dụng Java 21, Gradle wrapper 9.5.1 và Spring Boot 4.0.6 theo cấu hình build hiện hành. Các nhóm thư viện được khai báo gồm Spring MVC, Spring Security, Spring Data JPA, Redis, Elasticsearch, Flyway, AMQP, Kafka, mail, Quartz và WebSocket.

Việc một thư viện xuất hiện trong cấu hình build xác nhận dự án khai báo thư viện đó. Mức độ sử dụng thực tế cần được xác định qua cấu hình ứng dụng, mã nguồn tích hợp và kiểm thử.

## Android Native

Ứng dụng Android Native sử dụng Android Gradle Plugin 9.2.1, Gradle wrapper 9.4.1, Compile SDK 36 và Minimum SDK 24. Mã nguồn Java đặt mức tương thích 11. Retrofit và OkHttp phục vụ giao tiếp mạng; OkHttp WebSocket được dùng cho kênh nhận sự kiện thời gian thực.

## Flutter

Ứng dụng Flutter sử dụng Flutter Stable 3.50.2 và Dart 3.14.2. Dependency giao diện Material được khai báo qua \`material_ui 1.1.0\`; quy tắc phân tích mã nguồn sử dụng \`flutter_lints 6.0.0\`.

Android host của Flutter sử dụng Android Gradle Plugin 9.3.1, Gradle wrapper 9.5.0, Kotlin Gradle Plugin 2.4.20, Compile SDK 36 và Minimum SDK 24. Gradle chạy bằng JDK 21 trong workflow Flutter CI. Các giá trị này được lấy từ template ứng dụng Flutter 3.50.2 và cấu hình trong \`flutter/android/\`.

## Hạ tầng phát triển

Tệp Docker Compose trong Backend khai báo PostgreSQL 16, RabbitMQ 3.12-management, Redis 8.2 và Elasticsearch 9.2.8 cho môi trường phát triển. Những phiên bản này phản ánh cấu hình container trong repository.

## Nguồn xác nhận

Phiên bản Backend được xác định trong các tệp Gradle của thư mục \`backend/\`. Phiên bản Android Native được xác định trong cấu hình Gradle của thư mục \`android/\`. Phiên bản Flutter và Dart được xác định bởi Flutter SDK và \`flutter/pubspec.yaml\`; cấu hình Android host nằm trong \`flutter/android/\`. Phiên bản dịch vụ hạ tầng được xác định trong \`backend/docker-compose.yml\`.

Khi cập nhật tài liệu này, cần kiểm tra cấu hình thực tế trước khi ghi phiên bản mới. Kết quả build và CI xác nhận những tác vụ đã được chạy thành công trong workflow tương ứng.
