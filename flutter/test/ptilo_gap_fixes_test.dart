import 'dart:convert';

import 'package:flutter/gestures.dart';
import 'package:flutter/material.dart' hide WidgetSpan;
import 'package:flutter_test/flutter_test.dart';
import 'package:ptilo_flutter/i18n/strings.g.dart';
import 'package:ptilo_flutter/features/detail/ptilo_detail_bento_sections.dart';
import 'package:ptilo_flutter/features/detail/ptilo_detail_presentation.dart';
import 'package:ptilo_flutter/features/dialogs/ptilo_dock_customization_dialog.dart';
import 'package:ptilo_flutter/features/discover/ptilo_feed_cards.dart';
import 'package:ptilo_flutter/workspace/ptilo_interactive_workspace.dart';
import 'package:ptilo_flutter/features/reader/ptilo_manga_reader_view.dart';
import 'package:ptilo_flutter/features/discover/ptilo_masonry_grid.dart';
import 'package:ptilo_flutter/shell/ptilo_navigation_shell.dart';
import 'package:ptilo_flutter/features/settings/ptilo_network_settings_pane.dart';
import 'package:ptilo_flutter/features/reader/ptilo_novel_reader_view.dart';
import 'package:ptilo_flutter/features/search/ptilo_search_smart_router.dart';
import 'package:ptilo_flutter/features/settings/ptilo_settings_store.dart';
import 'package:ptilo_flutter/core/ptilo_theme_sync.dart';
import 'package:ptilo_flutter/features/settings/ptilo_sync_settings_pane.dart';
import 'package:ptilo_flutter/workspace/ptilo_workspace_controller.dart';
import 'package:ptilo_bridge/ptilo_bridge.dart';
import 'package:venire_bento_detail/venire_bento_detail.dart';
import 'package:venire_contracts/venire_contracts.dart';
import 'package:venire_design_system/venire_design_system.dart';
import 'package:venire_quick_review/venire_quick_review.dart';
import 'package:venire_widget_board/venire_widget_board.dart';

final class _NoopDispatcher implements CapabilityDispatcher {
  @override
  Future<CapabilityResult> dispatch(CapabilityRequest request) async {
    return const CapabilityResult.ok(handledByModuleId: 'rossi');
  }
}

Widget _wrapTestApp(Widget child, {Size size = const Size(1280, 800)}) {
  return MaterialApp(
    theme: VenireTheme.build(
      brightness: Brightness.light,
      preset: VenirePalettePreset.ptiloSage,
    ),
    home: MediaQuery(
      data: MediaQueryData(size: size),
      child: Scaffold(body: child),
    ),
  );
}

