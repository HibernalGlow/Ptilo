import 'dart:async';

import 'package:ptilo_bridge/ptilo_bridge.dart';

typedef Data = Map<String, Object?>;

final class TelegramFixture implements PtiloCoreTransport {
  final requests = <(String, Data)>[];
  Data? initialWorkspaces;
  final calls = <(String, Data)>[];
  final handlers = <String, FutureOr<Data> Function(Data)>{};
  final cacheHandlers = <String, FutureOr<Data> Function(Data)>{};
  final fallback = LoopbackPtiloTransport();
  late final client = PtiloCoreClient(transport: this);

  @override
  String get transportName => 'fixture';
  @override
  bool get isConnected => true;
  @override
  Future<void> connect() => fallback.connect();
  @override
  Future<void> disconnect() => fallback.disconnect();

  @override
  Future<PtiloBridgeResponse> invoke(
    String method, [
    Data params = const {},
  ]) async {
    requests.add((method, params));
    if (method == 'workspace.list' && initialWorkspaces != null) {
      return PtiloBridgeResponse(
        id: method,
        ok: true,
        result: <String, Object?>{'ok': true, 'data': initialWorkspaces},
      );
    }
    if (method.startsWith('social_cache.')) {
      final cacheKey = method.substring('social_cache.'.length);
      final handler = cacheHandlers[cacheKey];
      if (handler == null) {
        return PtiloBridgeResponse(
          id: method,
          ok: true,
          result: <String, Object?>{
            'ok': true,
            'data': <String, Object?>{'items': const <Data>[], 'cached': true},
          },
        );
      }
      try {
        final data = await handler(params);
        return PtiloBridgeResponse(
          id: method,
          ok: true,
          result: <String, Object?>{'ok': true, 'data': data},
        );
      } on PtiloBridgeError catch (error) {
        return PtiloBridgeResponse(id: method, ok: false, error: error);
      }
    }
    if (method == 'download.find_shared_asset') {
      return PtiloBridgeResponse(
        id: method,
        ok: true,
        result: <String, Object?>{
          'ok': true,
          'data': <String, Object?>{'path': null},
        },
      );
    }
    if (!method.startsWith('telegram.')) return fallback.invoke(method, params);
    final key = method.substring('telegram.'.length);
    if (key == 'chats.photo' && handlers[key] == null) {
      calls.add((key, params));
      return PtiloBridgeResponse(
        id: key,
        ok: true,
        result: <String, Object?>{
          'ok': true,
          'data': <String, Object?>{'bytes': null},
        },
      );
    }
    calls.add((key, params));
    try {
      final data = await handlers[key]!(params);
      return PtiloBridgeResponse(
        id: key,
        ok: true,
        result: <String, Object?>{'ok': true, 'data': data},
      );
    } on PtiloBridgeError catch (error) {
      return PtiloBridgeResponse(id: key, ok: false, error: error);
    }
  }
}

Data message(int id, String text, {int chat = -17}) => {
  'id': id,
  'text': text,
  'chatId': chat,
  'senderId': 19,
  'sentAtMs': 1700000000000,
};
