# Thiết lập môi trường Android

Repository có hai Android application target: ứng dụng Android Native trong thư mục gốc \`android/\` và Android host của Flutter trong \`flutter/android/\`. Hai target sử dụng chung Android SDK nhưng có cấu hình Gradle và quy trình build độc lập.

## Android Native

Cài đặt Android Studio và Android SDK theo phiên bản mà dự án yêu cầu, sau đó mở thư mục gốc \`android/\` trong Android Studio. Cấu hình API base URL qua Gradle properties, biến môi trường hoặc \`android/local.properties\`. Khi sử dụng Android Emulator để kết nối Backend trên máy tính, địa chỉ máy chủ là \`10.0.2.2\`.

Cấu trúc ứng dụng, thư viện, điều hướng, tài nguyên giao diện, kết nối Backend và kiểm thử được trình bày trong [Tài liệu kỹ thuật Android Native](../android/ANDROID_ANDROID_DESIGN.md).

## Android host của Flutter

Cài Flutter Stable 3.50.2 và Dart 3.14.2, sau đó mở thư mục \`flutter/\` trong IDE có hỗ trợ Flutter. Android host nằm trong \`flutter/android/\`; Flutter tool quản lý đường dẫn SDK trong \`flutter/android/local.properties\`. Khi build hoặc chạy ứng dụng, thao tác từ thư mục \`flutter/\` bằng Flutter CLI.

Cấu trúc mã nguồn Dart, Android host, dependency và lệnh build được trình bày trong [Tài liệu kỹ thuật Flutter](../flutter/FLUTTER_ANDROID_DESIGN.md).

## Kiểm thử

Thông tin về unit test, instrumentation test, widget test và build APK được trình bày trong [Hướng dẫn kiểm thử](TESTING.md). Hướng dẫn khởi chạy Backend nằm trong [Hướng dẫn bắt đầu](../../GETTING_STARTED.md).
