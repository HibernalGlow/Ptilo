import 'dart:io';

import 'package:flutter/material.dart';
import 'package:flutter/services.dart';
import 'package:flutter_localizations/flutter_localizations.dart';
import 'package:flutter_test/flutter_test.dart';
import 'package:ptilo_flutter/features/detail/ptilo_artist_and_tag_badges.dart';
import 'package:ptilo_flutter/features/discover/ptilo_local_ranking_board.dart';
import 'package:ptilo_flutter/i18n/strings.g.dart';
import 'package:ptilo_flutter/shell/ptilo_navigation_shell.dart';
import 'package:ptilo_flutter/workspace/ptilo_workspace_controller.dart';
import 'package:venire_design_system/venire_design_system.dart';
import 'package:venire_shell_ui/venire_shell_ui.dart';
import 'package:venire_workspace_bubbles/venire_workspace_bubbles.dart';

Future<void> _loadFonts() async {
  final cjkFile = File('/System/Library/Fonts/Hiragino Sans GB.ttc');
  if (cjkFile.existsSync()) {
    final loader = FontLoader('VenireGoldenCJK')
      ..addFont(
        Future<ByteData>.value(
          ByteData.sublistView(cjkFile.readAsBytesSync()),
        ),
      );
    await loader.load();
  }
  final iconFile = File(
    '/opt/homebrew/share/flutter/bin/cache/artifacts/material_fonts/MaterialIcons-Regular.otf',
  );
  if (iconFile.existsSync()) {
    final loader = FontLoader('MaterialIcons')
      ..addFont(
        Future<ByteData>.value(
          ByteData.sublistView(iconFile.readAsBytesSync()),
        ),
      );
    await loader.load();
  }
}

ThemeData _buildTheme(Brightness brightness) {
  final base = VenireTheme.build(
    brightness: brightness,
    preset: VenirePalettePreset.ptiloSage,
  );
  return base.copyWith(
    textTheme: base.textTheme.apply(fontFamily: 'VenireGoldenCJK'),
    primaryTextTheme: base.primaryTextTheme.apply(fontFamily: 'VenireGoldenCJK'),
  );
}

const _preset = PtiloSearchPreset(
  id: 'sky',
  name: '晴空精选榜单',
  query: 'sky',
  collectedCount: 1280,
);

const _sampleArts = <PtiloArtworkItem>[
  PtiloArtworkItem(
    id: '101',
    title: '晨曦海平面',
    translatedTitle: '晨曦海平面',
    artistId: 'artist:1',
    artistName: 'Haku',
    translatedArtistName: 'Haku',
    width: 900,
    height: 1100,
    pageCount: 3,
    bookmarkCount: 18500,
    totalViews: 142000,
    isR18: false,
    isAi: false,
    tags: ['sky', 'ocean'],
    topColor: Color(0xFF4A7AA8),
    bottomColor: Color(0xFF1F3B5C),
    artistStatus: ArtistStatusSnapshot(state: ArtistRelationshipState.neutral),
  ),
  PtiloArtworkItem(
    id: '102',
    title: '暮色云海',
    translatedTitle: '暮色云海',
    artistId: 'artist:2',
    artistName: 'Kaze',
    translatedArtistName: 'Kaze',
    width: 900,
    height: 1200,
    pageCount: 1,
    bookmarkCount: 14200,
    totalViews: 118000,
    isR18: false,
    isAi: false,
    tags: ['sunset', 'clouds'],
    topColor: Color(0xFFC26E55),
    bottomColor: Color(0xFF4A2C2A),
    artistStatus: ArtistStatusSnapshot(state: ArtistRelationshipState.neutral),
  ),
  PtiloArtworkItem(
    id: '103',
    title: '翡翠林间',
    translatedTitle: '翡翠林间',
    artistId: 'artist:3',
    artistName: 'Mori',
    translatedArtistName: 'Mori',
    width: 900,
    height: 1050,
    pageCount: 6,
    bookmarkCount: 11900,
    totalViews: 96000,
    isR18: false,
    isAi: false,
    tags: ['forest', 'light'],
    topColor: Color(0xFF5D8F63),
    bottomColor: Color(0xFF1F3A26),
    artistStatus: ArtistStatusSnapshot(state: ArtistRelationshipState.neutral),
  ),
];

