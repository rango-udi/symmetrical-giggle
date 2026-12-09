# Tài liệu kỹ thuật ứng dụng Flutter

**Nền tảng:** Flutter  
**Ngôn ngữ mã nguồn:** Dart  
**Flutter SDK:** 3.50.2 Stable  
**Dart SDK:** 3.14.2  
**Android Compile SDK:** 36  
**Android Minimum SDK:** 24  
**Trạng thái:** Scaffold ứng dụng và Android host đã được thiết lập

## Vai trò của ứng dụng

Flutter là ứng dụng di động viết bằng Dart, đặt trong thư mục gốc \`flutter/\`. Ứng dụng kết nối Backend Spring Boot và sử dụng API contract chung với Android Native. Cả hai client duy trì cấu trúc giao diện, trạng thái, điều hướng, build và kiểm thử theo nền tảng của mình.

Ứng dụng hiện cung cấp cấu trúc Flutter có thể phân tích, kiểm thử widget và build Android debug APK. Các chức năng tài khoản, quan hệ xã hội, hội thoại và tin nhắn sẽ được triển khai theo từng giai đoạn. Tài liệu chức năng và quy tắc nghiệp vụ được duy trì trong [Tài liệu chức năng và nghiệp vụ](../business/README.md).

## Công nghệ và dependency

| Phạm vi | Thành phần |
|---|---|
| Framework | Flutter 3.50.2 Stable |
| Ngôn ngữ | Dart 3.14.2 |
| Material UI | \`material_ui 1.1.0\` |
| Quy tắc phân tích mã nguồn | \`flutter_lints 6.0.0\` |
| Kiểm thử | \`flutter_test\` |
| Android Gradle Plugin | 9.3.1 |
| Gradle wrapper | 9.5.0 |
| Kotlin Gradle Plugin | 2.4.20 |
| JDK trong CI | 21 |
| Android SDK | Compile 36, Minimum 24 |

Phiên bản Flutter được cố định trong workflow [Flutter CI](../../.github/workflows/flutter-ci.yml). Dependency của ứng dụng được khai báo trong \`flutter/pubspec.yaml\`; tệp \`pubspec.lock\` lưu phiên bản dependency đã giải quyết.

## Cấu trúc mã nguồn

Mã nguồn Dart nằm trong \`flutter/lib/\`. \`main.dart\` là điểm khởi chạy ứng dụng. \`app/\` chứa cấu hình ứng dụng và theme. \`features/\` chứa các nhóm chức năng, mỗi nhóm tổ chức presentation, domain và data theo nhu cầu triển khai. Kiểm thử widget nằm trong \`flutter/test/\`.

Cấu trúc hiện tại:

\`\`\`text
flutter/
├── android/                 # Android host của ứng dụng Flutter
├── lib/
│   ├── app/
│   │   └── chat_app.dart
│   ├── features/
│   │   └── home/presentation/
│   │       └── home_screen.dart
│   └── main.dart
├── test/
│   └── widget_test.dart
├── analysis_options.yaml
├── pubspec.yaml
└── README.md
\`\`\`

Khi bổ sung chức năng, mã nguồn được đặt trong feature tương ứng. Lớp giao diện không truy cập trực tiếp dữ liệu Backend; việc giao tiếp được tổ chức qua repository và service khi chức năng được triển khai.

## Android host

Thư mục \`flutter/android/\` chứa Gradle project và Activity khởi chạy Flutter engine. Đây là Android host của ứng dụng Flutter, không phải ứng dụng Android Native trong thư mục gốc \`android/\`. Application ID của Flutter host là \`com.rangoudi.symmetricalgiggle\`.

Android host sử dụng Flutter Gradle Plugin và lấy source Flutter từ thư mục cha. Flutter tool ghi đường dẫn SDK trong \`flutter/android/local.properties\`; tệp này thuộc cấu hình máy phát triển và được Git bỏ qua.

## Kết nối Backend

Backend công bố REST API và WebSocket có xác thực. Flutter sử dụng các hợp đồng này cùng Android Native. Khi triển khai chức năng giao tiếp, cần dùng access token theo cơ chế xác thực Backend, kiểm tra quyền truy cập, xử lý phiên hết hạn và đồng bộ lịch sử sau khi WebSocket kết nối lại.

API base URL cần được cấu hình theo môi trường. Không đưa access token, mật khẩu, khóa dịch vụ hoặc endpoint chứa thông tin bí mật vào mã nguồn. Chi tiết hợp đồng giao tiếp nằm trong [Danh mục API](../api/README.md) và [Kiến trúc nhắn tin thời gian thực](../architecture/REALTIME_MESSAGING_ARCHITECTURE.md).

## Build và kiểm thử

Chạy các lệnh từ thư mục \`flutter/\`:

\`\`\`bash
flutter pub get
flutter analyze --fatal-infos
flutter test --coverage
flutter build apk --debug
\`\`\`

\`flutter pub get\` tải dependency theo \`pubspec.yaml\` và \`pubspec.lock\`. \`flutter analyze\` kiểm tra lỗi và cảnh báo Dart. \`flutter test\` chạy widget test. \`flutter build apk --debug\` tạo Android debug APK.

Workflow Flutter CI sử dụng Flutter Stable 3.50.2, JDK 21, chạy analyze, widget test và build APK trên GitHub Actions. Kết quả kiểm chứng cần gắn với revision và workflow run trong Hồ sơ diễn tiến.

## Cấu hình và bảo mật

Cấu hình SDK Android được lưu trong \`flutter/android/local.properties\` và không được commit. Cấu hình theo môi trường của ứng dụng cần được truyền qua tham số build hoặc cơ chế cấu hình được phê duyệt trước khi tích hợp API. Không lưu thông tin xác thực trong \`pubspec.yaml\`, Dart source, test fixture hoặc tài liệu ví dụ.

## Tài liệu liên quan

[Tổng quan kiến trúc](../architecture/ARCHITECTURE_OVERVIEW.md) mô tả mối quan hệ giữa Backend và hai client. [Cấu trúc repository](../architecture/PROJECT_STRUCTURE.md) mô tả vị trí thư mục Flutter. [Tài liệu kỹ thuật Android Native](../android/ANDROID_DESIGN.md) trình bày ứng dụng Java. [Hướng dẫn kiểm thử](../development/TESTING.md) liệt kê lệnh test cho ba thành phần.
