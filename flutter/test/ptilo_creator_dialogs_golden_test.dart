import 'dart:io';

import 'package:flutter/material.dart';
import 'package:flutter/rendering.dart';
import 'package:flutter/services.dart';
import 'package:flutter_test/flutter_test.dart';
import 'package:ptilo_bridge/ptilo_bridge.dart';
import 'package:ptilo_flutter/features/detail/ptilo_artist_related_sheet.dart';
import 'package:ptilo_flutter/features/discover/ptilo_recommended_artists_store.dart';
import 'package:ptilo_flutter/features/library/ptilo_bookmark_mirror_panel.dart';
import 'package:ptilo_flutter/features/library/ptilo_pawchive_creators_view.dart';
import 'package:ptilo_flutter/features/me/ptilo_me_dialogs.dart';
import 'package:ptilo_flutter/features/search/ptilo_search_compact_and_results.dart';
import 'package:ptilo_flutter/i18n/strings.g.dart';
import 'package:ptilo_flutter/workspace/ptilo_workspace_controller.dart';
import 'package:venire_design_system/venire_design_system.dart';
import 'package:venire_shell_ui/venire_shell_ui.dart';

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

  final iconsFile = File(
    '/opt/homebrew/share/flutter/bin/cache/artifacts/material_fonts/MaterialIcons-Regular.otf',
  );
  if (iconsFile.existsSync()) {
    final iconLoader = FontLoader('MaterialIcons');
    final bytes = await iconsFile.readAsBytes();
    iconLoader.addFont(Future.value(ByteData.sublistView(bytes)));
    await iconLoader.load();
  }
}

ThemeData _buildTheme({
  required Brightness brightness,
  required bool energy,
}) {
  final base = VenireTheme.build(
    brightness: brightness,
    preset: energy ? VenirePalettePreset.energy : VenirePalettePreset.ptiloSage,
  );
  return base.copyWith(
    splashFactory: InkRipple.splashFactory,
    textTheme: base.textTheme.apply(fontFamily: _goldenFontFamily),
    primaryTextTheme: base.primaryTextTheme.apply(
      fontFamily: _goldenFontFamily,
    ),
  );
}

Widget _wrapViewport({
  required String keyId,
  required Size size,
  required double dpr,
  required VenireViewportClass cls,
  required Widget child,
  Brightness brightness = Brightness.light,
  bool energy = false,
}) {
  final theme = _buildTheme(brightness: brightness, energy: energy);
  return RepaintBoundary(
    key: ValueKey('capture_$keyId'),
    child: TranslationProvider(
      child: MediaQuery(
        data: MediaQueryData(
          size: size,
          devicePixelRatio: dpr,
          platformBrightness: brightness,
        ),
        child: MaterialApp(
          key: ValueKey('app_$keyId'),
          debugShowCheckedModeBanner: false,
          theme: theme,
          darkTheme: theme,
          themeMode: brightness == Brightness.dark
              ? ThemeMode.dark
              : ThemeMode.light,
          home: VenireExpressiveThemeBridge(
            child: VenireViewportScope(
              width: size.width,
              viewportClass: cls,
              inSwimlane: false,
              child: child,
            ),
          ),
        ),
      ),
    ),
  );
}

PtiloWorkspaceController _buildSeededController() {
  final controller = PtiloWorkspaceController(
    client: PtiloCoreClient(transport: LoopbackPtiloTransport()),
  );
  controller.recommendHistory.setAccount(1);
  controller.authStatus = const PtiloAuthStatus(
    authenticated: true,
    activeUserId: 1,
    activeUserName: 'Freya 测试用户',
    activeUserAccount: 'freya_dev',
    totalAccounts: 1,
  );
  controller.followedArtistIds
    ..clear()
    ..addAll([
      for (final art in PtiloWorkspaceController.catalog) art.artistId,
      'booru:pawchive:fanbox:maki_studio',
      'booru:pawchive:patreon:kuroha_art',
    ]);
  controller.followingItems = PtiloWorkspaceController.catalog;

  final artistFeed = controller.recommendHistory.feed(
    PtiloRecommendationType.artist,
  );
  artistFeed.items = [
    {
      'id': 11,
      'title': '街子まき',
      'previewUrl': '',
      'works': [
        for (final art in PtiloWorkspaceController.catalog.take(3))
          {
            'id': int.tryParse(art.id) ?? 101,
            'title': art.title,
            'previewUrl': art.previewUrl,
            'authorId': 11,
            'authorName': '街子まき',
          },
      ],
    },
    {
      'id': 22,
      'title': '苍崎汐',
      'previewUrl': '',
      'works': [
        for (final art in PtiloWorkspaceController.catalog.skip(1).take(3))
          {
            'id': int.tryParse(art.id) ?? 102,
            'title': art.title,
            'previewUrl': art.previewUrl,
            'authorId': 22,
            'authorName': '苍崎汐',
          },
      ],
    },
    {
      'id': 33,
      'title': '星野凛',
      'previewUrl': '',
      'works': [
        for (final art in PtiloWorkspaceController.catalog.skip(2).take(3))
          {
            'id': int.tryParse(art.id) ?? 103,
            'title': art.title,
            'previewUrl': art.previewUrl,
            'authorId': 33,
            'authorName': '星野凛',
          },
      ],
    },
  ];

  controller.artistRelatedCache['11'] = const [
    PtiloUserSearchSummary(
      id: 22,
      name: '苍崎汐',
      account: 'aosaki_shio',
      isFollowed: true,
      sharedTags: ['海风', '透明感', '夏'],
      sampleIllustUrls: [
        'https://example.invalid/sample_22_1.jpg',
        'https://example.invalid/sample_22_2.jpg',
      ],
    ),
    PtiloUserSearchSummary(
      id: 33,
      name: '星野凛',
      account: 'hoshino_rin',
      isFollowed: false,
      sharedTags: ['霓虹', '雨夜'],
      sampleIllustUrls: [
        'https://example.invalid/sample_33_1.jpg',
        'https://example.invalid/sample_33_2.jpg',
      ],
    ),
    PtiloUserSearchSummary(
      id: 44,
      name: '白石千夏',
      account: 'shiraishi_chinatsu',
      isFollowed: false,
      sharedTags: ['日常', '水彩'],
      sampleIllustUrls: [
        'https://example.invalid/sample_44_1.jpg',
        'https://example.invalid/sample_44_2.jpg',
      ],
    ),
  ];

  return controller;
}

