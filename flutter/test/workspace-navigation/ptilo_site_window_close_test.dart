import 'dart:async';

import 'package:flutter_test/flutter_test.dart';
import 'package:ptilo_bridge/ptilo_bridge.dart';
import 'package:ptilo_flutter/shell/ptilo_workspace_switcher_state.dart';

import 'ptilo_workspace_transport.dart';

void main() {
  test(
    'closing a site registry during refresh safely abandons its result',
    () async {
      final workspaceList = Completer<void>();
      final client = PtiloCoreClient(
        transport: PtiloWorkspaceTransport(
          workspaceListGate: workspaceList.future,
        ),
      );
      final registry = PtiloWorkspaceRegistryController(client: client);
      final refresh = registry.refresh();
      await Future<void>.delayed(Duration.zero);

      registry.dispose();
      workspaceList.complete();

      await expectLater(refresh, completes);
      await client.disconnect();
    },
  );
}
