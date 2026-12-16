import 'dart:async';
import 'dart:convert';
import 'dart:typed_data';

import 'package:flutter/material.dart';
import 'package:flutter_localizations/flutter_localizations.dart';
import 'package:flutter_test/flutter_test.dart';
import 'package:ptilo_bridge/ptilo_bridge.dart';
import 'package:ptilo_flutter/features/telegram/ptilo_telegram_page.dart';
import 'package:ptilo_flutter/features/telegram/i18n/strings.g.dart' as l;
import 'package:venire_design_system/venire_design_system.dart';

import '../telegram_fixture.dart';

void main() {
  final s = l.AppLocale.enUs.buildSync().ptilo;
  late TelegramFixture rpc;
  final compose = find.byKey(const ValueKey('telegram-compose'));
  setUp(() {
    rpc = TelegramFixture();
    rpc.handlers.addAll({
      'auth.status': (_) => {'authenticated': true, 'step': null},
      'chats.list': (_) => {
        'items': [
          {'id': -17, 'title': 'Orchid', 'kind': 'group'},
          {'id': 22, 'title': 'River', 'kind': 'user'},
        ],
      },
      'messages.history': (_) => {
        'items': [message(12, 'Hello')],
      },
    });
  });

  Future<void> open(
    WidgetTester tester, {
    double width = 360,
    bool zh = false,
  }) async {
    tester.view.devicePixelRatio = 1;
    tester.view.physicalSize = Size(width, 800);
    addTearDown(tester.view.resetPhysicalSize);
    addTearDown(tester.view.resetDevicePixelRatio);
    await tester.pumpWidget(
      MaterialApp(
        locale: zh ? const Locale('zh', 'CN') : const Locale('en', 'US'),
        supportedLocales: const [Locale('en', 'US'), Locale('zh', 'CN')],
        localizationsDelegates: GlobalMaterialLocalizations.delegates,
        theme: zh ? ThemeData.dark() : ThemeData.light(),
        home: PtiloTelegramPage(client: rpc.client),
      ),
    );
    await tester.pumpAndSettle();
  }

  Future<void> tap(WidgetTester tester, Finder target) async {
    await tester.pump();
    await tester.tap(target);
    await tester.pumpAndSettle();
  }

  testWidgets('channel photo bytes render in the shaped Telegram avatar', (
    tester,
  ) async {
    final bytes = base64Decode(
      'iVBORw0KGgoAAAANSUhEUgAAAAEAAAABCAQAAAC1HAwCAAAAC0lEQVR42mP8/x8AAwMCAO+j7l8AAAAASUVORK5CYII=',
    );
    rpc.handlers['chats.list'] = (_) => {
      'items': [
        {
          'id': -1000000000017,
          'title': 'Channel photo',
          'kind': 'channel',
          'hasPhoto': true,
        },
      ],
    };
    rpc.handlers['chats.photo'] = (_) => {'bytes': Uint8List.fromList(bytes)};
    await open(tester);
    final row = find.byType(VenireSegmentedListTile).first;
    final avatarImage = find.descendant(of: row, matching: find.byType(Image));
    expect(avatarImage, findsOneWidget);
    final image = tester.widget<Image>(avatarImage);
    expect((image.image as MemoryImage).bytes, bytes);
    expect(tester.takeException(), isNull);
  });

  testWidgets('phone, invalid code, 2FA and logout use server steps', (
    tester,
  ) async {
    rpc.handlers.addAll({
      'auth.status': (_) => {'authenticated': false, 'step': null},
      'auth.request_code': (_) => {'step': 'code_sent'},
      'auth.submit_code': (p) => p['code'] == 'bad'
          ? throw const PtiloBridgeError(
              code: 'INVALID_OR_EXPIRED_CODE',
              message: 'private',
            )
          : {'step': 'password_required'},
      'auth.submit_password': (_) => {'step': 'authorized'},
      'auth.logout': (_) => {'loggedOut': true},
    });
    await open(tester);
    final field = find.byType(TextField);
    await tester.enterText(field, '+12345');
    await tap(tester, find.text(s.request));
    expect(find.text(s.code), findsOneWidget);
    await tester.enterText(field, 'bad');
    await tap(tester, find.text(s.submit));
    expect(find.text(s.invalidCode), findsOneWidget);
    expect(find.text('private'), findsNothing);
    await tester.enterText(field, '123');
    await tap(tester, find.text(s.submit));
    expect(tester.widget<TextField>(field).obscureText, isTrue);
    await tester.enterText(field, ' test ');
    await tap(tester, find.text(s.submit));
    expect(rpc.calls.firstWhere((c) => c.$1 == 'auth.submit_password').$2, {
      'password': ' test ',
    });
    expect(find.text('Orchid'), findsOneWidget);
    await tap(tester, find.byTooltip(s.logout));
    await tap(tester, find.text(s.logout));
    expect(find.text(s.phone), findsOneWidget);
    expect(find.text('Orchid'), findsNothing);
  });

  testWidgets('restores pending challenge and maps expired step in Chinese', (
    tester,
  ) async {
    final cn = l.AppLocale.zhCn.buildSync().ptilo;
    rpc.handlers['auth.status'] = (_) => {
      'authenticated': false,
      'step': 'code_sent',
    };
    rpc.handlers['auth.submit_code'] = (_) => throw const PtiloBridgeError(
      code: 'LOGIN_CHALLENGE_REQUIRED',
      message: 'private',
    );
    await open(tester, zh: true, width: 400);
    expect(find.text(cn.code), findsOneWidget);
    await tester.enterText(find.byType(TextField), '123');
    await tap(tester, find.text(cn.submit));
    expect(find.text(cn.expired), findsOneWidget);
    expect(find.text(cn.phone), findsOneWidget);
  });

  testWidgets(
    'history uses signed chat, deduplicates, scopes search and sends once',
    (tester) async {
      rpc.handlers['messages.history'] = (p) => p['beforeMessageId'] == null
          ? {
              'items': [message(12, 'Hello')],
              'nextBeforeMessageId': 12,
            }
          : {
              'items': [message(12, 'Hello'), message(11, 'Older')],
            };
      rpc.handlers['messages.search'] = (_) => {
        'items': [message(10, 'Found')],
      };
      rpc.handlers['messages.send'] = (p) => message(13, p['text'] as String);
      await open(tester);
      await tap(tester, find.text('Orchid'));
      await tap(tester, find.text(s.older));
      expect(rpc.calls.last.$2, {'chatId': -17, 'beforeMessageId': 12});
      expect(find.text('Hello'), findsOneWidget);
      expect(find.text('Older'), findsOneWidget);
      await tap(tester, find.byTooltip(s.findHere));
      await tester.enterText(find.byType(TextField), 'term');
      await tester.testTextInput.receiveAction(TextInputAction.search);
      await tester.pumpAndSettle();
      expect(rpc.calls.last.$2, {'chatId': -17, 'query': 'term'});
      expect(find.text('Found'), findsOneWidget);
      await tap(tester, find.byIcon(Icons.close_rounded).first);
      await tester.enterText(compose, 'ok');
      await tester.pump();
      await tap(tester, find.byTooltip(s.send));
      expect(rpc.calls.last.$2, {'chatId': -17, 'text': 'ok'});
      expect(find.text('ok'), findsOneWidget);
      expect(tester.widget<TextField>(compose).controller!.text, isEmpty);
    },
  );

  testWidgets(
    'global search opens the right chat, unknown send keeps draft without replay',
    (tester) async {
      rpc.handlers['chats.search'] = (_) => {'items': []};
      rpc.handlers['messages.search'] = (_) => {
        'items': [message(8, 'Match')],
      };
      rpc.handlers['messages.send'] = (_) => throw const PtiloBridgeError(
        code: 'SEND_RESULT_UNKNOWN',
        message: 'private',
      );
      await open(tester);
      await tester.enterText(find.byType(TextField), 'query');
      await tester.testTextInput.receiveAction(TextInputAction.search);
      await tester.pumpAndSettle();
      expect(rpc.calls.last.$1, 'chats.search');
      expect(find.text(s.noResults), findsOneWidget);
      await tap(tester, find.text(s.messages));
      expect(rpc.calls.last.$2, {'query': 'query'});
      await tap(tester, find.text('Match'));
      expect(rpc.calls.last.$2, {'chatId': -17});
      await tester.enterText(compose, 'draft');
      await tester.pump();
      await tap(tester, find.byTooltip(s.send));
      expect(find.text(s.unknown), findsOneWidget);
      await tap(tester, find.byTooltip(s.refresh));
      expect(tester.widget<TextField>(compose).controller!.text, 'draft');
      expect(
        rpc.calls.where((call) => call.$1 == 'messages.send'),
        hasLength(1),
      );
    },
  );

  testWidgets(
    'wide layout discards late history and clears the screen on auth loss',
    (tester) async {
      final late = Completer<Data>();
      rpc.handlers['messages.history'] = (p) => p['chatId'] == -17
          ? late.future
          : {
              'items': [message(1, 'New', chat: 22)],
            };
      await open(tester, width: 1000);
      await tester.tap(find.text('Orchid'));
      await tester.pump();
      await tap(tester, find.text('River'));
      late.complete({
        'items': [message(2, 'Stale')],
      });
      await tester.pumpAndSettle();
      expect(find.text('Stale'), findsNothing);
      expect(find.text('New'), findsOneWidget);
      rpc.handlers['messages.history'] = (_) => throw const PtiloBridgeError(
        code: 'AUTHENTICATION_REQUIRED',
        message: 'private',
      );
      await tap(tester, find.byKey(const ValueKey('telegram-thread-refresh')));
      expect(find.text('New'), findsNothing);
      expect(find.text(s.phone), findsOneWidget);
    },
  );

  testWidgets('system back keeps nonzero chat list position and anchor', (
    tester,
  ) async {
    rpc.handlers['chats.list'] = (_) => {
      'items': [
        for (int i = 1; i <= 50; i++)
          {'id': i, 'title': 'Chat $i', 'kind': 'group'},
      ],
    };
    rpc.handlers['messages.history'] = (_) => {'items': []};
    await open(tester);
    await tester.drag(find.byType(ListView), const Offset(0, -480));
    await tester.pumpAndSettle();
    final anchor = find.byType(VenireSegmentedListTile).hitTestable().at(2);
    final titleText = tester
        .widgetList<Text>(
          find.descendant(of: anchor, matching: find.byType(Text)),
        )
        .firstWhere((t) => (t.data ?? '').startsWith('Chat '))
        .data!;
    final y = tester.getTopLeft(anchor).dy;
    expect(find.text('Chat 1').hitTestable(), findsNothing);
    await tap(tester, anchor);
    expect(find.text(s.noMessages), findsOneWidget);
    await tester.binding.handlePopRoute();
    await tester.pumpAndSettle();
    expect(
      tester
          .getTopLeft(find.widgetWithText(VenireSegmentedListTile, titleText))
          .dy,
      closeTo(y, 0.1),
    );
    expect(rpc.calls.where((call) => call.$1 == 'chats.list'), hasLength(1));
  });

  testWidgets(
    'retry loads a failed list and pending sends survive a resize without replay',
    (tester) async {
      final list = rpc.handlers['chats.list']!;
      rpc.handlers['chats.list'] = (_) => throw const PtiloBridgeError(
        code: 'RATE_LIMITED',
        message: 'private',
      );
      await open(tester);
      expect(find.text(s.rate), findsOneWidget);
      rpc.handlers['chats.list'] = list;
      await tap(tester, find.text(s.retry));
      await tap(tester, find.text('Orchid'));
      final sent = Completer<Data>();
      rpc.handlers['messages.send'] = (_) => sent.future;
      await tester.enterText(compose, '  ');
      await tester.pump();
      await tester.tap(find.byTooltip(s.send));
      expect(rpc.calls.where((call) => call.$1 == 'messages.send'), isEmpty);
      await tester.enterText(compose, 'new draft');
      await tester.pump();
      await tester.tap(find.byTooltip(s.send));
      await tester.tap(find.byTooltip(s.send));
      await tester.pump();
      tester.view.physicalSize = const Size(1000, 800);
      await tester.pump();
      sent.complete(message(13, 'new draft'));
      await tester.pumpAndSettle();
      expect(
        rpc.calls.where((call) => call.$1 == 'messages.send'),
        hasLength(1),
      );
      expect(find.text('new draft'), findsOneWidget);
      expect(tester.widget<TextField>(compose).controller!.text, isEmpty);
    },
  );

  testWidgets(
    'switching sections retains loaded chats, active thread, and draft without reloading',
    (tester) async {
      tester.view.devicePixelRatio = 1;
      tester.view.physicalSize = const Size(1000, 800);
      addTearDown(tester.view.resetPhysicalSize);
      addTearDown(tester.view.resetDevicePixelRatio);
      await tester.pumpWidget(
        MaterialApp(
          locale: const Locale('en', 'US'),
          supportedLocales: const [Locale('en', 'US'), Locale('zh', 'CN')],
          localizationsDelegates: GlobalMaterialLocalizations.delegates,
          home: PtiloTelegramPage(
            client: rpc.client,
            sidebar: (section, select) => SizedBox(
              width: 80,
              child: Column(
                children: [
                  TextButton(
                    key: const ValueKey('nav-chats'),
                    onPressed: () => select(PtiloTelegramSection.chats),
                    child: const Text('ChatsTab'),
                  ),
                  TextButton(
                    key: const ValueKey('nav-messages'),
                    onPressed: () => select(PtiloTelegramSection.messages),
                    child: const Text('MessagesTab'),
                  ),
                  TextButton(
                    key: const ValueKey('nav-account'),
                    onPressed: () => select(PtiloTelegramSection.account),
                    child: const Text('AccountTab'),
                  ),
                  TextButton(
                    key: const ValueKey('nav-settings'),
                    onPressed: () => select(PtiloTelegramSection.settings),
                    child: const Text('SettingsTab'),
                  ),
                ],
              ),
            ),
            settingsBuilder: (_) => const Center(child: Text('SettingsPane')),
          ),
        ),
      );
      await tester.pumpAndSettle();

      expect(rpc.calls.where((c) => c.$1 == 'chats.list'), hasLength(1));
      await tap(tester, find.text('Orchid'));
      expect(rpc.calls.where((c) => c.$1 == 'messages.history'), hasLength(1));
      expect(find.text('Hello'), findsOneWidget);
      await tester.enterText(compose, 'draft keep');
      await tester.pump();

      await tap(tester, find.byKey(const ValueKey('nav-messages')));
      await tap(tester, find.byKey(const ValueKey('nav-account')));
      await tap(tester, find.byKey(const ValueKey('nav-settings')));
      expect(find.text('SettingsPane'), findsOneWidget);
      await tap(tester, find.byKey(const ValueKey('nav-chats')));

      expect(find.text('Orchid'), findsOneWidget);
      expect(find.text('Hello'), findsOneWidget);
      expect(tester.widget<TextField>(compose).controller!.text, 'draft keep');
      expect(rpc.calls.where((c) => c.$1 == 'chats.list'), hasLength(1));
      expect(rpc.calls.where((c) => c.$1 == 'messages.history'), hasLength(1));
    },
  );
}
