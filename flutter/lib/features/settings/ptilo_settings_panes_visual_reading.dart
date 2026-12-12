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
        child: PtiloReaderLiveStage(settingsStore: settingsStore),
      ),
      VenireSettingsWideSlot(
        child: LayoutBuilder(
          builder: (context, constraints) {
            const rossiHost = VenireImageReaderSettingsHost(
              consumerModuleId: 'ptilo',
              autoInitialize: false,
            );
            final nightHost = VenireNovelReaderSettingsHost(
              fallback: (_) => const SizedBox.shrink(),
            );
            if (constraints.maxWidth >= 720) {
              return Row(
                crossAxisAlignment: CrossAxisAlignment.start,
                children: [
                  const Expanded(child: rossiHost),
                  const SizedBox(width: 12),
                  Expanded(child: nightHost),
                ],
              );
            }
            return Column(
              crossAxisAlignment: CrossAxisAlignment.stretch,
              children: [
                rossiHost,
                const SizedBox(height: 12),
                nightHost,
              ],
            );
          },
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
