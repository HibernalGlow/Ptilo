import 'dart:io';

import 'package:flutter/material.dart';
import 'package:flutter/services.dart';
import 'package:flutter_test/flutter_test.dart';
import 'package:ptilo_flutter/i18n/strings.g.dart';
import 'package:ptilo_flutter/features/detail/ptilo_artist_and_tag_badges.dart';
import 'package:ptilo_flutter/features/detail/ptilo_detail_and_workspace_views.dart';
import 'package:ptilo_flutter/features/detail/ptilo_detail_bento_cards.dart';
import 'package:ptilo_flutter/features/detail/ptilo_detail_illust_modes.dart';
import 'package:ptilo_flutter/features/detail/ptilo_detail_live_host.dart';
import 'package:ptilo_flutter/features/detail/ptilo_detail_novel_inspector.dart';
import 'package:ptilo_flutter/features/detail/ptilo_detail_presentation.dart';
import 'package:ptilo_flutter/features/dialogs/ptilo_extra_pages_and_panes.dart'
    show PtiloStackReviewPlaygroundPane;
import 'package:ptilo_flutter/features/quick_review/ptilo_quick_review_page.dart';
import 'package:ptilo_flutter/workspace/ptilo_workspace_controller.dart';
import 'package:ptilo_bridge/ptilo_bridge.dart';
import 'package:venire_design_system/venire_design_system.dart';
import 'package:venire_quick_review/venire_quick_review.dart';
import 'package:venire_shell_ui/venire_shell_ui.dart';
import 'package:venire_workspace_bubbles/venire_workspace_bubbles.dart';

const _goldenFontFamily = 'VenireGoldenCJK';
bool _fontsLoaded = false;

Future<void> _ensureFonts() async {
  if (_fontsLoaded) return;
  _fontsLoaded = true;
  final cjkFile = File('/System/Library/Fonts/Hiragino Sans GB.ttc');
  if (cjkFile.existsSync()) {
    final loader = FontLoader(_goldenFontFamily);
    final bytes = await cjkFile.readAsBytes();
    loader.addFont(Future.value(ByteData.sublistView(bytes)));
    await loader.load();
  }
  final iconsFile = File(
    '/Users/glow/.local/share/mise/installs/flutter/3.50.0/bin/cache/artifacts/material_fonts/MaterialIcons-Regular.otf',
  );
  if (iconsFile.existsSync()) {
    final iconLoader = FontLoader('MaterialIcons');
    final bytes = await iconsFile.readAsBytes();
    iconLoader.addFont(Future.value(ByteData.sublistView(bytes)));
    await iconLoader.load();
  }
}

final _portraitIllust = const PtiloArtworkItem(
  id: '101',
  title: '夏きあちゃん・海风中的白色草帽',
  translatedTitle: '夏きあちゃん・海风中的白色草帽',
  artistId: 'artist:maki',
  artistName: '街子まき',
  translatedArtistName: '街子まき',
  width: 1000,
  height: 1480,
  pageCount: 3,
  bookmarkCount: 2400,
  totalViews: 9800,
  tags: ['萍亚', '女の子', '水着', '海边', '青髪'],
  caption: '使用平板绘制的水彩风格海边日常练习，欢迎收藏与评论交流。',
  topColor: Color(0xFFAAD7D3),
  bottomColor: Color(0xFF7FAEA9),
  artistStatus: ArtistStatusSnapshot(
    state: ArtistRelationshipState.followed,
    isFollowed: true,
  ),
);

final _landscapeIllust = const PtiloArtworkItem(
  id: '103',
  title: 'たまご寿司と朝ごはん',
  translatedTitle: 'たまご寿司と朝ごはん',
  artistId: 'artist:chai',
  artistName: 'チャイ',
  translatedArtistName: 'チャイ',
  width: 1400,
  height: 950,
  pageCount: 1,
  bookmarkCount: 940,
  totalViews: 3400,
  tags: ['オリジナル', '食べ物', '日常'],
  caption: '清晨的玉子寿司与温暖阳光。',
  topColor: Color(0xFFCDE9A3),
  bottomColor: Color(0xFF9EBC78),
  artistStatus: ArtistStatusSnapshot(
    state: ArtistRelationshipState.followed,
    isFollowed: true,
  ),
);

