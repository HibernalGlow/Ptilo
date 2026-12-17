import 'dart:io';
import 'dart:ui' as ui;

import 'package:flutter/material.dart';
import 'package:flutter/rendering.dart';
import 'package:flutter/services.dart';
import 'package:flutter_test/flutter_test.dart';
import 'package:ptilo_bridge/ptilo_bridge.dart';
import 'package:venire_bento_detail/venire_bento_detail.dart';
import 'package:venire_design_system/venire_design_system.dart';

import 'package:ptilo_flutter/core/ptilo_workspace_models.dart';
import 'package:ptilo_flutter/features/detail/ptilo_artist_and_tag_badges.dart';
import 'package:ptilo_flutter/features/discover/ptilo_social_feed_layout.dart';
import 'package:ptilo_flutter/features/settings/ptilo_settings_store.dart';
import 'package:ptilo_flutter/workspace/ptilo_card_settings_scope.dart';

const _goldenFontFamily = 'VenireGoldenCJK';
bool _fontsLoaded = false;

Future<void> _ensureGoldenFontsLoaded() async {
  if (_fontsLoaded) return;
  _fontsLoaded = true;

  final cjkFile = File('/System/Library/Fonts/Hiragino Sans GB.ttc');
  if (cjkFile.existsSync()) {
    final loader = FontLoader(_goldenFontFamily);
    final bytes = await cjkFile.readAsBytes();
    loader.addFont(Future.value(ByteData.sublistView(bytes)));
    await loader.load();
  }

  for (final iconPath in const [
    '/opt/homebrew/share/flutter/bin/cache/artifacts/material_fonts/MaterialIcons-Regular.otf',
    '/Users/glow/.local/share/mise/installs/flutter/3.50.0/bin/cache/artifacts/material_fonts/MaterialIcons-Regular.otf',
  ]) {
    final iconsFile = File(iconPath);
    if (iconsFile.existsSync()) {
      final iconLoader = FontLoader('MaterialIcons');
      final bytes = await iconsFile.readAsBytes();
      iconLoader.addFont(Future.value(ByteData.sublistView(bytes)));
      await iconLoader.load();
      break;
    }
  }
}

PtiloArtworkItem _sampleArtwork({
  required String id,
  required String title,
  required String artistName,
  int width = 1000,
  int height = 1400,
  int pageCount = 1,
  int bookmarkCount = 12450,
  int totalViews = 45600,
  String createDate = '2026-12-08T10:30:00+09:00',
  String? seriesTitle,
  List<String> tags = const ['白面鸮', '厚涂', '原创'],
  bool isAi = false,
  bool isR18 = false,
  PtiloMediaLens mediaType = PtiloMediaLens.illust,
  Color topColor = const Color(0xFF4A6648),
  Color bottomColor = const Color(0xFF222E21),
}) {
  final urls = List<String>.generate(
    pageCount,
    (i) => 'offline://sample/$id/p$i',
  );
  return PtiloArtworkItem(
    id: id,
    title: title,
    translatedTitle: title,
    artistId: 'artist:$id',
    artistName: artistName,
    translatedArtistName: artistName,
    width: width,
    height: height,
    pageCount: pageCount,
    bookmarkCount: bookmarkCount,
    totalViews: totalViews,
    createDate: createDate,
    seriesTitle: seriesTitle,
    tags: tags,
    topColor: topColor,
    bottomColor: bottomColor,
    artistStatus: const ArtistStatusSnapshot(
      state: ArtistRelationshipState.followed,
      isFollowed: true,
    ),
    previewUrl: urls.first,
    pageUrls: urls,
    mediaType: mediaType,
    isAi: isAi,
    isR18: isR18,
  );
}

