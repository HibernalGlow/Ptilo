import 'package:flutter_test/flutter_test.dart';
import 'package:ptilo_bridge/ptilo_bridge.dart';
import 'package:ptilo_flutter/shell/ptilo_workspace_switcher_state.dart';

import 'ptilo_workspace_transport.dart';

void main() {
  test(
    'a pinned site registry survives global changes and isolates its session',
    () async {
      final transport = PtiloWorkspaceTransport(includeTelegram: true);
      final client = PtiloCoreClient(transport: transport);
      final homeRegistry = PtiloWorkspaceRegistryController(client: client);
      final siteRegistry = PtiloWorkspaceRegistryController(client: client);
      addTearDown(() {
        homeRegistry.dispose();
        siteRegistry.dispose();
        client.disconnect();
      });

      await client.connect();
      await Future.wait([homeRegistry.refresh(), siteRegistry.refresh()]);
      siteRegistry.pinActiveWorkspace('ptilo');

      await homeRegistry.switchTo('telegram');
      await siteRegistry.refresh();

      expect(homeRegistry.activeWorkspaceId, 'telegram');
      expect(siteRegistry.activeWorkspaceId, 'ptilo');
      expect(siteRegistry.hasPinnedActiveWorkspace, isTrue);
      expect(transport.activeWorkspaceId, 'telegram');
      expect(
        transport.calls.where((call) => call.$1 == 'workspace.switch'),
        hasLength(1),
      );

      await homeRegistry.saveSession('ptilo', {'searchQuery': 'home window'});
      await siteRegistry.saveSession('ptilo', {
        'searchQuery': 'dedicated site window',
      }, sessionKey: 'site-window:pixiv');

      expect(await homeRegistry.getSession('ptilo'), {
        'searchQuery': 'home window',
      });
      expect(
        await siteRegistry.getSession('ptilo', sessionKey: 'site-window:pixiv'),
        {'searchQuery': 'dedicated site window'},
      );
      expect(
        transport.sessions.keys,
        containsAll(['ptilo', 'site-window:pixiv']),
      );
    },
  );
}
