# Tổng quan kiến trúc

**Kiểu kiến trúc Backend:** Ứng dụng nguyên khối mô-đun  
**Hiện trạng hệ thống:** [Danh mục trạng thái triển khai](../status/README.md)  
**Quyết định kiến trúc:** [Hồ sơ quyết định kiến trúc](decisions/README.md)

## Hình dạng hệ thống

Repository gồm một ứng dụng Backend sử dụng Spring Boot, một ứng dụng Android Native viết bằng Java và một ứng dụng Flutter viết bằng Dart. Backend được triển khai như một ứng dụng duy nhất. Mã nguồn Backend được chia theo năng lực nghiệp vụ và lớp trách nhiệm; hai ứng dụng di động kết nối Backend qua API contract đã công bố.

Giao diện Web không thuộc phạm vi repository. Cấu trúc hiện hành gồm Backend, Android Native, Flutter và các thư mục hỗ trợ phát triển, tài liệu, bảo trì.

## Trách nhiệm của các ứng dụng

Backend cung cấp API, xác thực, xử lý quy tắc nghiệp vụ, lưu trữ dữ liệu và phát sự kiện cho các ứng dụng kết nối. Android Native cung cấp giao diện di động bằng Java. Flutter cung cấp giao diện di động bằng Dart. Hai ứng dụng thực hiện thao tác người dùng qua REST và nhận sự kiện tin nhắn qua WebSocket có xác thực.

## Các miền nghiệp vụ

Backend được chia thành miền Danh tính, Quan hệ xã hội, Giao tiếp và Tương tác. Mỗi miền tập trung vào một nhóm năng lực của sản phẩm và phối hợp với các miền khác thông qua những hợp đồng ứng dụng có phạm vi rõ ràng. Chi tiết trách nhiệm và mối quan hệ giữa các miền được trình bày trong [Các miền nghiệp vụ](BOUNDED_CONTEXTS.md).

## Cách tổ chức mã nguồn

Mã nguồn Backend được tổ chức theo miền nghiệp vụ và lớp trách nhiệm. Các lớp trình bày, ứng dụng, miền nghiệp vụ và hạ tầng đảm nhiệm các phần việc xác định trong quá trình xử lý yêu cầu. Chi tiết về trách nhiệm của từng lớp được trình bày trong [Kiến trúc phân lớp Backend](LAYERED_ARCHITECTURE.md).

Android Native được tổ chức theo các nhóm chức năng và thành phần giao diện, trạng thái, điều hướng cùng giao tiếp dữ liệu. Flutter tổ chức mã nguồn trong \`flutter/lib/\`, phân tách lớp ứng dụng và các tính năng giao diện. Cấu trúc thư mục được mô tả trong [Cấu trúc repository](PROJECT_STRUCTURE.md), [Tài liệu kỹ thuật Android](../android/ANDROID_ANDROID_DESIGN.md) và [Tài liệu kỹ thuật Flutter](../flutter/FLUTTER_ANDROID_DESIGN.md).

## Giao tiếp giữa ứng dụng di động và Backend

Android Native và Flutter sử dụng REST để đăng nhập, tải dữ liệu, gửi tin nhắn và quản lý tài nguyên hội thoại. WebSocket có xác thực được dùng để nhận sự kiện tin nhắn trong hội thoại đang mở. Sau khi kết nối được khôi phục, client tải lịch sử gần nhất qua REST để đối chiếu dữ liệu.

Thiết kế kết nối, xác thực, đăng ký hội thoại và cấu trúc sự kiện được trình bày trong [Kiến trúc nhắn tin thời gian thực](REALTIME_MESSAGING_ARCHITECTURE.md).

## Nền tảng công nghệ

Các nền tảng, thư viện và phiên bản được khai báo trong cấu hình dự án được tổng hợp tại [Nền tảng công nghệ](TECHNOLOGY_STACK.md).

## Tài liệu liên quan

[Tổng quan các miền nghiệp vụ](BOUNDED_CONTEXTS.md) mô tả ranh giới chức năng trong Backend. [Kiến trúc phân lớp Backend](LAYERED_ARCHITECTURE.md) giải thích trách nhiệm của các lớp. [Cấu trúc repository](PROJECT_STRUCTURE.md) giúp tìm vị trí mã nguồn. [Hồ sơ quyết định kiến trúc](decisions/README.md) lưu lại những lựa chọn thiết kế quan trọng.
