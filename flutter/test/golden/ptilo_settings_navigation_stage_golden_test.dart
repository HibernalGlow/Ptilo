@Tags(['golden'])
library;

import 'package:flutter_test/flutter_test.dart';
import 'package:ptilo_flutter/features/settings/ptilo_settings_navigation_live_stage.dart';

import '../ptilo_settings_live_stage_golden_helper.dart';

void main() {
  setUpAll(setupPtiloStageGoldenEnv);

  registerPtiloStagePairGoldens(
    id: 'navigation',
    builder: (store, _) => PtiloNavigationLiveStage(
      settingsStore: store,
      sidebarExpanded: true,
      onToggleSidebarExpanded: () {},
    ),
  );
}
