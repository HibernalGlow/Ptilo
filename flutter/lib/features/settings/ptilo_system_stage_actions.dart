part of 'ptilo_settings_panes_system.dart';

extension _DownloadStage on _PtiloSystemSettingsDetailPaneState {
  ({Widget preview, Map<String, String> values, Map<String, Widget> actions})
  _downloadStage(BuildContext context) {
    final s = ptiloSettingTranslations(context).ptilo;
    final store = widget.settingsStore;
    final count = store.intValue('download.concurrent', 3);
    final format = store.stringValue('download.ugoiraSaveFormat', 'GIF');
    final conflict = store.stringValue(
      'download.conflictStrategy',
      'OVERWRITE',
    );
    final names = {
      'SKIP': s.stage_skip,
      'OVERWRITE': s.stage_overwrite,
      'RENAME': s.stage_rename,
    };
    final sample = buildPtiloPathPreview(
      store.stringValue(
        'download.pathTemplate',
        widget.controller.downloadPathTemplate,
      ),
      settingsStore: store,
    );
    final root = store.stringValue('download.dir', '');
    final folder = [
      root.isEmpty ? s.stage_folder : root,
      ...sample.autoPrefixFolders,
      ...sample.templateFolders,
    ].join(' / ');
    final page = store.boolValue('download.pageIndexFrom1', true) ? '1' : '0';
    final digits = store.boolValue('download.padPageNumber', false) ? 2 : 1;
    Widget group(String key, Map<String, String> choices, String current) {
      return ConnectedButtonGroup.singleSelect<String>(
        size: ConnectedButtonSize.s,
        selected: current,
        options: [
          for (final e in choices.entries)
            ConnectedButtonOption(value: e.key, label: Text(e.value)),
        ],
        onChanged: (v) => store.setValue(key, v),
      );
    }

    return (
      preview: VenirePreviewStage(
        title: s.stage_output,
        icon: Icons.drive_folder_upload_rounded,
        stage: Column(
          crossAxisAlignment: CrossAxisAlignment.stretch,
          spacing: 6,
          children: [
            VenirePreviewTarget(
              id: 'download.rollback',
              child: ListTile(
                dense: true,
                leading: const Icon(Icons.folder_open_rounded),
                title: Text(
                  folder,
                  maxLines: 2,
                  overflow: TextOverflow.ellipsis,
                ),
              ),
            ),
            VenirePreviewTarget(
              id: 'download.basics',
              child: Wrap(
                spacing: 4,
                runSpacing: 4,
                children: [
                  for (var i = 0; i < count.clamp(1, 8); i++)
                    VenireStageArtworkTile(seed: i, width: 32, height: 42),
                ],
              ),
            ),
            VenirePreviewTarget(
              id: 'download.conflict',
              child: ListTile(
                leading: const Icon(Icons.photo_library_rounded),
                dense: true,
                title: Text(
                  sample.fileName,
                  maxLines: 2,
                  overflow: TextOverflow.ellipsis,
                ),
                subtitle: Text(
                  '${s.stage_pages} · p${page.padLeft(digits, '0')}',
                ),
              ),
            ),
            VenirePreviewTarget(
              id: 'download.ugoira',
              child: ListTile(
                leading: const Icon(Icons.movie_filter_rounded),
                dense: true,
                title: Text(format),
              ),
            ),
          ],
        ),
      ),
      values: {
        'download.basics': s.stage_queue,
        'download.conflict': names[conflict] ?? conflict,
        'download.ugoira': format,
        'download.rollback': sample.fileName,
      },
      actions: {
        'download.basics': VenireSettingsStepControl(
          key: const ValueKey('download_stage_concurrent'),
          value: count,
          min: 1,
          max: 8,
          label: '×$count',
          onChanged: (v) => store.setValue('download.concurrent', v),
        ),
        'download.conflict': group(
          'download.conflictStrategy',
          names,
          conflict,
        ),
        'download.ugoira': group('download.ugoiraSaveFormat', const {
          'GIF': 'GIF',
          'WebP': 'WebP',
          'ZIP': 'ZIP',
        }, format),
      },
    );
  }
}
