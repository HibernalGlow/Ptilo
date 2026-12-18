import 'dart:async';

import 'package:flutter/material.dart';
import 'package:flutter_test/flutter_test.dart';
import 'package:ptilo_bridge/ptilo_bridge.dart';
import 'package:ptilo_flutter/features/detail/ptilo_artist_and_tag_badges.dart';
import 'package:ptilo_flutter/features/downloads/ptilo_download_automation.dart';
import 'package:ptilo_flutter/features/reactions/ptilo_reaction_store.dart';
import 'package:ptilo_flutter/features/settings/ptilo_settings_bookmark_novel_download_stage.dart';
import 'package:ptilo_flutter/features/settings/ptilo_settings_store.dart';
import 'package:ptilo_flutter/i18n/strings.g.dart';
import 'package:ptilo_flutter/workspace/ptilo_background_download_scheduler.dart';
import 'package:ptilo_flutter/workspace/ptilo_workspace_controller.dart';

final class _RecordingTransport implements PtiloCoreTransport {
  final List<(String method, Map<String, Object?> params)> calls = [];

  @override
  bool get isConnected => true;

  @override
  String get transportName => 'test-recording';

  @override
  Future<void> connect() async {}

  @override
  Future<void> disconnect() async {}

  @override
  Future<PtiloBridgeResponse> invoke(
    String method, [
    Map<String, Object?> params = const {},
  ]) async {
    calls.add((method, Map<String, Object?>.from(params)));
    return PtiloBridgeResponse(
      id: method,
      ok: true,
      result: _defaultDataFor(method, params),
    );
  }

  Map<String, Object?> _defaultDataFor(
    String method,
    Map<String, Object?> params,
  ) {
    return switch (method) {
      'download.illustration' => {
        'ok': true,
        'data': {
          'outputPath': '/tmp/ptilo_test/${params['illustId']}.jpg',
          'files': ['/tmp/ptilo_test/${params['illustId']}.jpg'],
        },
      },
      'download.list' => {
        'ok': true,
        'data': {'tasks': <Object?>[]},
      },
      'keep.toggle' => {
        'ok': true,
        'data': {'kept': true},
      },
      'watch_later.list' => {
        'ok': true,
        'data': {'items': <Object?>[]},
      },
      'reactions.batch_apply' => {
        'ok': true,
        'data': {
          'updatedCount': 1,
          'items': [
            for (final key in (params['subjectKeys'] as List? ?? const []))
              {
                'subject': params['subject'] ?? 'artwork',
                'subjectKey': '$key',
                'emojiIds': params['addEmojiIds'] ?? const <String>[],
                'isKept': true,
                'explicitKeep': false,
              },
          ],
        },
      },
      _ => {'ok': true, 'data': <String, Object?>{}},
    };
  }
}

PtiloArtworkItem _sampleArtwork(String id, {String sourceId = 'pixiv'}) =>
    PtiloArtworkItem(
      id: id,
      title: 'Artwork #$id',
      translatedTitle: 'Artwork #$id',
      artistId: 'artist:42',
      artistName: 'Tester',
      translatedArtistName: 'Tester',
      width: 1200,
      height: 1600,
      pageCount: 1,
      bookmarkCount: 100,
      tags: const ['tag1'],
      topColor: const Color(0xFF4A6648),
      bottomColor: const Color(0xFF222E21),
      artistStatus: const ArtistStatusSnapshot(
        state: ArtistRelationshipState.neutral,
      ),
      previewUrl: '',
      pageUrls: const [],
      sourceId: sourceId,
    );

