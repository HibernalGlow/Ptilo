part of 'ptilo_settings_panes_visual.dart';

extension _PtiloVisualSettingsNavPane on _PtiloVisualSettingsDetailPaneState {
  List<Widget> _buildNavigationPane(
    BuildContext context, {
    required int navTabIndex,
    required ValueChanged<int> onNavTabChanged,
    required String targetPlatform,
    required ValueChanged<String> onTargetPlatformChanged,
  }) {
    return [
      VenireSettingsWideSlot(
        child: PtiloNavigationLiveStage(
          settingsStore: settingsStore,
          sidebarExpanded: sidebarExpanded,
          onToggleSidebarExpanded: onToggleSidebarExpanded,
        ),
      ),
    ];
  }
}
