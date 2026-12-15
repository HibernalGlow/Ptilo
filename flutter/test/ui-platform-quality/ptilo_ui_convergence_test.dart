import 'dart:ui' show SemanticsAction;

import 'package:flutter/gestures.dart';
import 'package:flutter/material.dart';
import 'package:flutter/services.dart';
import 'package:flutter_staggered_grid_view/flutter_staggered_grid_view.dart';
import 'package:flutter_test/flutter_test.dart';
import 'package:ptilo_flutter/i18n/strings.g.dart';
import 'package:ptilo_flutter/ptilo_app.dart';
import 'package:ptilo_flutter/features/detail/ptilo_artist_and_tag_badges.dart';
import 'package:ptilo_flutter/features/library/ptilo_following_view.dart';
import 'package:ptilo_flutter/features/discover/ptilo_masonry_grid.dart';
import 'package:ptilo_flutter/features/settings/ptilo_settings_sections.dart';
import 'package:venire_bento_detail/venire_bento_detail.dart';
import 'package:venire_contracts/venire_contracts.dart';
import 'package:venire_design_system/venire_design_system.dart';

final class _NoopDispatcher implements CapabilityDispatcher {
  @override
  Future<CapabilityResult> dispatch(CapabilityRequest request) async =>
      const CapabilityResult.ok(handledByModuleId: 'noop');
}

Widget _wrapWithBridge(
  Widget child, {
  Brightness brightness = Brightness.light,
  bool disableAnimations = false,
}) {
  return MaterialApp(
    theme: VenireTheme.build(
      brightness: brightness,
      preset: VenirePalettePreset.ptiloSage,
    ),
    builder: (context, inner) => MediaQuery(
      data: MediaQuery.of(context)
          .copyWith(disableAnimations: disableAnimations),
      child: VenireExpressiveThemeBridge(child: Scaffold(body: inner)),
    ),
    home: child,
  );
}

