import 'dart:convert';

import 'package:flutter_test/flutter_test.dart';
import 'package:ptilo_bridge/ptilo_bridge.dart';
import 'package:ptilo_flutter/core/ptilo_window_chrome.dart';
import 'package:venire_window_chrome/venire_window_chrome.dart';

void main() {
  group('Ptilo 标题栏档位持久化', () {
    test('默认读不到时回落到原生标题栏', () async {
      final transport = _TitleBarTransport();
      final client = PtiloCoreClient(transport: transport);
      expect(
        await loadPtiloTitleBarStyle(client: client),
        VenireTitleBarStyle.native,
      );
    });

    test('只开透明档读到 transparent', () async {
      final transport = _TitleBarTransport()
        ..kv[ptiloTransparentTitleBarKey] = 'true';
      final client = PtiloCoreClient(transport: transport);
      expect(
        await loadPtiloTitleBarStyle(client: client),
        VenireTitleBarStyle.transparent,
      );
    });

    test('两档都开读到 fused', () async {
      final transport = _TitleBarTransport()
        ..kv[ptiloTransparentTitleBarKey] = 'true'
        ..kv[ptiloTransparentTitleBarFusedKey] = 'true';
      final client = PtiloCoreClient(transport: transport);
      expect(
        await loadPtiloTitleBarStyle(client: client),
        VenireTitleBarStyle.fused,
      );
    });

    test('只有 fused 为真时仍回落原生（没有可融合的透明栏）', () async {
      final transport = _TitleBarTransport()
        ..kv[ptiloTransparentTitleBarFusedKey] = 'true';
      final client = PtiloCoreClient(transport: transport);
      expect(
        await loadPtiloTitleBarStyle(client: client),
        VenireTitleBarStyle.native,
      );
    });

    test('持久化把三档拆回两个布尔键', () async {
      final writes = <(String, bool)>[];
      await persistPtiloTitleBarStyle(
        VenireTitleBarStyle.fused,
        setValue: (key, value) async => writes.add((key, value)),
      );
      expect(writes, [
        (ptiloTransparentTitleBarKey, true),
        (ptiloTransparentTitleBarFusedKey, true),
      ]);
    });

    test('原生档把两个键都写成 false', () async {
      final writes = <(String, bool)>[];
      await persistPtiloTitleBarStyle(
        VenireTitleBarStyle.native,
        setValue: (key, value) async => writes.add((key, value)),
      );
      expect(writes, [
        (ptiloTransparentTitleBarKey, false),
        (ptiloTransparentTitleBarFusedKey, false),
      ]);
    });

    test('读写往返保持档位不变', () async {
      for (final style in VenireTitleBarStyle.values) {
        final transport = _TitleBarTransport();
        await persistPtiloTitleBarStyle(
          style,
          setValue: (key, value) async => transport.kv[key] = '$value',
        );
        final client = PtiloCoreClient(transport: transport);
        expect(await loadPtiloTitleBarStyle(client: client), style);
      }
    });
  });
}

final class _TitleBarTransport implements PtiloCoreTransport {
  final kv = <String, String>{};

  @override
  bool get isConnected => true;

  @override
  String get transportName => 'test-title-bar';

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

    final key = params['key'] as String?;
    switch (method) {
      case 'settings.export':
        return ok({'json': jsonEncode(kv)});
      case 'settings.set':
        final value = params['value']! as String;
        kv[key!] = value;
        return ok();
      default:
        return ok();
    }
  }
}
