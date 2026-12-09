# Ứng dụng trò chuyện

Dự án gồm Backend Spring Boot và hai ứng dụng di động: Android Native viết bằng Java và Flutter viết bằng Dart. Hai ứng dụng sử dụng chung Backend để xác thực, quản lý quan hệ, hội thoại và trao đổi tin nhắn. Giao diện Web không thuộc phạm vi repository.

## Cấu trúc repository

| Thư mục | Nội dung |
|---|---|
| \`backend/\` | Máy chủ Spring Boot, các miền nghiệp vụ, REST API, lưu trữ dữ liệu và hạ tầng |
| \`android/\` | Ứng dụng Android Native viết bằng Java |
| \`flutter/\` | Ứng dụng Flutter viết bằng Dart; Android host nằm trong \`flutter/android/\` |
| \`docs/\` | Tài liệu nền tảng và Hồ sơ diễn tiến |
| [maintenance/](maintenance/README.md) | Nguyên tắc và hướng dẫn bảo trì repository |
| \`scripts/\` | Tập lệnh phát triển và kiểm tra repository |

## Môi trường phát triển

Backend sử dụng Java 21. Android Native được xây dựng bằng Android Studio và Android SDK. Ứng dụng Flutter sử dụng Flutter Stable 3.50.2 và Dart 3.14.2. Docker Engine cùng Docker Compose cung cấp các dịch vụ hạ tầng phục vụ môi trường phát triển. Git quản lý mã nguồn.

## Khởi chạy Backend

Sao chép \`backend/.env.template\` thành \`backend/.env\`, sau đó điền thông tin kết nối dành cho máy phát triển. Hướng dẫn cấu hình và khởi chạy nằm trong [Hướng dẫn bắt đầu](GETTING_STARTED.md). Tệp môi trường chứa thông tin cấu hình cục bộ và cần được giữ ngoài lịch sử Git.

## Chạy ứng dụng Android Native

Mở thư mục \`android/\` bằng Android Studio. Cấu hình địa chỉ API và Google Web Client ID thông qua Gradle properties, biến môi trường hoặc tệp \`android/local.properties\`. Khi chạy trên Android Emulator, địa chỉ \`10.0.2.2\` được dùng để kết nối đến Backend đang chạy trên máy phát triển.

## Chạy ứng dụng Flutter

Mở thư mục \`flutter/\` trong IDE có hỗ trợ Flutter hoặc chạy các lệnh sau từ thư mục gốc:

\`\`\`bash
cd flutter
flutter pub get
flutter run
\`\`\`

Ứng dụng Flutter hiện có scaffold giao diện và Android host. Tài liệu cấu trúc, cấu hình và kiểm thử nằm trong [Tài liệu kỹ thuật Flutter](docs/flutter/FLUTTER_ANDROID_DESIGN.md).

## Kiến trúc và trạng thái triển khai

Backend được tổ chức thành một ứng dụng Spring Boot duy nhất, chia theo năng lực nghiệp vụ và các lớp trách nhiệm. Hai ứng dụng di động giao tiếp với Backend qua REST; kênh WebSocket có xác thực cung cấp sự kiện tin nhắn thời gian thực. Có thể tìm hiểu kiến trúc trong [Tổng quan kiến trúc](docs/architecture/ARCHITECTURE_OVERVIEW.md), [Cấu trúc repository](docs/architecture/PROJECT_STRUCTURE.md), [Danh mục trạng thái hệ thống](docs/status/README.md) và [Các quyết định kiến trúc](docs/architecture/decisions/README.md).

## Tài liệu dự án

[Bộ nguyên tắc biên soạn và bảo trì tài liệu](maintenance/documentation/DOCUMENTATION_PRINCIPLES.md) tập hợp các quy tắc áp dụng cho toàn bộ tài liệu Markdown. Các hướng dẫn chi tiết được lưu trong [thư mục bảo trì tài liệu](maintenance/documentation/README.md).

Tài liệu được chia thành hai nhóm lớn: [Tài liệu kỹ thuật](docs/technical/README.md) mô tả kiến trúc, API, dữ liệu, mã nguồn, môi trường và kiểm thử; [Tài liệu chức năng và nghiệp vụ](docs/business/README.md) mô tả mục tiêu sản phẩm, vai trò người dùng, quy trình và hành vi chức năng. [Danh mục tài liệu](docs/README.md) là điểm bắt đầu để tra cứu toàn bộ nội dung. [Quy chuẩn biên soạn và quản lý tài liệu](docs/standards/DOCUMENTATION_GOVERNANCE.md) quy định cách phân loại và duy trì tài liệu nền tảng cùng Hồ sơ diễn tiến.

## Bản quyền và giấy phép

Repository do rango-udi quản lý tại [GitHub](https://github.com/rango-udi). Thông tin quyền tác giả đối với nội dung gốc do rango-udi tạo ra hoặc sở hữu hợp pháp được ghi trong tệp [COPYRIGHT](COPYRIGHT). Dự án được phân phối theo GNU GPL phiên bản 3; điều khoản được trình bày trong [LICENSE](LICENSE). Các thư viện và đóng góp của bên thứ ba tiếp tục tuân theo quyền và thông báo bản quyền tương ứng.
