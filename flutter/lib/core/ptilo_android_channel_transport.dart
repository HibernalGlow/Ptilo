import 'dart:async';
import 'dart:convert';
import 'dart:io';

import 'package:flutter/services.dart';
import 'package:ptilo_bridge/ptilo_bridge.dart';
import 'package:ptilo_flutter/i18n/strings.g.dart';

/// Android 宿主通道（独立版已切换为纯 Rust FRB 双模式，仅保留 `prepareFrbHost` 平台引导；
/// 保留 `invoke` 兼容既有测试及聚合壳过渡场景）。
final class PtiloAndroidChannelTransport implements PtiloCoreTransport {
  PtiloAndroidChannelTransport({
    MethodChannel? channel,
    this.requestTimeout = const Duration(seconds: 30),
  }) : _channel = channel ?? const MethodChannel(channelName);

  static const String channelName = 'org.venire.ptilo/bridge';

  final MethodChannel _channel;
  final Duration requestTimeout;

  int _seq = 0;
  bool _connected = false;

  @override
  String get transportName => 'android-kotlin-method-channel';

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
    if (!_connected) {
      await connect();
    }
    final id = 'and-${++_seq}';
    final requestJson = jsonEncode({
      'id': id,
      'method': method,
      'params': params,
    });
    try {
      final raw = await _channel
          .invokeMethod<String>('invoke', {'requestJson': requestJson})
          .timeout(requestTimeout);
      if (raw == null || raw.trim().isEmpty) {
        return PtiloBridgeResponse(
          id: id,
          ok: false,
          error: PtiloBridgeError(
            code: 'EMPTY_RESPONSE',
            message: t.ptilo.android_kotlin_bridge_returned_an_empty_response,
            retryable: true,
          ),
        );
      }
      final decoded = jsonDecode(raw) as Map<String, Object?>;
      return PtiloBridgeResponse.fromJson(decoded);
    } on TimeoutException {
      return PtiloBridgeResponse(
        id: id,
        ok: false,
        error: PtiloBridgeError(
          code: 'TIMEOUT',
          message: t.ptilo.android_kotlin_bridge_request_timed_out_method(
            ph1: method,
          ),
          retryable: true,
        ),
      );
    } on PlatformException catch (e) {
      return PtiloBridgeResponse(
        id: id,
        ok: false,
        error: PtiloBridgeError(
          code: e.code,
          message: e.message ?? t.ptilo.android_kotlin_bridge_call_failed,
          retryable: true,
        ),
      );
    } on MissingPluginException {
      return PtiloBridgeResponse(
        id: id,
        ok: false,
        error: PtiloBridgeError(
          code: 'MISSING_CHANNEL',
          message: t
              .ptilo
              .the_current_android_host_has_not_registered_the_org_venire_ptilo_bridge_channel,
        ),
      );
    } catch (e) {
      return PtiloBridgeResponse(
        id: id,
        ok: false,
        error: PtiloBridgeError(
          code: 'CHANNEL_ERROR',
          message: e.toString(),
          retryable: true,
        ),
      );
    }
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
