import 'dart:convert';

import 'package:flutter/material.dart';
import 'package:flutter_test/flutter_test.dart';
import 'package:ptilo_bridge/ptilo_bridge.dart';
import 'package:ptilo_flutter/features/discover/ptilo_discover_view.dart';
import 'package:ptilo_flutter/features/settings/ptilo_settings_store.dart';
import 'package:ptilo_flutter/i18n/strings.g.dart';
import 'package:ptilo_flutter/shell/ptilo_top_bar.dart';
import 'package:ptilo_flutter/shell/ptilo_top_bar_config.dart';
import 'package:ptilo_flutter/workspace/ptilo_workspace_controller.dart';
import 'package:venire_contracts/venire_contracts.dart';
import 'package:venire_workspace_bubbles/venire_workspace_bubbles.dart';

const _discover = PtiloTopBarPageIds.discover;
const _following = PtiloTopBarPageIds.following;
const _bubbleKey = 'navigation.mobileBubblePlacement';
final _customization = PtiloTopBarCustomization.empty
    .withPageOverride(
      _following,
      PtiloTopBarZoneConfig.globalDefault.copyWith(mergeHeaderRows: false),
    )
    .withPageOverride(
      _discover,
      PtiloTopBarZoneConfig.globalDefault.copyWith(showSearchBox: true),
    );

void main() {
  testWidgets('Discover restores its saved header on returning and reopening', (
    tester,
  ) async {
    tester.view.devicePixelRatio = 1;
    tester.view.physicalSize = const Size(400, 890);
    addTearDown(tester.view.resetDevicePixelRatio);
    addTearDown(tester.view.resetPhysicalSize);
    final rust = _SettingsTransport();
    final room = _SettingsTransport();
    final client = PtiloCoreClient(
      transport: PtiloBackendRouter(
        rustTransport: rust,
        kotlinTransport: room,
        config: PtiloBackendRoutingConfig.singleRustFirst,
      ),
    );
    final controller = PtiloWorkspaceController(
      client: client,
      dispatcher: _NoopDispatcher(),
    );
    addTearDown(controller.dispose);
    PtiloSettingsStore makeStore() {
      final store = PtiloSettingsStore(client: client);
      addTearDown(store.dispose);
      return store;
    }

    Widget app(PtiloSettingsStore? store) => TranslationProvider(
      child: MaterialApp(
        home: Scaffold(
          body: store == null
              ? const SizedBox.shrink()
              : PtiloDiscoverView(
                  controller: controller,
                  settingsStore: store,
                  onOpenDetail: (_, {page = 0}) {},
                  onOpenArtist: (_, _) {},
                  onOpenTagSearch: (_) {},
                  onOpenRecommend: () {},
                  onOpenRanking: () {},
                  onOpenSearch: () {},
                  onOpenQuickReview: () {},
                  onOpenSettings: () {},
                  onOpenLayoutPopover: (_) {},
                ),
        ),
      ),
    );
    final store = makeStore();
    await store.hydrate();
    await tester.pumpWidget(app(store));
    await tester.pumpAndSettle();

    final brandBar = find.byType(PtiloMobileBrandTopBar);
    bool showsSearchBox() =>
        tester.widget<PtiloMobileBrandTopBar>(brandBar).config.showSearchBox;
    expect(showsSearchBox(), isFalse);
    await tester.longPress(
      find.descendant(of: brandBar, matching: find.text('Ptilo')),
    );
    await tester.pumpAndSettle();
    final toggle = find.widgetWithText(SwitchListTile, '顶栏嵌入搜索框');
    await tester.tap(toggle);
    await tester.pumpAndSettle();

    final save = find.widgetWithText(FilledButton, '保存应用');
    rust.failWrite = true;
    await tester.tap(save);
    await tester.pumpAndSettle();
    expect(save, findsOneWidget);
    expect(find.text(t.ptilo.nav_customize_save_failed), findsOneWidget);
    expect(tester.widget<SwitchListTile>(toggle).value, isTrue);
    expect(loadPtiloTopBarCustomization(store).hasOverride(_discover), isFalse);

    rust.failWrite = false;
    await tester.tap(save);
    await tester.pumpAndSettle();
    expect(save, findsNothing);
    expect(showsSearchBox(), isTrue);

    await tester.pumpWidget(app(null));
    await tester.pumpAndSettle();
    await store.hydrate();
    await tester.pumpWidget(app(store));
    await tester.pumpAndSettle();
    expect(showsSearchBox(), isTrue);

    final reopened = makeStore();
    await reopened.hydrate();
    await tester.pumpWidget(app(reopened));
    await tester.pumpAndSettle();
    expect(showsSearchBox(), isTrue);
    expect(rust.calls.where((call) => call.$1 == 'settings.import'), isEmpty);
    expect(room.calls, isEmpty);
  });

  test(
    'top-bar settings do not read from or write to a Room-only host',
    () async {
      final room = _SettingsTransport({
        'navigation': {
          'topBarCustomization': _customization.toJson(),
          'mobileBubblePlacement': MobileBubblePlacement.inTopBar.settingValue,
        },
        'ptiloExtensions': {
          'appTheme': 'SYSTEM',
          'tabOrders': {
            'venire_navigation_topBarCustomization': [
              'v1',
              jsonEncode(_customization.toJson()),
            ],
            'venire_navigation_mobileBubblePlacement': [
              'v1',
              MobileBubblePlacement.inTopBar.settingValue,
            ],
          },
        },
      });
      final store = PtiloSettingsStore(
        client: PtiloCoreClient(transport: room),
      );
      addTearDown(store.dispose);
      await store.hydrate();
      expect(
        loadPtiloTopBarCustomization(store).hasOverride(_discover),
        isFalse,
      );
      expect(store.hasKey(kPtiloTopBarCustomizationKey), isFalse);
      expect(store.stringValue(_bubbleKey, 'default'), 'default');
      expect(
        room.calls.where(
          (call) =>
              call.$2 == kPtiloTopBarCustomizationKey || call.$2 == _bubbleKey,
        ),
        isEmpty,
      );

      room.calls.clear();
      expect(
        await store.setValues({
          kPtiloTopBarCustomizationKey: jsonEncode(_customization.toJson()),
          _bubbleKey: MobileBubblePlacement.inTopBar.settingValue,
        }),
        isFalse,
      );
      expect(store.lastError, contains('RUST_REQUIRED'));
      expect(room.calls, isEmpty);
      expect(
        loadPtiloTopBarCustomization(store).hasOverride(_discover),
        isFalse,
      );
    },
  );
}

