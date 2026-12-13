import 'dart:async';
import 'dart:convert';

import 'package:flutter_test/flutter_test.dart';
import 'package:ptilo_bridge/ptilo_bridge.dart';
import 'package:ptilo_flutter/core/ptilo_theme_sync.dart';
import 'package:ptilo_flutter/core/ptilo_window_chrome.dart';
import 'package:ptilo_flutter/features/settings/ptilo_settings_store.dart';
import 'package:shared_preferences/shared_preferences.dart';

class _SnapshotTransport implements PtiloCoreTransport {
  final calls = <String>[];
  final data = <String, Object?>{
    'appearance': {'blackTheme': true, 'transparentTitleBar': true},
    'ptiloExtensions': {'widgetBoards': <String, Object?>{}},
  };
  final pending = Completer<void>();

  @override
  String get transportName => 'snapshot-test';
  @override
  bool isConnected = false;
  @override
  Future<void> connect() async => isConnected = true;
  @override
  Future<void> disconnect() async => isConnected = false;

  @override
  Future<PtiloBridgeResponse> invoke(
    String method, [
    Map<String, Object?> params = const {},
  ]) async {
    calls.add(method);
    final snapshot = jsonEncode(data);
    if (method == 'settings.export') await pending.future;
    return PtiloBridgeResponse(
      id: '1',
      ok: true,
      result: {
        'ok': true,
        'data': {'json': snapshot},
      },
    );
  }
}

void main() {
  TestWidgetsFlutterBinding.ensureInitialized();
  test(
    'new keys round-trip through export with no startup registration',
    () async {
      final client = PtiloCoreClient(transport: LoopbackPtiloTransport());
      final initial = PtiloSettingsStore(client: client);
      final restored = PtiloSettingsStore(client: client);
      addTearDown(initial.dispose);
      addTearDown(restored.dispose);
      final key = 'future.${DateTime.now().microsecondsSinceEpoch}';
      final items = ['one', 'two'];
      final payload = {'items': items, 'enabled': true};
      await initial.setValues({
        '$key.mode': 'expressive',
        '$key.items': items,
        '$key.payload': payload,
        '$key.visible': false,
      });
      await restored.ensureHydrated();
      expect(restored.stringValue('$key.mode', ''), 'expressive');
      expect(jsonDecode(restored.stringValue('$key.items', '')), items);
      expect(jsonDecode(restored.stringValue('$key.payload', '')), payload);
      expect(restored.boolValue('$key.visible', true), isFalse);
    },
  );

  test(
    'startup fans out one snapshot and explicit refresh reads a new one',
    () async {
      SharedPreferences.setMockInitialValues({});
      final transport = _SnapshotTransport();
      final client = PtiloCoreClient(transport: transport);
      final store = PtiloSettingsStore(client: client);
      addTearDown(store.dispose);
      final payload = {
        'items': ['a', 'b'],
        'scale': 1.25,
      };
      transport.data['newModule'] = {'payload': payload, 'mode': 'old'};
      final workspace = store.ensureHydrated();
      final titleBar = loadPtiloTitleBarStyle(
        client: client,
        settingsStore: store,
      );
      await Future<void>.delayed(Duration.zero);
      expect(transport.calls, ['settings.export']);
      await store.setValue('newModule.mode', 'edited');
      transport.pending.complete();
      await workspace;
      await titleBar;
      final appearance = await loadSavedPtiloAppearance(
        client: client,
        settingsStore: store,
      );
      expect(appearance.amoledBlack, isTrue);
      expect(store.stringValue('newModule.mode', ''), 'edited');
      expect(store.doubleValue('newModule.payload.scale', 0), 1.25);
      expect(jsonDecode(store.stringValue('newModule.payload', '')), payload);
      expect(transport.calls, ['settings.export', 'settings.set']);

      transport.data['newModule'] = {'mode': 'updated'};
      await store.hydrate();
      expect(store.stringValue('newModule.mode', ''), 'updated');
      expect(store.hasKey('newModule.payload'), isFalse);
      expect(transport.calls, [
        'settings.export',
        'settings.set',
        'settings.export',
      ]);
    },
  );
}
