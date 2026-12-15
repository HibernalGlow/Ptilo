import 'dart:convert';

import 'package:flutter/material.dart';
import 'package:flutter_test/flutter_test.dart';
import 'package:ptilo_bridge/ptilo_bridge.dart';
import 'package:ptilo_flutter/features/detail/ptilo_artist_and_tag_badges.dart';
import 'package:ptilo_flutter/features/discover/ptilo_horizontal_feed_pager.dart';
import 'package:ptilo_flutter/features/library/ptilo_following_view.dart';
import 'package:ptilo_flutter/features/quick_review/ptilo_quick_review_page.dart';
import 'package:ptilo_flutter/features/reader/ptilo_feed_progress_controller.dart';
import 'package:ptilo_flutter/features/settings/ptilo_settings_store.dart';
import 'package:ptilo_flutter/i18n/strings.g.dart';
import 'package:ptilo_flutter/shell/ptilo_top_bar_config.dart';
import 'package:ptilo_flutter/workspace/ptilo_card_settings_scope.dart';
import 'package:ptilo_flutter/workspace/ptilo_workspace_controller.dart';
import 'package:venire_design_system/venire_design_system.dart';

void main() {
  setUpAll(() => LocaleSettings.setLocale(AppLocale.zhCn));

  group('PtiloFeedProgressController', () {
    test(
      'loads checkpoint, auto-collapses prompt, and still resumes manually afterwards',
      () async {
        final backend = _FeedProgressBackend();
        backend.savedCheckpoints['following:all:all'] = {
          'streamKey': 'following:all:all',
          'anchorWorkId': '15',
          'approxIndex': 14,
          'scrollPixels': 920.0,
          'scrollOffsetRatio': 0.5,
          'title': 'Artwork 15',
          'updatedAt': 1700000000000,
        };
        final client = PtiloCoreClient(transport: backend);
        final workspace = PtiloWorkspaceController(client: client);
        final settings = PtiloSettingsStore(client: client);
        await settings.setValue('navigation.topNotificationDurationSeconds', 3);

        final controller = PtiloFeedProgressController(
          workspaceController: workspace,
          streamKey: 'following:all:all',
          settingsStore: settings,
          autoCollapseDuration: const Duration(milliseconds: 50),
        );
        addTearDown(() {
          controller.dispose();
          settings.dispose();
          workspace.dispose();
        });

        await Future<void>.delayed(const Duration(milliseconds: 20));
        expect(controller.hasCheckpoint, isTrue);
        expect(controller.phase, PtiloResumeProgressPhase.promptExpanded);

        // Wait past topNotificationDurationSeconds (3s) so prompt auto-collapses.
        await Future<void>.delayed(const Duration(milliseconds: 3100));
        expect(controller.phase, PtiloResumeProgressPhase.promptCollapsed);
        expect(controller.hasCheckpoint, isTrue);

        // Even after disappearing, manual resume (via top bar / More menu) still works!
        var customResumed = false;
        controller.updateBindings(
          onCustomResume: (cp) async {
            customResumed = cp.anchorWorkId == '15';
            return true;
          },
        );
        await controller.resume();
        expect(customResumed, isTrue);
        expect(controller.phase, PtiloResumeProgressPhase.undoable);
      },
    );

    test(
      'supports fallbackStreamKeys, dismissForSession keeping checkpoint, and manual/silent modes',
      () async {
        final backend = _FeedProgressBackend();
        backend.savedCheckpoints['following:all'] = {
          'streamKey': 'following:all',
          'anchorWorkId': '20',
          'approxIndex': 19,
          'scrollPixels': 1200.0,
          'updatedAt': 1700000000000,
        };
        final client = PtiloCoreClient(transport: backend);
        final workspace = PtiloWorkspaceController(client: client);
        final settings = PtiloSettingsStore(client: client);

        final controller = PtiloFeedProgressController(
          workspaceController: workspace,
          streamKey: 'following:all:all',
          fallbackStreamKeys: const ['following:all'],
          settingsStore: settings,
        );
        addTearDown(() {
          controller.dispose();
          settings.dispose();
          workspace.dispose();
        });

        await Future<void>.delayed(const Duration(milliseconds: 20));
        expect(controller.hasCheckpoint, isTrue);
        expect(controller.checkpoint!.anchorWorkId, '20');
        expect(controller.phase, PtiloResumeProgressPhase.promptExpanded);

        // Dismissing hides the floating prompt but keeps checkpoint available.
        controller.dismissForSession();
        expect(controller.phase, PtiloResumeProgressPhase.promptCollapsed);
        expect(controller.hasCheckpoint, isTrue);

        // Switching to MANUAL mode suppresses auto-expanded banner on load.
        await settings.setValue('browsing.feedProgressResumeMode', 'MANUAL');
        await controller.updateStreamKey('following:public:all');
        backend.savedCheckpoints['following:public:all'] = {
          'streamKey': 'following:public:all',
          'anchorWorkId': '8',
          'approxIndex': 7,
          'scrollPixels': 400.0,
          'updatedAt': 1700000000000,
        };
        await controller.loadCheckpoint();
        expect(controller.hasCheckpoint, isTrue);
        expect(controller.phase, PtiloResumeProgressPhase.promptCollapsed);
      },
    );
  });

  group('Quick Review progress resume & jump', () {
    testWidgets(
      'seeds checkpoint from batch scrollOffset, auto-collapses banner, and resumes from More menu',
      (tester) async {
        final backend = _FeedProgressBackend();
        final client = PtiloCoreClient(transport: backend);
        final workspace = PtiloWorkspaceController(client: client);
        final settings = PtiloSettingsStore(client: client);
        await settings.setValue('quickReview.presentation', 'masonry');
        await settings.setValue('navigation.topNotificationDurationSeconds', 3);
        addTearDown(() {
          settings.dispose();
          workspace.dispose();
        });

        final works = List.generate(
          36,
          (i) => _makeWork(100 + i, prefix: 'Review Work', height: 1100),
        );
        workspace.quickReviewWorks = works;
        workspace.quickReview.restoreFromJson({
          'accountId': 0,
          'batchSeq': 1,
          'batchHistory': [
            {
              'id': 'batch-1',
              'workIds': [for (final w in works) w.id],
              'createdAt': 1700000000000,
              'scrollIndex': 12,
              'scrollOffset': 540,
            },
          ],
          'batchHistoryIndex': 0,
        }, accountId: 0);

        await tester.pumpWidget(
          _wrapTestApp(
            tester,
            settings: settings,
            child: PtiloQuickReviewPage(
              artworks: works,
              controller: workspace.quickReview,
              currentIndex: 0,
              onAdvanceIndex: (_) {},
              settingsStore: settings,
              topBarSettingsStore: settings,
              workspaceController: workspace,
              ready: true,
              active: true,
            ),
          ),
        );
        await tester.pump();
        await tester.pump(const Duration(milliseconds: 50));

        // Re-entering with saved scrollOffset shows the animated top prompt banner.
        expect(
          find.byKey(const ValueKey('ptilo_resume_banner_action_btn')),
          findsOneWidget,
        );

        // Wait past 3s auto-collapse timeout: banner disappears cleanly.
        await tester.pump(const Duration(milliseconds: 3300));
        await tester.pump(const Duration(milliseconds: 350));
        expect(
          find.byKey(const ValueKey('ptilo_resume_banner_action_btn')),
          findsNothing,
        );

        // Even after disappearing, user can open More menu and tap Resume Progress.
        final moreBtn = find.byTooltip(t.ptilo.more_actions);
        expect(moreBtn, findsOneWidget);
        await tester.tap(moreBtn);
        await tester.pumpAndSettle();

        final resumeMenuItem = find.byKey(
          const ValueKey('ptilo_top_bar_resume_progress_btn'),
        );
        expect(resumeMenuItem, findsOneWidget);
        await tester.tap(resumeMenuItem);
        await tester.pump();
        await tester.pump(const Duration(milliseconds: 400));

        final scrollable = find.descendant(
          of: find.byKey(const ValueKey('quick_review_feed')),
          matching: find.byType(Scrollable),
        );
        final scrollState = tester.state<ScrollableState>(scrollable.first);
        expect(scrollState.position.pixels, greaterThan(100));

        // Undo ("Back to Top") appears transiently after resuming.
        expect(
          find.byKey(const ValueKey('ptilo_resume_banner_undo_btn')),
          findsOneWidget,
        );
        // Drain undo timer (3.5s) cleanly before teardown.
        await tester.pump(const Duration(seconds: 4));
      },
    );

    testWidgets(
      'jump dialog scrolls vertically and handles stack mode index jumps',
      (tester) async {
        final backend = _FeedProgressBackend();
        final client = PtiloCoreClient(transport: backend);
        final workspace = PtiloWorkspaceController(client: client);
        final settings = PtiloSettingsStore(client: client);
        await settings.setValue('quickReview.presentation', 'masonry');
        addTearDown(() {
          settings.dispose();
          workspace.dispose();
        });

        final works = List.generate(
          30,
          (i) => _makeWork(200 + i, prefix: 'Jump Work', height: 1000),
        );
        workspace.quickReview.startBatch([for (final w in works) w.id]);

        await tester.pumpWidget(
          _wrapTestApp(
            tester,
            settings: settings,
            child: PtiloQuickReviewPage(
              artworks: works,
              controller: workspace.quickReview,
              currentIndex: 0,
              onAdvanceIndex: (_) {},
              settingsStore: settings,
              topBarSettingsStore: settings,
              workspaceController: workspace,
              ready: true,
              active: true,
            ),
          ),
        );
        await tester.pumpAndSettle();

        await tester.tap(find.byTooltip(t.ptilo.more_actions));
        await tester.pumpAndSettle();
        await tester.tap(
          find.byKey(const ValueKey('ptilo_top_bar_jump_page_btn')),
        );
        await tester.pumpAndSettle();

        await tester.enterText(
          find.byKey(const ValueKey('ptilo_jump_dialog_input')),
          '20',
        );
        await tester.tap(
          find.byKey(const ValueKey('ptilo_jump_dialog_confirm_btn')),
        );
        await tester.pumpAndSettle();

        final scrollable = find.descendant(
          of: find.byKey(const ValueKey('quick_review_feed')),
          matching: find.byType(Scrollable),
        );
        final scrollState = tester.state<ScrollableState>(scrollable.first);
        expect(scrollState.position.pixels, greaterThan(100));
      },
    );

    testWidgets(
      'stack mode resumes saved scrollIndex and jumps to requested card index',
      (tester) async {
        final backend = _FeedProgressBackend();
        final client = PtiloCoreClient(transport: backend);
        final workspace = PtiloWorkspaceController(client: client);
        final settings = PtiloSettingsStore(client: client);
        await settings.setValue('quickReview.presentation', 'stack');
        addTearDown(() {
          settings.dispose();
          workspace.dispose();
        });

        final works = List.generate(
          25,
          (i) => _makeWork(500 + i, prefix: 'Stack Work', height: 1000),
        );
        workspace.quickReview.restoreFromJson({
          'accountId': 0,
          'batchSeq': 1,
          'batchHistory': [
            {
              'id': 'stack-batch-1',
              'workIds': [for (final w in works) w.id],
              'createdAt': 1700000000000,
              'scrollIndex': 7,
              'scrollOffset': 0,
            },
          ],
          'batchHistoryIndex': 0,
        }, accountId: 0);

        await tester.pumpWidget(
          _wrapTestApp(
            tester,
            settings: settings,
            child: PtiloQuickReviewPage(
              artworks: works,
              controller: workspace.quickReview,
              currentIndex: 0,
              onAdvanceIndex: (_) {},
              settingsStore: settings,
              topBarSettingsStore: settings,
              workspaceController: workspace,
              ready: true,
              active: true,
            ),
          ),
        );
        await tester.pump();
        await tester.pump(const Duration(milliseconds: 350));

        await tester.tap(
          find.byKey(const ValueKey('ptilo_resume_banner_action_btn')),
        );
        await tester.pumpAndSettle();
        expect(
          find.byKey(const ValueKey('ptilo_resume_banner_undo_btn')),
          findsOneWidget,
        );
        expect(workspace.quickReview.currentBatch!.scrollIndex, 7);

        await tester.tap(find.byTooltip(t.ptilo.more_actions));
        await tester.pumpAndSettle();
        await tester.tap(
          find.byKey(const ValueKey('ptilo_top_bar_jump_page_btn')),
        );
        await tester.pumpAndSettle();
        await tester.enterText(
          find.byKey(const ValueKey('ptilo_jump_dialog_input')),
          '20',
        );
        await tester.tap(
          find.byKey(const ValueKey('ptilo_jump_dialog_confirm_btn')),
        );
        await tester.pumpAndSettle();
        expect(workspace.quickReview.currentBatch!.scrollIndex, 19);

        await tester.pump(const Duration(seconds: 4));
      },
    );
  });

  group('Following view progress & horizontal jump', () {
    testWidgets(
      'supports top-bar customization to visible button, horizontal page jump, and saves page progress',
      (tester) async {
        final backend = _FeedProgressBackend();
        final client = PtiloCoreClient(transport: backend);
        final workspace = PtiloWorkspaceController(client: client);
        final settings = PtiloSettingsStore(client: client);
        await settings.setValue('cards.masonryHorizontalMode', true);

        // Pin resumeProgress and jumpPage directly into top bar visible buttons!
        final custom = PtiloTopBarCustomization.empty.withPageOverride(
          PtiloTopBarPageIds.following,
          const PtiloTopBarZoneConfig(
            pageActions: [
              PtiloHeaderItemRule(
                id: PtiloTopBarActionIds.resumeProgress,
                placement: PtiloHeaderItemPlacement.visible,
              ),
              PtiloHeaderItemRule(
                id: PtiloTopBarActionIds.jumpPage,
                placement: PtiloHeaderItemPlacement.visible,
              ),
              PtiloHeaderItemRule(
                id: 'refresh',
                placement: PtiloHeaderItemPlacement.visible,
              ),
            ],
          ),
        );
        await savePtiloTopBarCustomization(settings, custom);

        workspace.followingItems = List.generate(
          40,
          (i) => _makeWork(300 + i, prefix: 'Following Work', height: 1200),
        );

        addTearDown(() {
          settings.dispose();
          workspace.dispose();
        });

        await tester.pumpWidget(
          _wrapTestApp(
            tester,
            settings: settings,
            size: const Size(1200, 820),
            child: PtiloFollowingView(
              controller: workspace,
              settingsStore: settings,
              onOpenDetail: (_) {},
              onOpenArtist: (_, _) {},
            ),
          ),
        );
        await tester.pumpAndSettle();

        // Both buttons are directly visible in the top bar per customization.
        expect(
          find.byKey(const ValueKey('ptilo_top_bar_resume_progress_btn')),
          findsOneWidget,
        );
        expect(
          find.byKey(const ValueKey('ptilo_top_bar_jump_page_btn')),
          findsOneWidget,
        );

        // Horizontal pager is active and shows page counter.
        final pagerFinder = find.byType(PtiloHorizontalFeedPager);
        expect(pagerFinder, findsOneWidget);
        expect(find.byKey(const ValueKey('ptilo_hpage_counter')), findsOneWidget);

        // Tap Jump Page button in top bar and jump to page 2.
        await tester.tap(
          find.byKey(const ValueKey('ptilo_top_bar_jump_page_btn')),
        );
        await tester.pumpAndSettle();
        await tester.enterText(
          find.byKey(const ValueKey('ptilo_jump_dialog_input')),
          '2',
        );
        await tester.tap(
          find.byKey(const ValueKey('ptilo_jump_dialog_confirm_btn')),
        );
        await tester.pumpAndSettle();

        expect(
          tester.widget<Text>(find.byKey(const ValueKey('ptilo_hpage_counter'))).data,
          startsWith('2 /'),
        );

        // Wait for 1500ms save debounce so feed_progress.save records pageIndex: 1.
        await tester.pump(const Duration(milliseconds: 1650));
        expect(backend.calls, contains('feed_progress.save'));
        final saved = backend.savedCheckpoints['following:all:all'];
        expect(saved, isNotNull);
        expect(saved!['pageIndex'], 1);

        // Tapping Resume when no prior checkpoint before page 2 -> shows undoable/restores cleanly.
        await tester.tap(
          find.byKey(const ValueKey('ptilo_top_bar_resume_progress_btn')),
        );
        await tester.pumpAndSettle();
        await tester.pump(const Duration(seconds: 4));
      },
    );
  });
}

