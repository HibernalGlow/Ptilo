import 'dart:async';
import 'dart:typed_data';
import 'dart:ui' as ui;

import 'package:flutter/material.dart';
import 'package:flutter_test/flutter_test.dart';
import 'package:ptilo_bridge/ptilo_bridge.dart';
import 'package:ptilo_flutter/features/telegram/i18n/strings.g.dart' as l;
import 'package:ptilo_flutter/features/telegram/ptilo_telegram_page.dart';

import '../telegram_fixture.dart';

Data photo(int id, String caption, {bool spoiler = false}) => {
  ...message(id, caption),
  'image': {'width': 480, 'height': 270, 'spoiler': spoiler},
};

Future<Uint8List> landscape(bool sunset) async {
  final recorder = ui.PictureRecorder();
  final canvas = Canvas(recorder);
  final paint = Paint();
  const sky = Rect.fromLTWH(0, 0, 480, 270);
  canvas.drawRect(
    sky,
    paint
      ..shader = ui.Gradient.linear(
        Offset.zero,
        const Offset(0, 220),
        sunset
            ? const [Color(0xff714586), Color(0xffffac76)]
            : const [Color(0xff317cba), Color(0xffc8f4f7)],
      ),
  );
  paint.shader = null;
  canvas.drawCircle(
    Offset(sunset ? 340 : 130, 92),
    42,
    paint..color = const Color(0xffffefc6),
  );
  for (var i = 0; i < 3; i++) {
    final path = Path()..moveTo(0, 270);
    for (var j = 0; j <= 6; j++) {
      path.lineTo(
        j * 80,
        80.0 + i * 42 + ((j * 53 + i * 36 + (sunset ? 20 : 0)) % 103),
      );
    }
    path
      ..lineTo(480, 270)
      ..close();
    canvas.drawPath(
      path,
      paint
        ..color = (sunset
            ? const [Color(0xffbc6876), Color(0xff743960), Color(0xff3d2656)]
            : const [
                Color(0xff5297b4),
                Color(0xff186685),
                Color(0xff12405d),
              ])[i],
    );
  }
  final picture = recorder.endRecording();
  final image = await picture.toImage(480, 270);
  final png = await image.toByteData(format: ui.ImageByteFormat.png);
  image.dispose();
  picture.dispose();
  return png!.buffer.asUint8List();
}

