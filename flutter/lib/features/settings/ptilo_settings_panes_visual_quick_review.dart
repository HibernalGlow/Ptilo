part of 'ptilo_settings_panes_visual.dart';

extension _PtiloVisualSettingsQuickReviewPanes
    on _PtiloVisualSettingsDetailPaneState {
  List<Widget> _buildQuickReviewPane(BuildContext context) {
    return [
      VenireSettingsWideSlot(
        child: PtiloQuickReviewLiveStage(
          controller: controller,
          settingsStore: settingsStore,
        ),
      ),
    ];
  }

  List<Widget> _buildStackReviewPane(BuildContext context) {
    return [
      VenireSettingsWideSlot(
        child: PtiloStackReviewLiveStage(
          controller: controller,
          settingsStore: settingsStore,
        ),
      ),
    ];
  }
}
