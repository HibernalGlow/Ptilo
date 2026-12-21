part of 'ptilo_settings_panes_system.dart';

extension _PtiloSystemDownloadAboutPanes
    on _PtiloSystemSettingsDetailPaneState {
  List<Widget> _buildDownloadPane(BuildContext context) {
    final store = widget.settingsStore;
    final scheme = Theme.of(context).colorScheme;
    final concurrent = store.intValue('download.concurrent', 3);
    final r18Split = store.boolValue('download.r18DivideSave', false);
    final aiSplit = store.boolValue(
      'download.AIDivideSave',
      store.boolValue('download.aiDivideSave', false),
    );
    final ugoiraFmt = store.stringValue('download.ugoiraSaveFormat', 'GIF');
    final conflict = store.stringValue(
      'download.conflictStrategy',
      'OVERWRITE',
    );
    final pageFrom1 = store.boolValue('download.pageIndexFrom1', true);
    final padZero = store.boolValue('download.padPageNumber', false);

    return [
      KeyedSubtree(
        key: _jumpKeys[0],
        child: PtiloSettingsSectionHeading(
          title: ptiloL10n(context, '下载基础配置', 'Download Basics'),
        ),
      ),
      Column(
        children: [
          PtiloSegmentedTile(
            index: 0,
            count: 2,
            child: PtiloLabeledSliderRow(
              label: ptiloL10n(context, '并发下载任务数', 'Concurrent Downloads'),
              valueText: ptiloL10n(
                context,
                '$concurrent 线程',
                '$concurrent threads',
              ),
              value: concurrent.toDouble(),
              min: 1,
              max: 8,
              divisions: 7,
              trailingIcon: Icons.bolt_rounded,
              onChanged: (v) =>
                  store.setValue('download.concurrent', v.round()),
            ),
          ),
          PtiloSegmentedTile(
            index: 1,
            count: 2,
            child: TextField(
              controller: _dirCtrl,
              onChanged: (v) => store.setValue('download.dir', v.trim()),
              decoration: InputDecoration(
                isDense: true,
                filled: true,
                fillColor: scheme.surfaceContainerHigh,
                labelText: ptiloL10n(
                  context,
                  '保存基础目录（留空为默认）',
                  'Save Base Directory (blank = default)',
                ),
              ),
            ),
          ),
        ],
      ),
      PtiloDownloadPipelineStage(
        settingsStore: store,
        workspaceController: widget.controller,
        siteIds: widget.controller.inheritedExternalSources
            .map((source) => source.descriptor.id)
            .toList(growable: false),
      ),
      KeyedSubtree(
        key: _jumpKeys[1],
        child: VenireSettingsWideSlot(
          child: PtiloDownloadStoragePanel(
            coreClient: widget.controller.client,
            settingsStore: store,
            onActiveRootPathChanged: (path) {
              if (_dirCtrl.text != path) {
                _dirCtrl.text = path;
              }
            },
          ),
        ),
      ),
      KeyedSubtree(
        key: _jumpKeys[2],
        child: PtiloSettingsSectionHeading(
          title: ptiloL10n(context, '插画文件同名时', 'On Filename Conflict'),
        ),
      ),
      PtiloConnectedPillGroup<String>(
        keyPrefix: 'dl_conflict',
        selectedValue: conflict,
        onSelected: (v) => store.setValue('download.conflictStrategy', v),
        options: [
          (value: 'SKIP', label: ptiloL10n(context, '跳过', 'Skip'), icon: null),
          (
            value: 'OVERWRITE',
            label: ptiloL10n(context, '覆盖', 'Overwrite'),
            icon: null,
          ),
          (
            value: 'RENAME',
            label: ptiloL10n(context, '另存', 'Rename'),
            icon: null,
          ),
        ],
      ),
      Column(
        children: [
          PtiloSegmentedSwitchTile(
            index: 0,
            count: 2,
            icon: Icons.grid_view_rounded,
            title: ptiloL10n(context, '页码从 1 开始', 'Page Index From 1'),
            subtitle: 'p0 -> p1',
            value: pageFrom1,
            onChanged: (v) => store.setValue('download.pageIndexFrom1', v),
          ),
          PtiloSegmentedSwitchTile(
            index: 1,
            count: 2,
            icon: Icons.grid_view_rounded,
            title: ptiloL10n(context, '页码补零', 'Zero-Pad Page Number'),
            subtitle: 'p1 -> p01',
            value: padZero,
            onChanged: (v) => store.setValue('download.padPageNumber', v),
          ),
        ],
      ),
      KeyedSubtree(
        key: _jumpKeys[3],
        child: PtiloSettingsGroupCard(
          title: t.ptilo.concurrent_threads_animated_format_category_routing,
          child: Column(
            crossAxisAlignment: CrossAxisAlignment.start,
            children: [
              PtiloConnectedPillGroup<String>(
                keyPrefix: 'dl_ugoira_fmt',
                selectedValue: ugoiraFmt,
                onSelected: (fmt) =>
                    store.setValue('download.ugoiraSaveFormat', fmt),
                options: const [
                  (value: 'GIF', label: 'GIF', icon: null),
                  (value: 'WebP', label: 'WebP', icon: null),
                  (value: 'ZIP', label: 'ZIP', icon: null),
                ],
              ),
              const SizedBox(height: 10),
              PtiloSegmentedSwitchTile(
                index: 0,
                count: 2,
                title: t.ptilo.save_r_18_artworks_in_a_separate_directory,
                value: r18Split,
                onChanged: (v) => store.setValue('download.r18DivideSave', v),
              ),
              PtiloSegmentedSwitchTile(
                index: 1,
                count: 2,
                title: t.ptilo.save_ai_artworks_in_a_separate_directory,
                value: aiSplit,
                onChanged: (v) => store.setValue('download.AIDivideSave', v),
              ),
            ],
          ),
        ),
      ),
      KeyedSubtree(
        key: _jumpKeys[4],
        child: VenireSettingsWideSlot(
          child: PtiloDownloadPathPlannerCard(
            template: store.stringValue(
              'download.pathTemplate',
              widget.controller.downloadPathTemplate,
            ),
            previousTemplate: widget.controller.previousPathTemplate,
            settingsStore: store,
            onApply: (tpl) {
              widget.controller.updateDownloadPathTemplate(tpl);
              store.setValue('download.pathTemplate', tpl);
            },
            onRollback: () {
              widget.controller.rollbackDownloadPathTemplate();
              store.setValue(
                'download.pathTemplate',
                widget.controller.downloadPathTemplate,
              );
            },
          ),
        ),
      ),
    ];
  }

  List<Widget> _buildAboutPane(BuildContext context) => [
    _PtiloAboutStage(controller: widget.controller),
  ];
}

