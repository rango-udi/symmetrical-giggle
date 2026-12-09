import 'package:flutter_test/flutter_test.dart';
import 'package:symmetrical_giggle/app/chat_app.dart';

void main() {
  testWidgets('renders the Flutter application shell', (tester) async {
    await tester.pumpWidget(const ChatApp());

    expect(find.text('Chat'), findsOneWidget);
    expect(find.text('Ứng dụng Flutter'), findsOneWidget);
    expect(
      find.text('Giao diện khởi tạo đã sẵn sàng cho quá trình phát triển tính năng.'),
      findsOneWidget,
    );
  });
}
