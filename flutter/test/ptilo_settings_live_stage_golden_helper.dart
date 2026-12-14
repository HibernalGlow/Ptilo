import 'dart:io';

import 'package:flutter/material.dart';
import 'package:flutter/services.dart';
import 'package:flutter_test/flutter_test.dart';
import 'package:ptilo_bridge/ptilo_bridge.dart';
import 'package:ptilo_flutter/features/settings/ptilo_settings_store.dart';
import 'package:ptilo_flutter/i18n/strings.g.dart';
import 'package:ptilo_flutter/workspace/ptilo_workspace_controller.dart';
import 'package:venire_design_system/venire_design_system.dart';

Future<void> _loadFont(String family, List<String> candidates) async {
  final roots = [
    if (Platform.environment['FLUTTER_ROOT'] case final r?) r,
    '/opt/homebrew/share/flutter',
  ];
  final loader = FontLoader(family);
  var loaded = 0;
  for (final candidate in candidates) {
    File? f;
    if (candidate.startsWith('/')) {
      final abs = File(candidate);
      if (abs.existsSync()) f = abs;
    } else {
      for (final root in roots) {
        final c = File('$root/bin/cache/artifacts/material_fonts/$candidate');
        if (c.existsSync()) {
          f = c;
          break;
        }
      }
    }
    if (f != null) {
      loader.addFont(Future.value(ByteData.sublistView(f.readAsBytesSync())));
      loaded++;
    }
  }
  if (loaded > 0) {
    await loader.load();
  }
}

/// 加载确定性西文 + 真实中文字体（避免测试环境用窄方块低估中文宽度导致漏检截断）并固定中文 locale。
Future<void> setupPtiloStageGoldenEnv() async {
  LocaleSettings.setLocale(AppLocale.zhCn);
  await _loadFont('Roboto', ['Roboto-Regular.ttf']);
  await _loadFont('PtiloTestCJK', [
    '/Users/glow/Base/Code/Freya/Venire/flutter/packages/venire_assets/asset/fonts/LXGWWenKaiLite-Regular.ttf',
  ]);
  await _loadFont('MaterialIcons', ['MaterialIcons-Regular.otf']);
}

/// 统一测试主题：附加真实中文字体回退链，确保中文字符按真实 1em 宽度排版与换行。
ThemeData buildPtiloStageTestTheme({Brightness brightness = Brightness.dark}) {
  final base = VenireTheme.build(
    brightness: brightness,
  ).copyWith(splashFactory: InkRipple.splashFactory);
  return base.copyWith(
    textTheme: base.textTheme.apply(
      fontFamilyFallback: const ['PtiloTestCJK', 'Roboto'],
    ),
    primaryTextTheme: base.primaryTextTheme.apply(
      fontFamilyFallback: const ['PtiloTestCJK', 'Roboto'],
    ),
  );
}

/// 离线、确定性设置存储与控制器对（走 LoopbackPtiloTransport，无网络/磁盘副作用）。
({PtiloSettingsStore store, PtiloWorkspaceController controller})
createOfflinePtiloStageHarness() {
  final client = PtiloCoreClient(transport: LoopbackPtiloTransport());
  final controller = PtiloWorkspaceController(client: client);
  final store = PtiloSettingsStore(client: client);
  return (store: store, controller: controller);
}

/// 构造宽屏或 360dp 窄屏离线舞台宿主。
Widget buildPtiloStageGoldenHost({
  required double width,
  required Widget child,
}) {
  return TranslationProvider(
    child: MaterialApp(
      debugShowCheckedModeBanner: false,
      theme: VenireTheme.build(
        brightness: Brightness.light,
      ).copyWith(splashFactory: InkRipple.splashFactory),
      home: VenireExpressiveThemeBridge(
        child: Scaffold(
          body: SingleChildScrollView(
            padding: const EdgeInsets.all(16),
            child: Center(
              child: SizedBox(width: width, child: child),
            ),
          ),
        ),
      ),
    ),
  );
}

/// flutter_test 默认关闭阴影；截图需真实阴影并在 finally 恢复。
void ptiloStageGoldenTest(String name, WidgetTesterCallback body) {
  testWidgets(name, (tester) async {
    debugDisableShadows = false;
    try {
      await body(tester);
    } finally {
      debugDisableShadows = true;
    }
  });
}

