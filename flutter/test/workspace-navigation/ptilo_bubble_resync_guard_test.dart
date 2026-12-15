import 'package:flutter_test/flutter_test.dart';
import 'package:ptilo_bridge/ptilo_bridge.dart';
import 'package:ptilo_flutter/workspace/ptilo_workspace_controller.dart';
import 'package:venire_workspace_bubbles/venire_workspace_bubbles.dart';

Map<String, Object?> _snapshot(String artistId, String title) => {
  'workspaces': [
    {
      'workspaceId': 'artist:$artistId',
      'displayTitle': title,
      'kind': 'artist',
      'artistId': artistId,
      'lastUsedAt': 1,
      'pinnedAsBubble': true,
      'preferredWindowMode': 'fullscreen',
    },
  ],
  'selectedWorkspaceId': 'artist:$artistId',
  'focusStack': ['artist:$artistId'],
  'windowMode': 'fullscreen',
  'barState': 'expanded',
};

void main() {
  test('同账号再次 hydrate（如云同步后）不恢复快照，也不收起当前气泡', () async {
    final transport = _PerAccountBubbleTransport({
      0: _snapshot('1001', '旧画师'),
    });
    final controller = PtiloWorkspaceController(
      client: PtiloCoreClient(transport: transport),
    );
    addTearDown(controller.dispose);

    await controller.syncBubblesForActiveAccount();
    expect(transport.loadCalls, 1);
    expect(controller.bubbles.workspaces.length, 1);

    // 用户在冷启动后继续打开新气泡
    controller.bubbles.openArtist(artistId: '2002', artistName: '新画师');
    final idsBefore = [
      for (final w in controller.bubbles.workspaces) w.workspaceId,
    ];
    final selectedBefore = controller.bubbles.selectedWorkspaceId;
    final windowModeBefore = controller.bubbles.windowMode;
    final barStateBefore = controller.bubbles.barState;
    expect(idsBefore.length, 2, reason: '冷启动后新开的气泡应已加入');

    // 模拟云同步 PULL/MERGE 后的再次 hydrate
    await controller.syncBubblesForActiveAccount();

    expect(transport.loadCalls, 1, reason: '同账号不应再读取持久化快照');
    expect(
      [for (final w in controller.bubbles.workspaces) w.workspaceId],
      idsBefore,
    );
    expect(controller.bubbles.selectedWorkspaceId, selectedBefore);
    expect(controller.bubbles.windowMode, windowModeBefore);
    expect(controller.bubbles.barState, barStateBefore);
  });

  test('切换账号时恢复新账号的气泡快照', () async {
    final transport = _PerAccountBubbleTransport({
      0: _snapshot('1001', '账号0画师'),
      42: _snapshot('4242', '账号42画师'),
    });
    final controller = PtiloWorkspaceController(
      client: PtiloCoreClient(transport: transport),
    );
    addTearDown(controller.dispose);

    await controller.syncBubblesForActiveAccount();
    expect(transport.loadCalls, 1);
    expect(transport.loadedAccountIds, [0]);
    expect(controller.bubbles.workspaces.single.workspaceId, 'artist:1001');

    controller.accounts = const [
      PtiloAccountSummary(
        userId: 42,
        userName: 'second',
        userAccount: 'second',
        isActive: true,
      ),
    ];
    await controller.syncBubblesForActiveAccount();

    expect(transport.loadCalls, 2);
    expect(transport.loadedAccountIds, [0, 42]);
    expect(controller.bubbles.workspaces.single.workspaceId, 'artist:4242');
    // 账号切换属于冷恢复语义：窗口收起
    expect(controller.bubbles.windowMode, WorkspaceWindowMode.collapsed);
  });
}

final class _PerAccountBubbleTransport implements PtiloCoreTransport {
  _PerAccountBubbleTransport(this.statesByAccount);

  final Map<int, Map<String, Object?>> statesByAccount;
  final List<int> loadedAccountIds = [];
  int get loadCalls => loadedAccountIds.length;

  @override
  bool get isConnected => true;

  @override
  String get transportName => 'rust-frb-test';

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
    switch (method) {
      case 'settings.get':
        final key = params['key'] as String? ?? '';
        return ok({
          'key': key,
          'value': key == 'navigation.restoreBubblesOnStartup' ? 'true' : null,
        });
      case 'bubbles.load':
        final id = (params['accountId'] as num?)?.toInt() ?? 0;
        loadedAccountIds.add(id);
        return ok({'accountId': id, 'state': statesByAccount[id]});
      case 'bubbles.save':
        final id = (params['accountId'] as num?)?.toInt() ?? 0;
        final raw = params['state'];
        if (raw is Map) statesByAccount[id] = Map<String, Object?>.from(raw);
        return ok({'saved': true});
      default:
        return ok();
    }
  }
}