Widget _wrapFeed({
  required PtiloSettingsStore store,
  required List<PtiloArtworkItem> items,
  required double viewportWidth,
  GlobalKey? boundaryKey,
  ValueChanged<(String, int)>? onOpenPage,
  ValueChanged<String>? onOpenArtist,
  Set<String> bookmarkedIds = const {},
}) {
  final cue = BookmarkArtistCueStore();
  final baseTheme = VenireTheme.build(brightness: Brightness.light);
  final themed = baseTheme.copyWith(
    textTheme: baseTheme.textTheme.apply(fontFamily: _goldenFontFamily),
    primaryTextTheme: baseTheme.primaryTextTheme.apply(
      fontFamily: _goldenFontFamily,
    ),
  );
  final content = MaterialApp(
    debugShowCheckedModeBanner: false,
    theme: themed,
    home: PtiloCardSettingsScope(
      store: store,
      child: Scaffold(
        body: Center(
          child: SizedBox(
            width: viewportWidth,
            child: CustomScrollView(
              slivers: [
                SliverPadding(
                  padding: const EdgeInsets.all(16),
                  sliver: SliverLayoutBuilder(
                    builder: (context, constraints) =>
                        buildPtiloStandardSocialFeedSliver(
                          context,
                          items: items,
                          width: constraints.crossAxisExtent,
                          spacing: 12,
                          sourcePrefix: 'test_social',
                          bookmarkCue: cue,
                          isBookmarked: (art) => bookmarkedIds.contains(art.id),
                          favoriteTags: const {'白面鸮'},
                          blockedTags: const {'机甲'},
                          showQuickDownload: true,
                          onOpenDetail: (_) {},
                          onOpenPage: (art, idx) =>
                              onOpenPage?.call((art.id, idx)),
                          onToggleBookmark: (_) {},
                          onOpenArtist: (id, _) => onOpenArtist?.call(id),
                          onQuickDownload: (_) {},
                        ),
                  ),
                ),
              ],
            ),
          ),
        ),
      ),
    ),
  );
  return boundaryKey == null
      ? content
      : RepaintBoundary(key: boundaryKey, child: content);
}

Future<void> _saveScreenshot(
  WidgetTester tester,
  GlobalKey boundaryKey,
  String filename,
) async {
  final dir = Platform.environment['PTILO_SCREENSHOT_DIR'];
  if (dir == null || dir.isEmpty) return;
  await tester.runAsync(() async {
    final boundary =
        boundaryKey.currentContext!.findRenderObject() as RenderRepaintBoundary;
    final image = await boundary.toImage(pixelRatio: 1.5);
    final byteData = await image.toByteData(format: ui.ImageByteFormat.png);
    if (byteData == null) return;
    final outDir = Directory(dir);
    if (!outDir.existsSync()) outDir.createSync(recursive: true);
    final file = File('${outDir.path}/$filename');
    await file.writeAsBytes(byteData.buffer.asUint8List());
  });
}

