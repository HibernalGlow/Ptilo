import 'dart:async';

import 'package:flutter/material.dart';
import 'package:flutter_test/flutter_test.dart';
import 'package:ptilo_bridge/ptilo_bridge.dart';
import 'package:ptilo_flutter/i18n/strings.g.dart';
import 'package:ptilo_flutter/ptilo_app.dart';
import 'package:venire_contracts/venire_contracts.dart';
import 'package:venire_design_system/venire_design_system.dart';

final class _NoOpDispatcher implements CapabilityDispatcher {
  @override
  Future<CapabilityResult> dispatch(CapabilityRequest request) async =>
      const CapabilityResult.ok(handledByModuleId: 'rossi');
}

/// 可控阻塞后端水合的传输层，用于验证：
/// 1. 启动默认 Tab 在注册表就绪后立即恢复，无需等待耗时的全量水合；
/// 2. 水合完成前若用户已抢先切换其他 Tab，水合结束后不会回弹覆盖用户选择。
final class _ControlledStartupTransport implements PtiloCoreTransport {
  _ControlledStartupTransport({
    required this.workspaces,
    required this.activeWorkspaceId,
    this.hydrationGate,
  });

  final List<PtiloWorkspaceDef> workspaces;
  final String activeWorkspaceId;
  final Completer<void>? hydrationGate;

  @override
  bool get isConnected => true;

  @override
  String get transportName => 'controlled-startup-test';

  @override
  Future<void> connect() async {}

  @override
  Future<void> disconnect() async {}

  @override
  Future<PtiloBridgeResponse> invoke(
    String method, [
    Map<String, Object?> params = const {},
  ]) async {
    if (method == 'workspace.list') {
      return PtiloBridgeResponse(
        id: '1',
        ok: true,
        result: {
          'data': {
            'activeWorkspaceId': activeWorkspaceId,
            'workspaces': [for (final w in workspaces) w.toJson()],
          },
        },
      );
    }
    if (method == 'capabilities.get' && hydrationGate != null) {
      await hydrationGate!.future;
    }
    return const PtiloBridgeResponse(id: '1', ok: true, result: {});
  }
}

PtiloWorkspaceDef _workspace({
  String id = 'ws_home',
  required String homeTabName,
  List<String> visibleTabNames = const [],
}) => PtiloWorkspaceDef(
  id: id,
  name: 'Home Tab',
  icon: 'HT',
  providers: const [
    {'providerId': 'pixiv', 'instanceId': 'pixiv', 'enabled': true},
  ],
  visibleTabNames: visibleTabNames,
  homeTabName: homeTabName,
);

Future<void> _pumpWorkspace(WidgetTester tester) async {
  await tester.pump();
  for (var i = 0; i < 12; i++) {
    await tester.pump(const Duration(milliseconds: 250));
  }
  await tester.pump();
}

void main() {
  setUpAll(() => LocaleSettings.setLocale(AppLocale.zhCn));

  group('resolvePtiloWorkspaceHomeTab', () {
    test('resolves a configured and allowed tab', () {
      expect(
        resolvePtiloWorkspaceHomeTab(_workspace(homeTabName: 'SEARCH')),
        PtiloTab.search,
      );
      expect(
        resolvePtiloWorkspaceHomeTab(_workspace(homeTabName: 'library')),
        PtiloTab.library,
      );
    });

    test('returns null for empty or gated tabs', () {
      expect(
        resolvePtiloWorkspaceHomeTab(_workspace(homeTabName: '')),
        isNull,
      );
      expect(
        resolvePtiloWorkspaceHomeTab(_workspace(homeTabName: 'unknown')),
        isNull,
      );
      expect(
        resolvePtiloWorkspaceHomeTab(
          _workspace(homeTabName: 'RECOMMEND', visibleTabNames: const ['SEARCH']),
        ),
        isNull,
      );
    });
  });

  testWidgets('cold start opens the workspace home tab', (tester) async {
    tester.view.physicalSize = const Size(1440, 900);
    tester.view.devicePixelRatio = 1;
    addTearDown(tester.view.reset);
    await tester.pumpWidget(
      TranslationProvider(
        child: MaterialApp(
          theme: VenireTheme.build(
            brightness: Brightness.light,
            preset: VenirePalettePreset.ptiloSage,
          ),
          home: PtiloInteractiveWorkspace(
            dispatcher: _NoOpDispatcher(),
            client: PtiloCoreClient(transport: LoopbackPtiloTransport()),
          ),
        ),
      ),
    );
    await _pumpWorkspace(tester);
    final shell = tester.widget<PtiloNavigationShell>(
      find.byType(PtiloNavigationShell),
    );
    // 内置 Ptilo 空间的 homeTabName 为 RECOMMEND，冷启动应直接进入推荐页。
    expect(shell.activeTab, PtiloTab.recommend);
    expect(tester.takeException(), isNull);
    await tester.pumpWidget(const SizedBox.shrink());
  });

  testWidgets(
    'restores workspace home tab immediately once registry loads and respects preemptive tab switch during hydration',
    (tester) async {
      tester.view.physicalSize = const Size(1440, 900);
      tester.view.devicePixelRatio = 1;
      addTearDown(tester.view.reset);

      final hydrationGate = Completer<void>();
      final transport = _ControlledStartupTransport(
        workspaces: [_workspace(id: 'ws_search', homeTabName: 'SEARCH')],
        activeWorkspaceId: 'ws_search',
        hydrationGate: hydrationGate,
      );

      await tester.pumpWidget(
        TranslationProvider(
          child: MaterialApp(
            theme: VenireTheme.build(
              brightness: Brightness.light,
              preset: VenirePalettePreset.ptiloSage,
            ),
            home: PtiloInteractiveWorkspace(
              dispatcher: _NoOpDispatcher(),
              client: PtiloCoreClient(transport: transport),
            ),
          ),
        ),
      );
      // 仅推进极短帧让 workspace.list 完成，此时后端全量水合仍被 hydrationGate 阻塞。
      await tester.pump();
      await tester.pump(const Duration(milliseconds: 50));

      final initialShell = tester.widget<PtiloNavigationShell>(
        find.byType(PtiloNavigationShell),
      );
      // 注册表就绪即立刻进入空间默认 Tab（SEARCH），无需等待全量水合结束。
      expect(initialShell.activeTab, PtiloTab.search);

      // 在水合仍在进行期间，用户抢先点击切换到其他 Tab（library）。
      initialShell.onTabSelect(PtiloTab.library);
      await tester.pump();
      expect(
        tester
            .widget<PtiloNavigationShell>(find.byType(PtiloNavigationShell))
            .activeTab,
        PtiloTab.library,
      );

      // 放行后端全量水合完成，验证不会把 Tab 自动恢复回默认 SEARCH。
      hydrationGate.complete();
      await _pumpWorkspace(tester);

      final finalShell = tester.widget<PtiloNavigationShell>(
        find.byType(PtiloNavigationShell),
      );
      expect(finalShell.activeTab, PtiloTab.library);
      expect(tester.takeException(), isNull);
      await tester.pumpWidget(const SizedBox.shrink());
    },
  );
}
