import 'dart:async';

import 'package:flutter_test/flutter_test.dart';
import 'package:ptilo_bridge/ptilo_bridge.dart';
import 'package:ptilo_flutter/core/ptilo_network_auto_tuner_hook.dart';

final class _RecordingTransport implements PtiloCoreTransport {
  final List<(String method, Map<String, Object?> params)> calls = [];

  @override
  String get transportName => 'test-recording-live';

  @override
  bool get isConnected => true;

  @override
  Future<void> connect() async {}

  @override
  Future<void> disconnect() async {}

  @override
  Future<PtiloBridgeResponse> invoke(
    String method, [
    Map<String, Object?> params = const {},
  ]) async {
    calls.add((method, Map<String, Object?>.from(params)));
    return PtiloBridgeResponse(
      id: 'rec-${calls.length}',
      ok: true,
      result: {'ok': true, 'data': <String, Object?>{}},
    );
  }
}

void main() {
  test('启动时自动触发一次后台 network.auto_tune 预热', () async {
    final transport = _RecordingTransport();
    final client = PtiloCoreClient(transport: transport);
    final controller = StreamController<Object?>.broadcast();
    addTearDown(controller.close);

    final hook = PtiloNetworkAutoTunerHook(
      client: client,
      networkEventStream: controller.stream,
      debounceDuration: const Duration(milliseconds: 50),
      allowInTests: true,
    );
    addTearDown(hook.dispose);

    hook.start();
    await Future<void>.delayed(const Duration(milliseconds: 20));

    expect(transport.calls.map((c) => c.$1).toList(), ['network.auto_tune']);
    expect(transport.calls.first.$2['includeImageProbe'], isTrue);
  });

  test('系统网络切换防抖后按序执行 清空图片失败缓存 → on_network_change → auto_tune', () async {
    final transport = _RecordingTransport();
    final client = PtiloCoreClient(transport: transport);
    final controller = StreamController<Object?>.broadcast();
    addTearDown(controller.close);

    final eventsLog = <String>[];
    final hook = PtiloNetworkAutoTunerHook(
      client: client,
      networkEventStream: controller.stream,
      debounceDuration: const Duration(milliseconds: 60),
      onClearImageFailures: () => eventsLog.add('clearFailures'),
      allowInTests: true,
    );
    addTearDown(hook.dispose);

    hook.start();
    await Future<void>.delayed(const Duration(milliseconds: 20));
    transport.calls.clear();

    // 连续抖动 3 次网络事件（如 Wi-Fi → 蜂窝 → VPN 建立），应合并为一次重置 + 调优
    controller.add({'reason': 'lost'});
    await Future<void>.delayed(const Duration(milliseconds: 15));
    controller.add({'reason': 'available', 'hasVpn': false});
    await Future<void>.delayed(const Duration(milliseconds: 15));
    controller.add({'reason': 'capabilities_changed', 'hasVpn': true});

    await Future<void>.delayed(const Duration(milliseconds: 140));

    expect(eventsLog, ['clearFailures']);
    expect(transport.calls.map((c) => c.$1).toList(), [
      'network.on_network_change',
      'network.auto_tune',
    ]);
  });

  test('dispose 后取消尚未触发的防抖重置', () async {
    final transport = _RecordingTransport();
    final client = PtiloCoreClient(transport: transport);
    final controller = StreamController<Object?>.broadcast();
    addTearDown(controller.close);

    final hook = PtiloNetworkAutoTunerHook(
      client: client,
      networkEventStream: controller.stream,
      debounceDuration: const Duration(milliseconds: 80),
      allowInTests: true,
    );

    hook.start();
    await Future<void>.delayed(const Duration(milliseconds: 20));
    transport.calls.clear();

    controller.add({'reason': 'available'});
    await hook.dispose();
    await Future<void>.delayed(const Duration(milliseconds: 120));

    expect(transport.calls, isEmpty);
  });
}
