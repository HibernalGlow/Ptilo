import 'dart:async';
import 'dart:convert';
import 'dart:io';

import 'package:flutter/material.dart';
import 'package:flutter_localizations/flutter_localizations.dart';
import 'package:flutter_test/flutter_test.dart';
import 'package:ptilo_bridge/ptilo_bridge.dart';
import 'package:ptilo_flutter/core/ptilo_x_client.dart';
import 'package:ptilo_flutter/features/telegram/ptilo_telegram_page.dart';
import 'package:ptilo_flutter/features/x/presenter/x_dm_presenter.dart';
import 'package:ptilo_flutter/features/x/ptilo_x_page.dart';
import 'package:ptilo_flutter/i18n/strings.g.dart';
import 'package:venire_design_system/venire_design_system.dart';

import '../telegram_fixture.dart';

final _tinyPngBytes = base64Decode(
  'iVBORw0KGgoAAAANSUhEUgAAAAEAAAABCAQAAAC1HAwCAAAAC0lEQVR42mP8/x8AAwMCAO+j7l8AAAAASUVORK5CYII=',
);

final class _SocialCacheXTransport implements PtiloCoreTransport {
  final calls = <(String, Map<String, Object?>)>[];
  final handlers =
      <String, FutureOr<Map<String, Object?>> Function(Map<String, Object?>)>{};

  @override
  String get transportName => 'social-cache-x-test';

  @override
  bool get isConnected => true;

  @override
  Future<void> connect() async {}

  @override
  Future<void> disconnect() async {}

  @override
  Future<PtiloBridgeResponse> invoke(
    String method, [
    Map<String, Object?> params = const {},
  ]) async {
    calls.add((method, params));
    final handler = handlers[method];
    if (handler == null) {
      return PtiloBridgeResponse(
        id: method,
        ok: true,
        result: const <String, Object?>{
          'ok': true,
          'data': <String, Object?>{},
        },
      );
    }
    final data = await handler(params);
    return PtiloBridgeResponse(
      id: method,
      ok: true,
      result: <String, Object?>{'ok': true, 'data': data},
    );
  }
}

