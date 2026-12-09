# Thiết lập môi trường phát triển

## Lấy mã nguồn

Sao chép repository về máy và chuyển vào thư mục dự án:

\`\`\`bash
git clone <repository-url>
cd symmetrical-giggle
\`\`\`

Danh sách công cụ cần chuẩn bị được trình bày trong [Yêu cầu môi trường](ENVIRONMENT_REQUIREMENTS.md). Hướng dẫn dành cho thành viên mới nằm trong [Hướng dẫn bắt đầu dành cho thành viên mới](NEWCOMER_GUIDE.md).

## Cấu hình Backend

Tạo tệp cấu hình cục bộ. Trên Linux hoặc macOS, chạy:

\`\`\`bash
cp backend/.env.template backend/.env
\`\`\`

Trên Windows PowerShell, chạy:

\`\`\`powershell
Copy-Item backend/.env.template backend/.env
\`\`\`

Điền thông tin cơ sở dữ liệu, bộ nhớ đệm, message broker, email và JWT theo các trường trong tệp mẫu. Tệp \`backend/.env\` chứa cấu hình máy phát triển.

## Khởi chạy hạ tầng và Backend

Trên Linux hoặc macOS:

\`\`\`bash
./scripts/start-dev.sh
\`\`\`

Trên Windows PowerShell:

\`\`\`powershell
.\scripts\start-dev.ps1
\`\`\`

Các tập lệnh khởi chạy dịch vụ Docker Compose và ứng dụng Spring Boot. Có thể kiểm tra trạng thái bằng \`./scripts/health-check.sh\` hoặc \`./scripts/health-check.ps1\`.

## Cấu hình Android Native

Mở thư mục \`android/\` trong Android Studio. Đặt \`chatappApiBaseUrl\` và \`google.web_client_id\` trong Gradle properties, biến môi trường hoặc \`android/local.properties\`. Android Emulator truy cập máy chủ trên máy tính qua \`10.0.2.2\`. Với thiết bị thật, sử dụng địa chỉ mạng nội bộ có thể truy cập hoặc endpoint HTTPS đã cấu hình.

## Cấu hình Flutter

Cài Flutter Stable 3.50.2, thêm thư mục \`bin\` của Flutter SDK vào PATH và xác nhận bằng:

\`\`\`bash
flutter doctor -v
\`\`\`

Từ thư mục gốc repository, chạy:

\`\`\`bash
cd flutter
flutter pub get
flutter analyze
flutter test
\`\`\`

Mở thư mục \`flutter/\` trong IDE có hỗ trợ Flutter. Android host của ứng dụng nằm trong \`flutter/android/\`; Flutter tool cập nhật \`flutter.sdk\` trong \`flutter/android/local.properties\` khi build. Không mở \`flutter/android/\` thay cho thư mục gốc Flutter khi phát triển giao diện.

## Các địa chỉ hữu ích

Backend health nằm tại \`http://localhost:8081/actuator/health\`. Swagger UI nằm tại \`http://localhost:8081/swagger-ui/index.html\`.

## Chạy kiểm thử đầu cuối

Chạy \`./scripts/run-e2e.sh\` trên Linux/macOS hoặc \`./scripts/run-e2e.ps1\` trên Windows PowerShell. Tập lệnh chuẩn bị cấu hình, khởi chạy dịch vụ, chờ Backend sẵn sàng và thực hiện bộ kiểm thử đầu cuối. Sau khi hoàn tất, container được dừng và dữ liệu trong Docker volume được giữ lại. Chỉ truyền \`--remove-volumes\` hoặc \`-RemoveVolumes\` khi chủ động muốn xóa dữ liệu dịch vụ. Profile E2E sử dụng Mailpit trong Docker Compose để nhận email xác minh; Mailpit chỉ được dùng trong kiểm thử và không thay thế máy chủ SMTP của môi trường phát triển.

## Dừng và đặt lại môi trường

Dùng các tập lệnh \`scripts/stop-dev.*\` để dừng Backend và hạ tầng trong khi vẫn giữ Docker volume chứa dữ liệu. Khi cần tạo lại dữ liệu cục bộ, sử dụng \`scripts/reset-dev.*\` sau khi đọc các tùy chọn của tập lệnh. Tham số \`--keep-database\` hoặc \`-KeepDatabase\` giúp giữ lại volume cơ sở dữ liệu.
