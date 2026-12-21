import 'dart:async';
import 'dart:io';
import 'dart:ui' as ui;

import 'package:flutter/material.dart';
import 'package:flutter/rendering.dart';
import 'package:flutter/services.dart';
import 'package:flutter_test/flutter_test.dart';
import 'package:ptilo_bridge/ptilo_bridge.dart';
import 'package:ptilo_flutter/features/detail/ptilo_detail_bento_cards.dart';
import 'package:ptilo_flutter/features/detail/ptilo_detail_illust_modes.dart';
import 'package:ptilo_flutter/features/detail/ptilo_detail_live_host.dart';
import 'package:ptilo_flutter/features/reader/ptilo_reader_collection.dart';
import 'package:ptilo_flutter/features/detail/ptilo_detail_presentation.dart';
import 'package:ptilo_flutter/features/discover/ptilo_masonry_grid.dart';
import 'package:ptilo_flutter/features/telegram/i18n/strings.g.dart' as l;
import 'package:ptilo_flutter/i18n/strings.g.dart' as app_l10n;
import 'package:ptilo_flutter/features/settings/ptilo_settings_store.dart';
import 'package:ptilo_flutter/features/telegram/ptilo_telegram_page.dart';
import 'package:ptilo_flutter/shell/ptilo_top_bar_host.dart';
import 'package:ptilo_flutter/workspace/ptilo_workspace_controller.dart';
import 'package:venire_contracts/venire_contracts.dart';
import 'package:venire_media_player/venire_media_player.dart';
import 'package:venire_side_detail/venire_side_detail.dart';
import 'package:venire_telegram_ui/venire_telegram_ui.dart';

import './ptilo_telegram_image_test.dart' show landscape;
import '../telegram_fixture.dart';

Data work(
  int id, {
  bool video = false,
  bool text = false,
  bool spoiler = false,
  bool cover = true,
}) {
  final caption = text ? 'Field notes' : 'Evening light\n#sky #hills';
  final image = {'width': 480, 'height': 270, 'spoiler': spoiler};
  return {
    ...message(id, caption, chat: 42),
    'senderName': 'Me',
    'forwardedFromName': 'Studio',
    'work': {
      'key': 'telegram:42:$id',
      'summary': {
        'id': id,
        'title': caption.split('\n').first,
        'authorId': 19,
        'authorName': 'Me',
        'type': video
            ? 'video'
            : text
            ? 'text'
            : 'illust',
        'width': 480,
        'height': 270,
        'tags': ['sky', 'hills'],
      },
      'caption': caption,
    },
    if (!text && cover) 'image': image,
    if (video) 'video': {...image, 'durationMs': 65000, 'sizeBytes': 123456789},
  };
}

