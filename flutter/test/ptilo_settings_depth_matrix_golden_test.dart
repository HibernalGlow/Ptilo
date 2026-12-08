import 'dart:io';

import 'package:flutter/material.dart';
import 'package:flutter/services.dart';
import 'package:flutter_test/flutter_test.dart';
import 'package:ptilo_flutter/features/settings/ptilo_settings_sections.dart';
import 'package:ptilo_flutter/features/settings/ptilo_settings_store.dart';
import 'package:ptilo_flutter/features/settings/ptilo_settings_view.dart';
import 'package:ptilo_flutter/workspace/ptilo_workspace_controller.dart';
import 'package:ptilo_bridge/ptilo_bridge.dart';
import 'package:venire_design_system/venire_design_system.dart';
import 'package:venire_shell_ui/venire_shell_ui.dart';
import 'package:ptilo_flutter/i18n/strings.g.dart';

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
    '/Users/glow/.local/share/mise/installs/flutter/3.50.0/bin/cache/artifacts/material_fonts/MaterialIcons-Regular.otf',
  );
  if (iconsFile.existsSync()) {
    final iconLoader = FontLoader('MaterialIcons');
    final bytes = await iconsFile.readAsBytes();
    iconLoader.addFont(Future.value(ByteData.sublistView(bytes)));
    await iconLoader.load();
  }
}

/// 设置中心 Bento 首页 + WebDAV 同步与导入页横竖屏组合截图矩阵。
void main() {
  setUpAll(() => LocaleSettings.setLocale(AppLocale.zhCn));
  const goldenRoot = '../../../../docs/parity/screenshots/settings_slice';

  setUpAll(() async {
    await _ensureGoldenFontsLoaded();
  });

  for (final vp in const [
    (
      tag: 'landscape',
      size: Size(1280, 800),
      cls: VenireViewportClass.expanded,
    ),
    (tag: 'portrait', size: Size(390, 844), cls: VenireViewportClass.compact),
  ]) {
    testWidgets('设置中心 Bento 首页与 WebDAV 同步导入页 [${vp.tag}]', (tester) async {
      tester.view.physicalSize = vp.size;
      tester.view.devicePixelRatio = 1.0;
      addTearDown(tester.view.reset);

      final client = PtiloCoreClient(transport: LoopbackPtiloTransport());
      final controller = PtiloWorkspaceController(client: client);
      final store = PtiloSettingsStore(client: client);
      addTearDown(() {
        controller.dispose();
        store.dispose();
      });

      final baseTheme = VenireTheme.build(
        brightness: Brightness.light,
        preset: VenirePalettePreset.ptiloSage,
      );
      final themed = baseTheme.copyWith(
        splashFactory: InkRipple.splashFactory,
        textTheme: baseTheme.textTheme.apply(fontFamily: _goldenFontFamily),
        primaryTextTheme: baseTheme.primaryTextTheme.apply(
          fontFamily: _goldenFontFamily,
        ),
      );

      await tester.pumpWidget(
        MediaQuery(
          data: MediaQueryData(size: vp.size),
          child: MaterialApp(
            debugShowCheckedModeBanner: false,
            theme: themed,
            home: VenireViewportScope(
              width: vp.size.width,
              viewportClass: vp.cls,
              inSwimlane: false,
              child: PtiloSettingsView(
                controller: controller,
                settingsStore: store,
                sidebarExpanded: true,
                onToggleSidebarExpanded: () {},
                initialSection: PtiloSettingSection.cards,
              ),
            ),
          ),
        ),
      );
      await tester.pumpAndSettle();

      // 1. 设置 Bento 首页
      await expectLater(
        find.byType(MaterialApp),
        matchesGoldenFile('$goldenRoot/venire_${vp.tag}_26_settings_home.png'),
      );

      // 2. 进入「同步与备份」并切至 WebDAV 表单
      // bento 首页是带 ValueKey 的 ListView，直接用它定位滚动容器，
      // 不要依赖 find.byType(Scrollable).first（嵌套面板下会解析到别的 Scrollable）。
      final bentoScrollable = find.descendant(
        of: find.byKey(const ValueKey('ptilo_settings_bento_home')),
        matching: find.byType(Scrollable),
      );
      final backupTile = find.byKey(const ValueKey('bento_tile_backup'));
      if (backupTile.hitTestable().evaluate().isEmpty) {
        await tester.scrollUntilVisible(
          backupTile,
          300,
          scrollable: bentoScrollable,
        );
      }
      expect(backupTile.hitTestable(), findsOneWidget);
      await tester.tap(backupTile);
      await tester.pumpAndSettle();

      final backupPane = find.byKey(const ValueKey('settings_pane_backup'));
      expect(backupPane, findsOneWidget);
      final webdavChip = find.descendant(
        of: backupPane,
        matching: find.byKey(const ValueKey('sync_provider_WEBDAV')),
      );
      final backupScrollable = find.descendant(
        of: backupPane,
        matching: find.byType(Scrollable),
      );
      if (webdavChip.hitTestable().evaluate().isEmpty) {
        await tester.scrollUntilVisible(
          webdavChip,
          250,
          scrollable: backupScrollable,
        );
      }
      await Scrollable.ensureVisible(
        tester.element(webdavChip),
        alignment: 0.45,
      );
      await tester.pumpAndSettle();
      expect(webdavChip.hitTestable(), findsOneWidget);
      await tester.tap(webdavChip);
      await tester.pumpAndSettle();
      final webdavUrl = find.byKey(const ValueKey('sync_webdav_url'));
      if (webdavUrl.hitTestable().evaluate().isEmpty) {
        await tester.scrollUntilVisible(
          webdavUrl,
          120,
          scrollable: backupScrollable,
        );
      }
      await Scrollable.ensureVisible(
        tester.element(webdavUrl),
        alignment: 0.35,
      );
      await tester.pumpAndSettle();
      expect(webdavUrl.hitTestable(), findsOneWidget);

      await expectLater(
        find.byType(MaterialApp),
        matchesGoldenFile(
          '$goldenRoot/venire_${vp.tag}_41_settings_sync_webdav.png',
        ),
      );
    }, tags: const ['golden']);
  }
}
