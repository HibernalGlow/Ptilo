part of 'ptilo_settings_panes_visual.dart';

/// 「外观与详情」设置页：全舞台 Expressive 直操，无重复旧表单。
extension _PtiloVisualSettingsAppearancePane
    on _PtiloVisualSettingsDetailPaneState {
  List<Widget> _buildAppearancePane(BuildContext context) {
    return [
      VenireSettingsWideSlot(
        child: PtiloAppearanceLiveStage(
          controller: controller,
          settingsStore: settingsStore,
        ),
      ),
    ];
  }
}