void main() {
  final s = l.AppLocale.enUs.buildSync().ptilo;
  late TelegramFixture rpc;
  late Uint8List day;
  late Uint8List sunset;
  setUpAll(() async {
    day = await landscape(false);
    sunset = await landscape(true);
  });
  setUp(() {
    rpc = TelegramFixture();
    rpc.handlers.addAll({
      'auth.status': (_) => {'authenticated': true},
      'chats.list': (_) => {
        'items': [
          {'id': -17, 'title': 'Orchid', 'kind': 'channel'},
          {'id': 22, 'title': 'River', 'kind': 'user'},
        ],
      },
      'messages.history': (_) => {
        'items': [photo(2, 'Sunset'), photo(1, '')],
      },
      'messages.image': (p) => {'bytes': p['messageId'] == 2 ? sunset : day},
    });
  });

  Future<void> open(WidgetTester tester, {double width = 390}) async {
    tester.view.devicePixelRatio = 1;
    tester.view.physicalSize = Size(width, 840);
    addTearDown(tester.view.resetPhysicalSize);
    addTearDown(tester.view.resetDevicePixelRatio);
    await tester.pumpWidget(
      MaterialApp(home: PtiloTelegramPage(client: rpc.client)),
    );
    await tester.pumpAndSettle();
    await tester.tap(find.text('Orchid'));
    await tester.pump();
    await tester.pump();
  }

  Future<void> decoded(
    WidgetTester tester,
    int count, {
    bool full = false,
  }) async {
    final target = full
        ? find.descendant(
            of: find.byKey(const ValueKey('telegram-work-detail-pane')),
            matching: find.byType(RawImage),
          )
        : find.byType(RawImage);
    for (var i = 0; i < 50; i++) {
      await tester.runAsync(
        () => Future<void>.delayed(const Duration(milliseconds: 10)),
      );
      await tester.pump(const Duration(milliseconds: 20));
      if (tester
              .widgetList<RawImage>(target)
              .where((w) => w.image != null)
              .length ==
          count) {
        break;
      }
    }
    final images = tester.widgetList<RawImage>(target).map((w) => w.image);
    expect(images, hasLength(count));
    for (final image in images) {
      expect(image?.width, 480);
      expect(image?.height, 270);
    }
    await tester.pumpAndSettle();
  }

  testWidgets(
    'renders actual PNGs with and without caption and opens a zoomable full image',
    (tester) async {
      await open(tester);
      await decoded(tester, 2);
      expect(find.text('Sunset'), findsOneWidget);
      expect(find.text(s.media), findsNothing);
      expect(
        rpc.calls.where((c) => c.$1 == 'messages.image').map((c) => c.$2),
        [
          {'chatId': -17, 'messageId': 2, 'full': false},
          {'chatId': -17, 'messageId': 1, 'full': false},
        ],
      );
      final anchor = tester.getTopLeft(find.text('Sunset'));
      await tester.tap(find.byType(RawImage).first);
      await tester.pump();
      await tester.pump(const Duration(milliseconds: 400));
      await decoded(tester, 1, full: true);
      expect(find.byType(InteractiveViewer), findsOneWidget);
      expect(rpc.calls.last.$2, {'chatId': -17, 'messageId': 2, 'full': true});
      await tester.tap(find.byType(CloseButton));
      await tester.pumpAndSettle();
      expect(tester.getTopLeft(find.text('Sunset')), anchor);
      expect(rpc.calls.where((c) => c.$1 == 'messages.image'), hasLength(3));
    },
  );

  testWidgets(
    'failed preview retries only that message and non-images retain fallback',
    (tester) async {
      rpc.handlers['messages.history'] = (_) => {
        'items': [photo(2, 'Sunset'), message(1, '')],
      };
      rpc.handlers['messages.image'] = (_) => throw const PtiloBridgeError(
        code: 'TELEGRAM_UNAVAILABLE',
        message: 'private',
      );
      await open(tester);
      await tester.pumpAndSettle();
      expect(find.text('Sunset'), findsOneWidget);
      expect(find.text(s.media), findsOneWidget);
      expect(find.text('private'), findsNothing);
      rpc.handlers['messages.image'] = (_) => {'bytes': day};
      await tester.tap(find.textContaining(s.retry));
      await tester.pump();
      await decoded(tester, 1);
      expect(rpc.calls.where((c) => c.$1 == 'messages.history'), hasLength(1));
      expect(rpc.calls.where((c) => c.$1 == 'messages.image'), hasLength(2));
    },
  );

  testWidgets('spoiler waits for tap and authorization loss closes preview', (
    tester,
  ) async {
    rpc.handlers['messages.history'] = (_) => {
      'items': [photo(2, 'Sunset', spoiler: true)],
    };
    rpc.handlers['messages.image'] = (_) => throw const PtiloBridgeError(
      code: 'AUTHENTICATION_REQUIRED',
      message: 'private',
    );
    await open(tester);
    await tester.pumpAndSettle();
    expect(rpc.calls.last.$1, 'messages.history');
    await tester.tap(find.text(s.spoiler));
    await tester.pumpAndSettle();
    expect(rpc.calls.last.$2['full'], true);
    expect(
      find.byKey(const ValueKey('telegram-work-detail-pane')),
      findsNothing,
    );
    expect(find.text(s.phone), findsOneWidget);
  });

  testWidgets(
    'late photo cannot replace another chat with the same message id',
    (tester) async {
      final late = Completer<Data>();
      rpc.handlers['messages.history'] = (p) => {
        'items': [
          p['chatId'] == -17 ? photo(2, 'Sunset') : message(2, 'New', chat: 22),
        ],
      };
      rpc.handlers['messages.image'] = (_) => late.future;
      await open(tester, width: 1000);
      expect(rpc.calls.last.$1, 'messages.image');
      await tester.tap(find.text('River'));
      await tester.pump();
      late.complete({'bytes': day});
      await tester.pumpAndSettle();
      expect(find.byType(Image), findsNothing);
      expect(find.text('New'), findsOneWidget);
    },
  );
}