final _ultrawideIllust = const PtiloArtworkItem(
  id: '199',
  title: '超宽全景 · 夕阳海岸线',
  translatedTitle: '超宽全景 · 夕阳海岸线',
  artistId: 'artist:chai',
  artistName: 'チャイ',
  translatedArtistName: 'チャイ',
  width: 2400,
  height: 900,
  pageCount: 3,
  bookmarkCount: 940,
  totalViews: 3400,
  tags: ['萍亚', '女の子', '水着', '海边', '青髪'],
  caption: '使用平板绘制的水彩风格海边日常练习，欢迎收藏与评论交流。',
  topColor: Color(0xFFDDE5D2),
  bottomColor: Color(0xFFB5C4A5),
  artistStatus: ArtistStatusSnapshot(
    state: ArtistRelationshipState.followed,
    isFollowed: true,
  ),
);

final _sampleNovel = const PtiloArtworkItem(
  id: '301',
  title: '雨夜灯塔下的告别信',
  translatedTitle: '雨夜灯塔下的告别信',
  artistId: 'artist:maki',
  artistName: '街子まき',
  translatedArtistName: '街子まき',
  width: 900,
  height: 1200,
  pageCount: 1,
  bookmarkCount: 540,
  tags: ['オリジナル', '恋愛', '短編'],
  seriesTitle: '海岸物语',
  caption: '傍晚六点的防波堤，风声穿过旧灯塔。',
  mediaType: PtiloMediaLens.novel,
  topColor: Color(0xFFBFE9EE),
  bottomColor: Color(0xFF8CC4CC),
  artistStatus: ArtistStatusSnapshot(
    state: ArtistRelationshipState.followed,
    isFollowed: true,
  ),
);

final _sampleComments = const [
  PtiloIllustComment(
    id: 1,
    userId: 201,
    userName: '汐月',
    date: '2026-11-24',
    comment: '海面的光影和风吹动裙摆的质感太通透了！',
  ),
  PtiloIllustComment(
    id: 2,
    userId: 202,
    userName: '澄川',
    date: '2026-11-24',
    comment: '色彩好舒服，收藏支持老师！',
  ),
];

Widget _sampleFeedBackdrop(BuildContext context) {
  final scheme = Theme.of(context).colorScheme;
  return Container(
    color: scheme.surface,
    padding: const EdgeInsets.all(14),
    child: Column(
      crossAxisAlignment: CrossAxisAlignment.stretch,
      children: [
        Row(
          children: [
            Expanded(
              child: Container(
                height: 36,
                decoration: BoxDecoration(
                  color: scheme.primaryContainer,
                  borderRadius: BorderRadius.circular(999),
                ),
                alignment: Alignment.center,
                child: Row(
                  mainAxisSize: MainAxisSize.min,
                  children: [
                    Icon(
                      Icons.auto_awesome_rounded,
                      size: 14,
                      color: scheme.onPrimaryContainer,
                    ),
                    const SizedBox(width: 4),
                    Text(
                      '推荐内容',
                      style: TextStyle(
                        color: scheme.onPrimaryContainer,
                        fontWeight: FontWeight.w700,
                        fontSize: 12,
                      ),
                    ),
                  ],
                ),
              ),
            ),
            const SizedBox(width: 8),
            Expanded(
              child: Container(
                height: 36,
                decoration: BoxDecoration(
                  color: scheme.surfaceContainerHigh,
                  borderRadius: BorderRadius.circular(999),
                ),
                alignment: Alignment.center,
                child: Text(
                  '热门标签',
                  style: TextStyle(
                    color: scheme.onSurfaceVariant,
                    fontWeight: FontWeight.w600,
                    fontSize: 12,
                  ),
                ),
              ),
            ),
          ],
        ),
        const SizedBox(height: 12),
        Expanded(
          child: GridView.builder(
            physics: const NeverScrollableScrollPhysics(),
            gridDelegate: const SliverGridDelegateWithFixedCrossAxisCount(
              crossAxisCount: 3,
              mainAxisSpacing: 10,
              crossAxisSpacing: 10,
              childAspectRatio: 0.78,
            ),
            itemCount: 6,
            itemBuilder: (context, idx) => Container(
              decoration: BoxDecoration(
                color: idx.isEven
                    ? const Color(0xFFBFE9EE)
                    : const Color(0xFFCDE9A3),
                borderRadius: BorderRadius.circular(18),
              ),
            ),
          ),
        ),
      ],
    ),
  );
}

