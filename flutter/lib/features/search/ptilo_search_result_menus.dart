import 'package:flutter/material.dart';
import 'package:venire_design_system/venire_design_system.dart';

import '../../shell/ptilo_site_strings.dart';
import '../../shell/ptilo_workspace_switcher.dart';
import '../../workspace/ptilo_workspace_controller.dart';

// Keep the trigger and its full label accessible even in a floating window.
Widget buildSearchMenu({
  required BuildContext context,
  required Key key,
  required String tooltip,
  required String label,
  required IconData icon,
  required bool compact,
  required List<VenireMoreMenuItem> Function() items,
  bool highlighted = false,
}) {
  final theme = Theme.of(context);
  final colors = theme.colorScheme;
  final fg = highlighted ? colors.onSecondaryContainer : colors.onSurface;
  return VenireMoreMenuButton(
    key: key,
    tooltip: '$tooltip · $label',
    placement: PopupPlacement.overAnchorStart,
    itemsBuilder: (_) => items(),
    child: DecoratedBox(
      decoration: ShapeDecoration(
        shape: RoundedSuperellipseBorder(
          borderRadius: BorderRadius.circular(VenireShapes.full),
        ),
        color: highlighted
            ? colors.secondaryContainer
            : colors.surfaceContainer,
      ),
      child: Padding(
        padding: EdgeInsets.symmetric(horizontal: compact ? 10 : 12),
        child: ConstrainedBox(
          constraints: BoxConstraints(minHeight: compact ? 34 : 38),
          child: Row(
            mainAxisSize: MainAxisSize.min,
            children: [
              if (!compact) ...[
                Icon(icon, color: fg, size: 17),
                const SizedBox(width: 6),
              ],
              Flexible(
                child: Text(
                  label,
                  maxLines: 1,
                  overflow: TextOverflow.ellipsis,
                  style: (compact
                          ? theme.textTheme.labelMedium
                          : theme.textTheme.labelLarge)
                      ?.copyWith(
                        color: fg,
                        fontWeight: FontWeight.w600,
                      ),
                ),
              ),
              Icon(Icons.expand_more_rounded, color: fg, size: 16),
            ],
          ),
        ),
      ),
    ),
  );
}

Widget buildSearchSourceMenu(
  BuildContext context, {
  required PtiloWorkspaceController controller,
  required bool compact,
  VoidCallback? onOpenSourceTools,
}) {
  final c = controller;
  final id = c.activeSearchSourceId;
  final s = siteStrings(context);
  final scope = PtiloWorkspaceSwitcherScope.maybeOf(context);
  final query = c.searchQuery.trim();
  final sources = <String, String>{
    'pixiv': 'Pixiv',
    if (c.inheritedExternalSources.isNotEmpty) 'all_prisma': s.acrossSources,
    for (final src in c.enabledExternalSources)
      src.descriptor.id: src.descriptor.displayName,
  };
  return buildSearchMenu(
    context: context,
    key: const ValueKey('ptilo_source_selector_dropdown'),
    tooltip: s.sources,
    label: sources[id] ?? c.sourceCapabilities.displayNameOf(id),
    icon: Icons.public_rounded,
    compact: compact,
    items: () {
      final registry = scope?.registry;
      final others = registry == null || query.isEmpty
          ? null
          : (registry.orderedWorkspaces.isEmpty
                    ? registry.workspaces
                    : registry.orderedWorkspaces)
                .where((w) => w.id != registry.activeWorkspaceId)
                .toList();
      return [
        if (onOpenSourceTools != null)
          VenireMoreMenuItem(
            key: const ValueKey('ptilo_source_scope_expand_btn'),
            label: s.sourceTools,
            icon: Icons.tune_rounded,
            onPressed: onOpenSourceTools,
          ),
        if (others != null)
          for (final (index, ws) in others.indexed)
            VenireMoreMenuItem(
              key: ValueKey('ptilo_cross_site_research_${ws.id}'),
              sectionTitle: index == 0 ? s.searchElsewhere : null,
              label: ws.name,
              icon: Icons.travel_explore_rounded,
              onPressed: () async {
                if (scope!.onCrossSiteReSearch != null) {
                  await scope.onCrossSiteReSearch!(ws.id, query);
                } else {
                  await scope.onSwitchWorkspace(ws.id);
                  c.setSearchDraft(query);
                  await c.executeRemoteSearch(refresh: true);
                }
              },
            ),
        for (final entry in sources.entries)
          VenireMoreMenuItem(
            key: ValueKey('ptilo_src_${entry.key}'),
            sectionTitle: entry.key == 'pixiv' ? s.sources : null,
            dividerBefore: entry.key == 'pixiv',
            label: entry.value,
            checked: entry.key == id,
            onPressed: () => c.selectSearchSource(entry.key),
          ),
      ];
    },
  );
}
