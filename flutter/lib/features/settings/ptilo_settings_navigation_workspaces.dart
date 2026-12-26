part of 'ptilo_settings_navigation_live_stage.dart';

extension _NavigationWorkspaces on _PtiloNavigationLiveStageState {
  Widget _workspaceIslandOptions(BuildContext context) {
    final workspaceIslandPresentation = _store.stringValue(
      'navigation.workspaceIslandPresentation',
      'pill',
    );
    return Column(
      mainAxisSize: MainAxisSize.min,
      crossAxisAlignment: CrossAxisAlignment.start,
      children: [
        const SizedBox(height: 8),
        Text(
          ptiloL10n(context, '气泡条展示', 'Workspace bubble display'),
          style: Theme.of(context).textTheme.labelLarge,
        ),
        const SizedBox(height: 4),
        Row(
          children: [
            for (final option in [
              ('pill', ptiloL10n(context, '小白条', 'Pill handle')),
              ('full', ptiloL10n(context, '完整气泡', 'Full island')),
            ])
              Expanded(
                child: PtiloVisualOptionTile(
                  key: ValueKey('workspace_island_option_${option.$1}'),
                  height: 34,
                  label: option.$2,
                  glyph: Icon(
                    option.$1 == 'pill'
                        ? Icons.horizontal_rule_rounded
                        : Icons.view_agenda_outlined,
                  ),
                  selected: workspaceIslandPresentation == option.$1,
                  accentColor: Theme.of(context).colorScheme.primary,
                  onTap: () => unawaited(
                    _store.setValue(
                      'navigation.workspaceIslandPresentation',
                      option.$1,
                    ),
                  ),
                ),
              ),
          ],
        ),
      ],
    );
  }

  Widget _navigationHeader(
    BuildContext context, {
    required PtiloWorkspaceSwitcherScope? workspace,
    required bool compact,
    required bool showBubble,
  }) {
    final scheme = Theme.of(context).colorScheme;
    final strings = ptiloSettingTranslations(context).ptilo;
    final style = compact ? strings.compact : strings.normal;
    final hasWorkspace = workspace?.registry.activeWorkspace != null;
    return Row(
      spacing: 8,
      children: [
        if (workspace != null && hasWorkspace)
          Flexible(
            flex: 3,
            child: VenirePreviewTarget(
              id: PtiloNavigationEntry.workspaces.id,
              child: PtiloMobileWorkspacePill(
                registry: workspace.registry,
                workspaceController: workspace.workspaceController,
                onSwitchWorkspace: workspace.onSwitchWorkspace,
              ),
            ),
          ),
        Expanded(
          flex: 2,
          child: VenirePreviewTarget(
            id: 'top_bar',
            child: Container(
              constraints: BoxConstraints(minHeight: compact ? 30 : 40),
              padding: const EdgeInsets.symmetric(horizontal: 8),
              decoration: ShapeDecoration(
                color: scheme.surfaceBright,
                shape: RoundedSuperellipseBorder(
                  borderRadius: BorderRadius.circular(14),
                ),
              ),
              child: Row(
                spacing: 6,
                children: [
                  if (!hasWorkspace)
                    PtiloBrandLogo(size: compact ? 18 : 22)
                  else
                    Icon(Icons.web_asset_rounded, size: compact ? 14 : 18),
                  Expanded(
                    child: Text(
                      hasWorkspace ? style : 'Ptilo · $style',
                      maxLines: 1,
                      overflow: TextOverflow.ellipsis,
                      style: Theme.of(context).textTheme.labelMedium
                          ?.copyWith(fontWeight: FontWeight.w700),
                    ),
                  ),
                  if (showBubble)
                    Icon(Icons.circle, size: 12, color: scheme.tertiary),
                ],
              ),
            ),
          ),
        ),
      ],
    );
  }

