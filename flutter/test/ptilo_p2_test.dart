import 'dart:io';

import 'package:flutter_test/flutter_test.dart';
import 'package:ptilo_flutter/core/ptilo_p2_helpers.dart';
import 'package:ptilo_flutter/features/reader/ptilo_reader_handoff.dart';
import 'package:ptilo_bridge/ptilo_bridge.dart';

class _FakeP2Transport implements PtiloCoreTransport {
  final Map<String, Object?> lastParams = {};
  final Map<String, Object? Function(Map<String, Object?>)> handlers = {};

  @override
  String get transportName => 'fake-p2';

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
    lastParams[method] = params;
    final handler = handlers[method];
    final result = handler != null
        ? handler(params)
        : <String, Object?>{'data': {}};
    return PtiloBridgeResponse(id: '1', ok: true, result: result);
  }
}

void main() {
  group('P2 Bridge & UI Helpers', () {
    test('GAP-DISC-006 / GAP-ME-001 trailing chip and subscription button', () {
      var openedRec = false;
      final chip = PtiloRecommendedArtistTrailingChip.build(
        onOpenRecommendedArtists: () => openedRec = true,
      );
      expect(chip.keyId, 'following_bar_recommended_artists_chip');
      chip.onTap();
      expect(openedRec, isTrue);

      var openedSub = false;
      final sub = PtiloMeHeaderSubscriptionAction.build(
        unreadCount: -5,
        onOpen: () => openedSub = true,
      );
      expect(sub.keyId, 'me_header_subscription_btn');
      expect(sub.unreadCount, 0);
      sub.onOpen();
      expect(openedSub, isTrue);
    });

    test(
      'GAP-DET-007 / GAP-DET-008 / GAP-DET-011 gestures, inspector, highlight',
      () {
        expect(
          PtiloDetailSpatialGestures.hitsResidualZone(
            x: 5,
            y: 50,
            mediaLeft: 20,
            mediaTop: 20,
            mediaRight: 120,
            mediaBottom: 120,
          ),
          isTrue,
        );
        expect(
          PtiloDetailSpatialGestures.resolveCompactSymmetricSnap(
            offsetPx: -120,
            viewportWidthPx: 400,
          ),
          -1,
        );
        expect(
          PtiloDetailSpatialGestures.shouldTogglePullLock(pullDistancePx: 100),
          isTrue,
        );
        expect(
          PtiloDetailSpatialGestures.shouldOpenViewerOnBottomBarSwipe(
            dx: -60,
            velocityX: 0,
          ),
          isTrue,
        );
        expect(
          PtiloDetailSpatialGestures.shouldShowHoverPreview(
            isHovering: true,
            dwellMs: 300,
          ),
          isTrue,
        );

        const cfg = PtiloInspectorLayoutConfig(
          hideSingleTab: true,
          sidebarWidthDp: 999,
          thumbnailSizeDp: 60,
        );
        expect(cfg.clampedSidebarWidthDp, 820.0);
        expect(cfg.shouldShowTabBar(1), isFalse);
        expect(cfg.shouldShowTabBar(2), isTrue);
        expect(cfg.computeThumbnailColumns(availableWidthDp: 40), 1);

        final hl = PtiloDetailHighlightStore();
        hl.markDetailEntered('   ');
        hl.markDetailEntered('0');
        expect(hl.highlightedId, isNull);
        hl.markDetailEntered('123456');
        expect(hl.highlightedId, '123456');
        hl.clear();
        expect(hl.highlightedId, isNull);
      },
    );

    test(
      'GAP-READ-002 wheel inertia adapter wires to reader.wheel.step',
      () async {
        final transport = _FakeP2Transport();
        transport.handlers['reader.wheel.step'] = (p) => {
          'data': {
            'step': (p['delta'] as num) > 0 ? 1 : -1,
            'nextState': {'acc': 1},
          },
        };
        final client = PtiloCoreClient(transport: transport);
        final adapter = PtiloReaderWheelInertiaAdapter(client);
        expect(await adapter.step(delta: 32, nowMs: 1000), 1);
        expect(await adapter.step(delta: -32, nowMs: 1100), -1);
      },
    );

    test('GAP-DISC-007 / GAP-DISC-009 / GAP-DISC-010 / GAP-ME-009', () {
      expect(PtiloDiscoverShelfModule.canonicalOrder, [
        'HERO_ENTRY',
        'CATEGORIES',
        'SHAFT_RANKS',
        'PLAZA',
      ]);

      final guard = PtiloDiscoverShelfGenerationGuard();
      final g1 = guard.onAccountSwitched(1001);
      expect(
        guard.commitShelf(requestGeneration: g1, shelfKey: 'PLAZA', items: [1]),
        isTrue,
      );
      final g2 = guard.onAccountSwitched(1002);
      expect(guard.shelves, isEmpty);
      // Stale response from account 1001 is dropped.
      expect(
        guard.commitShelf(requestGeneration: g1, shelfKey: 'PLAZA', items: [2]),
        isFalse,
      );
      expect(
        guard.commitShelf(requestGeneration: g2, shelfKey: 'PLAZA', items: [3]),
        isTrue,
      );

      expect(
        PtiloP2L10n.translate('ptilo.discover.plaza', locale: 'zh_CN'),
        '发现广场',
      );
      expect(
        PtiloP2L10n.translate('ptilo.me.subscriptions', locale: 'en_US'),
        'Subscriptions',
      );
    });

    test('GAP-ME-012 unified bookmark toggle rolls back on failure', () async {
      final coord = PtiloBookmarkToggleCoordinator();
      coord.seedState('pixiv:42', false);
      final failed = await coord.toggle(
        workKey: 'pixiv:42',
        remoteCommit: (_) async => false,
      );
      expect(failed, isFalse);
      expect(coord.readState('pixiv:42'), isFalse);

      final succeeded = await coord.toggle(
        workKey: 'pixiv:42',
        remoteCommit: (_) async => true,
      );
      expect(succeeded, isTrue);
      expect(coord.readState('pixiv:42'), isTrue);
    });

    test('GAP-SRCH-003 / GAP-SRCH-010 / GAP-SRCH-011 / GAP-SRCH-015', () {
      final origin = PtiloSearchBubbleSnapshot(
        query: 'ptilopsis',
        results: [
          {'id': 1},
        ],
        cursor: 'next_page_2',
        sort: 'popular_desc',
      );
      final bubble = PtiloSearchBubbleSnapshot.copyFrom(origin);
      expect(bubble.results.length, 1);
      expect(bubble.cursor, isEmpty);
      bubble.results.add({'id': 2});
      expect(origin.results.length, 1);

      // Hysteresis: enter at <= 640, stay until >= 700
      expect(
        shouldPromoteSearchBarToOwnRow(
          availableWidthDp: 630,
          currentlyPromoted: false,
        ),
        isTrue,
      );
      expect(
        shouldPromoteSearchBarToOwnRow(
          availableWidthDp: 680,
          currentlyPromoted: true,
        ),
        isTrue,
      );
      expect(
        shouldPromoteSearchBarToOwnRow(
          availableWidthDp: 710,
          currentlyPromoted: true,
        ),
        isFalse,
      );

      final spans = computeAutocompleteHighlightSpans(
        candidate: 'Arknights Ptilopsis',
        query: 'ptilo',
      );
      expect(spans.any((s) => s.matched && s.text == 'Ptilo'), isTrue);

      expect(PtiloSearchFilterDimension.values.length, 14);
      final filter = PtiloSearchFilterState();
      filter.set(PtiloSearchFilterDimension.aiMode, 'hide_ai');
      filter.set(PtiloSearchFilterDimension.minBookmarks, '500');
      expect(filter.activeChips.length, 2);
      filter.resetDimension(PtiloSearchFilterDimension.aiMode);
      expect(filter.activeChips.length, 1);
      expect(filter.valueOf(PtiloSearchFilterDimension.minBookmarks), '500');
    });

    test(
      'GAP-TAG-007 / GAP-TAG-011 library tags & chip paste state machine',
      () async {
        final works = [
          {
            'id': 1,
            'tags': ['ptilopsis', 'solo'],
          },
          {
            'id': 2,
            'tags': ['ptilopsis', 'arknights'],
          },
        ];
        final cards = PtiloLibraryTagFilter.buildTagCards(works);
        expect(cards.first.tag, 'ptilopsis');
        expect(cards.first.count, 2);
        expect(
          PtiloLibraryTagFilter.filterByTags(works, {'arknights'}).length,
          1,
        );

        final ctrl = PtiloSearchTagChipController();
        ctrl.updateDraft('#ptilopsis');
        expect(ctrl.commitDraft(), isTrue);
        await ctrl.handlePaste('ptilopsis, solo，#arknights');
        expect(ctrl.chips, ['ptilopsis', 'solo', 'arknights']);
        expect(ctrl.toQueryString(), 'ptilopsis solo arknights');
      },
    );

    test('P2 bridge extension dispatches expected RPC methods', () async {
      final transport = _FakeP2Transport();
      final client = PtiloCoreClient(transport: transport);
      await client.composeDetailTagSearch(selected: ['a'], toggleTag: 'b');
      await client.parsePrimeTagsJson('["ptilopsis"]');
      await client.scheduleDanmakuRegions(items: []);
      await client.quantizeUgoiraGifDelays([33, 33, 34]);
      await client.resolveExportRoute(kind: 'novel', workId: '1', title: 'T');
      await client.mergeUnifiedSearchBatches([]);
      await client.snapshotCollectedRanking(presetId: 'p1');
      expect(
        transport.lastParams.keys,
        containsAll([
          'tags.compose_detail_search',
          'tags.parse_prime_json',
          'danmaku.schedule_regions',
          'ugoira.quantize_gif_delays',
          'download.resolve_export_route',
          'search.unified_merge',
          'ranking.collected_snapshot',
        ]),
      );
    });

    test(
      'Pixiv ugoira coordinator resolves GIF once via Rust RPC and caches path',
      () async {
        PtiloUgoiraGifCoordinator.instance.resetForTest();
        final tmpDir = await Directory.systemTemp.createTemp(
          'ptilo_ugoira_p2_',
        );
        final gifFile = File('${tmpDir.path}/ugoira_987654.gif');
        await gifFile.writeAsBytes(const [0x47, 0x49, 0x46, 0x38, 0x39, 0x61]);

        var calls = 0;
        final transport = _FakeP2Transport();
        transport.handlers['illustration.ugoira_resolve_gif'] = (p) {
          calls++;
          return {
            'data': {
              'illustId': p['illustId'],
              'gifPath': gifFile.path,
              'cached': false,
            },
          };
        };
        final client = PtiloCoreClient(transport: transport);
        expect(ptiloUgoiraPageUrl(987654), 'ptilo-ugoira://987654');

        final first = await PtiloUgoiraGifCoordinator.instance
            .resolveToLocalGifPath(client, 987654);
        final second = await PtiloUgoiraGifCoordinator.instance
            .resolveToLocalGifPath(client, 987654);
        expect(first, gifFile.path);
        expect(second, gifFile.path);
        expect(calls, 1);

        await tmpDir.delete(recursive: true);
      },
    );
  });
}
