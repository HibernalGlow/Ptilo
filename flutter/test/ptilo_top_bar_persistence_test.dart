import 'dart:convert';
import 'dart:io';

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
    final transport = _TopBarRoomTransport();
    final client = PtiloCoreClient(transport: transport);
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
    transport.failImport = true;
    await tester.tap(save);
    await tester.pumpAndSettle();
    expect(save, findsOneWidget);
    expect(find.text(t.ptilo.nav_customize_save_failed), findsOneWidget);
    expect(tester.widget<SwitchListTile>(toggle).value, isTrue);
    expect(loadPtiloTopBarCustomization(store).hasOverride(_discover), isFalse);

    transport.failImport = false;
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
  });

  final daemon = Platform.environment['VENIRE_PTILO_TEST_DAEMON'];
  test(
    'Discover and Following overrides survive restarting the Room daemon',
    () async {
      final home = await Directory.systemTemp.createTemp('ptilo-top-bar-room-');
      addTearDown(() => home.delete(recursive: true));
      PtiloSettingsStore launch() {
        final transport = PtiloNdjsonDaemonTransport(
          executable: daemon!,
          arguments: [],
          environment: {'JAVA_TOOL_OPTIONS': '-Duser.home=${home.path}'},
        );
        final store = PtiloSettingsStore(
          client: PtiloCoreClient(transport: transport),
        );
        addTearDown(transport.disconnect);
        addTearDown(store.dispose);
        return store;
      }

      final first = launch();
      await first.hydrate();
      final backup = jsonDecode(await first.exportFullJson()) as Map;
      final extensions = backup['ptiloExtensions'] as Map;
      extensions['tabOrders'] = {
        'cmp-existing': ['a', 'b'],
      };
      expect(await first.importFullJson(jsonEncode(backup)), isTrue);
      expect(
        await first.setValues({
          kPtiloTopBarCustomizationKey: jsonEncode(_customization.toJson()),
          _bubbleKey: MobileBubblePlacement.inTopBar.settingValue,
        }, optimistic: false),
        isTrue,
        reason: first.lastError,
      );
      await first.client.disconnect();

      final restarted = launch();
      await restarted.hydrate();
      final restored = loadPtiloTopBarCustomization(restarted);
      expect(restored.toJson(), _customization.toJson());
      expect(
        restarted.stringValue(_bubbleKey, ''),
        MobileBubblePlacement.inTopBar.settingValue,
      );
      final persisted = jsonDecode(await restarted.exportFullJson()) as Map;
      expect(persisted['ptiloExtensions']['tabOrders']['cmp-existing'], [
        'a',
        'b',
      ]);
    },
    skip: daemon == null
        ? 'Set VENIRE_PTILO_TEST_DAEMON to the installed JVM bridge'
        : false,
  );
}

final class _NoopDispatcher implements CapabilityDispatcher {
  @override
  Future<CapabilityResult> dispatch(CapabilityRequest request) async =>
      CapabilityResult.unhandled('No handler in tests');
}

/// Models the legacy import contract: only supported extension fields survive.
final class _TopBarRoomTransport implements PtiloCoreTransport {
  bool failImport = false;
  Map<String, Object?> _snapshot = const {
    'ptiloExtensions': {'appTheme': 'SYSTEM'},
  };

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
    PtiloBridgeResponse ok([Map<String, Object?> data = const {}]) =>
        PtiloBridgeResponse(
          id: method,
          ok: true,
          result: {'ok': true, 'data': data},
        );
    PtiloBridgeResponse error(String code) => PtiloBridgeResponse(
      id: method,
      ok: true,
      result: {
        'ok': false,
        'error': {'code': code},
      },
    );
    switch (method) {
      case 'settings.export':
        return ok({'json': jsonEncode(_snapshot)});
      case 'settings.get':
        return error('NOT_FOUND');
      case 'settings.set':
        return error('INVALID_ARGUMENT');
      case 'settings.import':
        if (failImport) return error('INTERNAL');
        final imported = jsonDecode(params['json']! as String) as Map;
        final extensions = imported['ptiloExtensions'] as Map;
        _snapshot = {
          'ptiloExtensions': {
            'appTheme': extensions['appTheme'],
            'tabOrders': extensions['tabOrders'],
          },
        };
        return ok();
      default:
        return ok();
    }
  }
}