  Widget _venireTarget(BuildContext context, VenireShellController? shell) {
    final strings = ptiloSettingTranslations(context).ptilo;
    return VenirePreviewTarget(
      id: PtiloNavigationEntry.venire.id,
      child: shell == null
          ? TextButton.icon(
              onPressed: () => _toggleEntry(PtiloNavigationEntry.venire),
              icon: const Icon(Icons.apps_rounded),
              label: const Text('Venire'),
            )
          : VenireWorkspaceSwitcherWidget(
              density: VenireWorkspaceWidgetDensity.wide,
              borderless: true,
              title: strings.venire_workspace_switch,
              currentBadgeLabel: strings.ws_current_badge,
              activeWorkspaceId: shell.activeModuleId,
              onSelectWorkspace: shell.switchToModule,
              workspaces: [
                for (final module in shell.modules)
                  VenireSidebarWorkspaceItem(
                    id: module.descriptor.id,
                    name: module.descriptor.displayName,
                    subtitle: module.descriptor.summary,
                    iconText: module.descriptor.displayName.characters
                        .take(1)
                        .toString(),
                    leading: VenireAutoGlyphIcon.fromIconData(module.icon),
                  ),
              ],
            ),
    );
  }

  VenireLivePreviewItem _workspaceItem(
    BuildContext context,
    PtiloWorkspaceSwitcherScope workspace,
  ) {
    final strings = ptiloSettingTranslations(context).ptilo;
    return _entryItem(
      entry: PtiloNavigationEntry.workspaces,
      title: strings.ws_switch_title,
      value:
          workspace.registry.activeWorkspace?.name ?? strings.ws_switch_title,
      icon: Icons.workspaces_outline,
      details: const PtiloSettingsWorkspaceCard(),
    );
  }

  VenireLivePreviewItem _venireItem(
    BuildContext context,
    VenireShellController? shell,
    Widget? host,
  ) {
    final modules = shell?.modules ?? const [];
    final active = modules
        .where((m) => m.descriptor.id == shell?.activeModuleId)
        .firstOrNull;
    return _entryItem(
      entry: PtiloNavigationEntry.venire,
      title: ptiloSettingTranslations(context).ptilo.venire_workspace_switch,
      value: active?.descriptor.displayName ?? 'Venire',
      icon: Icons.apps_rounded,
      details: Column(
        mainAxisSize: MainAxisSize.min,
        crossAxisAlignment: CrossAxisAlignment.stretch,
        spacing: 8,
        children: [
          if (shell != null)
            ConnectedButtonGroup.singleSelect<String>(
              size: ConnectedButtonSize.s,
              equalWidth: true,
              selected: shell.activeModuleId,
              onChanged: shell.switchToModule,
              options: [
                for (final module in modules)
                  ConnectedButtonOption(
                    value: module.descriptor.id,
                    key: ValueKey(
                      'ptilo_settings_switch_${module.descriptor.id}',
                    ),
                    icon: VenireAutoGlyphIcon.fromIconData(module.icon),
                    label: Text(module.descriptor.displayName),
                  ),
              ],
            ),
          ?host,
        ],
      ),
    );
  }

  VenireLivePreviewItem _entryItem({
    required PtiloNavigationEntry entry,
    required String title,
    required String value,
    required IconData icon,
    required Widget details,
  }) {
    final expanded = _openEntry == entry;
    return VenireLivePreviewItem(
      id: entry.id,
      label: title,
      icon: icon,
      visible: true,
      importance: 3,
      bentoWeight: 1.6,
      editorBuilder: (_) => VenireSettingSectionAnchor(
        sectionId: entry.id,
        child: Column(
          mainAxisSize: MainAxisSize.min,
          crossAxisAlignment: CrossAxisAlignment.stretch,
          spacing: 8,
          children: [
            FilledButton.tonalIcon(
              key: ValueKey('ptilo_navigation_${entry.name}'),
              onPressed: () => _toggleEntry(entry),
              icon: Icon(
                expanded
                    ? Icons.expand_less_rounded
                    : Icons.expand_more_rounded,
              ),
              label: Text(value, maxLines: 1, overflow: TextOverflow.ellipsis),
            ),
            if (expanded) details,
          ],
        ),
      ),
    );
  }
}
