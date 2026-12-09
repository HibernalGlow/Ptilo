import 'dart:async';
import 'dart:io';

import 'package:flutter/foundation.dart';
import 'package:flutter/services.dart';
import 'package:ptilo_bridge/ptilo_bridge.dart';
import 'package:ptilo_flutter/core/ptilo_async_image.dart';

/// 跨端（移动端 + 桌面端）Rust 直连自动调优与网络切换监听挂钩：
/// 1. 启动/连接成功后后台非阻塞触发一次 `network.auto_tune`，提前选定最优直连档位；
/// 2. Android 端监听 `org.venire.ptilo/network_events`（Wi-Fi ↔ 蜂窝 / VPN 开关），
///    防抖后清空 Dart 图片失败缓存、调用 `network.on_network_change` 重置 Rust 缓存，
///    再立即触发 `network.auto_tune` 重新探测。
final class PtiloNetworkAutoTunerHook {
  PtiloNetworkAutoTunerHook({
    required this.client,
    Stream<Object?>? networkEventStream,
    this.debounceDuration = const Duration(milliseconds: 800),
    this.rpcTimeout = const Duration(seconds: 25),
    VoidCallback? onClearImageFailures,
    bool? allowInTests,
  }) : _customEventStream = networkEventStream,
       _onClearImageFailures =
           onClearImageFailures ??
           PtiloImageCacheCoordinator.instance.clearFailures,
       _allowInTests = allowInTests ?? false;

  static const String networkEventsChannelName =
      'org.venire.ptilo/network_events';

  final PtiloCoreClient client;
  final Stream<Object?>? _customEventStream;
  final Duration debounceDuration;
  final Duration rpcTimeout;
  final VoidCallback _onClearImageFailures;
  final bool _allowInTests;

  StreamSubscription<Object?>? _subscription;
  Timer? _debounceTimer;
  bool _started = false;
  bool _disposed = false;
  bool _inFlight = false;
  bool _pendingRerun = false;

  bool get _isSkippedEnvironment {
    if (_allowInTests) return false;
    if (Platform.environment.containsKey('FLUTTER_TEST')) return true;
    if (client.transport is LoopbackPtiloTransport) return true;
    return false;
  }

  /// 在 `PtiloModule.initialize()` 完成 `_client.connect()` 后调用。
  void start() {
    if (_started || _disposed || _isSkippedEnvironment) return;
    _started = true;

    // 1. 移动端 + 桌面端统一执行一次非阻塞后台启动预热调优。
    unawaited(triggerInitialAutoTune());

    // 2. 监听系统网络切换事件（Android EventChannel 或测试注入流）。
    final Stream<Object?>? stream;
    if (_customEventStream != null) {
      stream = _customEventStream;
    } else if (!kIsWeb && Platform.isAndroid) {
      stream = const EventChannel(
        networkEventsChannelName,
      ).receiveBroadcastStream();
    } else {
      stream = null;
    }

    if (stream != null) {
      _subscription = stream.listen(
        (_) => _scheduleNetworkChangeReset(),
        onError: (_) {
          // 宿主未注册或处于测试环境时静默降级，不影响主流程。
        },
      );
    }
  }

  /// 后台预热调优（单次非阻塞，异常静默吞掉）。
  Future<void> triggerInitialAutoTune({bool? bypassProxy}) async {
    if (_disposed || _isSkippedEnvironment) return;
    try {
      await client
          .autoTuneDirectRust(
            includeImageProbe: true,
            bypassProxy: bypassProxy,
          )
          .timeout(rpcTimeout);
    } catch (_) {
      // 离线或启动尚未就绪时静默忽略，首次实际请求时仍会按需自适应。
    }
  }

  void _scheduleNetworkChangeReset() {
    if (_disposed) return;
    _debounceTimer?.cancel();
    _debounceTimer = Timer(debounceDuration, () {
      unawaited(handleNetworkChangeNow());
    });
  }

  /// 立即执行一次“清空图片失败缓存 → Rust on_network_change → Rust auto_tune”。
  /// 供防抖回调、设置页手动重置与单元测试调用；串行防重入。
  Future<void> handleNetworkChangeNow({bool? bypassProxy}) async {
    if (_disposed) return;
    if (_inFlight) {
      _pendingRerun = true;
      return;
    }
    _inFlight = true;
    try {
      _onClearImageFailures();
      try {
        await client.notifyNetworkChangeRust().timeout(rpcTimeout);
      } catch (_) {}
      if (_disposed) return;
      try {
        await client
            .autoTuneDirectRust(
              includeImageProbe: true,
              bypassProxy: bypassProxy,
            )
            .timeout(rpcTimeout);
      } catch (_) {}
    } finally {
      _inFlight = false;
      if (_pendingRerun && !_disposed) {
        _pendingRerun = false;
        unawaited(handleNetworkChangeNow(bypassProxy: bypassProxy));
      }
    }
  }

  Future<void> dispose() async {
    _disposed = true;
    _debounceTimer?.cancel();
    _debounceTimer = null;
    await _subscription?.cancel();
    _subscription = null;
  }
}