class _PtiloAboutStage extends StatefulWidget {
  const _PtiloAboutStage({required this.controller});

  final PtiloWorkspaceController controller;

  @override
  State<_PtiloAboutStage> createState() => _PtiloAboutStageState();
}

class _PtiloAboutStageState extends State<_PtiloAboutStage> {
  final _package = PackageInfo.fromPlatform();

  @override
  Widget build(BuildContext context) {
    final s = ptiloSettingTranslations(context).ptilo;
    final theme = Theme.of(context);
    final colors = theme.colorScheme;
    final controller = widget.controller;
    final compact = MediaQuery.textScalerOf(context).scale(14) > 18;
    return VenirePreviewStage(
      key: const ValueKey('ptilo_about_stage'),
      title: s.about_ptilo,
      icon: Icons.info_outline_rounded,
      stagePadding: EdgeInsets.zero,
      stage: Column(
        crossAxisAlignment: CrossAxisAlignment.stretch,
        children: [
          Row(
            children: [
              ExcludeSemantics(child: PtiloBrandLogo(size: compact ? 60 : 80)),
              const SizedBox(width: 14),
              Expanded(
                child: Column(
                  crossAxisAlignment: CrossAxisAlignment.start,
                  children: [
                    Text(
                      'Ptilo',
                      style: theme.textTheme.headlineLarge?.copyWith(
                        fontWeight: FontWeight.w800,
                        color: colors.primary,
                      ),
                    ),
                    FutureBuilder<PackageInfo>(
                      future: _package,
                      builder: (context, snapshot) {
                        final package = snapshot.data;
                        if (package == null || package.version.isEmpty) {
                          return const SizedBox.shrink();
                        }
                        final version = [
                          if (package.appName.isNotEmpty &&
                              package.appName.toLowerCase() != 'ptilo')
                            package.appName,
                          'v${package.version}',
                          if (package.buildNumber.isNotEmpty)
                            '#${package.buildNumber}',
                        ].join(' · ');
                        return SelectableText(
                          version,
                          key: const ValueKey('ptilo_about_version'),
                          style: theme.textTheme.labelLarge?.copyWith(
                            color: colors.onSurfaceVariant,
                          ),
                        );
                      },
                    ),
                  ],
                ),
              ),
              IconButton.filledTonal(
                key: const ValueKey('ptilo_about_project'),
                tooltip: s.github_repository,
                icon: const GlyphIcon(AppGlyphs.code, size: 22),
                onPressed: () => controller.openExternalUrl(
                  'https://github.com/HibernalGlow/Ptilo',
                ),
              ),
            ],
          ),
          const SizedBox(height: 18),
          ListenableBuilder(
            listenable: controller,
            builder: (context, _) {
              final engine = controller.capabilities?.backendEngine;
              final transport = controller.client.transport.transportName;
              return VenireSettingsFlow(
                key: const ValueKey('ptilo_about_runtime'),
                linkTargets: false,
                steps: [
                  (
                    id: 'about.client',
                    icon: Icons.flutter_dash,
                    label: 'Flutter',
                  ),
                  (
                    id: 'about.transport',
                    icon: Icons.cable_rounded,
                    label: transport,
                  ),
                  if (engine != null && engine.isNotEmpty)
                    (
                      id: 'about.engine',
                      icon: Icons.memory_rounded,
                      label: engine,
                    ),
                ],
              );
            },
          ),
          const SizedBox(height: 18),
          LayoutBuilder(
            builder: (context, box) {
              final paired = box.maxWidth >= 540 && !compact;
              final width = paired ? (box.maxWidth - 8) / 2 : box.maxWidth;
              return Wrap(
                spacing: 8,
                runSpacing: 8,
                children: [
                  for (final project in [
                    (
                      repo: 'nsh07/Tomato',
                      role: 'Material 3 Expressive',
                      icon: Icons.palette_rounded,
                      bg: colors.tertiaryContainer,
                      fg: colors.onTertiaryContainer,
                    ),
                    (
                      repo: 'CeuiLiSA/Pixiv-Shaft',
                      role: 'Pixiv API',
                      icon: Icons.hub_rounded,
                      bg: colors.secondaryContainer,
                      fg: colors.onSecondaryContainer,
                    ),
                  ])
                    SizedBox(
                      width: width,
                      child: VenireSurfaceCard(
                        key: ValueKey('ptilo_about_${project.repo}'),
                        variant: VenireSurfaceVariant.elevated,
                        borderRadius: BorderRadius.circular(22),
                        onTap: () => controller.openExternalUrl(
                          'https://github.com/${project.repo}',
                        ),
                        child: Row(
                          children: [
                            CircleAvatar(
                              backgroundColor: project.bg,
                              foregroundColor: project.fg,
                              child: VenireAutoGlyphIcon.fromIconData(
                                project.icon,
                              ),
                            ),
                            const SizedBox(width: 10),
                            Expanded(
                              child: Column(
                                crossAxisAlignment: CrossAxisAlignment.start,
                                children: [
                                  Text(
                                    project.repo,
                                    style: theme.textTheme.titleSmall?.copyWith(
                                      fontWeight: FontWeight.w700,
                                    ),
                                  ),
                                  Text(
                                    project.role,
                                    style: theme.textTheme.bodySmall?.copyWith(
                                      color: colors.onSurfaceVariant,
                                    ),
                                  ),
                                ],
                              ),
                            ),
                            const SizedBox(width: 6),
                            GlyphIcon(
                              AppGlyphs.openExternal,
                              size: 18,
                              color: colors.primary,
                            ),
                          ],
                        ),
                      ),
                    ),
                ],
              );
            },
          ),
          const SizedBox(height: 8),
          FilledButton.tonalIcon(
            key: const ValueKey('about_open_license_sheet'),
            onPressed: () => showPtiloLicenseBottomSheet(context),
            icon: const GlyphIcon(AppGlyphs.gavel, size: 18),
            label: const Text('GNU GPL v3.0'),
          ),
        ],
      ),
    );
  }
}
