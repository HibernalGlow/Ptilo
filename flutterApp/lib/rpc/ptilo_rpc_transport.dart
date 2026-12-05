import 'dart:async';
import 'dart:convert';
import 'dart:io';
import 'package:flutter/services.dart';
import 'ptilo_rpc_models.dart';

/// 唯一的极薄 Transport 抽象：业务层和 UI 层只认 [PtiloRpcClient]，零平台判断。
abstract class PtiloRpcTransport {
  Future<Map<String, dynamic>> invoke(String method, Map<String, dynamic> params);
  Stream<PtiloRpcEvent> get events;
  String get transportLabel;
  Future<void> dispose();
}

/// Android 进程内单入口通道（通过 1 个 MethodChannel + 1 个 EventChannel 直接调 Kotlin `PtiloRpcSession`）。
class MethodChannelPtiloTransport implements PtiloRpcTransport {
  MethodChannelPtiloTransport({
    MethodChannel? methodChannel,
    EventChannel? eventChannel,
  })  : _methodChannel = methodChannel ?? const MethodChannel('org.ptilo.rpc/invoke'),
        _eventChannel = eventChannel ?? const EventChannel('org.ptilo.rpc/events');

  final MethodChannel _methodChannel;
  final EventChannel _eventChannel;
  Stream<PtiloRpcEvent>? _cachedEvents;

  @override
  String get transportLabel => 'android-inprocess';

  @override
  Future<Map<String, dynamic>> invoke(String method, Map<String, dynamic> params) async {
    final raw = await _methodChannel.invokeMethod<String>('invoke', <String, String>{
      'method': method,
      'paramsJson': jsonEncode(params),
    });
    if (raw == null || raw.isEmpty) {
      return {'ok': false, 'error': {'code': 'INTERNAL_ERROR', 'message': 'Empty response from Android host'}};
    }
    return jsonDecode(raw) as Map<String, dynamic>;
  }

  @override
  Stream<PtiloRpcEvent> get events => _cachedEvents ??= _eventChannel.receiveBroadcastStream().map((raw) {
        final map = raw is String
            ? jsonDecode(raw) as Map<String, dynamic>
            : Map<String, dynamic>.from(raw as Map);
        return PtiloRpcEvent(
          event: (map['event'] ?? map['type'] ?? '').toString(),
          payload: (map['payload'] is Map) ? Map<String, dynamic>.from(map['payload'] as Map) : const {},
        );
      });

  @override
  Future<void> dispose() async {}
}

/// Desktop 独立 NDJSON Daemon Transport（stdin/stdout，与 LSP/MCP 同构，随进程退出自动回收）。
class StdioProcessPtiloTransport implements PtiloRpcTransport {
  StdioProcessPtiloTransport({
    required this.executable,
    required this.arguments,
    this.workingDirectory,
    this.environment,
  });

  final String executable;
  final List<String> arguments;
  final String? workingDirectory;
  final Map<String, String>? environment;

  Process? _process;
  int _seq = 0;
  final _pending = <String, Completer<Map<String, dynamic>>>{};
  final _eventsController = StreamController<PtiloRpcEvent>.broadcast();

  @override
  String get transportLabel => 'desktop-ndjson-daemon';

  Future<void> _ensureStarted() async {
    if (_process != null) return;
    final proc = await Process.start(
      executable,
      arguments,
      workingDirectory: workingDirectory,
      environment: environment,
    );
    _process = proc;
    proc.stdout.transform(utf8.decoder).transform(const LineSplitter()).listen(_handleLine);
    proc.exitCode.then((code) {
      _process = null;
      for (final completer in _pending.values) {
        if (!completer.isCompleted) {
          completer.complete({
            'ok': false,
            'error': {'code': 'INTERNAL_ERROR', 'message': 'Kotlin RPC daemon exited ($code)'},
          });
        }
      }
      _pending.clear();
    });
  }

  void _handleLine(String line) {
    final trimmed = line.trim();
    if (trimmed.isEmpty || !trimmed.startsWith('{')) return;
    final dynamic decoded = jsonDecode(trimmed);
    if (decoded is! Map<String, dynamic>) return;

    if (decoded['type'] == 'event') {
      _eventsController.add(
        PtiloRpcEvent(
          event: (decoded['event'] ?? '').toString(),
          payload: decoded['payload'] is Map<String, dynamic>
              ? decoded['payload'] as Map<String, dynamic>
              : const {},
        ),
      );
      return;
    }

    if (decoded['type'] == 'response') {
      final id = (decoded['id'] ?? '').toString();
      final completer = _pending.remove(id);
      if (completer != null && !completer.isCompleted) {
        final payload = decoded['payload'];
        completer.complete(
          payload is Map<String, dynamic>
              ? payload
              : {'ok': false, 'error': {'code': 'INTERNAL_ERROR', 'message': 'Invalid RPC payload'}},
        );
      }
    }
  }

