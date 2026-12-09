# Hướng dẫn dành cho thành viên mới

Tài liệu này giúp người mới tham gia làm quen với repository, chuẩn bị môi trường và chạy các thành phần chính. Dự án gồm Backend Spring Boot, Android Native và Flutter.

## Tìm hiểu cấu trúc repository

| Đường dẫn | Nội dung |
|---|---|
| \`backend/\` | Ứng dụng Spring Boot, các miền nghiệp vụ, REST API, lưu trữ và cấu hình hạ tầng |
| \`android/\` | Ứng dụng Android Native viết bằng Java |
| \`flutter/\` | Ứng dụng Flutter viết bằng Dart; Android host nằm trong \`flutter/android/\` |
| \`docs/\` | Tài liệu kỹ thuật và nghiệp vụ |
| \`scripts/\` | Tập lệnh phát triển Backend và hạ tầng |
| \`maintenance/\` | Quy trình và hướng dẫn bảo trì repository |

Nên bắt đầu từ [Tổng quan kiến trúc](../architecture/ARCHITECTURE_OVERVIEW.md), [Các miền nghiệp vụ](../architecture/BOUNDED_CONTEXTS.md) và [Cấu trúc repository](../architecture/PROJECT_STRUCTURE.md). Tài liệu kỹ thuật của hai ứng dụng di động nằm tại [Android Native](../android/ANDROID_ANDROID_DESIGN.md) và [Flutter](../flutter/FLUTTER_ANDROID_DESIGN.md).

## Chuẩn bị môi trường

Phát triển Backend cần Java 21 trở lên, Docker có Docker Compose và Git. Phát triển Android Native cần Android Studio cùng Android SDK. Phát triển Flutter cần Flutter Stable 3.50.2 và Dart 3.14.2. Danh sách công cụ và phiên bản được trình bày trong [Yêu cầu môi trường](ENVIRONMENT_REQUIREMENTS.md).

## Cấu hình và khởi chạy Backend

Tạo tệp cấu hình cục bộ từ mẫu:

\`\`\`bash
cp backend/.env.template backend/.env
\`\`\`

Điền thông tin dịch vụ dành cho máy phát triển rồi chạy:

\`\`\`bash
./scripts/start-dev.sh
\`\`\`

Trên Windows PowerShell, dùng lệnh:

\`\`\`powershell
Copy-Item backend/.env.template backend/.env
.\scripts\start-dev.ps1
\`\`\`

API được cung cấp tại \`http://localhost:8081\`. Swagger UI nằm tại \`http://localhost:8081/swagger-ui/index.html\`, còn endpoint kiểm tra sức khỏe là \`http://localhost:8081/actuator/health\`.

## Chạy Android Native

Mở thư mục \`android/\` trong Android Studio. Cấu hình API base URL và Google Web Client ID bằng Gradle properties, biến môi trường hoặc tệp \`android/local.properties\`. Khi Android Emulator kết nối đến Backend chạy trên máy tính, sử dụng địa chỉ \`10.0.2.2\`.

Chi tiết cấu trúc và cấu hình nằm trong [Tài liệu kỹ thuật Android Native](../android/ANDROID_ANDROID_DESIGN.md).

## Chạy Flutter

Từ thư mục gốc repository, chạy:

\`\`\`bash
cd flutter
flutter pub get
flutter analyze
flutter test
flutter run
\`\`\`

Flutter sử dụng Android host trong \`flutter/android/\`. Chi tiết cấu trúc và cấu hình nằm trong [Tài liệu kỹ thuật Flutter](../flutter/FLUTTER_ANDROID_DESIGN.md).

## Chạy kiểm thử

Có thể chạy kiểm thử đầu cuối bằng \`./scripts/run-e2e.sh\` trên Linux/macOS hoặc \`./scripts/run-e2e.ps1\` trên Windows. Hai tập lệnh giữ lại Docker volume sau khi chạy; chỉ dùng tùy chọn xóa volume khi chủ động muốn loại bỏ dữ liệu phát triển. Chi tiết tham số nằm trong [Hướng dẫn sử dụng tập lệnh](../../scripts/README.md).

Kiểm thử Backend nằm trong \`backend/src/test/\`; kiểm thử đầu cuối nằm trong \`backend/src/e2eTest/\`. Kiểm thử JVM của Android Native nằm trong \`android/app/src/test/\`, còn kiểm thử instrumentation nằm trong \`android/app/src/androidTest/\`. Kiểm thử Flutter nằm trong \`flutter/test/\`. Các lệnh chạy được trình bày trong [Hướng dẫn kiểm thử](../development/TESTING.md).

## Cách hoạt động của nhắn tin

Hai ứng dụng di động dùng REST để gửi tin nhắn và tải lịch sử. WebSocket có xác thực chuyển sự kiện tin nhắn đến các thiết bị đang kết nối. Khi kết nối được khôi phục, client tải lịch sử gần nhất qua REST để đối chiếu dữ liệu. Chi tiết kỹ thuật nằm trong [Tài liệu nhắn tin thời gian thực](../architecture/REALTIME_MESSAGING_ARCHITECTURE.md).
