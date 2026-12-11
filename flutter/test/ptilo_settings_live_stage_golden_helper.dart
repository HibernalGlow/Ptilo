import 'dart:io';

import 'package:flutter/material.dart';
import 'package:flutter/services.dart';
import 'package:flutter_test/flutter_test.dart';
import 'package:ptilo_bridge/ptilo_bridge.dart';
import 'package:ptilo_flutter/features/settings/ptilo_settings_store.dart';
import 'package:ptilo_flutter/i18n/strings.g.dart';
import 'package:ptilo_flutter/workspace/ptilo_workspace_controller.dart';
import 'package:venire_design_system/venire_design_system.dart';

Future<void> _loadFont(String family, String file) async {
  final roots = [
    if (Platform.environment['FLUTTER_ROOT'] case final r?) r,
    '/opt/homebrew/share/flutter',
  ];
  File? f;
  for (final root in roots) {
    final c = File('$root/bin/cache/artifacts/material_fonts/$file');
    if (c.existsSync()) {
      f = c;
      break;
    }
  }
  if (f == null) return;
  final loader = FontLoader(family)
    ..addFont(Future.value(ByteData.sublistView(f.readAsBytesSync())));
  await loader.load();
}

/// 加载确定性字体（避免测试环境渲染方块）并固定中文 locale。
Future<void> setupPtiloStageGoldenEnv() async {
  LocaleSettings.setLocale(AppLocale.zhCn);
  await _loadFont('Roboto', 'Roboto-Regular.ttf');
  await _loadFont('MaterialIcons', 'MaterialIcons-Regular.otf');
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
