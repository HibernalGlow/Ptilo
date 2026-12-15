import 'package:flutter/material.dart';
import 'package:flutter_test/flutter_test.dart';
import 'package:ptilo_flutter/i18n/strings.g.dart';
import 'package:ptilo_flutter/ptilo_app.dart';
import 'package:venire_contracts/venire_contracts.dart';
import 'package:venire_design_system/venire_design_system.dart';

final class _NoOpDispatcher implements CapabilityDispatcher {
  @override
  Future<CapabilityResult> dispatch(CapabilityRequest request) async =>
      const CapabilityResult.ok(handledByModuleId: 'rossi');
}

PtiloWorkspaceDef _workspace({
  required String homeTabName,
  List<String> visibleTabNames = const [],
}) => PtiloWorkspaceDef(
  id: 'ws_home',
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
}
