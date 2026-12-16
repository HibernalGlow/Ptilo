import 'package:flutter_test/flutter_test.dart';
import 'package:ptilo_bridge/ptilo_bridge.dart';
import 'package:ptilo_flutter/features/settings/ptilo_settings_store.dart';

import 'ptilo_workspace_transport.dart';

void main() {
  test(
    'shared settings persistence reaches live window owners until each closes',
    () async {
      final store = PtiloSettingsStore(
        client: PtiloCoreClient(transport: PtiloWorkspaceTransport()),
      );
      addTearDown(store.dispose);
      final firstWindow = Object();
      final secondWindow = Object();
      final persistedBy = <String>[];
      store.addSettingsPersistListener(
        firstWindow,
        () => persistedBy.add('first'),
      );
      store.addSettingsPersistListener(
        secondWindow,
        () => persistedBy.add('second'),
      );

      await store.setValue('appearance.sidebarMaterial', true);
      expect(persistedBy, ['first', 'second']);

      store.removeSettingsPersistListener(secondWindow);
      await store.setValue('appearance.sidebarMaterial', false);
      expect(persistedBy, ['first', 'second', 'first']);

      store.removeSettingsPersistListener(firstWindow);
      await store.setValue('appearance.sidebarMaterial', true);
      expect(persistedBy, ['first', 'second', 'first']);
    },
  );
}