Widget _wrapDetailTest({
  required Size viewport,
  required Widget child,
  Brightness brightness = Brightness.light,
}) {
  final base = VenireTheme.build(
    brightness: brightness,
    preset: VenirePalettePreset.ptiloSage,
  );
  final themed = base.copyWith(
    textTheme: base.textTheme.apply(fontFamily: _goldenFontFamily),
    primaryTextTheme: base.primaryTextTheme.apply(
      fontFamily: _goldenFontFamily,
    ),
  );
  return TranslationProvider(
    child: MediaQuery(
      data: MediaQueryData(size: viewport),
      child: VenireViewportScope(
        width: viewport.width,
        viewportClass: viewport.width < 600
            ? VenireViewportClass.compact
            : VenireViewportClass.expanded,
        inSwimlane: false,
        child: MaterialApp(
          debugShowCheckedModeBanner: false,
          theme: themed,
          home: Scaffold(
            body: VenireExpressiveThemeBridge(
              child: DefaultTextStyle.merge(
                style: const TextStyle(fontFamily: _goldenFontFamily),
                child: child,
              ),
            ),
          ),
        ),
      ),
    ),
  );
}

void main() {
  setUpAll(() async {
    LocaleSettings.setLocale(AppLocale.zhCn);
    await _ensureFonts();
  });

  testWidgets('详情形态、回顾状态与画师工作区横竖屏截图矩阵', (tester) async {
    const illustOnly = bool.fromEnvironment('PTILO_ILLUST_GOLDENS_ONLY');
    const sliceRoot =
        '../../../../docs/parity/screenshots/detail_readers_slice';
    const desktopSize = Size(1280, 840);
    const mobileSize = Size(400, 890);

    final controller = PtiloWorkspaceController();
    addTearDown(controller.dispose);
    addTearDown(tester.view.resetPhysicalSize);
    addTearDown(tester.view.resetDevicePixelRatio);

    final booruItem = const PtiloArtworkItem(
      id: '8842331',
      title: '海边少女与白色草帽',
      translatedTitle: '海边少女与白色草帽',
      artistId: 'booru:danbooru:maki',
      artistName: '街子まき',
      translatedArtistName: '街子まき',
      width: 800,
      height: 1200,
      pageCount: 2,
      bookmarkCount: 1420,
      totalViews: 2840,
      tags: ['街子まき', '女の子', '麦わら帽子', '海'],
      caption: '正在加载相关推荐...',
      sourceId: 'danbooru',
      topColor: Color(0xFFDDE5D2),
      bottomColor: Color(0xFFAAD7D3),
      artistStatus: ArtistStatusSnapshot(
        state: ArtistRelationshipState.neutral,
      ),
    );
    const booruMeta = PtiloBooruExtensionMeta(
      sourceDisplayName: 'Danbooru',
      nativeId: '8842331',
      ratingLabel: '全年龄',
      score: 2840,
      sourceUrl: 'https://www.pixiv.net/artworks/101',
      parentId: '8842000',
      hasChildren: true,
      pools: [
        PtiloBooruPool(id: '1', name: '夏日海滨精选', postCount: 42),
        PtiloBooruPool(id: '2', name: '透明感风景合集', postCount: 128),
      ],
      notes: [
        PtiloBooruNote(id: 'n1', body: '海風の音が聞こえる'),
        PtiloBooruNote(id: 'n2', body: '夏の朝、白い帽子'),
      ],
    );

    Future<void> capturePaths({
      required Size size,
      required List<String> paths,
      required Widget child,
      Brightness brightness = Brightness.light,
      bool settle = true,
      Future<void> Function()? verifyState,
    }) async {
      tester.view.physicalSize = size;
      tester.view.devicePixelRatio = 1.0;
      await tester.pumpWidget(
        _wrapDetailTest(viewport: size, brightness: brightness, child: child),
      );
      if (settle) {
        await tester.pumpAndSettle();
      } else {
        for (var i = 0; i < 8; i++) {
          await tester.pump(const Duration(milliseconds: 80));
        }
      }
      await verifyState?.call();
      for (final p in paths) {
        await expectLater(find.byType(MaterialApp), matchesGoldenFile(p));
      }
    }

    Widget illustHost({
      required PtiloDetailPlacement placement,
      required PtiloArtworkItem artwork,
      required bool isPhone,
      bool standalone = false,
      PtiloBooruExtensionMeta? booru,
    }) => Builder(
      builder: (context) {
        final pane = PtiloIllustInspectorPane(
          artwork: artwork,
          controller: controller,
          presentationStyle: placement.presentationStyle,
          sidebarSide: placement.sidebarSide,
          sidebarPinned: placement.isPinned,
          isPhone: isPhone,
          onChangeStyle: (_, _) {},
          onTogglePinned: () {},
          onClose: () {},
          onOpenArtwork: (_) {},
          onOpenArtist: () {},
          onOpenTagSearch: (_) {},
          onOpenReader: (_) {},
          commentsOverride: _sampleComments,
          booruMetaOverride: booru,
        );
        if (standalone) return pane;
        return PtiloDetailOverlayHost(
          placement: placement,
          isPhone: isPhone,
          sidebarWidth: 420,
          onClose: () {},
          background: _sampleFeedBackdrop(context),
          detail: pane,
        );
      },
    );

    Widget novelHost({
      required PtiloDetailPlacement placement,
      required bool isPhone,
      bool standalone = false,
    }) => Builder(
      builder: (context) {
        final pane = PtiloNovelInspectorPane(
          novel: _sampleNovel,
          controller: controller,
          presentationStyle: placement.presentationStyle,
          sidebarSide: placement.sidebarSide,
          isPhone: isPhone,
          onChangeStyle: (_, _) {},
          onStartReading: () {},
          onOpenArtist: () {},
          onTapTag: (_) {},
          onToggleBookmark: () {},
          onClose: () {},
        );
        if (standalone) return pane;
        return PtiloDetailOverlayHost(
          placement: placement,
          isPhone: isPhone,
          sidebarWidth: 420,
          onClose: () {},
          background: _sampleFeedBackdrop(context),
          detail: pane,
        );
      },
    );

    // ── 详情形态 + 基础态 46/47/48（同时写入 goldens/detail_modes 与 detail_readers_slice）──
    final illustDesktopCases = [
      (
        name: '46a_inspector_illust_side_right_docked.png',
        placement: PtiloDetailPlacement.dockedRight,
        artwork: _portraitIllust,
      ),
      (
        name: '46b_inspector_illust_side_left_docked.png',
        placement: PtiloDetailPlacement.dockedLeft,
        artwork: _portraitIllust,
      ),
      (
        name: '46c_inspector_illust_side_floating_right.png',
        placement: PtiloDetailPlacement.floatingRight,
        artwork: _portraitIllust,
      ),
      (
        name: '46d_inspector_illust_side_floating_left.png',
        placement: PtiloDetailPlacement.floatingLeft,
        artwork: _portraitIllust,
      ),
      (
        name: '47a_inspector_illust_floating_portrait.png',
        placement: PtiloDetailPlacement.center,
        artwork: _portraitIllust,
      ),
      (
        name: '47b_inspector_illust_floating_landscape.png',
        placement: PtiloDetailPlacement.center,
        artwork: _landscapeIllust,
      ),
      (
        name: '47c_inspector_illust_floating_ultrawide.png',
        placement: PtiloDetailPlacement.center,
        artwork: _ultrawideIllust,
      ),
      (
        name: '47d_inspector_illust_dome_sheet.png',
        placement: PtiloDetailPlacement.dome,
        artwork: _portraitIllust,
      ),
    ];
    for (final cCase in illustDesktopCases) {
      await capturePaths(
        size: desktopSize,
        paths: [
          'goldens/detail_modes/desktop/${cCase.name}',
          '$sliceRoot/venire_desktop_${cCase.name}',
        ],
        child: illustHost(
          placement: cCase.placement,
          artwork: cCase.artwork,
          isPhone: false,
        ),
      );
    }

    if (!illustOnly) {
      await capturePaths(
        size: desktopSize,
        paths: [
          'goldens/detail_modes/desktop/48a_inspector_novel_floating.png',
          '$sliceRoot/venire_desktop_48a_inspector_novel_floating.png',
        ],
        child: novelHost(
          placement: PtiloDetailPlacement.center,
          isPhone: false,
        ),
      );
      await capturePaths(
        size: desktopSize,
        paths: [
          'goldens/detail_modes/desktop/48b_inspector_novel_dome.png',
          '$sliceRoot/venire_desktop_48b_inspector_novel_dome.png',
        ],
        child: novelHost(placement: PtiloDetailPlacement.dome, isPhone: false),
      );
    }

    final illustMobileCases = [
      (
        name: '47a_inspector_illust_floating_portrait.png',
        placement: PtiloDetailPlacement.center,
        artwork: _portraitIllust,
      ),
      (
        name: '47b_inspector_illust_floating_landscape.png',
        placement: PtiloDetailPlacement.center,
        artwork: _landscapeIllust,
      ),
      (
        name: '47c_inspector_illust_floating_ultrawide.png',
        placement: PtiloDetailPlacement.center,
        artwork: _ultrawideIllust,
      ),
      (
        name: '47d_inspector_illust_dome_sheet.png',
        placement: PtiloDetailPlacement.dome,
        artwork: _portraitIllust,
      ),
    ];
    for (final cCase in illustMobileCases) {
      await capturePaths(
        size: mobileSize,
        paths: [
          'goldens/detail_modes/mobile/${cCase.name}',
          '$sliceRoot/venire_mobile_${cCase.name}',
        ],
        child: illustHost(
          placement: cCase.placement,
          artwork: cCase.artwork,
          isPhone: true,
        ),
      );
    }

    if (!illustOnly) {
      await capturePaths(
        size: mobileSize,
        paths: [
          'goldens/detail_modes/mobile/48a_inspector_novel_floating.png',
          '$sliceRoot/venire_mobile_48a_inspector_novel_floating.png',
        ],
        child: novelHost(placement: PtiloDetailPlacement.center, isPhone: true),
      );
      await capturePaths(
        size: mobileSize,
        paths: [
          'goldens/detail_modes/mobile/48b_inspector_novel_dome.png',
          '$sliceRoot/venire_mobile_48b_inspector_novel_dome.png',
        ],
        child: novelHost(placement: PtiloDetailPlacement.dome, isPhone: true),
      );
    }

    // The CMP 46/47/48 base panes are standalone, not aliases for overlays.
    for (final vp in const [
      (tag: 'desktop', size: desktopSize, isPhone: false),
      (tag: 'mobile', size: mobileSize, isPhone: true),
    ]) {
      for (final scene in const [
        (
          name: '46_inspector_illust_side',
          placement: PtiloDetailPlacement.dockedRight,
        ),
        (
          name: '47_inspector_illust_floating',
          placement: PtiloDetailPlacement.center,
        ),
      ]) {
        await capturePaths(
          size: vp.size,
          paths: ['$sliceRoot/venire_${vp.tag}_${scene.name}.png'],
          child: illustHost(
            placement: scene.placement,
            artwork: _portraitIllust,
            isPhone: vp.isPhone,
            standalone: true,
          ),
          verifyState: () async {
            final pane = tester.widget<PtiloIllustInspectorPane>(
              find.byType(PtiloIllustInspectorPane),
            );
            expect(pane.presentationStyle, scene.placement.presentationStyle);
            expect(find.byType(PtiloDetailOverlayHost), findsNothing);
          },
        );
      }
      if (illustOnly) continue;
      await capturePaths(
        size: vp.size,
        paths: ['$sliceRoot/venire_${vp.tag}_48_inspector_novel.png'],
        child: novelHost(
          placement: PtiloDetailPlacement.dockedRight,
          isPhone: vp.isPhone,
          standalone: true,
        ),
        verifyState: () async {
          expect(find.byType(PtiloNovelInspectorPane), findsOneWidget);
          expect(find.byType(PtiloDetailOverlayHost), findsNothing);
        },
      );
    }

    if (illustOnly) return;

    // Check the live page states first. The CMP 21 capture is the lab pane.
    final stackEngine = find.byKey(const ValueKey('ptilo_stack_review_engine'));
    final reviewFeed = find.byKey(const ValueKey('quick_review_feed'));
    final reviewWorks = PtiloWorkspaceController.catalog;
    for (final vp in const [
      (tag: 'desktop', size: desktopSize),
      (tag: 'mobile', size: mobileSize),
    ]) {
      final review = QuickReviewController();
      addTearDown(review.dispose);
      final page = PtiloQuickReviewPage(
        key: ValueKey(vp.tag),
        artworks: reviewWorks,
        controller: review,
        currentIndex: 0,
        onAdvanceIndex: (_) {},
        client: controller.client,
      );
      final startButton = find.widgetWithText(
        FilledButton,
        t.ptilo.start_review,
      );
      await capturePaths(
        size: vp.size,
        paths: ['$sliceRoot/venire_${vp.tag}_19_quick_review_start.png'],
        child: page,
        settle: false,
        verifyState: () async {
          // The production page auto-starts when sources are already present.
          review.endBatch();
          await tester.pump();
          expect(review.currentBatch, isNull);
          expect(startButton, findsOneWidget);
          expect(reviewFeed, findsNothing);
        },
      );
      await capturePaths(
        size: vp.size,
        paths: ['$sliceRoot/venire_${vp.tag}_20_quick_review_grid.png'],
        child: page,
        settle: false,
        verifyState: () async {
          await tester.tap(startButton);
          await tester.pumpAndSettle();
          expect(review.currentBatch!.workIds, isNotEmpty);
          expect(reviewFeed, findsOneWidget);
          expect(stackEngine, findsNothing);
        },
      );
      await capturePaths(
        size: vp.size,
        paths: ['$sliceRoot/venire_${vp.tag}_21_quick_review_stack.png'],
        child: page,
        settle: false,
        verifyState: () async {
          final batchId = review.currentBatch!.id;
          review.setUseStackMode(true);
          await tester.pumpAndSettle();
          expect(review.currentBatch!.id, batchId);
          expect(stackEngine, findsOneWidget);
          expect(find.text(t.ptilo.stack_state), findsOneWidget);
        },
      );

      await capturePaths(
        size: vp.size,
        paths: ['$sliceRoot/venire_${vp.tag}_21_quick_review_stack_lab.png'],
        child: const SingleChildScrollView(
          child: PtiloStackReviewPlaygroundPane(),
        ),
        verifyState: () async {
          expect(
            find.byKey(const ValueKey('stack_review_playground_pane')),
            findsOneWidget,
          );
          expect(stackEngine, findsNothing);
        },
      );
    }

    // ── 49 画师气泡工作区 & 75 Booru 画师工作区 ──
    final wsCtrl = PtiloWorkspaceController();
    addTearDown(wsCtrl.dispose);
    wsCtrl.artistIllustsCache['artist:maki'] = [
      _portraitIllust,
      _landscapeIllust,
      ...PtiloWorkspaceController.catalog.take(2),
    ];
    wsCtrl.bubbles.openOrFocus(
      const WorkspaceBubbleItem(
        workspaceId: 'artist:maki',
        displayTitle: '街子まき',
        kind: WorkspaceBubbleKind.artist,
        itemCount: 128,
      ),
    );
    wsCtrl.bubbles.openLocalDetail('artist:maki', _portraitIllust.id);

    for (final vp in const [
      (tag: 'desktop', size: desktopSize),
      (tag: 'mobile', size: mobileSize),
    ]) {
      await capturePaths(
        size: vp.size,
        paths: ['$sliceRoot/venire_${vp.tag}_49_workspace_artist.png'],
        settle: false,
        verifyState: () async {
          final localDetail = tester.widget<PtiloLiveDetailHost>(
            find.byType(PtiloLiveDetailHost),
          );
          expect(localDetail.artwork.id, _portraitIllust.id);
        },
        child: PtiloBubbleWorkspaceHost(
          controller: wsCtrl,
          onOpenDetail: (_) {},
        ),
      );
    }

    const booruWorkspaceId = 'booru:danbooru:maki';
    const secondBooruItem = PtiloArtworkItem(
      id: '8842332',
      title: '雨夜霓虹站台',
      translatedTitle: '雨夜霓虹站台',
      artistId: booruWorkspaceId,
      artistName: '街子まき',
      translatedArtistName: '街子まき',
      width: 800,
      height: 1200,
      pageCount: 1,
      bookmarkCount: 960,
      tags: ['街子まき', '雨夜'],
      topColor: Color(0xFFC6CEDF),
      bottomColor: Color(0xFFACB5D8),
      artistStatus: ArtistStatusSnapshot(
        state: ArtistRelationshipState.neutral,
      ),
      sourceId: 'danbooru',
    );
    wsCtrl.artistIllustsCache[booruWorkspaceId] = [booruItem, secondBooruItem];
    wsCtrl.bubbles.openOrFocus(
      const WorkspaceBubbleItem(
        workspaceId: booruWorkspaceId,
        displayTitle: '街子まき',
        kind: WorkspaceBubbleKind.artist,
        itemCount: 2,
      ),
    );
    wsCtrl.bubbles.openLocalDetail(booruWorkspaceId, secondBooruItem.id);
    wsCtrl.bubbles.openLocalDetail(booruWorkspaceId, booruItem.id);

    for (final vp in const [
      (tag: 'desktop', size: desktopSize),
      (tag: 'mobile', size: mobileSize),
    ]) {
      await capturePaths(
        size: vp.size,
        paths: ['$sliceRoot/venire_${vp.tag}_75_booru_artist_workspace.png'],
        settle: false,
        verifyState: () async {
          final localDetail = tester.widget<PtiloLiveDetailHost>(
            find.byType(PtiloLiveDetailHost),
          );
          expect(localDetail.artwork.id, booruItem.id);
          final workspaceChrome = find.byKey(
            const ValueKey('ptilo_artist_workspace_local_details'),
          );
          expect(
            workspaceChrome,
            vp.tag == 'mobile' ? findsOneWidget : findsNothing,
          );
          if (vp.tag == 'mobile') {
            final selectedWork = tester.widget<ChoiceChip>(
              find.byKey(
                ValueKey('ptilo_artist_workspace_work_${booruItem.id}'),
              ),
            );
            expect(selectedWork.selected, isTrue);
          }
        },
        child: ListenableBuilder(
          listenable: wsCtrl.bubbles,
          builder: (context, _) => PtiloBubbleWorkspaceHost(
            controller: wsCtrl,
            onOpenDetail: (_) {},
          ),
        ),
      );
      if (vp.tag == 'mobile') {
        await tester.tap(
          find.byKey(
            ValueKey('ptilo_artist_workspace_work_${secondBooruItem.id}'),
          ),
        );
        await tester.pumpAndSettle();
        final inspector = find.byType(PtiloLiveDetailHost);
        expect(
          tester.widget<PtiloLiveDetailHost>(inspector).artwork.id,
          secondBooruItem.id,
        );
        await tester.tap(
          find.descendant(
            of: find.byKey(
              const ValueKey('ptilo_artist_workspace_local_details'),
            ),
            matching: find.byTooltip(t.ptilo.back_one_level),
          ),
        );
        await tester.pumpAndSettle();
        expect(
          tester.widget<PtiloLiveDetailHost>(inspector).artwork.id,
          booruItem.id,
        );
      }
    }

    // ── 71 详情扩展槽位 & 74 Booru 详情面板 ──
    for (final vp in const [
      (tag: 'desktop', size: desktopSize, isPhone: false),
      (tag: 'mobile', size: mobileSize, isPhone: true),
    ]) {
      await capturePaths(
        size: vp.size,
        paths: ['$sliceRoot/venire_${vp.tag}_71_detail_extension_slots.png'],
        child: Padding(
          padding: const EdgeInsets.all(16),
          child: Align(
            alignment: Alignment.topCenter,
            child: PtiloDetailExtensionSlotsCard(
              artwork: booruItem,
              booruMeta: booruMeta,
              onOpenPixivOrigin: (_) {},
              onSearchPoolTag: (_) {},
            ),
          ),
        ),
      );
      await capturePaths(
        size: vp.size,
        paths: ['$sliceRoot/venire_${vp.tag}_74_booru_detail_inspector.png'],
        child: illustHost(
          placement: vp.isPhone
              ? PtiloDetailPlacement.center
              : PtiloDetailPlacement.dockedRight,
          artwork: booruItem,
          isPhone: vp.isPhone,
          booru: booruMeta,
        ),
      );
    }
  }, tags: const ['golden']);
}
