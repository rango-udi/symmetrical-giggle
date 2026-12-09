# Ứng dụng Flutter

Ứng dụng Flutter nằm trong thư mục gốc \`flutter/\`, sử dụng Flutter Stable 3.50.2 và Dart 3.14.2. Ứng dụng có Android host trong \`flutter/android/\` và sử dụng chung Backend với ứng dụng Android Native.

## Yêu cầu

- Flutter Stable 3.50.2.
- Dart 3.14.2 đi kèm Flutter SDK.
- Java 21.
- Android SDK Platform 36 và Android Emulator hoặc thiết bị Android.

## Lấy dependency và chạy

Chạy từ thư mục \`flutter/\`:

\`\`\`bash
flutter pub get
flutter analyze
flutter test
flutter run
\`\`\`

## Build Android debug APK

\`\`\`bash
flutter build apk --debug
\`\`\`

APK được tạo trong \`build/app/outputs/flutter-apk/\`. Đây là bản debug để phát triển và kiểm thử, không phải bản phát hành production.

## Cấu trúc

- \`lib/app/\`: cấu hình ứng dụng.
- \`lib/features/\`: các tính năng giao diện.
- \`test/\`: widget test.
- \`android/\`: Android host của Flutter.

Tài liệu kỹ thuật chi tiết nằm trong [Tài liệu kỹ thuật Flutter](../docs/flutter/FLUTTER_DESIGN.md).