void main() {
  setUpAll(() => LocaleSettings.setLocale(AppLocale.zhCn));

  group('PtiloBackgroundDownloadScheduler', () {
    test('enforces maxConcurrent, preserves FIFO order, and deduplicates keys',
        () async {
      final scheduler = PtiloBackgroundDownloadScheduler(
        maxConcurrent: 2,
        maxRetries: 0,
        baseRetryDelay: Duration.zero,
      );
      addTearDown(scheduler.dispose);

      final c1 = Completer<void>();
      final c2 = Completer<void>();
      final c3 = Completer<void>();
      final started = <String>[];

      final f1 = scheduler.schedule(
        'k1',
        () => c1.future,
        onStart: () => started.add('k1'),
      );
      final f1Dup = scheduler.schedule(
        'k1',
        () => fail('duplicate should not run'),
      );
      final f2 = scheduler.schedule(
        'k2',
        () => c2.future,
        onStart: () => started.add('k2'),
      );
      final f3 = scheduler.schedule(
        'k3',
        () => c3.future,
        onStart: () => started.add('k3'),
      );

      expect(identical(f1, f1Dup), isTrue);
      expect(scheduler.activeCount, 2);
      expect(scheduler.queuedCount, 1);
      expect(started, ['k1', 'k2']);

      c1.complete();
      await f1;
      expect(started, ['k1', 'k2', 'k3']);
      expect(scheduler.activeCount, 2);
      expect(scheduler.queuedCount, 0);

      c2.complete();
      c3.complete();
      await Future.wait([f2, f3]);
      expect(scheduler.activeCount, 0);
      expect(scheduler.queuedCount, 0);
    });

    test('retries transient errors up to maxRetries and skips permanent errors',
        () async {
      final scheduler = PtiloBackgroundDownloadScheduler(
        maxConcurrent: 2,
        maxRetries: 2,
        baseRetryDelay: Duration.zero,
      );
      addTearDown(scheduler.dispose);

      var attempts = 0;
      await scheduler.schedule('transient', () async {
        attempts++;
        if (attempts < 3) throw StateError('network blip');
      });
      expect(attempts, 3);

      var permanentAttempts = 0;
      await expectLater(
        scheduler.schedule(
          'permanent',
          () async {
            permanentAttempts++;
            throw const PtiloBridgeError(
              code: 'NO_MEDIA_URL',
              message: 'missing',
            );
          },
          shouldRetry: (e) =>
              !(e is PtiloBridgeError && e.code == 'NO_MEDIA_URL'),
        ),
        throwsA(isA<PtiloBridgeError>()),
      );
      expect(permanentAttempts, 1);
    });

    test('cancels queued task before it starts executing', () async {
      final scheduler = PtiloBackgroundDownloadScheduler(
        maxConcurrent: 1,
        maxRetries: 0,
        baseRetryDelay: Duration.zero,
      );
      addTearDown(scheduler.dispose);

      final gate = Completer<void>();
      var ranSecond = false;
      final f1 = scheduler.schedule('first', () => gate.future);
      final f2 = scheduler.schedule('second', () async {
        ranSecond = true;
      });

      expect(scheduler.queuedCount, 1);
      expect(scheduler.cancel('second'), isTrue);
      await f2;
      expect(scheduler.queuedCount, 0);

      gate.complete();
      await f1;
      expect(ranSecond, isFalse);
    });
  });

  group('PtiloWorkspaceController download automation', () {
    test(
      'auto-bookmarks, auto-keeps, auto-reacts with custom emojis, and avoids bookmark<->download cycle',
      () async {
        final transport = _RecordingTransport();
        final controller = PtiloWorkspaceController(
          client: PtiloCoreClient(transport: transport),
        );
        addTearDown(controller.dispose);
        controller.backgroundDownloads.baseRetryDelay = Duration.zero;
        controller.bookmarkAutoDownloadAfterStar = true;
        controller.updateDownloadAutomation(
          const PtiloDownloadAutomationConfig(
            maxConcurrent: 2,
            backgroundMaxRetries: 1,
            silentBackground: true,
            autoBookmark: true,
            autoKeep: true,
            autoWatchLater: true,
            autoReact: true,
            autoReactEmojiIds: ['heart', 'star', 'custom_fire'],
          ),
        );

        final reactionHookCalls = <(String, List<String>)>[];
        controller.attachReactionBatchAddHook((art, emojiIds) async {
          reactionHookCalls.add((art.id, List<String>.from(emojiIds)));
          controller.syncArtworkKeptFromReaction(art, kept: true);
        });

        final art = _sampleArtwork('10001');
        await controller.enqueueDownload(art);

        // Downloaded exactly once (no infinite loop with bookmarkAutoDownloadAfterStar).
        final downloadCalls = transport.calls
            .where((c) => c.$1 == 'download.illustration')
            .toList();
        expect(downloadCalls, hasLength(1));

        // Auto-bookmarked
        expect(controller.bookmarkedIds.contains('10001'), isTrue);
        expect(
          transport.calls.any((c) => c.$1 == 'bookmark.add'),
          isTrue,
        );

        // Auto-reacted with all custom emojis
        expect(reactionHookCalls, hasLength(1));
        expect(reactionHookCalls.first.$1, '10001');
        expect(reactionHookCalls.first.$2, ['heart', 'star', 'custom_fire']);

        // Auto-kept
        expect(controller.isArtworkKept(art), isTrue);

        // Auto watch-later
        expect(
          transport.calls.any((c) => c.$1 == 'watch_later.add'),
          isTrue,
        );
      },
    );

    test('save-while-reading respects applyOnSaveWhileReading flag', () async {
      final transport = _RecordingTransport();
      final controller = PtiloWorkspaceController(
        client: PtiloCoreClient(transport: transport),
      );
      addTearDown(controller.dispose);
      controller.backgroundDownloads.baseRetryDelay = Duration.zero;
      controller.saveWhileReadingSites.add('pixiv');

      // Disabled for save-while-reading -> should NOT auto-bookmark or react.
      controller.updateDownloadAutomation(
        const PtiloDownloadAutomationConfig(
          silentBackground: true,
          autoBookmark: true,
          autoReact: true,
          autoReactEmojiIds: ['heart'],
          applyOnSaveWhileReading: false,
        ),
      );
      final art1 = _sampleArtwork('20001');
      await controller.enqueueSaveWhileReading(art1);
      expect(controller.bookmarkedIds.contains('20001'), isFalse);
      expect(
        transport.calls.any((c) => c.$1 == 'reactions.batch_apply'),
        isFalse,
      );

      // Enabled for save-while-reading -> should auto-bookmark and batch_apply reactions.
      controller.updateDownloadAutomation(
        const PtiloDownloadAutomationConfig(
          silentBackground: true,
          autoBookmark: true,
          autoReact: true,
          autoReactEmojiIds: ['heart'],
          applyOnSaveWhileReading: true,
        ),
      );
      final art2 = _sampleArtwork('20002');
      await controller.enqueueSaveWhileReading(art2);
      expect(controller.bookmarkedIds.contains('20002'), isTrue);
      expect(
        transport.calls.any((c) => c.$1 == 'reactions.batch_apply'),
        isTrue,
      );
    });
  });

  group('PtiloDownloadAutomationSettingsSection widget', () {
    testWidgets(
      'customizes auto-bookmark, auto-keep, multi-select emojis, and updates live stage',
      (tester) async {
        final transport = _RecordingTransport();
        final client = PtiloCoreClient(transport: transport);
        final store = PtiloSettingsStore(client: client);
        final reactionStore = PtiloReactionStore(
          client: client,
          settingsStore: store,
        );
        addTearDown(store.dispose);
        addTearDown(reactionStore.dispose);

        await tester.pumpWidget(
          TranslationProvider(
            child: MaterialApp(
              theme: ThemeData.light(useMaterial3: true),
              home: Scaffold(
                body: PtiloReactionScope(
                  store: reactionStore,
                  child: SingleChildScrollView(
                    child: AnimatedBuilder(
                      animation: store,
                      builder: (context, _) =>
                          PtiloDownloadPipelineStage(settingsStore: store),
                    ),
                  ),
                ),
              ),
            ),
          ),
        );
        await tester.pumpAndSettle();

        // Enable Auto-Bookmark
        await tester.ensureVisible(
          find.byKey(const ValueKey('dl_auto_bookmark_chip')),
        );
        await tester.tap(find.byKey(const ValueKey('dl_auto_bookmark_chip')));
        await tester.pumpAndSettle();
        expect(
          store.boolValue(PtiloDownloadAutomationConfig.autoBookmarkKey, false),
          isTrue,
        );

        // Enable Auto-Keep
        await tester.tap(find.byKey(const ValueKey('dl_auto_keep_chip')));
        await tester.pumpAndSettle();
        expect(
          store.boolValue(PtiloDownloadAutomationConfig.autoKeepKey, false),
          isTrue,
        );

        // Enable Auto-Emoji -> auto-seeds first catalog emoji and shows picker
        await tester.tap(find.byKey(const ValueKey('dl_auto_react_chip')));
        await tester.pumpAndSettle();
        expect(
          store.boolValue(PtiloDownloadAutomationConfig.autoReactKey, false),
          isTrue,
        );
        expect(
          find.byKey(const ValueKey('dl_auto_react_emoji_picker')),
          findsOneWidget,
        );
        final firstId = reactionStore.catalog.first.emojiId;
        final secondId = reactionStore.catalog[1].emojiId;
        expect(
          PtiloDownloadAutomationConfig.fromSettingsStore(
            store,
          ).autoReactEmojiIds,
          [firstId],
        );

        // Tap a second emoji to customize multi-select list
        await tester.ensureVisible(
          find.byKey(ValueKey('dl_auto_emoji_$secondId')),
        );
        await tester.tap(find.byKey(ValueKey('dl_auto_emoji_$secondId')));
        await tester.pumpAndSettle();
        expect(
          PtiloDownloadAutomationConfig.fromSettingsStore(
            store,
          ).autoReactEmojiIds,
          [firstId, secondId],
        );

        // Run pipeline simulation and verify automation steps appear
        await tester.ensureVisible(
          find.byKey(const ValueKey('download_stage_simulate_btn')),
        );
        await tester.tap(
          find.byKey(const ValueKey('download_stage_simulate_btn')),
        );
        await tester.pumpAndSettle();
        expect(
          find.byKey(const ValueKey('download_stage_pipeline_log')),
          findsOneWidget,
        );
        expect(tester.takeException(), isNull);
      },
    );
  });
}