/// 跑一张宽屏（1200dp）+ 一张窄屏（360dp）离线 golden 截图，同时校验无异常/溢出。
void registerPtiloStagePairGoldens({
  required String id,
  required Widget Function(
    PtiloSettingsStore store,
    PtiloWorkspaceController controller,
  )
  builder,
  double wideHeight = 760,
  double narrowHeight = 1000,
}) {
  ptiloStageGoldenTest('golden: $id 宽屏（1200dp）', (tester) async {
    tester.view.physicalSize = Size(1280, wideHeight);
    tester.view.devicePixelRatio = 1;
    addTearDown(tester.view.reset);

    final h = createOfflinePtiloStageHarness();
    addTearDown(h.controller.dispose);
    addTearDown(h.store.dispose);

    await tester.pumpWidget(
      buildPtiloStageGoldenHost(
        width: 1200,
        child: builder(h.store, h.controller),
      ),
    );
    await tester.pumpAndSettle();
    expect(tester.takeException(), isNull);
    await expectLater(
      find.byType(MaterialApp),
      matchesGoldenFile('goldens/stage_${id}_wide.png'),
    );
  });

  ptiloStageGoldenTest('golden: $id 窄屏（360dp）', (tester) async {
    tester.view.physicalSize = Size(392, narrowHeight);
    tester.view.devicePixelRatio = 1;
    addTearDown(tester.view.reset);

    final h = createOfflinePtiloStageHarness();
    addTearDown(h.controller.dispose);
    addTearDown(h.store.dispose);

    await tester.pumpWidget(
      buildPtiloStageGoldenHost(
        width: 360,
        child: builder(h.store, h.controller),
      ),
    );
    await tester.pumpAndSettle();
    expect(tester.takeException(), isNull);
    await expectLater(
      find.byType(MaterialApp),
      matchesGoldenFile('goldens/stage_${id}_narrow_360.png'),
    );
  });
}

/// 严格门禁：检查 [VenireSettingsLivePreview] / [VenireWidgetBoard] 中所有 Bento 槽位
/// 是否发生内部垂直截断（`SingleChildScrollView` 产生 `maxScrollExtent > tolerance`）。
///
/// `_wrapBoardSlot` 用 `SingleChildScrollView` 包裹每个 Bento 卡片，导致内容超出格子高度时
/// Flutter 不会抛出 `RenderFlex overflow`，而是静默截断并出现滚动条。本门禁直接读取每个槽位
/// 垂直 `Scrollable` 的 `maxScrollExtent`，任何 > [tolerance] 的截断都会立即报错并指出具体卡片 ID
/// 与所需高度，彻底杜绝静默截断。
void expectNoBentoCellClipping(
  WidgetTester tester, {
  required String stageName,
  required double width,
  double tolerance = 0.5,
}) {
  final violations = <String>[];

  final keyedSubtrees = find.byType(KeyedSubtree);
  for (final element in keyedSubtrees.evaluate()) {
    final key = element.widget.key;
    if (key is! ValueKey<String>) continue;
    final slotKey = key.value;
    final isItemSlot = slotKey.startsWith('venire-preview-grid-item-');
    final isStageSlot = slotKey == 'venire-preview-stage-grid-item';
    if (!isItemSlot && !isStageSlot) continue;

    final slotFinder = find.byKey(key);
    final scrollables = find.descendant(
      of: slotFinder,
      matching: find.byType(Scrollable),
    );
    for (final scrollElement in scrollables.evaluate()) {
      final state = (scrollElement as StatefulElement).state;
      if (state is! ScrollableState) continue;
      if (state.widget.axis != Axis.vertical) continue;
      final pos = state.position;
      if (!pos.hasContentDimensions || !pos.hasViewportDimension) continue;
      if (pos.maxScrollExtent > tolerance) {
        final contentH = pos.viewportDimension + pos.maxScrollExtent;
        violations.add(
          '[$slotKey] 垂直截断 +${pos.maxScrollExtent.toStringAsFixed(1)}dp '
          '(格子高 ${pos.viewportDimension.toStringAsFixed(1)}dp, '
          '内容高 ${contentH.toStringAsFixed(1)}dp)',
        );
      }
      // 舞台槽位只检查最外层槽位包装滚动器，避免误伤舞台内嵌子列表
      if (isStageSlot) break;
    }
  }

  expect(
    violations,
    isEmpty,
    reason:
        '$stageName @${width.round()}dp 存在 ${violations.length} 处 Bento 卡片内部截断：\n'
        '${violations.map((v) => '  • $v').join('\n')}',
  );
}