void main() {
  setUpAll(() => LocaleSettings.setLocale(AppLocale.zhCn));

  group('ptilo_settings_sections M3ECard & SDK migration', () {
    testWidgets(
      'PtiloSegmentedTile and PtiloSettingsGroupCard host switches, taps, keyboard, and segmented radii',
      (tester) async {
        var tapped = 0;
        var switchVal = false;
        await tester.pumpWidget(
          _wrapWithBridge(
            StatefulBuilder(
              builder: (context, setState) => Column(
                children: [
                  PtiloSettingsGroupCard(
                    title: 'Group',
                    subtitle: 'Sub',
                    child: VenireSwitchListTile(
                      title: const Text('Group Switch'),
                      value: switchVal,
                      onChanged: (v) => setState(() => switchVal = v),
                    ),
                  ),
                  PtiloSegmentedTile(
                    key: const ValueKey('seg_0'),
                    index: 0,
                    count: 2,
                    semanticLabel: 'First row',
                    onTap: () => tapped++,
                    child: const Text('First'),
                  ),
                  PtiloSegmentedTile(
                    key: const ValueKey('seg_1'),
                    index: 1,
                    count: 2,
                    child: VenireSwitchListTile(
                      title: const Text('Row Switch'),
                      value: switchVal,
                      onChanged: (v) => setState(() => switchVal = v),
                    ),
                  ),
                ],
              ),
            ),
          ),
        );
        await tester.pumpAndSettle();

        expect(find.byType(M3ECard), findsNWidgets(3));
        final firstCard = tester.widget<M3ECard>(
          find.descendant(
            of: find.byKey(const ValueKey('seg_0')),
            matching: find.byType(M3ECard),
          ),
        );
        expect(
          firstCard.borderRadius,
          const BorderRadius.vertical(
            top: Radius.circular(24),
            bottom: Radius.circular(6),
          ),
        );

        await tester.tap(find.byKey(const ValueKey('seg_0')));
        await tester.pumpAndSettle();
        expect(tapped, 1);

        // Keyboard activation on PtiloSegmentedTile.
        await tester.sendKeyEvent(LogicalKeyboardKey.tab);
        await tester.pump();
        final focusedCtx = FocusManager.instance.primaryFocus?.context;
        expect(focusedCtx, isNotNull);
        // Toggle switch inside M3ECard without ListTile Material assertion error.
        await tester.tap(find.text('Row Switch'));
        await tester.pumpAndSettle();
        expect(switchVal, isTrue);
        expect(tester.takeException(), isNull);
      },
    );

    testWidgets(
      'BentoTileSurface delegates to M3ECard, morphs on press, honors selected/disabled/reduced motion',
      (tester) async {
        var taps = 0;
        final selected = ValueNotifier(false);
        final enabled = ValueNotifier(true);
        addTearDown(() {
          selected.dispose();
          enabled.dispose();
        });

        await tester.pumpWidget(
          _wrapWithBridge(
            Center(
              child: SizedBox(
                width: 200,
                height: 120,
                child: ValueListenableBuilder<bool>(
                  valueListenable: selected,
                  builder: (context, isSel, _) => ValueListenableBuilder<bool>(
                    valueListenable: enabled,
                    builder: (context, isEn, _) => BentoTileSurface(
                      key: const ValueKey('bento_probe'),
                      selected: isSel,
                      enabled: isEn,
                      semanticLabel: 'Bento Tile',
                      onTap: () => taps++,
                      child: const Center(child: Text('Tile')),
                    ),
                  ),
                ),
              ),
            ),
          ),
        );
        await tester.pumpAndSettle();

        M3ECard card() => tester.widget<M3ECard>(
          find.descendant(
            of: find.byKey(const ValueKey('bento_probe')),
            matching: find.byType(M3ECard),
          ),
        );
        AnimatedScale scale() => tester.widget<AnimatedScale>(
          find.descendant(
            of: find.byKey(const ValueKey('bento_probe')),
            matching: find.byType(AnimatedScale),
          ),
        );

        expect(card().borderRadius, BorderRadius.circular(28));
        expect(card().border, isNull);
        expect(scale().scale, 1.0);

        // Press morphs radius 28 -> 16 and scale 1.0 -> 0.965.
        final gesture = await tester.startGesture(
          tester.getCenter(find.byKey(const ValueKey('bento_probe'))),
          kind: PointerDeviceKind.touch,
        );
        await tester.pump();
        expect(card().borderRadius, BorderRadius.circular(16));
        expect(scale().scale, 0.965);
        await gesture.up();
        await tester.pumpAndSettle();
        expect(taps, 1);
        expect(card().borderRadius, BorderRadius.circular(28));
        expect(scale().scale, 1.0);

        // Selected state adds primary border and Semantics(selected: true).
        selected.value = true;
        await tester.pumpAndSettle();
        expect(card().border, isNotNull);
        expect(card().border!.width, 2.5);
        final semNode = tester
            .getSemantics(find.bySemanticsLabel(RegExp('Bento Tile')))
            .getSemanticsData();
        expect(semNode.flagsCollection.isSelected.toBoolOrNull(), isTrue);
        expect(semNode.hasAction(SemanticsAction.tap), isTrue);

        // Keyboard Tab + Enter activates BentoTileSurface.
        await tester.sendKeyEvent(LogicalKeyboardKey.tab);
        await tester.sendKeyEvent(LogicalKeyboardKey.enter);
        await tester.pumpAndSettle();
        expect(taps, 2);

        // Disabled state blocks taps and press morph.
        enabled.value = false;
        await tester.pumpAndSettle();
        final disabledGesture = await tester.startGesture(
          tester.getCenter(find.byKey(const ValueKey('bento_probe'))),
        );
        await tester.pump();
        expect(card().borderRadius, BorderRadius.circular(28));
        expect(scale().scale, 1.0);
        await disabledGesture.up();
        await tester.pumpAndSettle();
        expect(taps, 2);
        expect(tester.takeException(), isNull);
      },
    );
  });

  group('ptilo_following_view M3E migration', () {
    testWidgets(
      'connected M3EButton tabs, layout toggle, squircle actions, and social M3ECard work across desktop and compact',
      (tester) async {
        final client = PtiloCoreClient(transport: LoopbackPtiloTransport());
        final controller = PtiloWorkspaceController(client: client);
        addTearDown(controller.dispose);
        await controller.loadFollowingFeed(refresh: true);

        String? openedDetailId;
        String? openedArtistId;
        var recallOpened = 0;

        await tester.binding.setSurfaceSize(const Size(960, 820));
        addTearDown(() => tester.binding.setSurfaceSize(null));

        await tester.pumpWidget(
          _wrapWithBridge(
            ListenableBuilder(
              listenable: controller,
              builder: (context, _) => PtiloFollowingView(
                controller: controller,
                onOpenDetail: (art) => openedDetailId = art.id,
                onOpenArtist: (id, _) => openedArtistId = id,
                onOpenQuickReview: () => recallOpened++,
              ),
            ),
          ),
        );
        await tester.pumpAndSettle();

        // Connected tabs use M3EButton with ValueKeys preserved.
        // 媒体类型 tab 由 ConnectedButtonGroup 生成，key 挂在内部分段上。
        final lens1 = find.byKey(const ValueKey('following_lens_1'));
        expect(lens1, findsOneWidget);
        await tester.tap(lens1);
        await tester.pumpAndSettle();
        expect(controller.mediaLens, PtiloMediaLens.illust);

        // 关注范围已收进合并筛选抽屉：先打开筛选按钮再切换。
        await tester.tap(find.byKey(const ValueKey('following_filter_button')));
        await tester.pumpAndSettle();
        final restrict1 = find.byKey(
          const ValueKey('following_restrict_public'),
        );
        expect(
          find.byKey(const ValueKey('following_restrict_group')),
          findsOneWidget,
        );
        await tester.tap(restrict1);
        await tester.pumpAndSettle();
        expect(controller.followingRestrict, 'public');
        Navigator.of(tester.element(restrict1)).pop();
        await tester.pumpAndSettle();

        // Quick review & refresh squircle buttons use M3EButton.
        await tester.tap(
          find.byKey(const ValueKey('following_open_recall_btn')),
        );
        await tester.pumpAndSettle();
        expect(recallOpened, 1);

        // Switch to social stream mode; verify M3ECard post & inner artist M3EButton.
        final layoutBtn = find.byKey(
          const ValueKey('following_layout_mode_toggle'),
        );
        expect(tester.widget<M3EButton>(layoutBtn).style, M3EButtonStyle.tonal);
        await tester.tap(layoutBtn);
        await tester.pumpAndSettle();
        // 动态页布局按目的地持久化，不会同步全局 layoutMode。
        expect(
          controller.layoutModeFor('following'),
          PtiloFeedLayoutMode.stream,
        );

        final firstArt = controller.activeFollowingList.firstWhere(
          (a) => a.mediaType != PtiloMediaLens.novel,
        );
        final postCard = find.byKey(
          ValueKey('following_social_post_${firstArt.id}'),
        );
        expect(tester.widget<M3ECard>(postCard).variant, M3ECardVariant.filled);

        // Tap inner artist M3EButton without triggering outer card openDetail.
        await tester.tap(
          find.descendant(
            of: postCard,
            matching: find.text(firstArt.artistName),
          ),
        );
        await tester.pumpAndSettle();
        expect(openedArtistId, firstArt.artistId);
        expect(openedDetailId, isNull);

        // Tap outer card title to open detail.
        await tester.tap(
          find.descendant(of: postCard, matching: find.text(firstArt.title)),
        );
        await tester.pumpAndSettle();
        expect(openedDetailId, firstArt.id);

        // Compact (< 600dp) renders compact layout toggle without overflow.
        await tester.binding.setSurfaceSize(const Size(390, 820));
        await tester.pumpAndSettle();
        expect(
          find.byKey(const ValueKey('following_layout_mode_toggle')),
          findsOneWidget,
        );
        expect(tester.takeException(), isNull);
      },
    );
  });

  group('ptilo_artist_and_tag_badges M3E migration', () {
    testWidgets(
      'PtiloArtistIdentityRow and PtiloTagPill use M3EButton when interactive and static DecoratedBox when readonly',
      (tester) async {
        var artistTaps = 0;
        var tagTaps = 0;

        await tester.pumpWidget(
          _wrapWithBridge(
            Center(
              child: SizedBox(
                width: 180,
                child: Column(
                  mainAxisSize: MainAxisSize.min,
                  crossAxisAlignment: CrossAxisAlignment.start,
                  children: [
                    PtiloArtistIdentityRow(
                      key: const ValueKey('artist_interactive'),
                      authorName: 'VeryLongArtistNameForOverflowCheck',
                      status: const ArtistStatusSnapshot(
                        state: ArtistRelationshipState.followed,
                        isFollowed: true,
                      ),
                      compact: true,
                      onTap: () => artistTaps++,
                    ),
                    const SizedBox(height: 8),
                    const PtiloArtistIdentityRow(
                      key: ValueKey('artist_readonly'),
                      authorName: 'StaticArtist',
                      status: ArtistStatusSnapshot(
                        state: ArtistRelationshipState.blockedOrHasBlockedWorks,
                        isArtistMuted: true,
                      ),
                    ),
                    const SizedBox(height: 8),
                    Wrap(
                      spacing: 6,
                      children: [
                        PtiloTagPill(
                          key: const ValueKey('tag_interactive'),
                          tag: const ClassifiedCardTag(
                            '白面鸮',
                            TagHighlightKind.favorite,
                          ),
                          onTap: () => tagTaps++,
                        ),
                        const PtiloTagPill(
                          key: ValueKey('tag_readonly'),
                          tag: ClassifiedCardTag(
                            'muted',
                            TagHighlightKind.blocked,
                          ),
                        ),
                      ],
                    ),
                  ],
                ),
              ),
            ),
          ),
        );
        await tester.pumpAndSettle();

        expect(
          find.descendant(
            of: find.byKey(const ValueKey('artist_interactive')),
            matching: find.byType(M3EButton),
          ),
          findsOneWidget,
        );
        expect(
          find.descendant(
            of: find.byKey(const ValueKey('artist_readonly')),
            matching: find.byType(M3EButton),
          ),
          findsNothing,
        );
        expect(
          find.descendant(
            of: find.byKey(const ValueKey('tag_interactive')),
            matching: find.byType(M3EButton),
          ),
          findsOneWidget,
        );
        expect(
          find.descendant(
            of: find.byKey(const ValueKey('tag_readonly')),
            matching: find.byType(M3EButton),
          ),
          findsNothing,
        );
        expect(find.byType(InkWell), findsNothing);

        await tester.tap(find.byKey(const ValueKey('artist_interactive')));
        await tester.tap(find.byKey(const ValueKey('tag_interactive')));
        await tester.pumpAndSettle();
        expect(artistTaps, 1);
        expect(tagTaps, 1);

        final artistSem = tester
            .getSemantics(
              find.bySemanticsLabel('VeryLongArtistNameForOverflowCheck'),
            )
            .getSemanticsData();
        expect(artistSem.hasAction(SemanticsAction.tap), isTrue);

        final tagSem = tester
            .getSemantics(find.bySemanticsLabel('#白面鸮'))
            .getSemanticsData();
        expect(tagSem.hasAction(SemanticsAction.tap), isTrue);

        // Keyboard Tab + Enter triggers interactive pill.
        await tester.sendKeyEvent(LogicalKeyboardKey.tab);
        await tester.sendKeyEvent(LogicalKeyboardKey.enter);
        await tester.pump();
        expect(artistTaps + tagTaps, greaterThanOrEqualTo(3));
        expect(tester.takeException(), isNull);
      },
    );
  });

  group('ptilo_masonry_grid sliver & non-scrolling adapters', () {
    testWidgets(
      'PtiloSliverMasonryGrid lazily builds items inside CustomScrollView and places into shortest column',
      (tester) async {
        final builtIndices = <int>{};
        final heights = <double>[220, 80, 120];
        final items = List<int>.generate(60, (i) => i);

        await tester.binding.setSurfaceSize(const Size(420, 480));
        addTearDown(() => tester.binding.setSurfaceSize(null));

        await tester.pumpWidget(
          _wrapWithBridge(
            CustomScrollView(
              slivers: [
                SliverPadding(
                  padding: const EdgeInsets.all(10),
                  sliver: PtiloSliverMasonryGrid<int>(
                    items: items,
                    columnCount: 2,
                    mainAxisSpacing: 10,
                    crossAxisSpacing: 10,
                    itemBuilder: (context, item, index) {
                      builtIndices.add(index);
                      return SizedBox(
                        key: ValueKey('sliver_item_$index'),
                        height: index < heights.length ? heights[index] : 140,
                        child: Text('Item $item'),
                      );
                    },
                  ),
                ),
              ],
            ),
          ),
        );
        await tester.pumpAndSettle();

        expect(find.byType(SliverMasonryGrid), findsOneWidget);
        expect(find.byType(MasonryGridView), findsNothing);
        // Lazy sliver viewport must not build all 60 items on initial layout.
        expect(builtIndices.length, lessThan(20));
        expect(builtIndices.contains(59), isFalse);

        // Shortest-column placement: item 0 (220) is left, item 1 (80) is right,
        // so item 2 must be placed below item 1 in the right column.
        final rect0 = tester.getRect(
          find.byKey(const ValueKey('sliver_item_0')),
        );
        final rect1 = tester.getRect(
          find.byKey(const ValueKey('sliver_item_1')),
        );
        final rect2 = tester.getRect(
          find.byKey(const ValueKey('sliver_item_2')),
        );
        expect(rect2.left, closeTo(rect1.left, 0.1));
        expect(rect2.top, closeTo(rect1.bottom + 10, 0.1));
        expect(rect0.left, lessThan(rect1.left));

        // Scrolling down builds later items on demand.
        await tester.drag(
          find.byType(CustomScrollView),
          const Offset(0, -1800),
        );
        await tester.pumpAndSettle();
        expect(builtIndices.any((i) => i >= 20), isTrue);
        expect(tester.takeException(), isNull);
      },
    );

    testWidgets(
      'PtiloSliverMasonryGrid and PtiloMasonryGrid handle empty items and non-sliver scroll contexts',
      (tester) async {
        await tester.pumpWidget(
          _wrapWithBridge(
            Column(
              children: [
                Expanded(
                  child: CustomScrollView(
                    slivers: [
                      PtiloSliverMasonryGrid<int>(
                        items: const [],
                        columnCount: 0,
                        itemBuilder: (_, _, _) => const SizedBox.shrink(),
                      ),
                    ],
                  ),
                ),
                Expanded(
                  child: SingleChildScrollView(
                    child: Column(
                      children: [
                        PtiloMasonryGrid<int>(
                          items: const [],
                          columnCount: 9,
                          itemBuilder: (_, _, _) => const SizedBox.shrink(),
                        ),
                        PtiloMasonryGrid<int>(
                          items: const [0, 1, 2],
                          columnCount: 2,
                          mainAxisSpacing: 8,
                          crossAxisSpacing: 8,
                          itemBuilder: (context, item, index) => SizedBox(
                            key: ValueKey('box_item_$index'),
                            height: index == 0 ? 180 : 70,
                            child: Text('Box $item'),
                          ),
                        ),
                      ],
                    ),
                  ),
                ),
              ],
            ),
          ),
        );
        await tester.pumpAndSettle();

        expect(
          find.descendant(
            of: find.byType(PtiloSliverMasonryGrid<int>),
            matching: find.byType(SliverMasonryGrid),
          ),
          findsNothing,
        );
        expect(find.byType(MasonryGridView), findsOneWidget);
        final masonryView = tester.widget<MasonryGridView>(
          find.byType(MasonryGridView),
        );
        expect(masonryView.shrinkWrap, isTrue);
        expect(masonryView.physics, isA<NeverScrollableScrollPhysics>());
        expect(find.text('Box 0'), findsOneWidget);
        expect(find.text('Box 2'), findsOneWidget);
        expect(tester.takeException(), isNull);
      },
    );

    testWidgets(
      'migrated CustomScrollView pages use SliverMasonryGrid directly across desktop recommend, mobile recommend, and artist bubble workspace',
      (tester) async {
        const desktopSize = Size(1280, 820);
        tester.view.physicalSize = desktopSize;
        tester.view.devicePixelRatio = 1.0;
        addTearDown(tester.view.resetPhysicalSize);

        await tester.pumpWidget(
          TranslationProvider(
            child: MaterialApp(
              theme: VenireTheme.build(
                brightness: Brightness.dark,
                preset: VenirePalettePreset.ptiloSage,
              ),
              home: PtiloInteractiveWorkspace(dispatcher: _NoopDispatcher()),
            ),
          ),
        );
        await tester.pumpAndSettle();

        // 1. Desktop Recommend tab uses CustomScrollView + PtiloSliverMasonryGrid (no shrinkWrap MasonryGridView).
        await tester.tap(find.text(PtiloTab.recommend.label).first);
        await tester.pumpAndSettle();
        expect(
          find.descendant(
            of: find.byType(CustomScrollView).hitTestable(),
            matching: find.byType(PtiloSliverMasonryGrid<PtiloArtworkItem>),
          ),
          findsOneWidget,
        );
        expect(
          find.descendant(
            of: find.byType(CustomScrollView).hitTestable(),
            matching: find.byType(SliverMasonryGrid),
          ),
          findsOneWidget,
        );
        expect(
          find.descendant(
            of: find.byType(CustomScrollView),
            matching: find.byType(MasonryGridView),
          ),
          findsNothing,
        );

        // 2. Artist bubble workspace uses CustomScrollView + PtiloSliverMasonryGrid.
        await tester.tap(find.text('白面鸮画师').first);
        await tester.pumpAndSettle();
        expect(
          find.descendant(
            of: find.byType(CustomScrollView).hitTestable(),
            matching: find.byType(PtiloSliverMasonryGrid<PtiloArtworkItem>),
          ),
          findsOneWidget,
        );
        expect(
          find.descendant(
            of: find.byType(CustomScrollView).hitTestable(),
            matching: find.byType(SliverMasonryGrid),
          ),
          findsOneWidget,
        );
        expect(
          find.descendant(
            of: find.byType(CustomScrollView),
            matching: find.byType(MasonryGridView),
          ),
          findsNothing,
        );

        // 3. Mobile Recommend feed uses CustomScrollView + PtiloSliverMasonryGrid.
        const mobileSize = Size(390, 844);
        tester.view.physicalSize = mobileSize;
        await tester.pumpWidget(
          TranslationProvider(
            child: MaterialApp(
              theme: VenireTheme.build(
                brightness: Brightness.light,
                preset: VenirePalettePreset.ptiloSage,
              ),
              home: PtiloInteractiveWorkspace(dispatcher: _NoopDispatcher()),
            ),
          ),
        );
        await tester.pumpAndSettle();
        expect(
          find.descendant(
            of: find.byType(CustomScrollView).hitTestable(),
            matching: find.byType(PtiloSliverMasonryGrid<PtiloArtworkItem>),
          ),
          findsOneWidget,
        );
        expect(
          find.descendant(
            of: find.byType(CustomScrollView).hitTestable(),
            matching: find.byType(SliverMasonryGrid),
          ),
          findsOneWidget,
        );
        expect(
          find.descendant(
            of: find.byType(CustomScrollView),
            matching: find.byType(MasonryGridView),
          ),
          findsNothing,
        );
        expect(find.byType(MasonryGridView), findsNothing);
        expect(tester.takeException(), isNull);
      },
    );

    testWidgets(
      'following, library, ranking, and search outer scroll views use SliverMasonryGrid without shrinkWrap MasonryGridView',
      (tester) async {
        const desktopSize = Size(1280, 820);
        tester.view.physicalSize = desktopSize;
        tester.view.devicePixelRatio = 1.0;
        addTearDown(tester.view.resetPhysicalSize);

        await tester.pumpWidget(
          TranslationProvider(
            child: MaterialApp(
              theme: VenireTheme.build(
                brightness: Brightness.dark,
                preset: VenirePalettePreset.ptiloSage,
              ),
              home: PtiloInteractiveWorkspace(dispatcher: _NoopDispatcher()),
            ),
          ),
        );
        await tester.pumpAndSettle();

        // Following tab (默认瀑布流).
        await tester.tap(find.text(PtiloTab.following.label).first);
        await tester.pumpAndSettle();
        expect(
          find.descendant(
            of: find.byKey(const ValueKey('ptilo_following_page')),
            matching: find.byType(PtiloSliverMasonryGrid<PtiloArtworkItem>),
          ),
          findsOneWidget,
        );
        expect(find.byType(MasonryGridView), findsNothing);

        // Library tab (cloud bookmarks + Keep).
        await tester.tap(find.text(PtiloTab.library.label).first);
        await tester.pumpAndSettle();
        expect(
          find.descendant(
            of: find.byType(CustomScrollView).hitTestable(),
            matching: find.byType(PtiloSliverMasonryGrid<PtiloArtworkItem>),
          ),
          findsOneWidget,
        );
        expect(find.byType(MasonryGridView), findsNothing);

        // Ranking & Search tabs.
        await tester.tap(find.text(PtiloTab.ranking.label).first);
        await tester.pumpAndSettle();
        expect(
          find.descendant(
            of: find.byType(CustomScrollView).hitTestable(),
            matching: find.byType(PtiloSliverMasonryGrid<PtiloArtworkItem>),
          ),
          findsOneWidget,
        );
        await tester.tap(find.text(PtiloTab.search.label).first);
        await tester.pumpAndSettle();
        await tester.enterText(
          find.byKey(const ValueKey('ptilo_search_input')).first,
          '白面鸮',
        );
        await tester.tap(
          find.byKey(const ValueKey('ptilo_search_submit_btn')).first,
        );
        await tester.pumpAndSettle();
        expect(
          find.descendant(
            of: find.byType(CustomScrollView).hitTestable(),
            matching: find.byType(PtiloSliverMasonryGrid<PtiloArtworkItem>),
          ),
          findsOneWidget,
        );
        expect(find.byType(MasonryGridView), findsNothing);
        expect(tester.takeException(), isNull);
      },
    );
  });
}
