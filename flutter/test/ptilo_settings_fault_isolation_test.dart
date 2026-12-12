import 'package:flutter/material.dart';
import 'package:flutter_test/flutter_test.dart';
import 'package:ptilo_bridge/ptilo_bridge.dart';
import 'package:ptilo_flutter/core/ptilo_ui_strings_scope.dart';
import 'package:ptilo_flutter/features/settings/ptilo_settings_cards_live_stage.dart';
import 'package:ptilo_flutter/features/settings/ptilo_settings_sections.dart';
import 'package:ptilo_flutter/features/settings/ptilo_settings_store.dart';
import 'package:ptilo_flutter/features/settings/ptilo_settings_view.dart';
import 'package:ptilo_flutter/i18n/strings.g.dart';
import 'package:ptilo_flutter/workspace/ptilo_workspace_controller.dart';
import 'package:venire_design_system/venire_design_system.dart';
import 'package:venire_shell_ui/venire_shell_ui.dart';

class _InjectedStore extends PtiloSettingsStore {
  _InjectedStore({required super.client});

  bool failCards = false;

  @override
  bool boolValue(String key, bool fallback) {
    if (failCards && key == 'cards.multiImageCarousel') {
      throw StateError('injected cards stage failure');
    }
    return super.boolValue(key, fallback);
  }
}

void main() {
  testWidgets('cards Done failure leaves compact settings navigation usable', (
    tester,
  ) async {
    LocaleSettings.setLocale(AppLocale.zhCn);
    tester.view.physicalSize = const Size(400, 890);
    tester.view.devicePixelRatio = 1;
    addTearDown(tester.view.reset);
    final client = PtiloCoreClient(transport: LoopbackPtiloTransport());
    final controller = PtiloWorkspaceController(client: client);
    final store = _InjectedStore(client: client);
    addTearDown(controller.dispose);
    addTearDown(store.dispose);

    await tester.pumpWidget(
      TranslationProvider(
        child: MaterialApp(
          theme: VenireTheme.build(brightness: Brightness.light).copyWith(
            splashFactory: NoSplash.splashFactory,
            platform: TargetPlatform.macOS,
          ),
          home: PtiloUiStringsScope(
            child: Scaffold(
              body: VenireViewportScope(
                width: 400,
                viewportClass: VenireViewportClass.compact,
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
        ),
      ),
    );
    await tester.pumpAndSettle();
    final cardsTile = find.byKey(const ValueKey('bento_tile_cards'));
    final aboutTile = find.byKey(const ValueKey('bento_tile_about'));
    final categories = find
        .descendant(
          of: find.byKey(const ValueKey('ptilo_settings_bento_home')),
          matching: find.byType(Scrollable),
        )
        .first;
    final back = find.byKey(const ValueKey('ptilo_settings_detail_back'));
    final stage = find.byType(PtiloCardsLiveStage);
    final edit = find.byKey(const ValueKey('venire-preview-edit-layout'));
    final retry = find.widgetWithText(FilledButton, t.ptilo.retry);

    await tester.tap(cardsTile);
    await tester.pumpAndSettle();
    expect(stage, findsOneWidget);
    await tester.ensureVisible(edit);
    await tester.tap(edit);
    await tester.pumpAndSettle();
    expect(
      find.byKey(const ValueKey('venire-preview-reset-layout')),
      findsOneWidget,
    );

    store.failCards = true;
    await tester.tap(edit);
    await tester.pumpAndSettle();
    expect(tester.takeException(), isA<StateError>());
    expect(stage, findsNothing);
    expect(find.byKey(const ValueKey('settings_pane_cards')), findsOneWidget);
    expect(back, findsOneWidget);
    expect(retry, findsOneWidget);

    // The sidebar and a different section remain usable, and returning does
    // not automatically remount the failing stage.
    await tester.ensureVisible(back);
    await tester.tap(back);
    await tester.pumpAndSettle();
    await tester.scrollUntilVisible(aboutTile, 500, scrollable: categories);
    await tester.tap(aboutTile);
    await tester.pumpAndSettle();
    expect(find.byKey(const ValueKey('settings_pane_about')), findsOneWidget);
    await tester.tap(back);
    await tester.pumpAndSettle();
    await tester.scrollUntilVisible(cardsTile, -500, scrollable: categories);
    await tester.tap(cardsTile);
    await tester.pumpAndSettle();
    expect(stage, findsNothing);
    expect(tester.takeException(), isNull);

    store.failCards = false;
    await tester.ensureVisible(retry);
    await tester.tap(retry);
    await tester.pumpAndSettle();
    expect(stage, findsOneWidget);
    expect(
      find.byKey(const ValueKey('venire-preview-reset-layout')),
      findsNothing,
    );
    expect(tester.takeException(), isNull);
    await tester.pumpWidget(const SizedBox.shrink());
  });
}
