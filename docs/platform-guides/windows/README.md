# Hướng dẫn phát triển trên Windows

Nhóm tài liệu này hướng dẫn chạy dự án trên Windows bằng PowerShell. Các tập lệnh trong repository có phiên bản PowerShell để khởi chạy Backend, kiểm tra dịch vụ và chạy kiểm thử đầu cuối. Flutter sử dụng Flutter CLI trên PowerShell.

## Các hướng dẫn hiện có

[Tra cứu lệnh nhanh](QUICK_REFERENCE.md) tập hợp những lệnh thường dùng trong quá trình phát triển. [Hướng dẫn tích hợp PowerShell](POWERSHELL_INTEGRATION.md) giải thích cách cấu hình và chạy tập lệnh trên Windows. [Hướng dẫn cấu trúc tệp](FILE_STRUCTURE.md) giúp tìm các thư mục và tệp quan trọng trong repository.

## Bắt đầu trên Windows

Mở PowerShell tại thư mục gốc repository. Tạo \`backend/.env\` từ tệp mẫu, điền thông tin dành cho máy phát triển rồi chạy \`./scripts/start-dev.ps1\`. Có thể dùng \`./scripts/health-check.ps1\` để kiểm tra các dịch vụ và \`./scripts/stop-dev.ps1\` để dừng môi trường.

Để chạy Flutter, cài Flutter Stable 3.50.2, thêm thư mục \`bin\` của Flutter SDK vào PATH và chạy:

\`\`\`powershell
Set-Location flutter
flutter pub get
flutter analyze
flutter test
flutter run
\`\`\`

## Các tiện ích hỗ trợ

Repository có các tập lệnh PowerShell để khởi chạy, dừng, khởi động lại, đặt lại môi trường, kiểm tra tình trạng dịch vụ và chạy kiểm thử đầu cuối. Các tập lệnh giữ lại mã thoát của lệnh được gọi để kết quả có thể được sử dụng trong quy trình tự động hóa.

## Liên kết liên quan

[Hướng dẫn phát triển](../../development/), [Yêu cầu môi trường](../../getting-started/ENVIRONMENT_REQUIREMENTS.md), [Thiết lập môi trường](../../getting-started/DEVELOPMENT_SETUP.md) và [Danh mục hướng dẫn nền tảng](../README.md) cung cấp thêm thông tin.