void main() {
  setUpAll(_loadFonts);

  for (final brightness in [Brightness.light, Brightness.dark]) {
    final suffix = brightness == Brightness.light ? 'light' : 'dark';

    testWidgets('Ptilo 榜单页视觉验证 ($suffix)', (tester) async {
      tester.view.physicalSize = const Size(430, 860);
      tester.view.devicePixelRatio = 1.0;
      addTearDown(() {
        tester.view.resetPhysicalSize();
        tester.view.resetDevicePixelRatio();
      });

      final controller = PtiloWorkspaceController()
        ..localRankingTotalCount = 1280
        ..localRankingItems = _sampleArts;
      addTearDown(controller.dispose);

      await tester.pumpWidget(
        TranslationProvider(
          child: MaterialApp(
            debugShowCheckedModeBanner: false,
            theme: _buildTheme(brightness),
            locale: const Locale('zh', 'CN'),
            supportedLocales: const [Locale('zh', 'CN')],
            localizationsDelegates: GlobalMaterialLocalizations.delegates,
            home: VenireExpressiveThemeBridge(
              child: Scaffold(
                body: SafeArea(
                  child: SingleChildScrollView(
                    padding: const EdgeInsets.all(10),
                    child: PtiloLocalRankingCollectedBoard(
                      controller: controller,
                      preset: _preset,
                      onOpenDetail: (_) {},
                    ),
                  ),
                ),
              ),
            ),
          ),
        ),
      );
      await tester.pumpAndSettle();

      await expectLater(
        find.byType(MaterialApp),
        matchesGoldenFile(
          '../../../../../docs/parity/screenshots/tactile_expressive/business_pages/ptilo_ranking_board_$suffix.png',
        ),
      );
    });

    testWidgets('Ptilo 导航壳与悬浮停靠簇视觉验证 ($suffix)', (tester) async {
      tester.view.physicalSize = const Size(412, 860);
      tester.view.devicePixelRatio = 1.0;
      addTearDown(() {
        tester.view.resetPhysicalSize();
        tester.view.resetDevicePixelRatio();
      });

      final bubbles = WorkspaceBubbleController();
      addTearDown(bubbles.dispose);
      bubbles.openArtist(
        artistId: '42',
        artistName: '白面鸮画师工作区',
        initialWindowMode: WorkspaceWindowMode.collapsed,
      );

      final theme = _buildTheme(brightness);
      await tester.pumpWidget(
        TranslationProvider(
          child: MediaQuery(
            data: const MediaQueryData(size: Size(412, 860)),
            child: MaterialApp(
              debugShowCheckedModeBanner: false,
              theme: theme,
              locale: const Locale('zh', 'CN'),
              supportedLocales: const [Locale('zh', 'CN')],
              localizationsDelegates: GlobalMaterialLocalizations.delegates,
              home: VenireResponsiveContainer(
                child: PtiloNavigationShell(
                  activeTab: PtiloTab.discover,
                  sidebarExpanded: false,
                  showBottomDockBubble: true,
                  useTactileDockCluster: true,
                  bottomDockVisible: true,
                  bubbleController: bubbles,
                  onTabSelect: (_) {},
                  onToggleSidebarExpand: () {},
                  onCustomizeNavigation: () {},
                  onSelectBubble: bubbles.selectWorkspace,
                  onDismissBubble: bubbles.dismissWorkspace,
                  body: Container(
                    color: theme.colorScheme.surface,
                    padding: const EdgeInsets.all(20),
                    child: Column(
                      crossAxisAlignment: CrossAxisAlignment.start,
                      children: [
                        Text(
                          'Ptilo 手机端导航壳 + 悬浮触感停靠簇',
                          style: theme.textTheme.titleMedium?.copyWith(
                            fontWeight: FontWeight.w700,
                          ),
                        ),
                        const SizedBox(height: 8),
                        Text(
                          'VenireDesktopFeelScope + VenireTactileDockCluster (compactFloating)',
                          style: theme.textTheme.bodySmall?.copyWith(
                            color: theme.colorScheme.onSurfaceVariant,
                          ),
                        ),
                      ],
                    ),
                  ),
                ),
              ),
            ),
          ),
        ),
      );
      await tester.pumpAndSettle();

      await expectLater(
        find.byType(MaterialApp),
        matchesGoldenFile(
          '../../../../../docs/parity/screenshots/tactile_expressive/business_pages/ptilo_navigation_shell_$suffix.png',
        ),
      );
    });
  }
}
