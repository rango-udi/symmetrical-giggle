# Bắt đầu phát triển dự án

Tài liệu này hướng dẫn chuẩn bị môi trường, cấu hình dịch vụ và chạy Backend cùng hai ứng dụng di động. Repository gồm Backend Spring Boot, ứng dụng Android Native viết bằng Java và ứng dụng Flutter viết bằng Dart.

## Công cụ cần chuẩn bị

Máy phát triển cần có Java 21, Docker Engine hoặc Docker Desktop kèm Docker Compose, Android Studio, Android SDK, Git và OpenSSL. Phát triển Flutter cần Flutter Stable 3.50.2 và Dart 3.14.2. Android Studio cần có Android SDK Platform 36 và Android SDK Build-Tools theo yêu cầu của cấu hình Gradle.

## Cấu hình môi trường Backend

Tạo tệp cấu hình từ mẫu. Trên Linux hoặc macOS, chạy:

\`\`\`bash
cp backend/.env.template backend/.env
\`\`\`

Trên Windows PowerShell, chạy:

\`\`\`powershell
Copy-Item backend/.env.template backend/.env
\`\`\`

Đặt \`POSTGRES_PASSWORD\` và \`SPRING_DATASOURCE_PASSWORD\` cùng một mật khẩu mạnh dành cho môi trường phát triển. Tạo \`JWT_SECRET\` bằng lệnh \`openssl rand -hex 32\`. Thay các giá trị mẫu trước khi khởi chạy dịch vụ. Tệp \`backend/.env\` chứa cấu hình máy phát triển và cần được giữ ngoài Git.

## Khởi chạy Backend

Trên Linux hoặc macOS, chạy:

\`\`\`bash
./scripts/start-dev.sh
\`\`\`

Trên Windows PowerShell, chạy:

\`\`\`powershell
.\scripts\start-dev.ps1
\`\`\`

API sử dụng địa chỉ \`http://localhost:8081\`. Swagger UI nằm tại \`http://localhost:8081/swagger-ui/index.html\`, còn endpoint kiểm tra tình trạng dịch vụ nằm tại \`http://localhost:8081/actuator/health\`.

## Chạy ứng dụng Android Native

Mở thư mục \`android/\` bằng Android Studio. Cấu hình \`chatappApiBaseUrl\`, \`google.web_client_id\` và các khóa dịch vụ qua Gradle properties, biến môi trường hoặc tệp \`android/local.properties\`. Khi ứng dụng chạy trên Android Emulator và Backend chạy trên máy tính, địa chỉ \`10.0.2.2\` được dùng để truy cập dịch vụ.

Hướng dẫn chi tiết nằm trong [Tài liệu kỹ thuật Android Native](docs/android/ANDROID_ANDROID_DESIGN.md).

## Chạy ứng dụng Flutter

Cài Flutter Stable 3.50.2 và xác nhận môi trường bằng \`flutter doctor -v\`. Từ thư mục gốc repository, chạy:

\`\`\`bash
cd flutter
flutter pub get
flutter analyze
flutter test
flutter run
\`\`\`

Ứng dụng Flutter có Android host trong \`flutter/android/\`. Khi Android Emulator đã khởi chạy, \`flutter run\` cài đặt và mở ứng dụng trên thiết bị được chọn. Hướng dẫn cấu trúc và cấu hình nằm trong [Tài liệu kỹ thuật Flutter](docs/flutter/FLUTTER_ANDROID_DESIGN.md).

## Chạy kiểm thử đầu cuối Backend

Trên Linux hoặc macOS, chạy \`./scripts/run-e2e.sh\`; trên Windows PowerShell, chạy \`./scripts/run-e2e.ps1\`. Tập lệnh kiểm tra cấu hình, khởi chạy Backend và hạ tầng, chờ health endpoint rồi chạy bộ kiểm thử. Docker volume được giữ lại sau khi chạy. Chỉ dùng \`--remove-volumes\` hoặc \`-RemoveVolumes\` khi chủ động yêu cầu xóa dữ liệu.
