part of 'ptilo_settings_panes_system.dart';

extension _PtiloSystemDownloadAboutPanes
    on _PtiloSystemSettingsDetailPaneState {
  List<Widget> _buildDownloadPane(BuildContext context) => [
    VenireSettingsWideSlot(
      child: PtiloDownloadLiveStage(
        controller: widget.controller,
        settingsStore: widget.settingsStore,
      ),
    ),
  ];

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