PtiloArtworkItem _makeWork(
  int id, {
  String prefix = 'Work',
  int height = 1100,
}) => PtiloArtworkItem(
  id: '$id',
  title: '$prefix $id',
  translatedTitle: '',
  artistId: '1',
  artistName: 'Artist',
  translatedArtistName: '',
  width: 800,
  height: height,
  pageCount: 1,
  bookmarkCount: 10,
  tags: const ['tag'],
  topColor: Color(0xFF4F6D7A),
  bottomColor: Color(0xFF2B3A42),
  artistStatus: const ArtistStatusSnapshot(state: ArtistRelationshipState.neutral),
);

Widget _wrapTestApp(
  WidgetTester tester, {
  required PtiloSettingsStore settings,
  required Widget child,
  Size size = const Size(960, 820),
}) {
  tester.view.devicePixelRatio = 1.0;
  tester.view.physicalSize = size;
  addTearDown(() {
    tester.view.resetPhysicalSize();
    tester.view.resetDevicePixelRatio();
  });
  return TranslationProvider(
    child: MaterialApp(
      home: VenireMotionScope(
        tier: VenireMotionTier.standard,
        child: PtiloCardSettingsScope(
          store: settings,
          child: Scaffold(body: child),
        ),
      ),
    ),
  );
}

