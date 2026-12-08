import 'dart:convert';

import 'package:flutter_test/flutter_test.dart';
import 'package:ptilo_flutter/features/settings/ptilo_settings_store.dart';
import 'package:ptilo_flutter/core/ptilo_theme_sync.dart';
import 'package:ptilo_flutter/workspace/ptilo_workspace_controller.dart';
import 'package:ptilo_bridge/ptilo_bridge.dart';
import 'package:venire_workspace_bubbles/venire_workspace_bubbles.dart';

void main() {
  test(
    '开启启动恢复开关时：冷启动恢复气泡并收起窗口，后续变更防抖落盘',
    () async {
      final savedState = <String, Object?>{
        'workspaces': [
          {
            'workspaceId': 'artist:1001',
            'displayTitle': '白面鸮画师',
            'kind': 'artist',
            'artistId': '1001',
            'lastUsedAt': 3,
            'pinnedAsBubble': true,
            'preferredWindowMode': 'fullscreen',
          },
        ],
        'selectedWorkspaceId': 'artist:1001',
        'focusStack': ['artist:1001'],
        'windowMode': 'fullscreen',
        'barState': 'expanded',
      };
      final transport = _BubblePersistenceTransport(
        settings: {'navigation.restoreBubblesOnStartup': 'true'},
        persistedBubbles: savedState,
      );
      final client = PtiloCoreClient(transport: transport);
      final controller = PtiloWorkspaceController(client: client);
      addTearDown(controller.dispose);

      await controller.syncBubblesForActiveAccount();
      expect(controller.restoreBubblesOnStartup, isTrue);
      expect(controller.bubbles.workspaces.length, 1);
      expect(controller.bubbles.workspaces.first.workspaceId, 'artist:1001');
      expect(controller.bubbles.windowMode, WorkspaceWindowMode.collapsed);
      expect(controller.bubbles.barState, BubbleBarVisualState.collapsed);
      expect(controller.bubbles.isWorkspaceFocused, isFalse);

      // 新增气泡后等待 600ms 防抖保存
      controller.bubbles.openArtist(artistId: '2002', artistName: '新画师');
      await Future<void>.delayed(const Duration(milliseconds: 700));
      expect(transport.saveCalls, 1);
      final savedList =
          (transport.persistedBubbles?['workspaces'] as List?) ?? const [];
      expect(savedList.length, 2);
    },
  );

  test(
    '关闭启动恢复开关时：冷启动跳过恢复且不向后端覆写持久化快照',
    () async {
      final savedState = <String, Object?>{
        'workspaces': [
          {
            'workspaceId': 'artist:1001',
            'displayTitle': '旧画师',
            'kind': 'artist',
            'artistId': '1001',
            'lastUsedAt': 2,
            'pinnedAsBubble': true,
            'preferredWindowMode': 'fullscreen',
          },
        ],
        'selectedWorkspaceId': 'artist:1001',
        'focusStack': ['artist:1001'],
        'windowMode': 'fullscreen',
        'barState': 'collapsed',
      };
      final transport = _BubblePersistenceTransport(
        settings: {'navigation.restoreBubblesOnStartup': 'false'},
        persistedBubbles: savedState,
      );
      final client = PtiloCoreClient(transport: transport);
      final controller = PtiloWorkspaceController(client: client);
      addTearDown(controller.dispose);

      await controller.syncBubblesForActiveAccount();
      expect(controller.restoreBubblesOnStartup, isFalse);
      expect(controller.bubbles.restoreOnStartup, isFalse);
      expect(controller.bubbles.workspaces, isEmpty);
      expect(transport.loadCalls, 0);

      // 关闭期间打开气泡不应触发后台保存
      controller.bubbles.openArtist(artistId: '3003', artistName: '临时画师');
      await Future<void>.delayed(const Duration(milliseconds: 700));
      expect(transport.saveCalls, 0);
    },
  );

  test('设置存储水合同步 navigation.restoreBubblesOnStartup 至工作区控制器', () async {
    final transport = _BubblePersistenceTransport(
      settings: {'navigation.restoreBubblesOnStartup': 'false'},
    );
    final client = PtiloCoreClient(transport: transport);
    final store = PtiloSettingsStore(client: client);
    final controller = PtiloWorkspaceController(client: client);
    addTearDown(store.dispose);
    addTearDown(controller.dispose);

    await store.hydrate();
    applyHydratedSettingsToController(
      settingsStore: store,
      controller: controller,
    );
    expect(controller.restoreBubblesOnStartup, isFalse);
    expect(controller.bubbles.restoreOnStartup, isFalse);
  });
}

final class _BubblePersistenceTransport implements PtiloCoreTransport {
  _BubblePersistenceTransport({
    Map<String, String>? settings,
    this.persistedBubbles,
  }) : settings = Map<String, String>.of(settings ?? const {});

  final Map<String, String> settings;
  Map<String, Object?>? persistedBubbles;
  int loadCalls = 0;
  int saveCalls = 0;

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
        return ok({'key': key, 'value': settings[key]});
      case 'settings.set':
        final key = params['key'] as String? ?? '';
        final value = params['value']?.toString() ?? '';
        settings[key] = value;
        return ok();
      case 'settings.export':
        final nav = <String, Object?>{};
        for (final entry in settings.entries) {
          if (entry.key.startsWith('navigation.')) {
            final field = entry.key.substring('navigation.'.length);
            nav[field] = entry.value == 'true'
                ? true
                : (entry.value == 'false' ? false : entry.value);
          }
        }
        return ok({'json': jsonEncode({'navigation': nav})});
      case 'bubbles.load':
        loadCalls++;
        return ok({
          'accountId': params['accountId'] ?? 0,
          'state': persistedBubbles,
        });
      case 'bubbles.save':
        saveCalls++;
        final raw = params['state'];
        persistedBubbles = raw is Map
            ? Map<String, Object?>.from(raw)
            : null;
        return ok({'saved': true});
      default:
        return ok();
    }
  }
}
