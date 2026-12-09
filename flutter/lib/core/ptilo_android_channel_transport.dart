import 'dart:async';
import 'dart:io';

import 'package:flutter/services.dart';
import 'package:ptilo_bridge/ptilo_bridge.dart';

/// Android 宿主引导通道（纯 Rust FRB 模式）：
/// 仅负责 `prepareFrbHost`（初始化系统 TLS、返回纯 Rust SQLite 存储规范与图片缓存目录）；
/// 已退役 Kotlin/Room `invoke` 业务回退通道。
final class PtiloAndroidChannelTransport implements PtiloCoreTransport {
  PtiloAndroidChannelTransport({
    MethodChannel? channel,
    this.requestTimeout = const Duration(seconds: 30),
  }) : _channel = channel ?? const MethodChannel(channelName);

  static const String channelName = 'org.venire.ptilo/bridge';

  final MethodChannel _channel;
  final Duration requestTimeout;

  bool _connected = false;

  @override
  String get transportName => 'android-frb-host-bootstrap';

  @override
  bool get isConnected => _connected;

  @override
  Future<void> connect() async {
    if (_connected) return;
    try {
      final ok = await _channel
          .invokeMethod<bool>('ping')
          .timeout(const Duration(seconds: 5));
      _connected = ok == true;
    } on MissingPluginException {
      _connected = false;
    } catch (_) {
      _connected = false;
    }
  }

  @override
  Future<void> disconnect() async {
    _connected = false;
  }

  @override
  Future<PtiloBridgeResponse> invoke(
    String method, [
    Map<String, Object?> params = const {},
  ]) async {
    return PtiloBridgeResponse(
      id: 'retired-$method',
      ok: false,
      error: const PtiloBridgeError(
        code: 'KOTLIN_FALLBACK_RETIRED',
        message: 'Android Kotlin/Room MethodChannel fallback is retired; use Rust FRB transport.',
      ),
    );
  }

  Future<PtiloFrbHostBootstrap> _prepareFrbHost() async {
    final raw = await _channel
        .invokeMethod<Object?>('prepareFrbHost')
        .timeout(requestTimeout);
    if (raw is Map) {
      final cacheDir = (raw['cacheDir'] as String?) ?? '';
      final storageSpec = raw['storageSpec'] as String?;
      if (cacheDir.isEmpty) {
        throw StateError('Ptilo Android host did not return an image cache path');
      }
      return (cacheDir: cacheDir, storageSpec: storageSpec);
    }
    if (raw is String && raw.isNotEmpty) {
      return (cacheDir: raw, storageSpec: null);
    }
    throw StateError('Ptilo Android host did not return an image cache path');
  }

  /// Pure-Rust Android transport: directly binds `libptilo_uniffi.so` via generated
  /// FRB 2.12.0 bindings (both Direct Fast-Path and Async RPC), without Kotlin fallback.
  static PtiloCoreTransport resolvePlatformTransport() {
    if (!Platform.environment.containsKey('FLUTTER_TEST') &&
        Platform.isAndroid) {
      final hostChannel = PtiloAndroidChannelTransport();
      return PtiloRustFrbTransport(
        libraryPath: 'libptilo_uniffi.so',
        prepareHost: hostChannel._prepareFrbHost,
      );
    }
    return PtiloDaemonLocator.createDefaultTransport();
  }
}