void main() {
  testWidgets(
    'Telegram cold-start hydrates cached chats & history before live RPC completes',
    (tester) async {
      tester.view.devicePixelRatio = 1;
      tester.view.physicalSize = const Size(1000, 800);
      addTearDown(tester.view.resetPhysicalSize);
      addTearDown(tester.view.resetDevicePixelRatio);

      final liveChats = Completer<Data>();
      final liveHistory = Completer<Data>();
      final rpc = TelegramFixture();
      rpc.handlers['auth.status'] = (_) => {
        'authenticated': true,
        'step': null,
      };
      rpc.cacheHandlers['telegram.chats'] = (_) => {
        'items': [
          {'id': -42, 'title': 'Cached Artist Channel', 'kind': 'channel'},
        ],
        'cached': true,
      };
      rpc.handlers['chats.list'] = (_) => liveChats.future;
      rpc.cacheHandlers['telegram.history'] = (_) => {
        'items': [message(9, 'Cached first paint message', chat: -42)],
        'nextBeforeMessageId': 9,
        'cached': true,
      };
      rpc.handlers['messages.history'] = (_) => liveHistory.future;

      await tester.pumpWidget(
        MaterialApp(
          locale: const Locale('en', 'US'),
          supportedLocales: const [Locale('en', 'US')],
          localizationsDelegates: GlobalMaterialLocalizations.delegates,
          home: PtiloTelegramPage(client: rpc.client),
        ),
      );
      await tester.pump();
      await tester.pump();

      // Cached chat is visible immediately even while live chats.list is still pending.
      expect(find.text('Cached Artist Channel'), findsOneWidget);

      await tester.tap(find.text('Cached Artist Channel'));
      await tester.pump();
      await tester.pump();

      // Cached message paints immediately while live messages.history is pending.
      expect(find.text('Cached first paint message'), findsOneWidget);

      // Live responses update smoothly without errors.
      liveChats.complete({
        'items': [
          {'id': -42, 'title': 'Live Artist Channel', 'kind': 'channel'},
        ],
      });
      liveHistory.complete({
        'items': [message(10, 'Live fresh message', chat: -42)],
      });
      await tester.pumpAndSettle();

      expect(find.text('Live Artist Channel'), findsOneWidget);
      expect(find.text('Live fresh message'), findsOneWidget);
      expect(tester.takeException(), isNull);
    },
  );

  testWidgets(
    'Telegram message image reads directly from local FileImage when cache path exists',
    (tester) async {
      tester.view.devicePixelRatio = 1;
      tester.view.physicalSize = const Size(1000, 800);
      addTearDown(tester.view.resetPhysicalSize);
      addTearDown(tester.view.resetDevicePixelRatio);

      final tmpDir = await Directory.systemTemp.createTemp('tg_img_cache_');
      addTearDown(() async {
        if (await tmpDir.exists()) await tmpDir.delete(recursive: true);
      });
      final cachedFile = File('${tmpDir.path}/sample.png');
      await cachedFile.writeAsBytes(_tinyPngBytes, flush: true);

      final rpc = TelegramFixture();
      rpc.handlers['auth.status'] = (_) => {
        'authenticated': true,
        'step': null,
      };
      rpc.handlers['chats.list'] = (_) => {
        'items': [
          {'id': -77, 'title': 'Media Channel', 'kind': 'channel'},
        ],
      };
      rpc.handlers['messages.history'] = (_) => {
        'items': [
          {
            'id': 501,
            'chatId': -77,
            'sentAtMs': 1700000000000,
            'text': 'Artwork post',
            'image': {'width': 400, 'height': 400, 'spoiler': false},
          },
        ],
      };
      rpc.handlers['messages.image'] = (_) => {
        'bytes': null,
        'path': cachedFile.path,
        'cached': true,
      };

      await tester.pumpWidget(
        MaterialApp(
          locale: const Locale('en', 'US'),
          supportedLocales: const [Locale('en', 'US')],
          localizationsDelegates: GlobalMaterialLocalizations.delegates,
          home: PtiloTelegramPage(client: rpc.client),
        ),
      );
      await tester.pumpAndSettle();
      await tester.tap(find.text('Media Channel'));
      await tester.pumpAndSettle();

      final images = tester.widgetList<Image>(find.byType(Image)).toList();
      final hasFileImage = images.any((img) {
        final provider = img.image;
        if (provider is ResizeImage) {
          return provider.imageProvider is FileImage &&
              (provider.imageProvider as FileImage).file.path ==
                  cachedFile.path;
        }
        return provider is FileImage && provider.file.path == cachedFile.path;
      });
      expect(hasFileImage, isTrue);
      expect(tester.takeException(), isNull);
    },
  );

  testWidgets(
    'X page cold-start hydrates cached timeline from social_cache.x.timeline',
    (tester) async {
      tester.view.devicePixelRatio = 1;
      tester.view.physicalSize = const Size(1100, 820);
      addTearDown(tester.view.resetPhysicalSize);
      addTearDown(tester.view.resetDevicePixelRatio);

      final transport = _SocialCacheXTransport();
      transport.handlers.addAll({
        'x.session.local.read': (_) => {
          'session': null,
          'migrationChecked': true,
        },
        'x.capabilities': (_) => {
          'authenticated': true,
          'available': true,
          'homeTimeline': true,
          'followingTimeline': true,
          'transport': 'rust',
        },
        'x.account': (_) => {'id': 'u_1', 'handle': 'tester', 'name': 'Tester'},
        'x.badgeCount': (_) => {'notifications': 0, 'dm': 0},
        'social_cache.x.timeline': (params) => {
          'feedKey': params['feedKey'],
          'items': params['feedKey'] == 'for_you'
              ? [
                  {
                    'id': 'post_cached_1',
                    'text': 'Instant cached X post from SQLite',
                    'authorId': 'artist_1',
                    'authorName': 'Artist One',
                    'authorHandle': 'artist_one',
                    'createdAt': '2026-12-16T00:00:00Z',
                  },
                ]
              : const <Map<String, Object?>>[],
          'nextCursor': 'cur_cached_1',
          'fetchedAtMs': 1765843200000,
          'cached': true,
        },
      });
      final coreClient = PtiloCoreClient(transport: transport);

      await tester.pumpWidget(
        TranslationProvider(
          child: MaterialApp(
            theme: VenireTheme.build(
              brightness: Brightness.light,
              preset: VenirePalettePreset.ptiloSage,
            ),
            home: PtiloXPage(client: coreClient),
          ),
        ),
      );
      await tester.pumpAndSettle();

      expect(find.text('Instant cached X post from SQLite'), findsOneWidget);
      expect(
        transport.calls.any((c) => c.$1 == 'social_cache.x.timeline'),
        isTrue,
      );
      expect(transport.calls.any((c) => c.$1 == 'x.homeTimeline'), isFalse);
      expect(tester.takeException(), isNull);
    },
  );

  test('XDmPresenter hydrates cached DM messages before remote dmMessages finishes', () async {
    final liveDm = Completer<Map<String, Object?>>();
    final transport = _SocialCacheXTransport();
    transport.handlers['social_cache.x.dm_messages'] = (_) => {
      'items': [
        {'id': 'dm_1', 'text': 'Cached DM hello', 'senderId': 'u_2'},
      ],
      'cached': true,
    };
    transport.handlers['x.dmMessages'] = (_) => liveDm.future;
    final coreClient = PtiloCoreClient(transport: transport);
    final xClient = PtiloXClient(coreClient);
    final presenter = XDmPresenter(client: xClient);

    final openFuture = presenter.openRoom({'id': 'room_9', 'name': 'Artist'});
    await Future<void>.delayed(Duration.zero);
    await Future<void>.delayed(Duration.zero);

    expect(presenter.messages, hasLength(1));
    expect(presenter.messages.first['text'], 'Cached DM hello');

    liveDm.complete({
      'items': [
        {'id': 'dm_2', 'text': 'Live DM reply', 'senderId': 'u_2'},
      ],
    });
    await openFuture;
    expect(presenter.messages.first['text'], 'Live DM reply');
    presenter.dispose();
  });
}
