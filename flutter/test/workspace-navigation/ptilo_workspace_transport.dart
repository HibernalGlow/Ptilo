import 'package:ptilo_bridge/ptilo_bridge.dart';
import 'package:ptilo_flutter/shell/ptilo_workspace_switcher_state.dart';

final class PtiloWorkspaceTransport implements PtiloCoreTransport {
  PtiloWorkspaceTransport({
    bool includeTelegram = false,
    this.workspaceListGate,
  }) {
    workspaces.addAll([
      for (final workspace in PtiloWorkspaceDef.defaultPresets())
        workspace.toJson(),
    ]);
    if (includeTelegram) {
      workspaces.add(
        const PtiloWorkspaceDef(
          id: 'telegram',
          name: 'Telegram',
          icon: 'TG',
          homeTabName: 'CHATS',
        ).toJson(),
      );
    }
  }

  String activeWorkspaceId = 'ptilo';
  final calls = <(String, Map<String, Object?>)>[];
  final sessions = <String, Map<String, Object?>>{};
  final workspaces = <Map<String, Object?>>[];
  final Future<void>? workspaceListGate;

  @override
  String get transportName => 'site-window-fixture';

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
    final data = switch (method) {
      'workspace.list' => await _listWorkspaces(),
      'workspace.active' => _workspacePayload(),
      'workspace.switch' => _switchWorkspace(params),
      'workspace.upsert' => _upsertWorkspace(params),
      'workspace.session.get' => _getSession(params),
      'workspace.session.save' => _saveSession(params),
      _ => <String, Object?>{},
    };
    return PtiloBridgeResponse(
      id: 'fixture-${calls.length}',
      ok: true,
      result: {'ok': true, 'data': data},
    );
  }

  Map<String, Object?> _workspacePayload() => {
    'activeWorkspaceId': activeWorkspaceId,
    'workspaces': List<Map<String, Object?>>.unmodifiable(workspaces),
    'orderedWorkspaces': List<Map<String, Object?>>.unmodifiable(workspaces),
  };

  Future<Map<String, Object?>> _listWorkspaces() async {
    await workspaceListGate;
    return _workspacePayload();
  }

  Map<String, Object?> _switchWorkspace(Map<String, Object?> params) {
    activeWorkspaceId = params['workspaceId']?.toString() ?? activeWorkspaceId;
    return _workspacePayload();
  }

  Map<String, Object?> _upsertWorkspace(Map<String, Object?> params) {
    final raw = params['workspace'];
    if (raw is Map) {
      final workspace = Map<String, Object?>.from(raw);
      final id = workspace['id']?.toString();
      final index = workspaces.indexWhere((entry) => entry['id'] == id);
      if (index < 0) {
        workspaces.add(workspace);
      } else {
        workspaces[index] = workspace;
      }
    }
    return _workspacePayload();
  }

  Map<String, Object?> _getSession(Map<String, Object?> params) =>
      Map<String, Object?>.from(
        sessions[params['workspaceId']?.toString()] ?? const {},
      );

  Map<String, Object?> _saveSession(Map<String, Object?> params) {
    final key = params['workspaceId']?.toString() ?? '';
    final snapshot = params['snapshot'];
    if (key.isNotEmpty && snapshot is Map) {
      sessions[key] = Map<String, Object?>.from(snapshot);
    }
    return {'saved': true};
  }
}