void main() {
  setUpAll(() => LocaleSettings.setLocale(AppLocale.zhCn));
  test('GAP-NAV-002: desktop expanded sidebar width aligns to 220dp', () {
    expect(PtiloSidebarMetrics.expandedDesktopWidth, 220.0);
    expect(PtiloSidebarMetrics.width(expanded: true, isTablet: false), 220.0);
  });

  test('GAP-ME-002: PtiloBrowseHistoryItem preserves multi-source tags and sourceId', () {
    final item = PtiloBrowseHistoryItem.fromJson({
      'workId': 9001,
      'title': 'Danbooru Sample',
      'authorId': 42,
      'authorName': 'artist_x',
      'tags': ['ptilopsis', 'arknights'],
      'sourceId': 'danbooru',
    });
    expect(item.sourceId, 'danbooru');
    expect(item.tags, ['ptilopsis', 'arknights']);
  });

  testWidgets(
    'GAP-DISC-001: artwork card context menu Keep/Download call real actions without opening detail',
    (tester) async {
      var detailOpened = 0;
      var keepToggled = 0;
      var downloaded = 0;
      final store = BookmarkArtistCueStore();
      final art = PtiloWorkspaceController.catalog.first;

      await tester.pumpWidget(
        _wrapTestApp(
          SizedBox(
            width: 240,
            height: 320,
            child: PtiloOverlayArtworkCard(
              artwork: art,
              sourcePrefix: 'test',
              bookmarkCue: store,
              bookmarked: false,
              isKept: false,
              favoriteTags: const {},
              blockedTags: const {},
              onOpenDetail: () => detailOpened++,
              onToggleBookmark: () {},
              onToggleKeep: () => keepToggled++,
              onQuickDownload: () => downloaded++,
              onOpenArtist: () {},
            ),
          ),
        ),
      );
      await tester.pumpAndSettle();

      // Long press card top area (away from overlay tags) to open artwork context menu
      final cardFinder = find.byType(PtiloOverlayArtworkCard);
      final topCenter = tester.getTopLeft(cardFinder) + const Offset(120, 40);
      await tester.longPressAt(topCenter);
      await tester.pumpAndSettle();

      final keepItem = find.textContaining('留存');
      expect(keepItem, findsOneWidget);
      await tester.tap(keepItem);
      await tester.pumpAndSettle();

      expect(keepToggled, 1);
      expect(detailOpened, 0);

      // Long press again and pick download
      await tester.longPressAt(topCenter);
      await tester.pumpAndSettle();
      final dlItem = find.textContaining('下载');
      expect(dlItem, findsOneWidget);
      await tester.tap(dlItem);
      await tester.pumpAndSettle();

      expect(downloaded, 1);
      expect(detailOpened, 0);
      store.dispose();
    },
  );

  testWidgets(
    'GAP-TAG-002: long-pressing overlay tag opens tag menu only, never parent card menu',
    (tester) async {
      var menuSearchedTag = '';
      var bookmarkToggled = 0;
      final store = BookmarkArtistCueStore();
      final art = PtiloWorkspaceController.catalog.first;
      final firstTag = art.tags.first;

      await tester.pumpWidget(
        _wrapTestApp(
          SizedBox(
            width: 280,
            height: 360,
            child: PtiloOverlayArtworkCard(
              artwork: art,
              sourcePrefix: 'test',
              bookmarkCue: store,
              bookmarked: false,
              favoriteTags: const {},
              blockedTags: const {},
              onOpenDetail: () {},
              onToggleBookmark: () => bookmarkToggled++,
              onToggleKeep: () {},
              onOpenArtist: () {},
              onSearchTagFromMenu: (tag) => menuSearchedTag = tag,
            ),
          ),
        ),
      );
      await tester.pumpAndSettle();

      final tagFinder = find.byKey(ValueKey('ptilo_tag_region_$firstTag'));
      expect(tagFinder, findsOneWidget);
      await tester.longPress(tagFinder);
      await tester.pumpAndSettle();

      expect(
        find.byKey(const ValueKey('ptilo_tag_menu_search')),
        findsOneWidget,
      );
      await tester.tap(find.byKey(const ValueKey('ptilo_tag_menu_search')));
      await tester.pumpAndSettle();

      expect(menuSearchedTag, firstTag);
      expect(bookmarkToggled, 0);
      store.dispose();
    },
  );

  testWidgets(
    'GAP-TAG-001 & GAP-TAG-004: detail Bento tag card opens menu on tap, supports multi-select & collapse, routes menu search distinctly',
    (tester) async {
      String? directTapped;
      String? menuSearched;
      final favs = <String>{};

      await tester.pumpWidget(
        _wrapTestApp(
          StatefulBuilder(
            builder: (context, setState) => PtiloDetailTagsBentoCard(
              tags: const ['白面鸮', '厚涂', '风景'],
              favoriteTags: favs,
              onTapTag: (t) => directTapped = t,
              onSearchTagFromMenu: (t) => menuSearched = t,
              onToggleFavoriteTag: (t) => setState(() {
                if (!favs.remove(t)) favs.add(t);
              }),
            ),
          ),
        ),
      );
      await tester.pumpAndSettle();

      // Single tap opens tag action menu -> search routes to onSearchTagFromMenu
      await tester.tap(find.byKey(const ValueKey('ptilo_tag_region_白面鸮')));
      await tester.pumpAndSettle();
      expect(
        find.byKey(const ValueKey('ptilo_tag_menu_search')),
        findsOneWidget,
      );
      await tester.tap(find.byKey(const ValueKey('ptilo_tag_menu_search')));
      await tester.pumpAndSettle();
      expect(menuSearched, '白面鸮');
      expect(directTapped, isNull);

      // Multi-select mode toggles selection and reveals batch bar
      await tester.tap(
        find.byKey(const ValueKey('ptilo_detail_tags_multiselect_pill')),
      );
      await tester.pumpAndSettle();
      await tester.tap(find.byKey(const ValueKey('ptilo_tag_region_白面鸮')));
      await tester.pumpAndSettle();
      await tester.tap(find.byKey(const ValueKey('ptilo_tag_region_厚涂')));
      await tester.pumpAndSettle();
      expect(
        find.byKey(const ValueKey('ptilo_detail_tags_batch_bar')),
        findsOneWidget,
      );
      expect(find.text('2/3'), findsOneWidget);

      // Collapse pill hides tags
      await tester.tap(
        find.byKey(const ValueKey('ptilo_detail_tags_collapse_pill')),
      );
      await tester.pumpAndSettle();
      expect(find.byKey(const ValueKey('ptilo_tag_region_白面鸮')), findsNothing);
    },
  );

  testWidgets(
    'CMP-TAG-PARITY: tri-state sort/visuals, M3E multi-select morph, hover copy, and didUpdateWidget pruning',
    (tester) async {
      var currentTags = const ['NormalTag', 'blocked_tag', 'FavTag'];
      final favs = <String>{' favtag '};
      final muted = <String>{'BLOCKED_TAG'};
      late StateSetter hostSetState;

      await tester.pumpWidget(
        _wrapTestApp(
          StatefulBuilder(
            builder: (context, setState) {
              hostSetState = setState;
              return PtiloDetailTagsBentoCard(
                tags: currentTags,
                favoriteTags: favs,
                mutedTags: muted,
                onTapTag: (_) {},
                onToggleFavoriteTag: (t) => setState(() {
                  if (!favs.remove(t)) favs.add(t);
                }),
                onToggleMuteTag: (t) => setState(() {
                  if (!muted.remove(t)) muted.add(t);
                }),
              );
            },
          ),
        ),
      );
      await tester.pumpAndSettle();

      // 1. Case-insensitive & trimmed sorting: favorite > blocked > normal
      final favLeft = tester
          .getTopLeft(find.byKey(const ValueKey('ptilo_detail_tag_chip_FavTag')))
          .dx;
      final blockedLeft = tester
          .getTopLeft(
            find.byKey(const ValueKey('ptilo_detail_tag_chip_blocked_tag')),
          )
          .dx;
      final normalLeft = tester
          .getTopLeft(
            find.byKey(const ValueKey('ptilo_detail_tag_chip_NormalTag')),
          )
          .dx;
      expect(favLeft, lessThan(blockedLeft));
      expect(blockedLeft, lessThan(normalLeft));

      // Tri-state status icons & superellipse resting radii (18 / 5 / 8)
      expect(
        find.byKey(const ValueKey('ptilo_tag_mark_fav_FavTag')),
        findsOneWidget,
      );
      expect(
        find.byKey(const ValueKey('ptilo_tag_mark_blocked_blocked_tag')),
        findsOneWidget,
      );
      ShapeDecoration chipDeco(String clean) {
        final container = tester.widget<AnimatedContainer>(
          find.byKey(ValueKey('ptilo_detail_tag_chip_$clean')),
        );
        return container.decoration! as ShapeDecoration;
      }
      double chipRadius(String clean) {
        final shape = chipDeco(clean).shape as RoundedSuperellipseBorder;
        return shape.borderRadius.resolve(TextDirection.ltr).topLeft.x;
      }
      BorderSide chipBorder(String clean) {
        final shape = chipDeco(clean).shape as RoundedSuperellipseBorder;
        return shape.side;
      }

      expect(chipRadius('FavTag'), 18.0);
      expect(chipRadius('blocked_tag'), 5.0);
      expect(chipRadius('NormalTag'), 8.0);
      expect(chipBorder('blocked_tag').width, 1.0);
      expect(chipBorder('NormalTag'), BorderSide.none);

      // 2. Desktop hover reveals inline copy button and 1400ms check feedback
      final mouse = await tester.createGesture(kind: PointerDeviceKind.mouse);
      await mouse.addPointer(location: Offset.zero);
      addTearDown(mouse.removePointer);
      await mouse.moveTo(
        tester.getCenter(
          find.byKey(const ValueKey('ptilo_detail_tag_chip_NormalTag')),
        ),
      );
      await tester.pumpAndSettle();
      final copyFinder = find.byKey(
        const ValueKey('ptilo_tag_hover_copy_NormalTag'),
      );
      expect(copyFinder, findsOneWidget);
      await tester.tap(copyFinder);
      await tester.pump();
      // Copy button turns into check icon without opening tag menu
      expect(find.byKey(const ValueKey('ptilo_tag_menu_search')), findsNothing);
      expect(
        find.descendant(
          of: copyFinder,
          matching: find.byIcon(Icons.check_rounded),
        ),
        findsOneWidget,
      );
      await mouse.moveTo(Offset.zero);
      await tester.pump(const Duration(milliseconds: 1500));
      await tester.pumpAndSettle();
      expect(copyFinder, findsNothing);

      // 3. Multi-select mode: immediate guidance row, 40dp touch height, 1dp outlineVariant border
      await tester.tap(
        find.byKey(const ValueKey('ptilo_detail_tags_multiselect_pill')),
      );
      await tester.pumpAndSettle();
      expect(
        find.byKey(const ValueKey('ptilo_detail_tags_selection_status')),
        findsOneWidget,
      );
      expect(find.text('点选要操作的标签'), findsOneWidget);
      expect(
        find.byKey(const ValueKey('ptilo_detail_tags_batch_bar')),
        findsOneWidget,
      );
      expect(
        tester
            .getSize(
              find.byKey(const ValueKey('ptilo_detail_tag_chip_NormalTag')),
            )
            .height,
        greaterThanOrEqualTo(40.0),
      );
      expect(chipBorder('NormalTag').width, 1.0);

      // 4. Selecting normal & favorite tags: 2dp border, check icon, radius morph, preserved favorite container
      final scheme = Theme.of(
        tester.element(find.byType(PtiloDetailTagsBentoCard)),
      ).colorScheme;
      await tester.tap(find.byKey(const ValueKey('ptilo_tag_region_NormalTag')));
      await tester.tap(find.byKey(const ValueKey('ptilo_tag_region_FavTag')));
      await tester.pumpAndSettle();

      expect(find.text('已选 2 个标签'), findsOneWidget);
      expect(
        find.byKey(const ValueKey('ptilo_tag_selected_check_NormalTag')),
        findsOneWidget,
      );
      expect(
        find.byKey(const ValueKey('ptilo_tag_selected_check_FavTag')),
        findsOneWidget,
      );
      expect(chipRadius('NormalTag'), 6.0);
      expect(chipRadius('FavTag'), 12.0);
      expect(chipBorder('NormalTag').width, 2.0);
      expect(chipBorder('FavTag').width, 2.0);
      expect(chipDeco('NormalTag').color, scheme.primaryContainer);
      expect(chipDeco('FavTag').color, scheme.tertiaryContainer);

      // 5. Switching artwork prunes stale selected tags via didUpdateWidget
      hostSetState(() {
        currentTags = const ['FavTag', 'NewWorkTag'];
      });
      await tester.pumpAndSettle();
      expect(find.text('已选 1 个标签'), findsOneWidget);
      expect(find.text('1/2'), findsOneWidget);

      // 6. Clear button resets selection cleanly
      await tester.tap(
        find.byKey(const ValueKey('ptilo_detail_tags_clear_selection')),
      );
      await tester.pumpAndSettle();
      expect(find.text('点选要操作的标签'), findsOneWidget);
    },
  );

  testWidgets(
    'GAP-DET-001: sidebar resize handle emits onResizeEnd after drag, not on tap',
    (tester) async {
      var deltaSum = 0.0;
      var resizeEnded = 0;
      var collapsed = 0;

      await tester.pumpWidget(
        _wrapTestApp(
          SizedBox(
            width: 100,
            height: 400,
            child: PtiloSidebarResizeHandle(
              side: PtiloDetailSidebarSide.right,
              onResizeDelta: (d) => deltaSum += d,
              onResizeEnd: () => resizeEnded++,
              onCollapse: () => collapsed++,
            ),
          ),
        ),
      );

      final handle = find.byKey(const ValueKey('ptilo_sidebar_resize_handle'));
      await tester.drag(handle, const Offset(-40, 0));
      await tester.pumpAndSettle();
      expect(deltaSum, greaterThan(0));
      expect(resizeEnded, 1);
      expect(collapsed, 0);

      await tester.tap(handle);
      await tester.pumpAndSettle();
      expect(collapsed, 1);
      expect(resizeEnded, 1);
    },
  );

  testWidgets(
    'GAP-NAV-001: long-pressing left sidebar opens Dock customization dialog without cycling style',
    (tester) async {
      await tester.binding.setSurfaceSize(const Size(1280, 800));
      addTearDown(() => tester.binding.setSurfaceSize(null));

      await tester.pumpWidget(
        MaterialApp(
          theme: VenireTheme.build(
            brightness: Brightness.light,
            preset: VenirePalettePreset.ptiloSage,
          ),
          home: PtiloInteractiveWorkspace(dispatcher: _NoopDispatcher()),
        ),
      );
      await tester.pump(const Duration(milliseconds: 200));

      final toggle = find.byKey(const ValueKey('ptilo_sidebar_toggle'));
      expect(toggle, findsOneWidget);
      await tester.longPress(toggle);
      await tester.pumpAndSettle();

      expect(
        find.byKey(const ValueKey('ptilo_dock_customization_dialog')),
        findsOneWidget,
      );
    },
  );

  test('GAP-SET-002 & GAP-SET-003 & GAP-NET-005: flat KV hydrate, first-class widget boards, and network.diagnose', () async {
    final recordedMethods = <String>[];
    final kv = <String, String>{
      'appearance.reducedMotion': 'true',
      'detail.sidebarWidth': '540',
    };
    String savedBoardsJson = '';

    final transport = _RecordingPtiloTransport((method, params) {
      recordedMethods.add(method);
      switch (method) {
        case 'settings.export':
          return _okResp({
            'ok': true,
            'data': {'json': jsonEncode(kv)},
          });
        case 'settings.set':
          kv[params['key'] as String] = params['value'].toString();
          return _okResp({
            'ok': true,
            'data': {'ok': true},
          });
        case 'settings.get':
          return _okResp({
            'ok': true,
            'data': {'key': params['key'], 'value': kv[params['key']]},
          });
        case 'sync.widget_boards.import':
          savedBoardsJson = (params['json'] as String?) ?? '';
          return _okResp({
            'ok': true,
            'data': {'ok': true},
          });
        case 'sync.widget_boards.export':
          return _okResp({
            'ok': true,
            'data': {'json': savedBoardsJson},
          });
        case 'network.diagnose':
          return _okResp({
            'ok': true,
            'data': {
              'items': [
                {'name': 'App API', 'success': true, 'message': '12ms'},
              ],
            },
          });
        default:
          return _okResp({});
      }
    });
    final client = PtiloCoreClient(transport: transport);
    final store1 = PtiloSettingsStore(client: client);
    await store1.hydrate();

    expect(store1.boolValue('appearance.reducedMotion', false), isTrue);
    expect(store1.intValue('detail.sidebarWidth', 420), 540);

    await store1.updateMePlacements(const [
      PtiloMeWidgetPlacement(
        id: PtiloMeWidgetIds.statistics,
        span: WidgetSpan.wide2x1,
      ),
    ]);
    expect(recordedMethods, contains('sync.widget_boards.import'));

    final store2 = PtiloSettingsStore(client: client);
    await store2.hydrate();
    expect(store2.mePlacements.first.id, PtiloMeWidgetIds.statistics);
    expect(store2.mePlacements.first.span, WidgetSpan.wide2x1);

    await store2.runDiagnostics();
    expect(recordedMethods, contains('network.diagnose'));
    expect(recordedMethods, isNot(contains('system.diagnostics')));
    expect(store2.lastDiagnosticsJson, contains('App API'));

    store1.dispose();
    store2.dispose();
  });

  testWidgets(
    'GAP-NET-001 & GAP-NET-002: network pane uses schema camelCase keys and per-target modes stay independent',
    (tester) async {
      final kv = <String, String>{};
      final transport = _RecordingPtiloTransport((method, params) {
        if (method == 'settings.set') {
          kv[params['key'] as String] = params['value'].toString();
          return _okResp({
            'ok': true,
            'data': {'ok': true},
          });
        }
        if (method == 'settings.export') {
          return _okResp({
            'ok': true,
            'data': {'json': jsonEncode(kv)},
          });
        }
        return _okResp({});
      });
      final client = PtiloCoreClient(transport: transport);
      final controller = PtiloWorkspaceController(client: client);
      final store = PtiloSettingsStore(client: client);
      addTearDown(() {
        store.dispose();
        controller.dispose();
      });

      await tester.pumpWidget(
        _wrapTestApp(
          PtiloNetworkSettingsPane(
            controller: controller,
            settingsStore: store,
          ),
        ),
      );
      await tester.pumpAndSettle();

      await tester.scrollUntilVisible(
        find.byKey(const ValueKey('net_target_APP_API')),
        200,
        scrollable: find.byType(Scrollable).first,
      );
      await tester.tap(find.byKey(const ValueKey('net_target_APP_API')));
      await tester.pumpAndSettle();
      await tester.tap(find.byKey(const ValueKey('net_mode_APP_API_ENHANCED')));
      await tester.pumpAndSettle();
      expect(kv['network.appApiMode'], 'ENHANCED');
      expect(kv.containsKey('network.pixivNetworkPolicy'), isFalse);
      expect(store.stringValue('network.oauthMode', 'AUTO'), 'AUTO');

      await tester.scrollUntilVisible(
        find.byKey(const ValueKey('net_direct_connect')),
        250,
        scrollable: find.byType(Scrollable).first,
      );
      await tester.tap(find.byKey(const ValueKey('net_direct_connect')));
      await tester.pumpAndSettle();
      expect(kv['network.directConnect'], 'true');
      expect(kv.containsKey('network.direct_connect'), isFalse);
    },
  );

  testWidgets(
    'GAP-READ-006: novel merge studio smart sort places 第2章 before 第10章',
    (tester) async {
      await tester.pumpWidget(
        _wrapTestApp(
          Builder(
            builder: (context) => FilledButton(
              onPressed: () => showPtiloNovelMergeStudioSheet(
                context,
                items: const [
                  PtiloNovelMergeItem(
                    id: '10',
                    title: '第10章 终幕',
                    authorName: 'A',
                    content: 'c10',
                  ),
                  PtiloNovelMergeItem(
                    id: '2',
                    title: '第2章 起步',
                    authorName: 'A',
                    content: 'c2',
                  ),
                ],
              ),
              child: const Text('open'),
            ),
          ),
        ),
      );
      await tester.tap(find.text('open'));
      await tester.pumpAndSettle();

      await tester.tap(
        find.byKey(const ValueKey('novel_merge_smart_sort_btn')),
      );
      await tester.pumpAndSettle();

      final y2 = tester.getTopLeft(find.text('第2章 起步')).dy;
      final y10 = tester.getTopLeft(find.text('第10章 终幕')).dy;
      expect(y2, lessThan(y10));
    },
  );

  test(
    'GAP-SRCH-005: ranking catalog matches 19 CMP/Rust modes with R-18 filter',
    () {
      final nonLocal = PtiloRankingDimension.forCategory(
        includeR18: true,
        includeLocal: false,
      );
      expect(nonLocal.length, 19);
      expect(
        PtiloRankingDimension.forCategory(
          manga: false,
          includeR18: true,
          includeLocal: false,
        ).length,
        14,
      );
      expect(
        PtiloRankingDimension.forCategory(
          manga: true,
          includeR18: true,
          includeLocal: false,
        ).length,
        5,
      );
      final safeOnly = PtiloRankingDimension.forCategory(
        includeR18: false,
        includeLocal: false,
      );
      expect(safeOnly.every((d) => !d.isR18), isTrue);
      expect(safeOnly.length, 12);
    },
  );

  test('GAP-REV-001/002/003: QuickReview persists per account and scoped reset preserves other batches & clears undo', () async {
    final persisted = <int, Map<String, Object?>>{};
    final qr = QuickReviewController(
      accountId: 101,
      onPersistState: (aid, state) async {
        persisted[aid] = state;
      },
    );
    qr.startBatch(['101', '102']);
    qr.markWorkStatus('101', QuickReviewReadState.read);
    qr.startBatch(['201', '202']);
    qr.markWorkStatus('201', QuickReviewReadState.read);
    qr.markWorkStatus('202', QuickReviewReadState.skipped);
    expect(qr.canUndo, isTrue);
    expect(qr.batchHistoryCount, 2);
    await qr.pendingPersistence;
    expect(persisted[101], isNotNull);

    qr.resetRead(QuickReviewResetScope.currentBatch);
    expect(qr.canUndo, isFalse);
    expect(qr.batchHistoryCount, 1);
    expect(qr.statuses['101'], QuickReviewReadState.read);
    expect(qr.statuses['201'], QuickReviewReadState.unread);
    expect(qr.statuses['202'], QuickReviewReadState.skipped);
    expect(qr.resetWatermarkMs, isNotNull);

    await qr.pendingPersistence;
    final savedFor101 = persisted[101]!;
    qr.restoreFromJson(null, accountId: 0);
    expect(qr.accountId, 0);
    expect(qr.batchHistoryCount, 0);
    expect(qr.statuses, isEmpty);

    qr.restoreFromJson(savedFor101, accountId: 101);
    expect(qr.accountId, 101);
    expect(qr.batchHistoryCount, 1);
    expect(qr.statuses['101'], QuickReviewReadState.read);
    qr.dispose();
  });

  testWidgets(
    'GAP-DET-013: DanmakuOverlay filters spam when filterSpam is enabled',
    (tester) async {
      const entries = [
        DanmakuEntry(text: '构图太棒了', source: DanmakuSource.comments),
        DanmakuEntry(text: '12345!!!', source: DanmakuSource.comments),
        DanmakuEntry(text: 'wwwwwwww', source: DanmakuSource.comments),
      ];
      await tester.pumpWidget(
        _wrapTestApp(
          const DanmakuOverlay(
            entries: entries,
            enabledSources: {DanmakuSource.comments},
            filterSpam: true,
          ),
        ),
      );
      expect(find.textContaining('构图太棒了'), findsOneWidget);
      expect(find.textContaining('12345!!!'), findsNothing);
      expect(find.textContaining('wwwwwwww'), findsNothing);
    },
  );

  test('GAP-READ-001 & GAP-READ-011 & GAP-TAG-008: single-point reader mode, illust+manga lens, case-insensitive mute', () {
    final store = PtiloSettingsStore(client: PtiloCoreClient());
    expect(resolvePtiloDefaultReaderMode(store), 'paged');
    store.dispose();

    final controller = PtiloWorkspaceController();
    controller.mutedTags = ['r-18g', '风景'];
    controller.setMediaLens(PtiloMediaLens.illust);
    final visible = controller.visibleFeedArtworks;
    expect(visible.any((a) => a.mediaType == PtiloMediaLens.manga), isTrue);
    expect(visible.any((a) => a.mediaType == PtiloMediaLens.novel), isFalse);
    expect(visible.any((a) => a.id == '120002'), isFalse);
    expect(
      controller.isArtworkMuted(PtiloWorkspaceController.catalog.first),
      isFalse,
    );
    controller.mutedTags = ['白面鸮'.toUpperCase(), 'ARKNIGHTS'];
    expect(
      controller.isArtworkMuted(PtiloWorkspaceController.catalog.first),
      isTrue,
    );
    controller.dispose();
  });

  test('GAP-SET-007: PtiloSettingsStore hydrates nested Shaft JSON into kvCache and supports opt-in account export', () async {
    Map<String, Object?>? lastExportParams;
    final nestedShaft = {
      'autoFuckChina': true,
      'appearance': {'appTheme': 'dark', 'reducedMotion': true},
      'download': {'maxConcurrentDownloads': 6},
      'ptiloExtensions': {'detailSidebarWidthDp': 600},
    };
    final transport = _RecordingPtiloTransport((method, params) {
      if (method == 'settings.export') {
        lastExportParams = Map<String, Object?>.from(params);
        return _okResp({
          'ok': true,
          'data': {'json': jsonEncode(nestedShaft)},
        });
      }
      if (method == 'settings.import') {
        return _okResp({
          'ok': true,
          'data': {'importedCount': 4, 'restoredAccounts': 1},
        });
      }
      return _okResp({});
    });
    final store = PtiloSettingsStore(
      client: PtiloCoreClient(transport: transport),
    );
    await store.hydrate();
    expect(store.stringValue('appearance.appTheme', 'system'), 'dark');
    expect(store.boolValue('appearance.reducedMotion', false), isTrue);
    expect(store.intValue('download.maxConcurrentDownloads', 3), 6);
    expect(store.intValue('ptiloExtensions.detailSidebarWidthDp', 420), 600);

    await store.exportFullJson(includeAccount: true);
    expect(lastExportParams?['includeAccount'], isTrue);
    store.dispose();
  });

  testWidgets(
    'GAP-SYNC-002: PtiloSyncSettingsPane renders 6 domain include switches and persists via sync.config.save',
    (tester) async {
      Map<String, Object?>? lastSaved;
      final transport = _RecordingPtiloTransport((method, params) {
        if (method == 'sync.status') {
          return _okResp({
            'ok': true,
            'data': {
              'provider': 'NONE',
              'syncIncludeSettings': true,
              'syncIncludeSearchPresets': true,
              'syncIncludeHistory': true,
              'syncIncludeWatchLater': true,
              'syncIncludeMutes': true,
              'syncIncludeCollections': true,
            },
          });
        }
        if (method == 'sync.config.save') {
          lastSaved = Map<String, Object?>.from(params);
          return _okResp({'ok': true, 'data': params});
        }
        return _okResp({});
      });
      final client = PtiloCoreClient(transport: transport);
      final controller = PtiloWorkspaceController(client: client);
      final store = PtiloSettingsStore(client: client);
      addTearDown(() {
        store.dispose();
        controller.dispose();
      });

      await tester.pumpWidget(
        _wrapTestApp(
          PtiloSyncSettingsPane(controller: controller, settingsStore: store),
        ),
      );
      await tester.pumpAndSettle();

      final histSwitch = find.byKey(
        const ValueKey('sync_include_history_switch'),
      );
      await tester.scrollUntilVisible(
        histSwitch,
        300,
        scrollable: find.byType(Scrollable).first,
      );
      expect(histSwitch, findsOneWidget);
      expect(
        find.byKey(const ValueKey('sync_include_mutes_switch')),
        findsOneWidget,
      );
      expect(
        find.byKey(const ValueKey('sync_include_collections_switch')),
        findsOneWidget,
      );

      await tester.tap(histSwitch);
      await tester.pumpAndSettle();
      expect(lastSaved?['syncIncludeHistory'], isFalse);
      expect(lastSaved?['syncIncludeSettings'], isTrue);
    },
  );

  test('GAP-SRCH-012 & GAP-SET-001: smart route covers pixivision/series/tag/url and Dock order/hidden resolver works', () async {
    expect(
      PtiloSearchSmartRoute.parse('https://www.pixivision.net/zh/a/9876')?.kind,
      PtiloSearchSmartRouteKind.pixivision,
    );
    expect(
      PtiloSearchSmartRoute.parse('https://www.pixiv.net/novel/series/123456')
          ?.kind,
      PtiloSearchSmartRouteKind.novelSeries,
    );
    expect(
      PtiloSearchSmartRoute.parse(
        'https://www.pixiv.net/tags/Arknights/artworks',
      )?.kind,
      PtiloSearchSmartRouteKind.tag,
    );
    expect(
      PtiloSearchSmartRoute.parse('#白面鸮')?.kind,
      PtiloSearchSmartRouteKind.tag,
    );
    expect(
      PtiloSearchSmartRoute.parse('https://example.com/page')?.kind,
      PtiloSearchSmartRouteKind.externalUrl,
    );

    final kv = <String, String>{
      'navigation.dockTabOrder': jsonEncode(['me', 'discover']),
      'navigation.dockHiddenTabs': jsonEncode(['ranking']),
    };
    final transport = _RecordingPtiloTransport((method, params) {
      if (method == 'settings.export') {
        return _okResp({
          'ok': true,
          'data': {'json': jsonEncode(kv)},
        });
      }
      return _okResp({});
    });
    final store = PtiloSettingsStore(
      client: PtiloCoreClient(transport: transport),
    );
    await store.hydrate();
    final visible = resolvePtiloDockVisibleTabs(store);
    expect(visible.first, PtiloTab.me);
    expect(visible[1], PtiloTab.discover);
    expect(visible.contains(PtiloTab.ranking), isFalse);
    store.dispose();
  });

  test('GAP-DISC-003 & GAP-ME-004 & GAP-ME-005 & GAP-TAG-009: per-destination layout, multi-source Keep, account isolation, user/work mute', () async {
    final transport = LoopbackPtiloTransport();
    final client = PtiloCoreClient(transport: transport);
    final controller = PtiloWorkspaceController(client: client);
    await controller.hydrateFromBackend();

    // GAP-DISC-003: switching following layout does not mutate discover layout
    expect(controller.layoutModeFor('discover'), PtiloFeedLayoutMode.masonry);
    await controller.setLayoutModeFor('following', PtiloFeedLayoutMode.stream);
    expect(controller.layoutModeFor('following'), PtiloFeedLayoutMode.stream);
    expect(controller.layoutModeFor('discover'), PtiloFeedLayoutMode.masonry);

    // GAP-ME-004: multi-source Keep supports Booru string native IDs
    final booruArt = PtiloArtworkItem(
      id: 'danbooru_post_778899',
      title: 'Booru Sample',
      translatedTitle: 'Booru Sample',
      artistId: 'artist:77',
      artistName: 'Booru Artist',
      translatedArtistName: 'Booru Artist',
      artistStatus: PtiloWorkspaceController.catalog.first.artistStatus,
      mediaType: PtiloMediaLens.illust,
      tags: ['ptilopsis'],
      pageCount: 1,
      bookmarkCount: 10,
      width: 1000,
      height: 1200,
      topColor: Color(0xFF334455),
      bottomColor: Color(0xFF556677),
      sourceId: 'danbooru',
    );
    expect(controller.isArtworkKept(booruArt), isFalse);
    await controller.toggleKeep(booruArt);
    expect(controller.isArtworkKept(booruArt), isTrue);
    expect(controller.keptKeys, contains('danbooru:danbooru_post_778899'));

    // GAP-ME-005: switching account isolates Keep, WatchLater, and clears bookmarks
    controller.bookmarkedIds.add('120001');
    expect(controller.watchLaterItems, isNotEmpty);
    await controller.switchAccount(9002002);
    expect(controller.activeAccountId, 9002002);
    expect(controller.bookmarkedIds, isEmpty);
    expect(controller.isArtworkKept(booruArt), isFalse);
    expect(controller.watchLaterItems, isEmpty);

    // GAP-TAG-009: user & work mute CRUD hides matching works
    final targetArt = PtiloArtworkItem(
      id: '555001',
      title: 'Target Work',
      translatedTitle: 'Target Work',
      artistId: 'artist:888001',
      artistName: 'Spam Artist',
      translatedArtistName: 'Spam Artist',
      artistStatus: PtiloWorkspaceController.catalog.first.artistStatus,
      mediaType: PtiloMediaLens.illust,
      tags: ['safe'],
      pageCount: 1,
      bookmarkCount: 5,
      width: 1000,
      height: 1000,
      topColor: Color(0xFF112233),
      bottomColor: Color(0xFF223344),
    );
    expect(controller.isArtworkMuted(targetArt), isFalse);
    await controller.muteUser(888001, userName: 'Spam Artist');
    expect(controller.isArtworkMuted(targetArt), isTrue);
    await controller.unmuteUser(888001);
    expect(controller.isArtworkMuted(targetArt), isFalse);
    await controller.muteWork(555001, title: 'Target Work');
    expect(controller.isArtworkMuted(targetArt), isTrue);
    await controller.unmuteWork(555001);
    expect(controller.isArtworkMuted(targetArt), isFalse);

    controller.dispose();
  });

  test('Theme color, dark/light mode, and AMOLED settings persist and restore on relaunch', () async {
    final transport = LoopbackPtiloTransport();
    final client = PtiloCoreClient(transport: transport);
    final store1 = PtiloSettingsStore(client: client);
    await store1.setValue('appearance.activeThemePresetId', 'sakura');
    await store1.setValue('ui.theme', 'light');
    await store1.setValue('appearance.blackTheme', true);
    store1.dispose();

    // Simulate cold relaunch against the same backend store
    final loaded = await loadSavedPtiloAppearance(client: client);
    expect(loaded.preset, VenirePalettePreset.sakuraClay);
    expect(loaded.themeMode, ThemeMode.light);
    expect(loaded.amoledBlack, isTrue);

    // Verify switching back to system preset also persists
    final store2 = PtiloSettingsStore(client: client);
    expect(
      await store2.updateAppearance(
        preset: VenirePalettePreset.system,
        mode: ThemeMode.dark,
        amoledBlack: false,
      ),
      isTrue,
    );
    store2.dispose();
    final loaded2 = await loadSavedPtiloAppearance(client: client);
    expect(loaded2.preset, VenirePalettePreset.system);
    expect(loaded2.themeMode, ThemeMode.dark);
    expect(loaded2.amoledBlack, isFalse);
  });
}

PtiloBridgeResponse _okResp(Object? result) =>
    PtiloBridgeResponse(id: 'test', ok: true, result: result);

final class _RecordingPtiloTransport implements PtiloCoreTransport {
  _RecordingPtiloTransport(this._handler);

  final PtiloBridgeResponse Function(String method, Map<String, Object?> params)
  _handler;

  @override
  bool get isConnected => true;

  @override
  String get transportName => 'recording-test';

  @override
  Future<void> connect() async {}

  @override
  Future<void> disconnect() async {}

  @override
  Future<PtiloBridgeResponse> invoke(
    String method, [
    Map<String, Object?> params = const {},
  ]) async => _handler(method, params);
}
