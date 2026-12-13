import 'dart:io';

import 'package:flutter/material.dart';
import 'package:flutter/services.dart';
import 'package:flutter_test/flutter_test.dart';
import 'package:ptilo_flutter/core/ptilo_vector_icons.dart';
import 'package:ptilo_flutter/features/dialogs/ptilo_dock_customization_dialog.dart';
import 'package:ptilo_flutter/features/settings/ptilo_settings_store.dart';
import 'package:ptilo_flutter/features/search/ptilo_search_bar_and_controls.dart';
import 'package:ptilo_flutter/features/search/ptilo_search_smart_router.dart';
import 'package:ptilo_flutter/i18n/strings.g.dart';
import 'package:ptilo_flutter/ptilo_app.dart';
import 'package:ptilo_flutter/shell/ptilo_page_badge.dart';
import 'package:venire_contracts/venire_contracts.dart';
import 'package:venire_design_system/venire_design_system.dart';

final class _NoopDispatcher implements CapabilityDispatcher {
  @override
  Future<CapabilityResult> dispatch(CapabilityRequest request) async =>
      const CapabilityResult.ok(handledByModuleId: 'rossi');
}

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

  final flutterRoot = Platform.environment['FLUTTER_ROOT'];
  final iconsFile = File(
    '$flutterRoot/bin/cache/artifacts/material_fonts/MaterialIcons-Regular.otf',
  );
  if (iconsFile.existsSync()) {
    final iconLoader = FontLoader('MaterialIcons');
    final bytes = await iconsFile.readAsBytes();
    iconLoader.addFont(Future.value(ByteData.sublistView(bytes)));
    await iconLoader.load();
  }
}

Widget _wrapPtiloApp({
  required Size viewport,
  required Widget child,
  required Brightness brightness,
  required String keyTag,
  VenirePalettePreset preset = VenirePalettePreset.energy,
}) {
  final baseTheme = VenireTheme.build(brightness: brightness, preset: preset);
  final themed = baseTheme.copyWith(
    splashFactory: InkRipple.splashFactory,
    textTheme: baseTheme.textTheme.apply(fontFamily: _goldenFontFamily),
    primaryTextTheme: baseTheme.primaryTextTheme.apply(
      fontFamily: _goldenFontFamily,
    ),
  );
  return MediaQuery(
    data: MediaQueryData(size: viewport),
    child: MaterialApp(
      key: ValueKey(keyTag),
      debugShowCheckedModeBanner: false,
      theme: themed,
      home: TranslationProvider(
        child: VenireExpressiveThemeBridge(child: child),
      ),
    ),
  );
}

Future<void> _settle(WidgetTester tester, {int frames = 10}) async {
  for (var i = 0; i < frames; i++) {
    await tester.pump(const Duration(milliseconds: 60));
  }
}

void _expectPageBadge(WidgetTester tester, PtiloTab tab) {
  final badge = find.byWidgetPredicate(
    (widget) => widget is PtiloPageBadge && widget.pageId == tab.name,
  );
  expect(badge, findsOneWidget);
  final mark = find.descendant(of: badge, matching: find.byType(VenirePageBadge));
  expect(tester.widget<VenirePageBadge>(mark).family, tab.energyFamily);
}

