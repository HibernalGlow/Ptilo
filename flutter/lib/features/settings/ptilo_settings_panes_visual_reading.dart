part of 'ptilo_settings_panes_visual.dart';

extension _PtiloVisualSettingsReadingPanes on _PtiloVisualSettingsDetailPaneState {
  List<Widget> _buildPulseHubPane(BuildContext context) {
    return [
      VenireSettingsWideSlot(
        child: PtiloPulseHubLiveStage(settingsStore: settingsStore),
      ),
    ];
  }

  List<Widget> _buildReaderPane(BuildContext context) {
    return [
      VenireSettingsWideSlot(
        child: PtiloReaderLiveStage(
          settingsStore: settingsStore,
          panels: [
            VenireLivePreviewItem(
              id: 'reader.rossi',
              label: t.ptilo.rossi_viewer,
              visible: true,
              selfFramed: true,
              importance: 0,
              editorBuilder: (_) => const VenireImageReaderSettingsHost(
                consumerModuleId: 'ptilo',
                autoInitialize: false,
              ),
            ),
            VenireLivePreviewItem(
              id: 'reader.night',
              label: t.ptilo.settings_night,
              visible: true,
              selfFramed: true,
              importance: 0,
              editorBuilder: (_) => VenireNovelReaderSettingsHost(
                fallback: (_) => const SizedBox.shrink(),
              ),
            ),
          ],
        ),
      ),
    ];
  }

  List<Widget> _buildBrowsePane(BuildContext context) {
    return [
      VenireSettingsWideSlot(
        child: PtiloBrowseSandboxStage(settingsStore: settingsStore),
      ),
    ];
  }
}
