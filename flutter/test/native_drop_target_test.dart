import 'package:flutter/material.dart';
import 'package:flutter_test/flutter_test.dart';
import 'package:ptilo_flutter/core/ptilo_native_drag.dart';
import 'package:venire_native_drag_drop/venire_native_drag_drop.dart';

void main() {
  TestWidgetsFlutterBinding.ensureInitialized();

  testWidgets('search bar owns the ptilo tag format', (tester) async {
    final drafts = <String>[];
    await tester.pumpWidget(
      MaterialApp(
        home: PtiloSearchDrop(onDraft: drafts.add, child: const Text('search')),
      ),
    );
    final target = tester.widget<NativeDropTarget>(
      find.byType(NativeDropTarget),
    );
    expect(target.customIds, const ['net.venire.ptilo.tag']);
    expect(find.text('search'), findsOneWidget);
    await target.onDrop(const [
      DragPayload(custom: {'net.venire.ptilo.tag': 'blue sky'}),
      DragPayload(text: 'landscape'),
    ]);
    expect(drafts.single, 'blue sky landscape');
  });

  testWidgets('tags and links join into one draft', (tester) async {
    final drafts = <String>[];
    await tester.pumpWidget(
      MaterialApp(
        home: PtiloSearchDrop(onDraft: drafts.add, child: const SizedBox()),
      ),
    );
    final target = tester.widget<NativeDropTarget>(
      find.byType(NativeDropTarget),
    );
    await target.onDrop([
      DragPayload(url: Uri.parse('https://www.pixiv.net/artworks/42')),
      const DragPayload(html: '<b>ignored</b>'),
    ]);
    expect(drafts.single, 'https://www.pixiv.net/artworks/42 <b>ignored</b>');
  });
}
