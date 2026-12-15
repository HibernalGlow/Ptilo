@Tags(['golden'])
library;

import 'package:flutter_test/flutter_test.dart';
import 'package:ptilo_flutter/features/settings/ptilo_settings_quick_review_live_stage.dart';

import '../ptilo_settings_live_stage_golden_helper.dart';

void main() {
  setUpAll(setupPtiloStageGoldenEnv);

  registerPtiloStagePairGoldens(
    id: 'quick_review',
    builder: (store, controller) => PtiloQuickReviewLiveStage(
      controller: controller,
      settingsStore: store,
    ),
  );
}
