# ADR-0004: Duy trì Android Native và Flutter như hai client di động

**Trạng thái:** Đã chấp thuận  
**Ngày:** 2026-12-09

## Bối cảnh

Repository có Backend Spring Boot và ứng dụng Android Native viết bằng Java. Dự án cần bổ sung ứng dụng Flutter ở cấp thư mục gốc để phát triển giao diện Flutter song song với Android Native. Hai client cần sử dụng chung năng lực nghiệp vụ và hợp đồng giao tiếp của Backend, đồng thời không làm xáo trộn cấu trúc build hiện tại của Android Native.

## Quyết định

Duy trì hai ứng dụng di động độc lập trong repository:

- \`android/\` là ứng dụng Android Native viết bằng Java.
- \`flutter/\` là ứng dụng Flutter viết bằng Dart; Android host của ứng dụng nằm trong \`flutter/android/\`.

Hai ứng dụng sử dụng chung Backend, REST API, cơ chế xác thực, WebSocket contract và quy tắc nghiệp vụ. Mỗi ứng dụng quản lý giao diện, trạng thái, điều hướng, dependency, build và kiểm thử theo nền tảng. Không đưa mã giao diện của một client vào thư mục của client còn lại.

## Phương án đã cân nhắc

**Thay thế Android Native bằng Flutter:** Không được chọn vì ứng dụng Android Native đang tồn tại và tiếp tục được duy trì.

**Đặt Flutter trong thư mục con của Android Native:** Không được chọn vì hai ứng dụng cần có project root, cấu hình build và vòng đời phát triển độc lập.

**Duy trì hai ứng dụng ở cấp root:** Được chọn vì cấu trúc này thể hiện rõ ranh giới ứng dụng và cho phép CI kiểm tra từng client theo phạm vi thay đổi.

## Hệ quả

Repository có hai Android project ở hai vị trí khác nhau. \`android/\` thuộc ứng dụng Android Native; \`flutter/android/\` thuộc Flutter host. Tài liệu, CODEOWNERS, .gitignore và CI cần phân biệt hai đường dẫn này.

API contract và quy tắc nghiệp vụ cần được duy trì thống nhất cho cả hai client. Thay đổi Backend ảnh hưởng đến client cần rà soát tài liệu API và kiểm thử tích hợp liên quan. Thay đổi giao diện của một client không yêu cầu sửa mã giao diện của client còn lại.

## Hướng triển khai và kiểm chứng

Flutter SDK và Dart SDK được cố định trong workflow Flutter CI. CI chạy \`flutter analyze\`, \`flutter test\` và build Android debug APK. Android Native tiếp tục sử dụng Android CI hiện hành. Backend tiếp tục sử dụng Backend CI và các workflow E2E.

## Tài liệu liên quan

[Tổng quan kiến trúc](../ARCHITECTURE_OVERVIEW.md), [Cấu trúc repository](../PROJECT_STRUCTURE.md), [Tài liệu kỹ thuật Android Native](../../android/ANDROID_DESIGN.md) và [Tài liệu kỹ thuật Flutter](../../flutter/FLUTTER_DESIGN.md).
