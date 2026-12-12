part of 'ptilo_settings_panes_visual.dart';

extension _PtiloVisualSettingsThemeAppearancePanes
    on _PtiloVisualSettingsDetailPaneState {
  List<Widget> _buildThemePane(BuildContext context) {
    return [
      VenireSettingsWideSlot(
        child: PtiloThemeLiveStage(settingsStore: settingsStore),
      ),
    ];
  }
}
