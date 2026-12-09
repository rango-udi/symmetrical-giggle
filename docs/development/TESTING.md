# Hướng dẫn kiểm thử

Repository có bộ kiểm thử cho Backend, Android Native và Flutter. Mỗi thay đổi cần được kiểm tra ở phạm vi của phần mã nguồn bị tác động. Kết quả cần gắn với revision cụ thể để người đọc biết phiên bản nào đã được xác nhận.

## Kiểm thử Backend

Kiểm thử đơn vị và kiểm thử tích hợp theo lát cắt nằm trong \`backend/src/test/java/\`. Kiểm thử đầu cuối nằm trong \`backend/src/e2eTest/java/\`, còn tài nguyên kiểm thử nằm trong \`backend/src/test/resources/\`.

Chạy bộ kiểm thử Backend từ thư mục \`backend/\`:

\`\`\`bash
./gradlew test
\`\`\`

Chạy bộ kiểm thử đầu cuối:

\`\`\`bash
./gradlew e2eTest
\`\`\`

Bộ tích hợp danh tính có kịch bản gửi đồng thời hai yêu cầu đổi cùng một refresh token. Kết quả được xác nhận ở cấp HTTP: một yêu cầu thành công và yêu cầu còn lại bị từ chối, qua đó kiểm tra khóa ghi và tính sử dụng một lần của token trong PostgreSQL. Các kiểm thử tích hợp trong bộ \`test\` có thể sử dụng Testcontainers để tạo dịch vụ phụ trợ; những kiểm thử này cần Docker hoạt động. Bộ \`e2eTest\` là kiểm thử HTTP trên một Backend đang chạy. Các yêu cầu ghi dữ liệu sử dụng REST Assured; những truy vấn đọc dữ liệu và thao tác với Mailpit sử dụng Java HttpClient để gửi yêu cầu HTTP trực tiếp. Hai bộ kiểm thử có mục đích và cách chuẩn bị môi trường khác nhau. Khi tên tác vụ thay đổi, kiểm tra phần khai báo trong \`backend/build.gradle.kts\`.

## Kiểm thử Android Native

Kiểm thử JVM cục bộ nằm trong \`android/app/src/test/\`. Kiểm thử chạy trên thiết bị hoặc trình giả lập nằm trong \`android/app/src/androidTest/\`.

Chạy các tác vụ từ thư mục \`android/\`:

\`\`\`bash
./gradlew test
./gradlew connectedAndroidTest
\`\`\`

Kiểm thử instrumentation cần có thiết bị thật hoặc trình giả lập đã được cấu hình.

GitHub Actions chạy kiểm thử JVM và tạo debug APK khi có thay đổi trong \`android/**\`:

\`\`\`bash
./gradlew --no-daemon testDebugUnitTest assembleDebug
\`\`\`

Môi trường CI sử dụng giá trị thay thế cho API base URL, Google Web Client ID và khóa dịch vụ hình ảnh. Những giá trị này phục vụ build và kiểm thử, không phải thông tin xác thực dùng cho bản phát hành. Khi phát triển Firebase hoặc Google Sign-In trên máy cá nhân, lập trình viên cần cấu hình dự án Firebase của mình và cung cấp Web Client ID hợp lệ.

## Kiểm thử Flutter

Kiểm thử widget nằm trong \`flutter/test/\`. Phân tích mã nguồn và chạy kiểm thử từ thư mục \`flutter/\`:

\`\`\`bash
flutter pub get
flutter analyze --fatal-infos
flutter test --coverage
\`\`\`

Build Android debug APK:

\`\`\`bash
flutter build apk --debug
\`\`\`

Workflow Flutter CI sử dụng Flutter Stable 3.50.2, chạy \`flutter pub get\`, \`flutter analyze\`, \`flutter test\` và build Android debug APK. Workflow được kích hoạt khi thay đổi trong \`flutter/**\` hoặc cấu hình Flutter CI.

## Kiểm thử chức năng nhắn tin thời gian thực

Các thay đổi liên quan đến WebSocket cần được kiểm tra từ nhiều góc độ. Backend cần xác minh JWT tại handshake, quyền đăng ký hội thoại, việc phát sự kiện sau commit, hành vi khi giao dịch rollback và việc ngừng gửi sự kiện khi thành viên mất quyền. Android Native và Flutter cần kiểm tra kết nối theo vòng đời màn hình, kết nối lại, đăng ký lại hội thoại, xử lý sự kiện trùng lặp và đối chiếu lịch sử qua REST.

Bộ kiểm thử cần phân biệt rõ kiểm thử đơn vị với kiểm thử tích hợp. Kiểm thử đơn vị xác nhận logic của từng thành phần; kiểm thử tích hợp xác nhận cách các thành phần phối hợp qua cấu hình và giao tiếp thực tế. Kết quả CI chỉ xác nhận những tác vụ được workflow thực sự chạy.

## Kiểm thử Realtime giữa hai Backend process

Kiểm thử \`RealtimeMultiInstanceEndToEndTests\` chỉ được thực thi khi có biến \`REALTIME_SECOND_BASE_URL\`; vì vậy bộ E2E một tiến trình tiếp tục kiểm tra các luồng HTTP thông thường, còn job nhiều tiến trình cung cấp địa chỉ Backend thứ hai để kích hoạt kịch bản này. Kiểm thử chạy hai tiến trình Backend độc lập trên hai cổng HTTP, cùng kết nối một PostgreSQL và một RabbitMQ. Mỗi tiến trình dùng \`APP_REALTIME_BROKER_INSTANCE_ID\` riêng. Kịch bản xác nhận một sự kiện được chuyển đến cả hai WebSocket session cùng đăng ký hội thoại, sau đó xác nhận từng tiến trình chỉ gửi sự kiện đến subscription cục bộ tương ứng.

Trên Linux, macOS hoặc WSL, chạy từ thư mục gốc repository:

\`\`\`bash
bash scripts/run-realtime-multi-instance-e2e.sh --timeout 300
\`\`\`

Trên Windows PowerShell, chạy:

\`\`\`powershell
.\scripts\run-realtime-multi-instance-e2e.ps1 -TimeoutSeconds 300
\`\`\`

Tập lệnh PowerShell sử dụng Bash của Git for Windows; máy cần có \`bash.exe\` trên PATH.

Tập lệnh cần Docker Compose, Java 21, curl, Gradle wrapper và tệp \`backend/.env\` có PostgreSQL password cùng JWT secret hợp lệ. Tập lệnh kiểm tra trạng thái các dịch vụ phụ trợ, build Backend, khởi chạy hai JVM, chờ health endpoint và chạy lớp kiểm thử nhiều tiến trình. Báo cáo cùng log của hai tiến trình được lưu trong \`backend/build/multi-instance-e2e/\`. Docker volume được giữ lại; các dịch vụ đã chạy trước khi gọi tập lệnh được giữ nguyên. Job \`Backend Multi-Instance Realtime E2E\` trong workflow \`Backend E2E CI\` thực hiện cùng kịch bản trên GitHub Actions.
