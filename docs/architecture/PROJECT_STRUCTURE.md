# Cấu trúc repository

Repository gồm một Backend Spring Boot và hai ứng dụng di động. Ba ứng dụng được đặt ở cấp thư mục cao nhất để mỗi nền tảng có thể phát triển, build và kiểm thử theo quy trình của nền tảng đó.

\`\`\`text
symmetrical-giggle/
├── .github/workflows/  # Quy trình kiểm tra tự động
├── android/            # Ứng dụng Android Native viết bằng Java
├── backend/            # Ứng dụng Spring Boot, dữ liệu và migration
├── docs/               # Tài liệu nền tảng và Hồ sơ diễn tiến
├── flutter/            # Ứng dụng Flutter viết bằng Dart
│   └── android/        # Android host của ứng dụng Flutter
├── maintenance/        # Quy trình và hướng dẫn bảo trì
├── scripts/            # Tập lệnh phát triển và kiểm tra
├── CONTRIBUTING.md
├── COPYRIGHT
├── DEDICATED_OWNER
├── GETTING_STARTED.md
├── GIT_PUSH_GUIDE.md
├── LICENSE
└── README.md
\`\`\`

## Trách nhiệm theo nền tảng

Backend quản lý quy tắc nghiệp vụ, dữ liệu, REST API, xác thực và phân phối sự kiện tin nhắn thời gian thực. Android Native cung cấp giao diện di động viết bằng Java. Flutter cung cấp giao diện di động viết bằng Dart. Hai ứng dụng sử dụng chung API contract và quy tắc nghiệp vụ do Backend công bố.

Thư mục \`android/\` ở project root là ứng dụng Android Native. Thư mục \`flutter/android/\` chứa cấu hình host Android được Flutter sử dụng để build ứng dụng Flutter. Hai thư mục này thuộc hai ứng dụng khác nhau và có vòng đời build độc lập.

Thư mục \`docs/\` chứa tài liệu nền tảng, được tổ chức theo chủ đề kỹ thuật và nghiệp vụ, cùng các hồ sơ có phiên bản trong \`docs/records/\`. Thư mục \`scripts/\` chứa các tập lệnh phục vụ phát triển và kiểm tra repository.

## Dữ liệu chạy và tệp được tạo

Tệp đính kèm, ảnh đại diện và hình nền do người dùng tải lên là dữ liệu phát sinh trong quá trình vận hành. Môi trường phát triển sử dụng vùng lưu trữ cục bộ được Git bỏ qua; môi trường triển khai cần dùng dịch vụ lưu trữ đáp ứng chính sách dữ liệu. Kết quả build, bộ nhớ đệm, nhật ký, thông tin xác thực và cấu hình máy phát triển được quản lý theo quy tắc trong \`.gitignore\`.

## Tài liệu liên quan

[Tổng quan kiến trúc](ARCHITECTURE_OVERVIEW.md) mô tả trách nhiệm của Backend và hai ứng dụng di động. [Tài liệu kỹ thuật Android](../android/ANDROID_ANDROID_DESIGN.md) trình bày ứng dụng Android Native. [Tài liệu kỹ thuật Flutter](../flutter/FLUTTER_ANDROID_DESIGN.md) trình bày ứng dụng Flutter. [Kiến trúc phân lớp Backend](LAYERED_ARCHITECTURE.md) giải thích trách nhiệm của các lớp xử lý.