void main() {
  setUpAll(() async {
    await LocaleSettings.setLocale(AppLocale.zhCn);
    await _ensureGoldenFontsLoaded();
  });

  testWidgets('Ptilo navigation background options at 360dp', (tester) async {
    const size = Size(360, 800);
    tester.view.physicalSize = size;
    tester.view.devicePixelRatio = 1;
    addTearDown(tester.view.resetPhysicalSize);
    addTearDown(tester.view.resetDevicePixelRatio);
    final store = PtiloSettingsStore(client: PtiloCoreClient());
    addTearDown(store.dispose);
    await tester.pumpWidget(
      _wrapPtiloApp(
        viewport: size,
        brightness: Brightness.light,
        keyTag: 'nav_picker',
        child: const Scaffold(body: SizedBox.expand()),
      ),
    );
    showPtiloDockCustomizationDialog(
      tester.element(find.byType(Scaffold)),
      settingsStore: store,
    );
    await tester.pumpAndSettle();
    for (final (mode, key) in [
      ('single', 'desktop/layers/discover'),
      ('double', 'layers/double'),
    ]) {
      await tester.tap(find.byKey(ValueKey(key)));
      await tester.pumpAndSettle();
      expect(
        find.byKey(const ValueKey('layers/done')).hitTestable(),
        findsOneWidget,
      );
      await expectLater(
        find.byType(MaterialApp),
        matchesGoldenFile('goldens/navigation/picker_$mode.png'),
      );
    }
  });

  for (final brightness in [Brightness.dark, Brightness.light]) {
    final tag = brightness == Brightness.dark ? 'dark' : 'light';
    testWidgets('Ptilo Discover & Search under EnergyUI [$tag]', (
      tester,
    ) async {
      const desktopSize = Size(1280, 860);
      tester.view.physicalSize = desktopSize;
      tester.view.devicePixelRatio = 1.0;
      addTearDown(tester.view.resetPhysicalSize);
      addTearDown(tester.view.resetDevicePixelRatio);

      await tester.pumpWidget(
        _wrapPtiloApp(
          viewport: desktopSize,
          brightness: brightness,
          keyTag: 'ptilo_energy_discover_search_$tag',
          child: PtiloInteractiveWorkspace(dispatcher: _NoopDispatcher()),
        ),
      );
      await _settle(tester);

      final sidebar = find.byType(VenireSidebar);
      _expectPageBadge(tester, PtiloTab.recommend);
      expect(
        find.descendant(of: sidebar, matching: find.byType(PtiloBrandLogo)),
        findsWidgets,
      );
      if (brightness == Brightness.dark) {
        await expectLater(
          find.byType(MaterialApp),
          matchesGoldenFile('goldens/page_badges/recommend_desktop.png'),
        );
      }
      Future<void> selectTab(String label) async {
        await tester.tap(
          find.descendant(of: sidebar, matching: find.text(label)),
        );
        await _settle(tester);
        final nav = tester.widget<VenireSidebar>(sidebar);
        expect(nav.destinations[nav.selectedIndex].label, label);
      }

      await selectTab(t.ptilo.tab_discover);
      _expectPageBadge(tester, PtiloTab.discover);
      expect(find.byType(VenireEnergyHeaderHorizon), findsOneWidget);
      await expectLater(
        find.byType(MaterialApp),
        matchesGoldenFile('goldens/navigation/energy_discover_$tag.png'),
      );

      await selectTab(t.ptilo.tab_search);
      _expectPageBadge(tester, PtiloTab.search);
      final nav = tester.widget<VenireSidebar>(sidebar);
      expect(
        nav.destinations[nav.selectedIndex].energyFamily,
        PtiloTab.search.energyFamily,
      );
      expect(find.byKey(const ValueKey('ptilo_search_input')), findsOneWidget);
      await expectLater(
        find.byType(MaterialApp),
        matchesGoldenFile('goldens/navigation/energy_search_$tag.png'),
      );
    });

    final size = brightness == Brightness.dark
        ? const Size(360, 800)
        : const Size(400, 890);
    testWidgets('Ptilo mobile navigation and discover [$tag]', (tester) async {
      tester.view.physicalSize = size;
      tester.view.devicePixelRatio = 1;
      addTearDown(tester.view.resetPhysicalSize);
      addTearDown(tester.view.resetDevicePixelRatio);
      await tester.pumpWidget(
        _wrapPtiloApp(
          viewport: size,
          brightness: brightness,
          keyTag: 'ptilo_mobile_$tag',
          child: PtiloInteractiveWorkspace(dispatcher: _NoopDispatcher()),
        ),
      );
      await _settle(tester);
      final dock = find.byType(VenireFloatingNavigation);
      _expectPageBadge(tester, PtiloTab.recommend);
      final discover = find.descendant(
        of: dock,
        matching: find.bySemanticsLabel(t.ptilo.tab_discover),
      );
      await tester.tap(discover);
      await _settle(tester);
      _expectPageBadge(tester, PtiloTab.discover);
      final nav = tester.widget<VenireFloatingNavigation>(dock);
      expect(
        nav.destinations[nav.selectedIndex!].energyFamily,
        PtiloTab.discover.energyFamily,
      );
      expect(find.byType(VenireEnergyHeaderHorizon), findsOneWidget);
      expect(tester.getRect(dock).right, lessThanOrEqualTo(size.width));
      await expectLater(
        find.byType(MaterialApp),
        matchesGoldenFile('goldens/navigation/energy_mobile_$tag.png'),
      );
    });
  }

  for (final size in const [Size(360, 800), Size(400, 890), Size(1280, 860)]) {
    testWidgets('Ptilo Expressive navigation at ${size.width}', (tester) async {
      tester.view.physicalSize = size;
      tester.view.devicePixelRatio = 1;
      addTearDown(tester.view.resetPhysicalSize);
      addTearDown(tester.view.resetDevicePixelRatio);
      final width = size.width.toInt();
      await tester.pumpWidget(
        _wrapPtiloApp(
          viewport: size,
          brightness: width == 360 ? Brightness.dark : Brightness.light,
          preset: VenirePalettePreset.ptiloSage,
          keyTag: 'ptilo_expressive_$width',
          child: PtiloInteractiveWorkspace(dispatcher: _NoopDispatcher()),
        ),
      );
      await _settle(tester);
      final mobile = width < 600;
      _expectPageBadge(tester, PtiloTab.recommend);
      if (width == 360) {
        await expectLater(
          find.byType(MaterialApp),
          matchesGoldenFile('goldens/page_badges/recommend_mobile.png'),
        );
      }
      final nav = find.byType(
        mobile ? VenireFloatingNavigation : VenireSidebar,
      );
      await tester.tap(
        find.descendant(
          of: nav,
          matching: mobile
              ? find.bySemanticsLabel(t.ptilo.tab_discover)
              : find.text(t.ptilo.tab_discover),
        ),
      );
      await _settle(tester);
      expect(find.byType(VenireNavigationMark), findsNothing);
      _expectPageBadge(tester, PtiloTab.discover);
      if (mobile) {
        final dock = tester.widget<VenireFloatingNavigation>(nav);
        expect(
          dock.destinations[dock.selectedIndex!].layers,
          PtiloTab.discover.defaultLayers,
        );
      } else {
        final sidebar = tester.widget<VenireSidebar>(nav);
        expect(
          sidebar.destinations[sidebar.selectedIndex].layers,
          PtiloTab.discover.defaultLayers,
        );
      }
      expect(tester.getRect(nav).right, lessThanOrEqualTo(size.width));
      await expectLater(
        find.byType(MaterialApp),
        matchesGoldenFile('goldens/navigation/expressive_$width.png'),
      );
    });
  }

  for (final size in const [Size(360, 800), Size(400, 890), Size(900, 860)]) {
    testWidgets('Smart search focus, submit and loading at ${size.width}', (
      tester,
    ) async {
      tester.view.physicalSize = size;
      tester.view.devicePixelRatio = 1;
      addTearDown(tester.view.resetPhysicalSize);
      addTearDown(tester.view.resetDevicePixelRatio);
      final controller = PtiloWorkspaceController();
      final query = TextEditingController();
      final loading = ValueNotifier(false);
      addTearDown(controller.dispose);
      addTearDown(query.dispose);
      addTearDown(loading.dispose);
      final compact = size.width < 600;
      final tag = size.width.toInt();
      const capture = ValueKey('search_interaction');
      await tester.pumpWidget(
        _wrapPtiloApp(
          viewport: size,
          brightness: size.width == 360 ? Brightness.dark : Brightness.light,
          keyTag: 'ptilo_focus_$tag',
          child: Scaffold(
            body: Align(
              alignment: Alignment.topCenter,
              child: RepaintBoundary(
                key: capture,
                child: Material(
                  child: Padding(
                    padding: const EdgeInsets.all(16),
                    child: Column(
                      mainAxisSize: MainAxisSize.min,
                      children: [
                        ValueListenableBuilder<bool>(
                          valueListenable: loading,
                          builder: (_, busy, _) => PtiloSearchBar(
                            controller: controller,
                            queryTextController: query,
                            searchType: PtiloSearchType.smart,
                            searchMode: 0,
                            isCompact: compact,
                            isLoading: busy,
                            chips: const [],
                            smartSuggestions: const [],
                            onSearchTypeChange: (_) {},
                            onDraftChanged: (_) {},
                            onClear: query.clear,
                            onSubmit: () => loading.value = true,
                            onRemoveChip: (_) {},
                            onSelectAutocomplete: (_) {},
                            onAppendAutocomplete: (_) {},
                            onSelectSmartSuggestion: (_) {},
                          ),
                        ),
                        const SizedBox(height: 10),
                        PtiloSearchModeTabs(
                          selectedMode: 0,
                          onSelectMode: (_) {},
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
      final field = find.byType(EditableText);
      final face = find.byKey(const ValueKey('ptilo_search_bar_face'));
      final submit = find.byKey(const ValueKey('ptilo_search_submit_btn'));
      final halo = find.byType(VenireEnergyHaloDecorator);
      bool active() => tester.widget<VenireEnergyHaloDecorator>(halo).active;
      final initial = tester.getRect(face);
      expect(initial.height, compact ? 46 : 48);
      expect(active(), isFalse);
      await tester.tap(field);
      await _settle(tester, frames: 5);
      expect(active(), isTrue);
      expect(tester.getRect(face), initial);
      if (compact) {
        await expectLater(
          find.byKey(capture),
          matchesGoldenFile('goldens/energy/search_focus_$tag.png'),
        );
      }
      await tester.enterText(field, 'Pixiv');
      await tester.pump();
      await tester.tap(submit);
      await _settle(tester);
      expect(active(), isFalse);
      expect(query.text, 'Pixiv');
      expect(tester.widget<VenireEnergyHaloDecorator>(halo).isLoading, isTrue);
      expect(find.byType(VenireEnergyHeaderHorizon), findsOneWidget);
      expect(tester.getRect(face), initial);
      loading.value = false;
      await _settle(tester);
      expect(active(), isFalse);
      expect(find.byType(VenireEnergyHeaderHorizon), findsNothing);
      expect(tester.getRect(face), initial);
    });
  }
}