final class _FeedProgressBackend implements PtiloCoreTransport {
  final calls = <String>[];
  final settings = <String, Object>{};
  final savedCheckpoints = <String, Map<String, Object?>>{};

  @override
  String get transportName => 'rust-frb-fixture-feed-progress';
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
    calls.add(method);
    switch (method) {
      case 'settings.set':
        settings[params['key']! as String] = params['value']!;
        return const PtiloBridgeResponse(
          id: 'settings.set',
          ok: true,
          result: {'ok': true, 'data': {}},
        );
      case 'settings.get':
        return PtiloBridgeResponse(
          id: 'settings.get',
          ok: true,
          result: {
            'ok': true,
            'data': {'value': settings[params['key']]?.toString()},
          },
        );
      case 'feed_progress.get':
        final key = params['streamKey'] as String? ?? '';
        final cp = savedCheckpoints[key];
        return PtiloBridgeResponse(
          id: 'feed_progress.get',
          ok: true,
          result: {
            'ok': true,
            'data': cp == null ? {} : {'payloadJson': jsonEncode(cp)},
          },
        );
      case 'feed_progress.save':
        final key = params['streamKey'] as String? ?? '';
        final raw = params['payloadJson'] as String? ?? '';
        if (key.isNotEmpty && raw.isNotEmpty) {
          savedCheckpoints[key] =
              (jsonDecode(raw) as Map).cast<String, Object?>();
        }
        return const PtiloBridgeResponse(
          id: 'feed_progress.save',
          ok: true,
          result: {'ok': true, 'data': {}},
        );
      case 'feed_progress.delete':
        final key = params['streamKey'] as String? ?? '';
        savedCheckpoints.remove(key);
        return const PtiloBridgeResponse(
          id: 'feed_progress.delete',
          ok: true,
          result: {'ok': true, 'data': {}},
        );
      default:
        return const PtiloBridgeResponse(
          id: 'ok',
          ok: true,
          result: {'ok': true, 'data': {}},
        );
    }
  }
}
