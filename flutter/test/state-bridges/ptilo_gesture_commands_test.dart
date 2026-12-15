import 'package:flutter/gestures.dart';
import 'package:flutter/material.dart';
import 'package:flutter_test/flutter_test.dart';
import 'package:ptilo_bridge/ptilo_bridge.dart';
import 'package:ptilo_flutter/features/gesture/ptilo_gesture_commands.dart';
import 'package:ptilo_flutter/features/settings/ptilo_settings_store.dart';
import 'package:ptilo_flutter/i18n/strings.g.dart';
import 'package:ptilo_flutter/workspace/ptilo_workspace_controller.dart';
import 'package:venire_design_system/venire_design_system.dart';
import 'package:venire_gesture_commands/venire_gesture_commands.dart';

void main() {
  setUpAll(() => LocaleSettings.setLocale(AppLocale.zhCn));

  group('Ptilo 手势命令恢复（对齐 CMP 原版 8 项默认动作 + Rust 引擎）', () {
    test('默认 8 项手势绑定与 CMP 原版 PtiloGestureCommandStore 1:1 一致', () {
      final cfg = defaultPtiloGestureEngineConfig();
      expect(cfg.minScoreThreshold, closeTo(0.78, 1e-6));
      expect(cfg.bindings.length, 8);
      final map = {for (final b in cfg.bindings) b.gestureId: b.actionId};
      expect(map[VenireBuiltInGestureIds.circleCw], 'ptilo.bookmark_current');
      expect(map[VenireBuiltInGestureIds.chevronRight], 'ptilo.scroll_to_top');
      expect(map[VenireBuiltInGestureIds.vDown], 'ptilo.watch_later_current');
      expect(map[VenireBuiltInGestureIds.swipeLeft], 'ptilo.navigate_back');
      expect(map[VenireBuiltInGestureIds.circleCcw], 'ptilo.keep_current');
      expect(map[VenireBuiltInGestureIds.check], 'ptilo.refresh_current');
      expect(map[VenireBuiltInGestureIds.lDownRight], 'ptilo.open_search');
      expect(map[VenireBuiltInGestureIds.zShape], 'ptilo.open_settings');
    });

    testWidgets('PtiloGestureCommandLayer 通过右键画圈真实触发作品收藏与持久化配置同步', (
      tester,
    ) async {
      final client = PtiloCoreClient(transport: LoopbackPtiloTransport());
      final settingsStore = PtiloSettingsStore(client: client);
      final controller = PtiloWorkspaceController(client: client);
      controller.gestureBackend.attachSettingsStore(settingsStore);
      await controller.gestureStore.hydrate();

      final target = PtiloWorkspaceController.catalog.first;
      final initiallyBookmarked = controller.bookmarkedIds.contains(target.id);
      final messages = <String>[];

      await tester.pumpWidget(
        MaterialApp(
          theme: VenireTheme.build(brightness: Brightness.dark),
          home: Scaffold(
            body: PtiloGestureCommandLayer(
              store: controller.gestureStore,
              controller: controller,
              activeArtwork: target,
              onNavigateBack: () {},
              onRefreshCurrent: () {},
              onOpenSearch: () {},
              onOpenSettings: () {},
              onShowMessage: messages.add,
              child: const SizedBox.expand(),
            ),
          ),
        ),
      );
      await tester.pumpAndSettle();

      final gesture = await tester.startGesture(
        const Offset(200, 120),
        kind: PointerDeviceKind.mouse,
        buttons: kSecondaryMouseButton,
      );
      for (final pt in const [
        Offset(260, 140),
        Offset(280, 200),
        Offset(240, 260),
        Offset(160, 240),
        Offset(150, 160),
        Offset(200, 120),
      ]) {
        await gesture.moveTo(pt);
        await tester.pump(const Duration(milliseconds: 16));
      }
      await gesture.up();
      await tester.pump(const Duration(milliseconds: 700));
      await tester.pumpAndSettle();

      expect(
        controller.bookmarkedIds.contains(target.id),
        isNot(initiallyBookmarked),
      );
      expect(messages, isNotEmpty);

      controller.dispose();
      settingsStore.dispose();
    });
  });
}