Future<void> _settle(WidgetTester tester) async {
  for (var i = 0; i < 12; i++) {
    await tester.pump(const Duration(milliseconds: 50));
  }
}

Future<void> _expectGolden(
  WidgetTester tester,
  String keyId,
  String path,
) async {
  final boundary = tester.renderObject<RenderRepaintBoundary>(
    find.byKey(ValueKey('capture_$keyId')),
  );
  final image = boundary.toImageSync(pixelRatio: tester.view.devicePixelRatio);
  try {
    await expectLater(image, matchesGoldenFile(path));
  } finally {
    image.dispose();
  }
}

void main() {
  setUpAll(() async {
    LocaleSettings.setLocale(AppLocale.zhCn);
    await _ensureGoldenFontsLoaded();
  });

  const outDir = 'goldens/creator_dialogs';

  testWidgets('推荐画师与我的关注新版 VenireDesignSystem 截图', (tester) async {
    final controller = _buildSeededController();
    addTearDown(controller.dispose);

    Future<void> captureWidget({
      required String id,
      required Size size,
      required double dpr,
      required VenireViewportClass cls,
      required Widget child,
      Brightness brightness = Brightness.light,
      bool energy = false,
    }) async {
      tester.view.physicalSize = size * dpr;
      tester.view.devicePixelRatio = dpr;
      await tester.pumpWidget(
        _wrapViewport(
          keyId: id,
          size: size,
          dpr: dpr,
          cls: cls,
          brightness: brightness,
          energy: energy,
          child: child,
        ),
      );
      await _settle(tester);
      expect(tester.takeException(), isNull, reason: id);
      await _expectGolden(tester, id, '$outDir/$id.png');
    }

    Future<void> captureOverlay({
      required String id,
      required Size size,
      required double dpr,
      required VenireViewportClass cls,
      required void Function(BuildContext ctx) openFn,
      Brightness brightness = Brightness.light,
      bool energy = false,
    }) async {
      tester.view.physicalSize = size * dpr;
      tester.view.devicePixelRatio = dpr;
      late BuildContext hostCtx;
      await tester.pumpWidget(
        _wrapViewport(
          keyId: id,
          size: size,
          dpr: dpr,
          cls: cls,
          brightness: brightness,
          energy: energy,
          child: Scaffold(
            body: Builder(
              builder: (ctx) {
                hostCtx = ctx;
                return const SizedBox.expand();
              },
            ),
          ),
        ),
      );
      await _settle(tester);
      openFn(hostCtx);
      await _settle(tester);
      expect(tester.takeException(), isNull, reason: id);
      await _expectGolden(tester, id, '$outDir/$id.png');
      Navigator.of(hostCtx, rootNavigator: true).pop();
      await _settle(tester);
    }

    addTearDown(tester.view.reset);

    // 1. 推荐画师（桌面 M3E 亮色 / 桌面 EnergyUI 暗色 / 移动端 M3E 亮色）
    await captureWidget(
      id: 'ptilo_recommended_artists_desktop_light',
      size: const Size(1280, 840),
      dpr: 1.0,
      cls: VenireViewportClass.expanded,
      child: Scaffold(
        body: PtiloArtistRecommendationsPanel(
          controller: controller,
          onOpenDetail: (_) {},
        ),
      ),
    );
    await captureWidget(
      id: 'ptilo_recommended_artists_desktop_dark_energy',
      size: const Size(1280, 840),
      dpr: 1.0,
      cls: VenireViewportClass.expanded,
      brightness: Brightness.dark,
      energy: true,
      child: Scaffold(
        body: PtiloArtistRecommendationsPanel(
          controller: controller,
          onOpenDetail: (_) {},
        ),
      ),
    );
    await captureWidget(
      id: 'ptilo_recommended_artists_mobile_light',
      size: const Size(400, 890),
      dpr: 2.0,
      cls: VenireViewportClass.compact,
      child: Scaffold(
        body: PtiloArtistRecommendationsPanel(
          controller: controller,
          onOpenDetail: (_) {},
        ),
      ),
    );

    // 2. 我的关注（有数据：桌面 M3E 亮色 / 桌面 EnergyUI 暗色 / 移动端 M3E 亮色）
    await captureOverlay(
      id: 'ptilo_following_users_populated_desktop_light',
      size: const Size(1280, 840),
      dpr: 1.0,
      cls: VenireViewportClass.expanded,
      openFn: (ctx) => showPtiloFollowingUsersDialog(ctx, controller),
    );
    await captureOverlay(
      id: 'ptilo_following_users_populated_desktop_dark_energy',
      size: const Size(1280, 840),
      dpr: 1.0,
      cls: VenireViewportClass.expanded,
      brightness: Brightness.dark,
      energy: true,
      openFn: (ctx) => showPtiloFollowingUsersDialog(ctx, controller),
    );
    await captureOverlay(
      id: 'ptilo_following_users_populated_mobile_light',
      size: const Size(400, 890),
      dpr: 2.0,
      cls: VenireViewportClass.compact,
      openFn: (ctx) => showPtiloFollowingUsersDialog(ctx, controller),
    );
    final emptyFollowCtrl = PtiloWorkspaceController(
      client: PtiloCoreClient(transport: LoopbackPtiloTransport()),
    )..followedArtistIds.clear();
    addTearDown(emptyFollowCtrl.dispose);
    await captureOverlay(
      id: 'ptilo_following_users_empty_desktop_light',
      size: const Size(1280, 840),
      dpr: 1.0,
      cls: VenireViewportClass.expanded,
      openFn: (ctx) => showPtiloFollowingUsersDialog(ctx, emptyFollowCtrl),
    );

    // 3. 相关画师弹窗（移动端）
    await captureOverlay(
      id: 'ptilo_related_artists_sheet_mobile_light',
      size: const Size(400, 890),
      dpr: 2.0,
      cls: VenireViewportClass.compact,
      openFn: (ctx) => showPtiloRelatedArtistsSheet(
        ctx,
        controller: controller,
        artistId: '11',
        artistName: '街子まき',
      ),
    );

    // 4. 本地书签镜像 & 跨源书签（移动端）
    await captureOverlay(
      id: 'ptilo_bookmark_mirror_sheet_mobile_light',
      size: const Size(400, 890),
      dpr: 2.0,
      cls: VenireViewportClass.compact,
      openFn: (ctx) => showPtiloBookmarkMirrorSheet(
        ctx,
        controller: controller,
        onOpenDetail: (_) {},
      ),
    );

    // 5. Pawchive 关注创作者列表（桌面端，带作品预览图卡片）
    await captureWidget(
      id: 'ptilo_pawchive_creators_desktop_light',
      size: const Size(1280, 840),
      dpr: 1.0,
      cls: VenireViewportClass.expanded,
      child: Scaffold(
        body: PtiloPawchiveCreatorsView(
          followedArtistIds: controller.followedArtistIds,
          onOpenArtist: (_, _) {},
          title: '关注的创作者',
          emptyLabel: '暂无关注的创作者',
          showBackButton: true,
          onBack: () {},
          client: controller.client,
          previewUrlsForArtist: (handle) => [
            'https://example.invalid/$handle/1.jpg',
            'https://example.invalid/$handle/2.jpg',
          ],
        ),
      ),
    );

    // 6. 搜索结果画师列表（桌面端，带代表作预览图卡片）
    await captureWidget(
      id: 'ptilo_search_artists_desktop_light',
      size: const Size(1280, 840),
      dpr: 1.0,
      cls: VenireViewportClass.expanded,
      child: Scaffold(
        body: CustomScrollView(
          slivers: [
            SliverPadding(
              padding: const EdgeInsets.all(16),
              sliver: PtiloSearchUserResultsSliver(
                users: const [],
                fallbackArtworks: PtiloWorkspaceController.catalog,
                controller: controller,
                onOpenArtist: (_, _) {},
                onFilterByArtist: (_, _) {},
              ),
            ),
          ],
        ),
      ),
    );
  }, tags: const ['golden']);
}
