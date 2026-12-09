# Yêu cầu môi trường phát triển

## Backend

Backend cần Java 21 trở lên và Gradle wrapper đi kèm trong thư mục \`backend/\`. Docker Engine hoặc Docker Desktop cùng Docker Compose được dùng để chạy các dịch vụ hạ tầng. Git phục vụ quản lý mã nguồn. Lần build đầu tiên cần kết nối mạng để tải dependency từ Gradle và Maven repository.

## Android Native

Phát triển Android Native cần Android Studio tương thích với Android Gradle Plugin trong repository. Android SDK Platform 36 cùng platform tools cần đáp ứng cấu hình trong \`android/app/build.gradle.kts\`. JDK sử dụng khi build là Java 21. Việc chạy ứng dụng và kiểm thử instrumentation cần trình giả lập hoặc thiết bị Android.

## Flutter

Phát triển Flutter cần Flutter Stable 3.50.2, đi kèm Dart 3.14.2. Android Studio cần Android SDK Platform 36 và JDK 21 để build Android host trong \`flutter/android/\`. Flutter SDK phải có trong PATH để chạy \`flutter doctor\`, \`flutter pub get\`, \`flutter analyze\`, \`flutter test\` và \`flutter run\`.

## Cấu hình cục bộ

Sao chép \`backend/.env.template\` thành \`backend/.env\` và điền thông tin dịch vụ cùng khóa bí mật dành cho môi trường phát triển. Android Native nhận cấu hình qua Gradle properties, biến môi trường hoặc \`android/local.properties\`. Android host của Flutter nhận đường dẫn SDK qua \`flutter/android/local.properties\`; Flutter tool quản lý trường \`flutter.sdk\` trong tệp này. Thông tin xác thực, khóa bí mật, tệp service account và dữ liệu người dùng tải lên cần được quản lý ngoài mã nguồn.