  @override
  Future<Map<String, dynamic>> invoke(String method, Map<String, dynamic> params) async {
    await _ensureStarted();
    final id = 'req-${++_seq}';
    final completer = Completer<Map<String, dynamic>>();
    _pending[id] = completer;
    final wire = jsonEncode({'id': id, 'method': method, 'params': params});
    _process!.stdin.writeln(wire);
    await _process!.stdin.flush();
    return completer.future.timeout(
      const Duration(seconds: 30),
      onTimeout: () {
        _pending.remove(id);
        return {'ok': false, 'error': {'code': 'NETWORK_ERROR', 'message': 'RPC timeout: $method'}};
      },
    );
  }

  @override
  Stream<PtiloRpcEvent> get events => _eventsController.stream;

  @override
  Future<void> dispose() async {
    _process?.kill();
    _process = null;
    await _eventsController.close();
  }
}

/// 跨端统一的业务客户端：全平台 Flutter 页面只依赖这个类。
class PtiloRpcClient {
  PtiloRpcClient(this.transport);

  final PtiloRpcTransport transport;

  Stream<PtiloRpcEvent> get events => transport.events;
  String get transportLabel => transport.transportLabel;

  Future<PtiloResponse<Map<String, String>>> health() async {
    final json = await transport.invoke('system.health', const {});
    return PtiloResponse.fromJson(
      json,
      (raw) => (raw as Map).map((k, v) => MapEntry(k.toString(), v.toString())),
    );
  }

  Future<PtiloResponse<AuthStatus>> authStatus() async {
    final json = await transport.invoke('auth.status', const {});
    return PtiloResponse.fromJson(json, (raw) => AuthStatus.fromJson(raw as Map<String, dynamic>));
  }

  Future<PtiloResponse<AccountSummary>> loginWithRefreshToken(String refreshToken) async {
    final json = await transport.invoke('auth.login.refresh_token', {'refreshToken': refreshToken});
    return PtiloResponse.fromJson(json, (raw) => AccountSummary.fromJson(raw as Map<String, dynamic>));
  }

  Future<PtiloResponse<PagedIllusts>> getHomeFeed({String mode = 'day', int limit = 30, String? cursor}) async {
    final json = await transport.invoke('feed.home', {
      'mode': mode,
      'limit': limit,
      if (cursor != null) 'cursor': cursor,
    });
    return PtiloResponse.fromJson(json, (raw) => PagedIllusts.fromJson(raw as Map<String, dynamic>));
  }

  Future<PtiloResponse<PagedIllusts>> getFollowingFeed({int limit = 30, String? cursor}) async {
    final json = await transport.invoke('feed.following', {
      'limit': limit,
      if (cursor != null) 'cursor': cursor,
    });
    return PtiloResponse.fromJson(json, (raw) => PagedIllusts.fromJson(raw as Map<String, dynamic>));
  }

  Future<PtiloResponse<PagedIllusts>> searchIllustrations(String query, {int limit = 30}) async {
    final json = await transport.invoke('search.illustrations', {'query': query, 'limit': limit});
    return PtiloResponse.fromJson(json, (raw) => PagedIllusts.fromJson(raw as Map<String, dynamic>));
  }

  Future<PtiloResponse<List<TrendingTag>>> getTrendingTags() async {
    final json = await transport.invoke('search.trending_tags', const {});
    return PtiloResponse.fromJson(
      json,
      (raw) => (raw as List<dynamic>)
          .whereType<Map<String, dynamic>>()
          .map(TrendingTag.fromJson)
          .toList(),
    );
  }

  Future<PtiloResponse<PagedIllusts>> listBookmarks({int limit = 30}) async {
    final json = await transport.invoke('bookmarks.list', {'limit': limit});
    return PtiloResponse.fromJson(json, (raw) => PagedIllusts.fromJson(raw as Map<String, dynamic>));
  }

  Future<PtiloResponse<Map<String, String>>> setBookmark(int illustId, bool bookmarked) async {
    final method = bookmarked ? 'bookmarks.add' : 'bookmarks.remove';
    final json = await transport.invoke(method, {'illustId': illustId});
    return PtiloResponse.fromJson(
      json,
      (raw) => (raw as Map).map((k, v) => MapEntry(k.toString(), v.toString())),
    );
  }

  Future<PtiloResponse<KeepStatus>> toggleKeep(int artworkId) async {
    final json = await transport.invoke('keep.toggle', {'artworkId': artworkId});
    return PtiloResponse.fromJson(json, (raw) => KeepStatus.fromJson(raw as Map<String, dynamic>));
  }

  Future<PtiloResponse<List<KeepEntry>>> listKeeps({int limit = 100}) async {
    final json = await transport.invoke('keep.list', {'limit': limit});
    return PtiloResponse.fromJson(json, (raw) {
      final map = raw as Map<String, dynamic>;
      return (map['items'] as List<dynamic>? ?? const [])
          .whereType<Map<String, dynamic>>()
          .map(KeepEntry.fromJson)
          .toList();
    });
  }

  Future<void> dispose() => transport.dispose();
}