void main() {
  setUpAll(_ensureGoldenFontsLoaded);

  testWidgets(
    'CMP 单列信息流：默认 BELOW 结构、960dp 最大宽度约束、作者栏/标题/标签/徽标/统计完整展示',
    (tester) async {
      await tester.binding.setSurfaceSize(const Size(1280, 900));
      addTearDown(() => tester.binding.setSurfaceSize(null));

      final store = PtiloSettingsStore(client: PtiloCoreClient());
      addTearDown(store.dispose);
      await store.setValues({
        'cards.cardShowTags': true,
        'cards.socialPostColumnMode': 'SINGLE',
        'cards.mergeSingleImagePosts': false,
      });

      final openedArtists = <String>[];
      final boundaryKey = GlobalKey();
      final items = [
        _sampleArtwork(
          id: '101',
          title: '晨雾中的白面鸮 · 完整的无裁切信息流帖子',
          artistName: '白面鸮画师',
          width: 1400,
          height: 980,
          pageCount: 1,
          bookmarkCount: 12450,
          totalViews: 45600,
          seriesTitle: '抚云间画集',
          tags: const ['白面鸮', '厚涂', '机甲', '原创'],
          isAi: true,
          isR18: true,
          mediaType: PtiloMediaLens.ugoira,
        ),
      ];

      await tester.pumpWidget(
        _wrapFeed(
          store: store,
          items: items,
          viewportWidth: 1280,
          boundaryKey: boundaryKey,
          bookmarkedIds: const {'101'},
          onOpenArtist: openedArtists.add,
        ),
      );
      await tester.pumpAndSettle();

      // 宽度受 960dp 约束居中
      final postRect = tester.getRect(find.byType(PtiloSocialIllustPost));
      expect(postRect.width, lessThanOrEqualTo(kPtiloSocialFeedMaxWidth + 0.1));
      expect(postRect.left, greaterThan(100));

      // 作者栏、系列与日期副标题、标题、徽标、紧凑统计均可见
      expect(find.text('白面鸮画师'), findsOneWidget);
      expect(find.text('系列 · 抚云间画集 · 2026-12-08'), findsOneWidget);
      expect(find.text('晨雾中的白面鸮 · 完整的无裁切信息流帖子'), findsOneWidget);
      expect(find.text('R-18'), findsOneWidget);
      expect(find.text('AI'), findsOneWidget);
      expect(
        find.descendant(
          of: find.byKey(const ValueKey('ptilo_social_gif_badge_101')),
          matching: find.text('GIF'),
        ),
        findsOneWidget,
      );
      expect(find.text('收藏 1.2w · 浏览 4.6w · 1 张'), findsOneWidget);

      // 点击作者栏回调画师主页
      await tester.tap(find.text('白面鸮画师'));
      await tester.pump();
      expect(openedArtists, ['artist:101']);

      await _saveScreenshot(tester, boundaryKey, 'social_single_post.png');
    },
  );

  testWidgets(
    'CMP 多图信息流：GRID 模式默认展示 4 张与展开/收起按钮，HORIZONTAL 模式横向滚动',
    (tester) async {
      await tester.binding.setSurfaceSize(const Size(1080, 1520));
      addTearDown(() => tester.binding.setSurfaceSize(null));

      final store = PtiloSettingsStore(client: PtiloCoreClient());
      addTearDown(store.dispose);
      await store.setValues({
        'cards.cardShowTags': true,
        'cards.multiImageLayoutMode': 'GRID',
      });

      final openedPages = <(String, int)>[];
      final boundaryKey = GlobalKey();
      final multiArt = _sampleArtwork(
        id: '202',
        title: '海岸物语 第4话 · 6页多图网格测试',
        artistName: '墨叶',
        width: 1000,
        height: 1250,
        pageCount: 6,
        bookmarkCount: 5120,
        totalViews: 19800,
        topColor: const Color(0xFF1F6366),
        bottomColor: const Color(0xFF102E31),
      );

      await tester.pumpWidget(
        _wrapFeed(
          store: store,
          items: [multiArt],
          viewportWidth: 1080,
          boundaryKey: boundaryKey,
          onOpenPage: openedPages.add,
        ),
      );
      await tester.pumpAndSettle();

      // 初始折叠态显示「展开其余 2 张」
      expect(find.text('展开其余 2 张'), findsOneWidget);
      await _saveScreenshot(tester, boundaryKey, 'social_multi_grid.png');

      // 点击展开按钮后显示「收起图片」
      await tester.ensureVisible(find.text('展开其余 2 张'));
      await tester.pumpAndSettle();
      await tester.tap(find.text('展开其余 2 张'));
      await tester.pumpAndSettle();
      expect(find.text('收起图片'), findsOneWidget);

      // 切换为横向滚动条模式
      await store.setValue('cards.multiImageLayoutMode', 'HORIZONTAL');
      await tester.pumpAndSettle();
      expect(find.text('收起图片'), findsNothing);
      expect(find.byType(ListView), findsOneWidget);
      await _saveScreenshot(tester, boundaryKey, 'social_multi_strip.png');
    },
  );

  testWidgets(
    'CMP 合并单图模式：相邻单图合入 PtiloCompactSocialPostGroup 且共享统一 mediaHeight',
    (tester) async {
      await tester.binding.setSurfaceSize(const Size(1080, 900));
      addTearDown(() => tester.binding.setSurfaceSize(null));

      final store = PtiloSettingsStore(client: PtiloCoreClient());
      addTearDown(store.dispose);
      await store.setValues({
        'cards.cardShowTags': true,
        'cards.mergeSingleImagePosts': true,
        'cards.socialMultiColumnThresholdDp': 1200,
      });

      final boundaryKey = GlobalKey();
      final items = [
        _sampleArtwork(
          id: '301',
          title: '左图 · 竖构图插画',
          artistName: '汐月',
          width: 900,
          height: 1350,
          pageCount: 1,
          bookmarkCount: 1850,
          topColor: const Color(0xFF566B36),
          bottomColor: const Color(0xFF232C18),
        ),
        _sampleArtwork(
          id: '302',
          title: '右图 · 横构图插画',
          artistName: '街子まき',
          width: 1600,
          height: 1000,
          pageCount: 1,
          bookmarkCount: 2400,
          topColor: const Color(0xFF2D6C70),
          bottomColor: const Color(0xFF143235),
        ),
      ];

      await tester.pumpWidget(
        _wrapFeed(
          store: store,
          items: items,
          viewportWidth: 1080,
          boundaryKey: boundaryKey,
        ),
      );
      await tester.pumpAndSettle();

      expect(find.byType(PtiloCompactSocialPostGroup), findsOneWidget);
      final tiles = tester
          .widgetList<PtiloCompactSocialPostTile>(
            find.byType(PtiloCompactSocialPostTile),
          )
          .toList();
      expect(tiles.length, 2);
      expect(tiles[0].mediaHeight, closeTo(tiles[1].mediaHeight, 0.01));

      await _saveScreenshot(tester, boundaryKey, 'social_merged_pair.png');
    },
  );

  testWidgets('CMP 双列信息流：多图帖独占整行，单图帖并排显示', (tester) async {
    await tester.binding.setSurfaceSize(const Size(1080, 1560));
    addTearDown(() => tester.binding.setSurfaceSize(null));

    final store = PtiloSettingsStore(client: PtiloCoreClient());
    addTearDown(store.dispose);
    await store.setValues({
      'cards.socialPostColumnMode': 'DOUBLE',
      'cards.mergeSingleImagePosts': false,
      'cards.socialMultiColumnThresholdDp': 1200,
    });

    final boundaryKey = GlobalKey();
    final items = [
      _sampleArtwork(
        id: '401',
        title: '双列多图横跨整行',
        artistName: '墨叶',
        width: 1550,
        height: 1000,
        pageCount: 4,
      ),
      _sampleArtwork(id: '402', title: '双列单图 A', artistName: '汐月', pageCount: 1),
      _sampleArtwork(id: '403', title: '双列单图 B', artistName: '夜轨', pageCount: 1),
    ];

    await tester.pumpWidget(
      _wrapFeed(
        store: store,
        items: items,
        viewportWidth: 1080,
        boundaryKey: boundaryKey,
      ),
    );
    await tester.pumpAndSettle();

    final multiRect = tester.getRect(
      find.ancestor(
        of: find.text('双列多图横跨整行'),
        matching: find.byType(PtiloSocialIllustPost),
      ),
    );
    final singleARect = tester.getRect(
      find.ancestor(
        of: find.text('双列单图 A'),
        matching: find.byType(PtiloSocialIllustPost),
      ),
    );
    final singleBRect = tester.getRect(
      find.ancestor(
        of: find.text('双列单图 B'),
        matching: find.byType(PtiloSocialIllustPost),
      ),
    );

    // 多图帖宽度显著大于单列单图帖，且两张单图帖位于同一水平行
    expect(multiRect.width, greaterThan(singleARect.width * 1.5));
    expect((singleARect.top - singleBRect.top).abs(), lessThan(2.0));

    await _saveScreenshot(tester, boundaryKey, 'social_double_span.png');
  });
}