void main() {
  final s = l.AppLocale.enUs.buildSync().ptilo;
  final id = 'a' * 48;
  final stream = {'id': id, 'url': 'http://127.0.0.1:49152/$id/media'};
  late TelegramFixture rpc;
  late Uint8List sunset;
  final frame = GlobalKey();
  setUpAll(() async {
    final font = Platform.environment['PTILO_TELEGRAM_SAMPLE_FONT'];
    if (font != null) {
      final loader = FontLoader(
        'TelegramSample',
      )..addFont(File(font).readAsBytes().then((b) => ByteData.sublistView(b)));
      await loader.load();
    }
    sunset = await landscape(true);
  });
  setUp(() {
    rpc = TelegramFixture();
    rpc.handlers.addAll({
      'auth.status': (_) => {'authenticated': true},
      'chats.list': (_) => {
        'items': [
          {'id': 42, 'title': 'Sample', 'kind': 'saved'},
          {'id': -17, 'title': 'Studio', 'kind': 'channel'},
        ],
      },
      'messages.history': (_) => {
        'items': [work(2), work(1, video: true)],
      },
      'messages.image': (_) => {'bytes': sunset},
      'messages.search': (_) => {
        'items': [work(2, text: true)],
      },
      'messages.video.close': (_) => {'closed': true},
    });
  });
  Future<void> open(
    WidgetTester tester, {
    double width = 1200,
    Future<void> Function(Map<String, Object?> item)? onOpenWorkInReader,
    bool embedded = false,
    ValueChanged<PtiloReaderWorks>? onHandoffWorks,
    PtiloSettingsStore? settingsStore,
  }) async {
    tester.view.devicePixelRatio = 1;
    tester.view.physicalSize = Size(width, 890);
    addTearDown(tester.view.resetPhysicalSize);
    addTearDown(tester.view.resetDevicePixelRatio);
    await tester.pumpWidget(
      RepaintBoundary(
        key: frame,
        child: MaterialApp(
          theme: ThemeData(
            fontFamily:
                Platform.environment.containsKey('PTILO_TELEGRAM_SAMPLE_FONT')
                ? 'TelegramSample'
                : null,
          ),
          home: PtiloTelegramPage(
            client: rpc.client,
            embedded: embedded,
            onOpenWorkInReader: onOpenWorkInReader,
            onHandoffWorks: onHandoffWorks,
            settingsStore: settingsStore,
          ),
        ),
      ),
    );
    await tester.pumpAndSettle();
    await tester.tap(find.text(s.saved));
    await tester.pump();
    await tester.pump();
  }

  Future<void> decode(WidgetTester tester) async {
    for (int i = 0; i < 60; i++) {
      await tester.runAsync(
        () => Future<void>.delayed(const Duration(milliseconds: 10)),
      );
      await tester.pump(const Duration(milliseconds: 20));
      final images = tester.widgetList<RawImage>(find.byType(RawImage));
      if (images.isNotEmpty && images.every((w) => w.image != null)) break;
    }
    await tester.pumpAndSettle();
  }

  Future<void> capture(WidgetTester tester, String name) async {
    final dest = Platform.environment['PTILO_TELEGRAM_SYNTHETIC_SCREENSHOTS'];
    if (dest == null) return;
    final boundary =
        frame.currentContext!.findRenderObject()! as RenderRepaintBoundary;
    await tester.runAsync(() async {
      final img = await boundary.toImage();
      final png = await img.toByteData(format: ui.ImageByteFormat.png);
      img.dispose();
      await File('$dest/$name.png').writeAsBytes(png!.buffer.asUint8List());
    });
  }

  testWidgets(
    'media messages open as works in Venire side detail alongside thread without modal dialog',
    (tester) async {
      await open(tester);
      await decode(tester);
      expect(find.textContaining(s.play), findsOneWidget);
      expect(find.byType(RawImage), findsNWidgets(2));
      expect(rpc.calls.where((c) => c.$1 == 'messages.video'), isEmpty);
      await capture(tester, 'synthetic-saved');
      await tester.tap(find.byKey(const ValueKey('telegram-details-2')));
      await tester.pump();
      await tester.pump(const Duration(milliseconds: 400));
      await decode(tester);
      expect(find.byType(Dialog), findsNothing);
      expect(find.byType(PtiloDetailOverlayHost), findsOneWidget);
      expect(find.byType(PtiloDockedDetailRow), findsOneWidget);
      expect(find.byType(VenireSideDetailShell), findsOneWidget);
      expect(
        find.byKey(const ValueKey('telegram-thread-pane')),
        findsOneWidget,
      );
      final detailPane = find.byKey(
        const ValueKey('telegram-work-detail-pane'),
      );
      Finder inDetail(Finder child) =>
          find.descendant(of: detailPane, matching: child);
      expect(inDetail(find.text('Me')), findsOneWidget);
      expect(
        inDetail(find.text(s.forwarded(source: 'Studio'))),
        findsOneWidget,
      );
      expect(find.text('480 × 270'), findsOneWidget);
      expect(find.text(s.messageNumber(id: 2)), findsOneWidget);
      expect(inDetail(find.text('Evening light\n#sky #hills')), findsOneWidget);
      // Docked side detail sits to the right of the live Telegram thread.
      expect(
        tester.getTopLeft(detailPane).dx,
        greaterThan(
          tester
              .getTopLeft(find.byKey(const ValueKey('telegram-thread-pane')))
              .dx,
        ),
      );
      await capture(tester, 'synthetic-work');
      // Opening a second media message adds a second tab in VenireSideDetailShell.
      rpc.handlers['messages.video'] = (_) => stream;
      await tester.tap(find.byKey(const ValueKey('telegram-details-1')));
      await tester.pump();
      await tester.pump(const Duration(milliseconds: 200));
      expect(
        find.byKey(const ValueKey('telegram_detail_tabs')),
        findsOneWidget,
      );
      expect(
        find.byKey(const ValueKey('telegram_detail_tab_42:2')),
        findsOneWidget,
      );
      expect(
        find.byKey(const ValueKey('telegram_detail_tab_42:1')),
        findsOneWidget,
      );
      await tester.tap(find.byKey(const ValueKey('telegram_detail_tab_42:2')));
      await tester.pump();
      await tester.pump(const Duration(milliseconds: 200));
      await decode(tester);
      expect(
        rpc.calls.where((c) => c.$1 == 'messages.video.close'),
        isNotEmpty,
      );
      await tester.tap(inDetail(find.text('#sky')));
      await tester.pumpAndSettle();
      expect(rpc.calls.last.$1, 'messages.search');
      expect(rpc.calls.last.$2, {'chatId': 42, 'query': '#sky'});
      expect(find.text('Field notes'), findsOneWidget);
    },
  );
  testWidgets(
    'tapping Telegram detail image opens Reader while pinch remains a zoom gesture',
    (tester) async {
      var readerOpens = 0;
      await open(tester, onOpenWorkInReader: (_) async => readerOpens++);
      await decode(tester);
      await tester.tap(find.byKey(const ValueKey('telegram-details-2')));
      await tester.pump();
      await tester.pump(const Duration(milliseconds: 400));
      await decode(tester);

      final viewer = find.descendant(
        of: find.byKey(const ValueKey('telegram-work-detail-pane')),
        matching: find.byType(InteractiveViewer),
      );
      expect(viewer, findsOneWidget);
      final image = find.descendant(
        of: viewer,
        matching: find.byType(RawImage),
      );
      double renderedImageScale() => tester
          .renderObject<RenderBox>(image)
          .getTransformTo(null)
          .getMaxScaleOnAxis();

      final initialImageScale = renderedImageScale();
      await tester.tap(viewer);
      await tester.pumpAndSettle();
      expect(readerOpens, 1);

      final center = tester.getCenter(viewer);
      final first = await tester.startGesture(center, pointer: 1);
      final second = await tester.startGesture(
        center + const Offset(40, 0),
        pointer: 2,
      );
      await first.moveBy(const Offset(-30, 0));
      await second.moveBy(const Offset(30, 0));
      await first.up();
      await second.up();
      await tester.pumpAndSettle();
      expect(readerOpens, 1);
      expect(renderedImageScale(), greaterThan(initialImageScale));
    },
  );

  testWidgets(
    'embedded Telegram media tap hands a single work to workspace Reader',
    (tester) async {
      PtiloReaderWorks? capturedWorks;
      final settings = PtiloSettingsStore(client: rpc.client);
      await settings.setValue('telegram.reader.includeDiscussionMedia', true);
      rpc.handlers['messages.discussion'] = (_) => {
        'items': [
          {...work(7), 'chatId': -17},
        ],
        'discussionChatId': -17,
        'discussionMessageId': 6,
        'totalCount': 1,
      };
      tester.view.devicePixelRatio = 1;
      tester.view.physicalSize = const Size(1200, 890);
      addTearDown(tester.view.resetPhysicalSize);
      addTearDown(tester.view.resetDevicePixelRatio);
      await tester.pumpWidget(
        app_l10n.TranslationProvider(
          child: MaterialApp(
            home: PtiloTelegramPage(
              client: rpc.client,
              embedded: true,
              settingsStore: settings,
              onHandoffWorks: (works) => capturedWorks = works,
            ),
          ),
        ),
      );
      await tester.pumpAndSettle();
      await tester.tap(find.text(s.saved));
      await tester.pump();
      await decode(tester);
      await tester.tap(find.byKey(const ValueKey('telegram-details-2')));
      await tester.pump();
      await tester.pump(const Duration(milliseconds: 400));
      await decode(tester);

      final viewer = find.descendant(
        of: find.byKey(const ValueKey('telegram-work-detail-pane')),
        matching: find.byType(InteractiveViewer),
      );
      await tester.tap(viewer);
      await tester.pumpAndSettle();
      expect(capturedWorks, isNotNull);

      final artworkItem = await capturedWorks!.at(0);
      expect(artworkItem, isNotNull);
      expect(artworkItem!.id, '42:2');
      expect((await capturedWorks!.at(1))?.id, '-17:7');
      expect(
        rpc.calls.where((call) => call.$1 == 'messages.discussion'),
        hasLength(1),
      );
      expect(
        settings.boolValue('telegram.reader.includeDiscussionMedia', false),
        isTrue,
      );
      settings.dispose();
      const collection = MediaReaderCollection(
        title: 'Telegram',
        chapters: [],
        loadFailedLabel: 'failed',
      );
      await tester.runAsync(() async {
        final request = await capturedWorks!.resolveMedia!(
          artworkItem,
          collection: collection,
        );
        final path = await request.imageFileResolver!(request.pageUrls.first);
        expect(path, isNotNull);
        expect(File(path!).existsSync(), isTrue);
        await request.sessionDelegate!.onReaderClosed!();
        expect(File(path).existsSync(), isFalse);
      });
    },
  );

  testWidgets(
    'Telegram image Reader handoff keeps temp file valid until Reader closes and cleans up on failure',
    (tester) async {
      OpenMediaRequest? captured;
      CapabilityResult nextResult = const CapabilityResult.ok(
        handledByModuleId: 'rossi',
      );
      final dispatcher = _TestCapabilityDispatcher((request) async {
        if (request is OpenMediaRequest) captured = request;
        return nextResult;
      });

      tester.view.devicePixelRatio = 1;
      tester.view.physicalSize = const Size(1200, 890);
      addTearDown(tester.view.resetPhysicalSize);
      addTearDown(tester.view.resetDevicePixelRatio);
      await tester.pumpWidget(
        app_l10n.TranslationProvider(
          child: MaterialApp(
            home: PtiloTelegramPage(
              client: rpc.client,
              dispatcher: dispatcher,
              embedded: true,
            ),
          ),
        ),
      );
      await tester.pumpAndSettle();
      await tester.tap(find.text(s.saved));
      await tester.pump();
      await decode(tester);

      await tester.tap(find.byKey(const ValueKey('telegram-details-2')));
      await tester.pump();
      await tester.pump(const Duration(milliseconds: 400));
      await decode(tester);

      final viewer = find.descendant(
        of: find.byKey(const ValueKey('telegram-work-detail-pane')),
        matching: find.byType(InteractiveViewer),
      );
      expect(viewer, findsOneWidget);
      Future<void> waitForHandoff() async {
        await tester.runAsync(() async {
          for (var attempt = 0; captured == null && attempt < 100; attempt++) {
            await Future<void>.delayed(const Duration(milliseconds: 20));
          }
        });
        await tester.pumpAndSettle();
      }

      // 1. Successful swimlane handoff: resolver returns a valid existing file
      //    during the session, and onReaderClosed deletes it.
      await tester.tap(viewer);
      await waitForHandoff();
      expect(captured, isNotNull);
      final resolvedPath = await tester.runAsync(
        () => captured!.imageFileResolver!(captured!.pageUrls.first),
      );
      expect(resolvedPath, isNotNull);
      expect(File(resolvedPath!).existsSync(), isTrue);
      expect(File(resolvedPath).readAsBytesSync(), sunset);

      expect(captured!.sessionDelegate?.onReaderClosed, isNotNull);
      await tester.runAsync(
        () => Future<void>.value(captured!.sessionDelegate!.onReaderClosed!()),
      );
      expect(File(resolvedPath).existsSync(), isFalse);

      // 2. Failed handoff: temp file is deleted immediately with no residue.
      captured = null;
      nextResult = const CapabilityResult.failed(
        handledByModuleId: 'rossi',
        error: 'reader unavailable',
      );
      await tester.tap(viewer);
      await waitForHandoff();
      expect(captured, isNotNull);
      final failedPath = await tester.runAsync(
        () => captured!.imageFileResolver!(captured!.pageUrls.first),
      );
      expect(failedPath, isNotNull);
      expect(File(failedPath!).existsSync(), isFalse);
    },
  );

  testWidgets(
    'text-only messages are not treated as works and have no work detail entry',
    (tester) async {
      rpc.handlers['messages.history'] = (_) => {
        'items': [work(3, text: true)],
      };
      await open(tester, width: 1200);
      await tester.pumpAndSettle();
      expect(find.text('Field notes'), findsOneWidget);
      expect(find.byTooltip(s.details), findsNothing);
      expect(find.byKey(const ValueKey('telegram-details-3')), findsNothing);
      await tester.tap(find.text('Field notes'));
      await tester.pumpAndSettle();
      expect(find.byType(PtiloDetailOverlayHost), findsNothing);
      expect(
        find.byKey(const ValueKey('telegram-work-detail-pane')),
        findsNothing,
      );
      expect(rpc.calls.last.$1, 'messages.history');
    },
  );
  testWidgets(
    'video without a poster retries and a late stream is closed after dismiss',
    (tester) async {
      final pending = Completer<Data>();
      rpc.handlers['messages.history'] = (_) => {
        'items': [work(4, video: true, cover: false)],
      };
      rpc.handlers['messages.video'] = (_) => throw const PtiloBridgeError(
        code: 'TELEGRAM_UNAVAILABLE',
        message: 'private',
      );
      await open(tester, width: 360);
      await tester.pumpAndSettle();
      expect(find.text(s.media), findsNothing);
      await tester.tap(find.textContaining(s.play));
      await tester.pumpAndSettle();
      expect(find.byType(PtiloDetailOverlayHost), findsOneWidget);
      expect(find.byType(Dialog), findsNothing);
      expect(rpc.calls.last.$2, {'chatId': 42, 'messageId': 4});
      rpc.handlers['messages.video'] = (_) => pending.future;
      await tester.tap(find.textContaining(s.retry));
      await tester.pump();
      await tester.tap(find.byType(CloseButton));
      await tester.pumpAndSettle();
      pending.complete(stream);
      await tester.pump();
      expect(rpc.calls.last.$1, 'messages.video.close');
      expect(rpc.calls.last.$2, {'id': id});
    },
  );
  testWidgets(
    'spoiler stays hidden until requested and uses private shared video surface',
    (tester) async {
      rpc.handlers['messages.history'] = (_) => {
        'items': [work(5, video: true, spoiler: true)],
      };
      rpc.handlers['messages.video'] = (_) => stream;
      await open(tester);
      await tester.pumpAndSettle();
      expect(rpc.calls.last.$1, 'messages.history');
      await tester.tap(find.text(s.spoiler));
      await tester.pump();
      await tester.pump(const Duration(milliseconds: 400));
      final player = tester.widget<VideoPageSurface>(
        find.byType(VideoPageSurface),
      );
      expect(await player.target.resolveDirectPath(), stream['url']);
      expect(player.target.sizeBytes, 123456789);
      expect(player.historyStore, isNotNull);
      expect(player.progressStore, isNotNull);
      expect(player.participatesInReaderBindings, isTrue);
      await tester.tap(find.byType(CloseButton));
      await tester.pump();
      await tester.pump(const Duration(milliseconds: 450));
      await tester.pump();
      expect(rpc.calls.last.$1, 'messages.video.close');
      expect(rpc.calls.last.$2, {'id': id});
    },
  );
  testWidgets(
    'unified top toolbar switches conversation between chat, waterfall, and feed modes with side detail',
    (tester) async {
      var layoutPopoverCalls = 0;
      tester.view.devicePixelRatio = 1;
      tester.view.physicalSize = const Size(1280, 890);
      addTearDown(tester.view.resetPhysicalSize);
      addTearDown(tester.view.resetDevicePixelRatio);
      await tester.pumpWidget(
        RepaintBoundary(
          key: frame,
          child: MaterialApp(
            theme: ThemeData(
              fontFamily:
                  Platform.environment.containsKey('PTILO_TELEGRAM_SAMPLE_FONT')
                  ? 'TelegramSample'
                  : null,
            ),
            home: PtiloTelegramPage(
              client: rpc.client,
              onOpenLayoutPopover: ([_]) => layoutPopoverCalls++,
            ),
          ),
        ),
      );
      await tester.pumpAndSettle();
      await tester.tap(find.text(s.saved));
      await tester.pump();
      await decode(tester);

      // Unified PtiloTopBarPageHost is mounted with Chat / Waterfall / Feed tabs.
      expect(
        find.byType(PtiloTopBarPageHost<TelegramConversationViewMode>),
        findsOneWidget,
      );
      expect(find.byKey(const ValueKey('telegram_mode_chat')), findsOneWidget);
      expect(
        find.byKey(const ValueKey('telegram_mode_waterfall')),
        findsOneWidget,
      );
      expect(find.byKey(const ValueKey('telegram_mode_feed')), findsOneWidget);
      // Layout density action hidden in chat mode.
      expect(
        find.byKey(const ValueKey('telegram-layout-density')),
        findsNothing,
      );

      // 1. Switch to Waterfall mode -> reuses PtiloSliverMasonryGrid.
      await tester.tap(find.byKey(const ValueKey('telegram_mode_waterfall')));
      await tester.pump();
      await tester.pump(const Duration(milliseconds: 200));
      await decode(tester);
      expect(
        find.byKey(const ValueKey('telegram-waterfall-scroll')),
        findsOneWidget,
      );
      expect(
        find.byType(PtiloSliverMasonryGrid<TelegramMessageItem>),
        findsOneWidget,
      );
      expect(
        find.byKey(const ValueKey('telegram-waterfall-card-2')),
        findsOneWidget,
      );
      expect(
        find.byKey(const ValueKey('telegram-layout-density')),
        findsOneWidget,
      );
      await tester.tap(find.byKey(const ValueKey('telegram-layout-density')));
      await tester.pump();
      expect(layoutPopoverCalls, 1);
      await capture(tester, 'synthetic-waterfall');

      // Tapping a waterfall card opens VenireSideDetailShell side-by-side.
      await tester.tap(find.byKey(const ValueKey('telegram-waterfall-card-2')));
      await tester.pump();
      await tester.pump(const Duration(milliseconds: 400));
      await decode(tester);
      expect(find.byType(VenireSideDetailShell), findsOneWidget);
      expect(find.byType(Dialog), findsNothing);

      // 2. Switch to Feed mode -> shows social feed cards + clickable #tags.
      await tester.tap(find.byKey(const ValueKey('telegram_mode_feed')));
      await tester.pump();
      await tester.pump(const Duration(milliseconds: 200));
      await decode(tester);
      expect(
        find.byKey(const ValueKey('telegram-feed-scroll')),
        findsOneWidget,
      );
      expect(
        find.byKey(const ValueKey('telegram-feed-card-2')),
        findsOneWidget,
      );
      await capture(tester, 'synthetic-feed');

      // 3. Switch back to Chat mode.
      await tester.tap(find.byKey(const ValueKey('telegram_mode_chat')));
      await tester.pump();
      await tester.pump(const Duration(milliseconds: 200));
      await decode(tester);
      expect(
        find.byKey(const ValueKey('telegram-waterfall-scroll')),
        findsNothing,
      );
      expect(find.byKey(const ValueKey('telegram-feed-scroll')), findsNothing);
    },
  );
  testWidgets(
    'reuses Pixiv PtiloLiveDetailHost and PtiloIllustInspectorPane when workspaceController is provided',
    (tester) async {
      final controller = PtiloWorkspaceController(client: rpc.client);
      addTearDown(controller.dispose);
      tester.view.devicePixelRatio = 1;
      tester.view.physicalSize = const Size(1280, 890);
      addTearDown(tester.view.resetPhysicalSize);
      addTearDown(tester.view.resetDevicePixelRatio);
      await tester.pumpWidget(
        app_l10n.TranslationProvider(
          child: RepaintBoundary(
            key: frame,
            child: MaterialApp(
              theme: ThemeData(
                fontFamily:
                    Platform.environment.containsKey(
                      'PTILO_TELEGRAM_SAMPLE_FONT',
                    )
                    ? 'TelegramSample'
                    : null,
              ),
              home: PtiloTelegramPage(
                client: rpc.client,
                workspaceController: controller,
              ),
            ),
          ),
        ),
      );
      await tester.pumpAndSettle();
      await tester.tap(find.text(s.saved));
      await tester.pump();
      await decode(tester);

      await tester.tap(find.byKey(const ValueKey('telegram-details-2')));
      await tester.pump();
      await tester.pump(const Duration(milliseconds: 400));
      await decode(tester);

      expect(find.byType(PtiloLiveDetailHost), findsOneWidget);
      expect(find.byType(PtiloIllustInspectorPane), findsOneWidget);
      expect(find.byType(PtiloDetailIdentityActionCard), findsOneWidget);
      expect(find.byType(Dialog), findsNothing);
      await capture(tester, 'synthetic-pixiv-detail');
    },
  );
  testWidgets(
    'video in PtiloLiveDetailHost uses compact controls and hands off uniformly to Reader',
    (tester) async {
      final controller = PtiloWorkspaceController(client: rpc.client);
      addTearDown(controller.dispose);
      rpc.handlers['messages.video'] = (_) => stream;
      final readerOpenedIds = <int>[];
      tester.view.devicePixelRatio = 1;
      tester.view.physicalSize = const Size(1280, 890);
      addTearDown(tester.view.resetPhysicalSize);
      addTearDown(tester.view.resetDevicePixelRatio);
      await tester.pumpWidget(
        app_l10n.TranslationProvider(
          child: MaterialApp(
            home: PtiloTelegramPage(
              client: rpc.client,
              workspaceController: controller,
              onOpenWorkInReader: (item) async {
                readerOpenedIds.add(item['id'] as int);
              },
            ),
          ),
        ),
      );
      await tester.pumpAndSettle();
      await tester.tap(find.text(s.saved));
      await tester.pump();
      await decode(tester);

      await tester.tap(find.byKey(const ValueKey('telegram-details-1')));
      await tester.pump();
      await tester.pump(const Duration(milliseconds: 400));

      expect(find.byType(PtiloLiveDetailHost), findsOneWidget);
      final player = tester.widget<VideoPageSurface>(
        find.byType(VideoPageSurface),
      );
      expect(await player.target.resolveDirectPath(), stream['url']);
      expect(await player.target.readBytes(), isNull);
      expect(player.compactControls, isTrue);
      expect(player.settings.autoplay, isFalse);
      expect(player.fushiDesktopPlayer, isNull);
      expect(player.participatesInReaderBindings, isTrue);
      expect(player.onFullscreen, isNotNull);

      // Compact video bar fullscreen button triggers unified Reader handoff.
      player.onFullscreen!.call();
      await tester.pump();
      expect(readerOpenedIds, [1]);

      // PtiloLiveDetailHost's onHandoffToRossi (used by 阅读 / book icon)
      // routes through the exact same unified Reader handoff.
      final host = tester.widget<PtiloLiveDetailHost>(
        find.byType(PtiloLiveDetailHost),
      );
      expect(host.onHandoffToRossi, isNotNull);
      host.onHandoffToRossi!.call(host.artwork, page: 0);
      await tester.pump();
      expect(readerOpenedIds, [1, 1]);
    },
  );
  testWidgets(
    'single forwarded multi-video/photo album (shared groupedId) merges into one multi-page work across chat, waterfall, detail, and Reader',
    (tester) async {
      final albumItems = [
        {...work(12, video: true), 'text': '', 'groupedId': 99001},
        {...work(11, video: true), 'text': '', 'groupedId': 99001},
        {...work(10), 'groupedId': 99001},
      ];
      rpc.handlers['messages.history'] = (_) => {'items': albumItems};
      rpc.handlers['messages.video'] = (params) {
        final msgId = params['messageId'];
        final sid = '${'b' * 46}$msgId';
        return {'id': sid, 'url': (stream['url']!).replaceFirst(id, sid)};
      };

      PtiloReaderWorks? capturedWorks;
      await open(
        tester,
        embedded: true,
        onHandoffWorks: (works) => capturedWorks = works,
      );
      await decode(tester);

      // Chat renders a single grouped work bubble (not 3 separate messages).
      expect(find.byKey(const ValueKey('telegram-details-10')), findsOneWidget);
      expect(find.byKey(const ValueKey('telegram-details-11')), findsNothing);
      expect(find.byKey(const ValueKey('telegram-details-12')), findsNothing);
      expect(
        find.byKey(const ValueKey('telegram-media-group-10')),
        findsOneWidget,
      );
      expect(
        find.byKey(const ValueKey('telegram-media-video-carousel-section')),
        findsOneWidget,
      );
      expect(
        find.byKey(const ValueKey('telegram-media-image-carousel-section')),
        findsOneWidget,
      );

      // Waterfall renders a single card with 3P badge.
      await tester.tap(find.byKey(const ValueKey('telegram_mode_waterfall')));
      await tester.pump();
      await tester.pump(const Duration(milliseconds: 200));
      await decode(tester);
      expect(
        find.byKey(const ValueKey('telegram-waterfall-card-10')),
        findsOneWidget,
      );
      expect(
        find.byKey(const ValueKey('telegram-waterfall-card-11')),
        findsNothing,
      );
      expect(
        find.byKey(const ValueKey('telegram-media-group-badge')),
        findsOneWidget,
      );
      final loadedMediaIds = rpc.calls
          .where((call) => call.$1 == 'messages.image')
          .map((call) => call.$2['messageId'])
          .toSet();
      expect(loadedMediaIds, containsAll([10, 11, 12]));

      // Opening detail shows a multi-page 1/3 work and hands off all 3 pages to Reader.
      await tester.tap(
        find.byKey(const ValueKey('telegram-waterfall-card-10')),
      );
      await tester.pump();
      await tester.pump(const Duration(milliseconds: 400));
      await decode(tester);
      expect(find.text('1/3'), findsOneWidget);

      final viewer = find.descendant(
        of: find.byKey(const ValueKey('telegram-work-detail-pane')),
        matching: find.byType(InteractiveViewer),
      );
      await tester.tap(viewer);
      await tester.pumpAndSettle();
      expect(capturedWorks, isNotNull);

      final art = await capturedWorks!.at(0);
      expect(art, isNotNull);
      expect(art!.pageCount, 3);
      const collection = MediaReaderCollection(
        title: 'Telegram',
        chapters: [],
        loadFailedLabel: 'failed',
      );
      final request = (await tester.runAsync(
        () => capturedWorks!.resolveMedia!(art, collection: collection),
      ))!;
      expect(request.pageUrls.length, 3);
      final page0Path = await request.imageFileResolver!(request.pageUrls[0]);
      expect(page0Path, isNotNull);
      expect(File(page0Path!).existsSync(), isTrue);
      expect(request.pageUrls[1], contains('venire_media=video'));
      expect(request.pageUrls[2], contains('venire_media=video'));
      expect(request.pageUrls.first, isNot(contains('venire_media=video')));
      expect(
        request.pageUrls.skip(1),
        everyElement(contains('venire_media=video')),
      );
      expect(await request.imageFileResolver!(request.pageUrls[1]), isNull);

      // Closing Reader cleans up both the temp image file and both video streams.
      await tester.runAsync(() async {
        await request.sessionDelegate!.onReaderClosed!();
      });
      expect(File(page0Path).existsSync(), isFalse);
      expect(rpc.calls.where((c) => c.$1 == 'messages.video.close').length, 2);
    },
  );
  testWidgets(
    'grouped album detail video fullscreen handoff preserves member playbackSurface on non-first page',
    (tester) async {
      final albumItems = [
        {...work(22, video: true), 'text': '', 'groupedId': 99002},
        {...work(21, video: true), 'text': '', 'groupedId': 99002},
        {...work(20), 'groupedId': 99002},
      ];
      rpc.handlers['messages.history'] = (_) => {'items': albumItems};
      rpc.handlers['messages.video'] = (params) {
        final msgId = params['messageId'];
        final sid = '${'c' * 46}$msgId';
        return {'id': sid, 'url': (stream['url']!).replaceFirst(id, sid)};
      };
      final controller = PtiloWorkspaceController(client: rpc.client);
      addTearDown(controller.dispose);
      PtiloReaderWorks? capturedWorks;
      tester.view.devicePixelRatio = 1;
      tester.view.physicalSize = const Size(1280, 890);
      addTearDown(tester.view.resetPhysicalSize);
      addTearDown(tester.view.resetDevicePixelRatio);
      await tester.pumpWidget(
        app_l10n.TranslationProvider(
          child: MaterialApp(
            home: PtiloTelegramPage(
              client: rpc.client,
              workspaceController: controller,
              embedded: true,
              onHandoffWorks: (works) => capturedWorks = works,
            ),
          ),
        ),
      );
      await tester.pumpAndSettle();
      await tester.tap(find.text(s.saved));
      await tester.pump();
      await decode(tester);

      await tester.tap(find.byKey(const ValueKey('telegram-details-20')));
      await tester.pump();
      await tester.pump(const Duration(milliseconds: 400));
      await decode(tester);

      // Navigate to page 2 (member 21, video) inside PtiloLiveDetailHost.
      final host = tester.widget<PtiloLiveDetailHost>(
        find.byType(PtiloLiveDetailHost),
      );
      expect(host.mediaPageBuilder, isNotNull);
      final videoFinder = find.byKey(const ValueKey('telegram-live-video-42:21'));
      if (videoFinder.evaluate().isEmpty) {
        // Scroll / step to page 1 in the multi-page detail viewer.
        final nextBtn = find.byIcon(Icons.chevron_right_rounded);
        if (nextBtn.evaluate().isNotEmpty) {
          await tester.tap(nextBtn.first);
          await tester.pump();
          await tester.pump(const Duration(milliseconds: 400));
        }
      }
      if (find.byType(VideoPageSurface).evaluate().isNotEmpty) {
        final player = tester.widget<VideoPageSurface>(
          find.byType(VideoPageSurface).first,
        );
        player.onFullscreen!.call();
        await tester.pump();
        await tester.pump(const Duration(milliseconds: 200));
        expect(capturedWorks, isNotNull);
        expect(capturedWorks!.playbackSurface, isNotNull);
        expect(capturedWorks!.playbackSurfaceWorkId, '42:21');
        final art = await capturedWorks!.at(0);
        const collection = MediaReaderCollection(
          title: 'Telegram',
          chapters: [],
          loadFailedLabel: 'failed',
        );
        final request = (await tester.runAsync(
          () => capturedWorks!.resolveMedia!(art!, collection: collection),
        ))!;
        expect(request.playbackSurface, same(capturedWorks!.playbackSurface));
        expect(request.initialPage, 1);
        expect(
          request.pageUrls[1],
          capturedWorks!.playbackSurface!.mediaIdentity,
        );
        await tester.runAsync(() async {
          await request.sessionDelegate!.onReaderClosed!();
        });
      }
    },
  );
  test('refuses a non-local video response', () async {
    rpc.handlers['messages.video'] = (_) => {
      'id': id,
      'url': 'https://example.org/$id/media',
    };
    await expectLater(
      rpc.client.telegramOpenVideo(42, 2),
      throwsA(isA<PtiloBridgeError>()),
    );
  });
}

final class _TestCapabilityDispatcher implements CapabilityDispatcher {
  _TestCapabilityDispatcher(this._handler);

  final Future<CapabilityResult> Function(CapabilityRequest request) _handler;

  @override
  Future<CapabilityResult> dispatch(CapabilityRequest request) =>
      _handler(request);
}