final class _NoopDispatcher implements CapabilityDispatcher {
  @override
  Future<CapabilityResult> dispatch(CapabilityRequest request) async =>
      CapabilityResult.unhandled('No handler in tests');
}

final class _SettingsTransport implements PtiloCoreTransport {
  _SettingsTransport([this.snapshot = const {}]);

  final Map<String, Object?> snapshot;
  final calls = <(String, Object?)>[];
  final _kv = <String, String>{};
  bool failWrite = false;

  @override
  bool get isConnected => true;
  @override
  String get transportName => 'top-bar-test';
  @override
  Future<void> connect() async {}
  @override
  Future<void> disconnect() async {}

  @override
  Future<PtiloBridgeResponse> invoke(
    String method, [
    Map<String, Object?> params = const {},
  ]) async {
    final key = params['key'] as String?;
    calls.add((method, key));
    PtiloBridgeResponse ok([Map<String, Object?> data = const {}]) =>
        PtiloBridgeResponse(
          id: method,
          ok: true,
          result: {'ok': true, 'data': data},
        );
    switch (method) {
      case 'settings.export':
        return ok({'json': jsonEncode(snapshot)});
      case 'settings.get':
        return ok({'value': _kv[key]});
      case 'settings.set':
        if (failWrite) {
          return PtiloBridgeResponse(
            id: method,
            ok: false,
            error: const PtiloBridgeError(
              code: 'INVALID_ARGUMENT',
              message: 'Injected Rust write failure',
            ),
          );
        }
        _kv[key!] = params['value']! as String;
        return ok();
      default:
        return ok();
    }
  }
}
