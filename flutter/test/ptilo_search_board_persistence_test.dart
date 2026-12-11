import 'dart:convert';

import 'package:flutter_test/flutter_test.dart';
import 'package:ptilo_bridge/ptilo_bridge.dart';
import 'package:ptilo_flutter/features/settings/ptilo_settings_store.dart';
import 'package:venire_widget_board/venire_widget_board.dart';

final class _RecordingPtiloTransport implements PtiloCoreTransport {
  _RecordingPtiloTransport(this._handler);

  final PtiloBridgeResponse Function(String method, Map<String, Object?> params)
  _handler;

  @override
  bool get isConnected => true;

  @override
  String get transportName => 'recording-test';

  @override
  Future<void> connect() async {}

  @override
  Future<void> disconnect() async {}

  @override
  Future<PtiloBridgeResponse> invoke(
    String method, [
    Map<String, Object?> params = const {},
  ]) async => _handler(method, params);
}

PtiloBridgeResponse _okResp(Object? result) =>
    PtiloBridgeResponse(id: 'test', ok: true, result: result);

/// 模拟 Rust `sync.widget_boards.import/export`：原样存取 JSON 字符串。
PtiloCoreClient _fakeClient(List<String> recorded) {
  final kv = <String, String>{};
  var savedBoardsJson = '';
  return PtiloCoreClient(
    transport: _RecordingPtiloTransport((method, params) {
      recorded.add(method);
      switch (method) {
        case 'settings.export':
          return _okResp({
            'ok': true,
            'data': {'json': jsonEncode(kv)},
          });
        case 'settings.set':
          kv[params['key'] as String] = params['value'].toString();
          return _okResp({
            'ok': true,
            'data': {'ok': true},
          });
        case 'sync.widget_boards.import':
          savedBoardsJson = (params['json'] as String?) ?? '';
          return _okResp({
            'ok': true,
            'data': {'ok': true},
          });
        case 'sync.widget_boards.export':
          return _okResp({
            'ok': true,
            'data': {'json': savedBoardsJson},
          });
        default:
          return _okResp({});
      }
    }),
  );
}

void main() {
  test(
    'search board round-trips every placement field (customHeightDp/groupId/shape/style/chrome)',
    () async {
      final recorded = <String>[];
      final client = _fakeClient(recorded);
      final store1 = PtiloSettingsStore(client: client);
      await store1.hydrate();
      expect(store1.searchPlacements, kDefaultSearchWidgetPlacements);

      // 每个字段都取非默认值，任何一层漏接都会让断言变红。
      final written = <VenireWidgetPlacement>[
        for (final p in kDefaultSearchWidgetPlacements.reversed)
          p.copyWith(
            span: const WidgetSpan(cols: 3, rows: 2),
            visible: p.id != PtiloSearchWidgetIds.trendingTags,
            surfaceStyle: WidgetSurfaceStyle.expressiveShape,
            chromeMode: WidgetChromeMode.header,
            shapeToken: 'sunny',
            groupId: p.id == PtiloSearchWidgetIds.presetBar ||
                    p.id == PtiloSearchWidgetIds.historyPinned
                ? 'stack_search'
                : null,
            customHeightDp: 312.0,
          ),
      ];
      await store1.updateSearchPlacements(written);
      expect(recorded, contains('sync.widget_boards.import'));

      final store2 = PtiloSettingsStore(client: client);
      await store2.hydrate();
      expect(store2.searchPlacements, written);
      final preset = store2.searchPlacements.firstWhere(
        (p) => p.id == PtiloSearchWidgetIds.presetBar,
      );
      expect(preset.customHeightDp, 312.0);
      expect(preset.groupId, 'stack_search');

      // 其他看板不受搜索看板写入影响。
      expect(store2.mePlacements, store1.mePlacements);

      store1.dispose();
      store2.dispose();
    },
  );

  test('clearing customHeightDp also survives a relaunch', () async {
    final client = _fakeClient(<String>[]);
    final store1 = PtiloSettingsStore(client: client);
    await store1.hydrate();
    await store1.updateSearchPlacements([
      for (final p in kDefaultSearchWidgetPlacements)
        p.copyWith(customHeightDp: 240.0),
    ]);
    await store1.updateSearchPlacements([
      for (final p in store1.searchPlacements)
        p.copyWith(clearCustomHeight: true),
    ]);

    final store2 = PtiloSettingsStore(client: client);
    await store2.hydrate();
    expect(
      store2.searchPlacements.every((p) => p.customHeightDp == null),
      isTrue,
    );

    store1.dispose();
    store2.dispose();
  });
}
