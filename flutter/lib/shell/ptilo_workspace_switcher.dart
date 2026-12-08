import 'package:flutter/material.dart';
import 'package:flutter/services.dart';
import 'package:ptilo_flutter/i18n/strings.g.dart';
import 'package:venire_design_system/venire_design_system.dart';

import 'package:ptilo_flutter/shell/ptilo_navigation_shell.dart';
import 'package:ptilo_flutter/core/ptilo_vector_icons.dart';
import 'package:ptilo_flutter/workspace/ptilo_workspace_controller.dart';
import 'package:ptilo_flutter/shell/ptilo_workspace_switcher_state.dart';

/// 精选工作空间强调色色板（0 表示跟随全局主题色）。
const List<({int argb, String label})> kPtiloWorkspaceAccentSwatches = [
  (argb: 0, label: '跟随全局'),
  (argb: 0xFF3E6B48, label: '抚云松绿'),
  (argb: 0xFF2B6CB0, label: '晴空湛蓝'),
  (argb: 0xFF8B4F9E, label: '星夜绛紫'),
  (argb: 0xFFC05621, label: '落日琥珀'),
  (argb: 0xFFB83254, label: '绯樱莓红'),
  (argb: 0xFF0E7490, label: '深海青碧'),
];

/// 将 [PtiloWorkspaceRegistryController] 转换为共享 Rossi 侧栏组件 [VenireSidebar]
/// 的原生 [VenireSidebarWorkspaceConfig] 配置，使桌面侧栏与 CMP 工作空间系统深度融合。
VenireSidebarWorkspaceConfig buildPtiloSidebarWorkspaceConfig({
  required BuildContext context,
  required PtiloWorkspaceRegistryController registry,
  required PtiloWorkspaceController workspaceController,
  required Future<void> Function(String targetWorkspaceId) onSwitchWorkspace,
  bool showQuickSwitchStrip = true,
}) {
  final ordered = registry.orderedWorkspaces.isNotEmpty
      ? registry.orderedWorkspaces
      : registry.workspaces;
  final active = registry.activeWorkspace;
  final useBrandLogo = active == null || active.id == 'ptilo';

  return VenireSidebarWorkspaceConfig(
    workspaces: [
      for (final ws in ordered)
        VenireSidebarWorkspaceItem(
          id: ws.id,
          name: ws.name,
          iconText: ws.icon,
          subtitle: ws.subtitle.isNotEmpty
              ? ws.subtitle
              : t.ptilo.ws_provider_count(ph1: ws.enabledInstanceIds.length),
          badgeText: '${ws.enabledInstanceIds.length}源',
          accentColor: ws.resolvedAccentColor,
          pinned: ws.pinned,
        ),
    ],
    activeWorkspaceId: registry.activeWorkspaceId,
    menuTitle: t.ptilo.ws_switch_title,
    manageLabel: t.ptilo.ws_manage_entry,
    currentBadgeLabel: t.ptilo.ws_current_badge,
    showQuickSwitchStrip: showQuickSwitchStrip,
    activeLeading: useBrandLogo ? const PtiloBrandLogo(size: 30) : null,
    onSelectWorkspace: (targetId) {
      if (targetId == registry.activeWorkspaceId) return;
      onSwitchWorkspace(targetId);
    },
    onManageWorkspaces: () => showPtiloWorkspaceManagerDialog(
      context,
      registry: registry,
      workspaceController: workspaceController,
    ),
  );
}

/// 移动端顶栏紧凑工作空间切换胶囊（严格遵循 CMP 架构：不占底栏 Tab）。
class PtiloMobileWorkspacePill extends StatelessWidget {
  const PtiloMobileWorkspacePill({
    super.key,
    required this.registry,
    required this.workspaceController,
    required this.onSwitchWorkspace,
  });

  final PtiloWorkspaceRegistryController registry;
  final PtiloWorkspaceController workspaceController;
  final Future<void> Function(String targetWorkspaceId) onSwitchWorkspace;

  @override
  Widget build(BuildContext context) {
    final active = registry.activeWorkspace;
    if (active == null) return const SizedBox.shrink();
    final scheme = Theme.of(context).colorScheme;
    final accent = active.resolvedAccentColor ?? scheme.primary;
    final shortIcon = active.icon
        .substring(0, active.icon.length.clamp(0, 2))
        .toUpperCase();

    return PtiloWorkspaceSwitcherAnchor(
      registry: registry,
      workspaceController: workspaceController,
      onWorkspaceSwitched: (ws) => onSwitchWorkspace(ws.id),
      child: Material(
        key: const ValueKey('ptilo_mobile_workspace_pill'),
        color: accent.withValues(alpha: 0.14),
        shape: const StadiumBorder(),
        child: Padding(
          padding: const EdgeInsets.fromLTRB(6, 4, 10, 4),
          child: Row(
            mainAxisSize: MainAxisSize.min,
            children: [
              CircleAvatar(
                radius: 11,
                backgroundColor: accent,
                child: Text(
                  shortIcon,
                  style: TextStyle(
                    fontSize: 9,
                    fontWeight: FontWeight.w800,
                    color: scheme.onPrimary,
                  ),
                ),
              ),
              const SizedBox(width: 6),
              Text(
                active.name,
                maxLines: 1,
                overflow: TextOverflow.ellipsis,
                style: Theme.of(context).textTheme.labelMedium?.copyWith(
                  color: accent,
                  fontWeight: FontWeight.w700,
                ),
              ),
              const SizedBox(width: 2),
              Icon(Icons.unfold_more_rounded, size: 14, color: accent),
            ],
          ),
        ),
      ),
    );
  }
}

/// 1:1 Flutter port of CMP `PtiloWorkspaceSwitcherAnchor` (`PtiloWorkspaceSwitcherHeader.kt`):
/// - Wraps any anchor (brand header or mobile pill) with Arc-style Workspace Popover
/// - Long-press or secondary-click opens the Workspace Manager Dialog directly
class PtiloWorkspaceSwitcherAnchor extends StatelessWidget {
  const PtiloWorkspaceSwitcherAnchor({
    super.key,
    required this.registry,
    required this.workspaceController,
    required this.child,
    this.onWorkspaceSwitched,
  });

  final PtiloWorkspaceRegistryController registry;
  final PtiloWorkspaceController workspaceController;
  final Widget child;
  final Future<void> Function(PtiloWorkspaceDef active)? onWorkspaceSwitched;

  Future<void> _openPopover(BuildContext context) async {
    if (registry.workspaces.isEmpty) {
      await registry.refresh();
    }
    if (!context.mounted) return;
    final box = context.findRenderObject() as RenderBox?;
    final overlay = Overlay.of(context).context.findRenderObject() as RenderBox?;
    if (box == null || overlay == null) return;
    final pos = RelativeRect.fromRect(
      Rect.fromPoints(
        box.localToGlobal(Offset.zero, ancestor: overlay),
        box.localToGlobal(box.size.bottomRight(Offset.zero), ancestor: overlay),
      ),
      Offset.zero & overlay.size,
    );

    final ordered = registry.orderedWorkspaces.isNotEmpty
        ? registry.orderedWorkspaces
        : registry.workspaces;
    final scheme = Theme.of(context).colorScheme;
    final textTheme = Theme.of(context).textTheme;

    final selected = await showMenu<String>(
      context: context,
      position: pos,
      constraints: const BoxConstraints(minWidth: 248, maxWidth: 300),
      items: [
        PopupMenuItem<String>(
          enabled: false,
          height: 32,
          child: Text(
            t.ptilo.ws_switch_title,
            style: textTheme.labelMedium?.copyWith(
              color: scheme.onSurfaceVariant,
            ),
          ),
        ),
        for (final ws in ordered)
          PopupMenuItem<String>(
            value: 'switch:${ws.id}',
            child: Row(
              children: [
                CircleAvatar(
                  radius: 15,
                  backgroundColor: ws.id == registry.activeWorkspaceId
                      ? (ws.resolvedAccentColor ?? scheme.primary)
                      : (ws.resolvedAccentColor?.withValues(alpha: 0.22) ??
                            scheme.surfaceContainerHighest),
                  child: Text(
                    ws.icon
                        .substring(0, ws.icon.length.clamp(0, 2))
                        .toUpperCase(),
                    style: TextStyle(
                      fontSize: 11,
                      fontWeight: FontWeight.w700,
                      color: ws.id == registry.activeWorkspaceId
                          ? scheme.onPrimary
                          : (ws.resolvedAccentColor ?? scheme.onSurfaceVariant),
                    ),
                  ),
                ),
                const SizedBox(width: 10),
                Expanded(
                  child: Column(
                    crossAxisAlignment: CrossAxisAlignment.start,
                    mainAxisSize: MainAxisSize.min,
                    children: [
                      Text(
                        '${ws.name}${ws.pinned ? ' ★' : ''}',
                        maxLines: 1,
                        overflow: TextOverflow.ellipsis,
                        style: textTheme.bodyMedium?.copyWith(
                          fontWeight: ws.id == registry.activeWorkspaceId
                              ? FontWeight.w700
                              : FontWeight.w500,
                        ),
                      ),
                      Text(
                        ws.subtitle.isNotEmpty
                            ? ws.subtitle
                            : t.ptilo.ws_provider_count(
                                ph1: ws.enabledInstanceIds.length,
                              ),
                        maxLines: 1,
                        overflow: TextOverflow.ellipsis,
                        style: textTheme.labelSmall?.copyWith(
                          color: scheme.onSurfaceVariant,
                        ),
                      ),
                    ],
                  ),
                ),
                if (ws.id == registry.activeWorkspaceId)
                  Text(
                    t.ptilo.ws_current_badge,
                    style: textTheme.labelSmall?.copyWith(
                      color: ws.resolvedAccentColor ?? scheme.primary,
                      fontWeight: FontWeight.w700,
                    ),
                  ),
              ],
            ),
          ),
        const PopupMenuDivider(),
        PopupMenuItem<String>(
          value: '__manage__',
          child: Text(
            t.ptilo.ws_manage_entry,
            style: textTheme.bodyMedium?.copyWith(
              color: scheme.primary,
              fontWeight: FontWeight.w600,
            ),
          ),
        ),
      ],
    );

    if (!context.mounted || selected == null) return;
    if (selected == '__manage__') {
      await showPtiloWorkspaceManagerDialog(
        context,
        registry: registry,
        workspaceController: workspaceController,
      );
      return;
    }
    if (selected.startsWith('switch:')) {
      final targetId = selected.substring('switch:'.length);
      await registry.switchTo(
        targetId,
        currentSessionSnapshot: {
          'searchQuery': workspaceController.searchQuery,
          'activeSearchSourceId': workspaceController.activeSearchSourceId,
        },
      );
      final active = registry.activeWorkspace;
      if (active != null && onWorkspaceSwitched != null) {
        await onWorkspaceSwitched!(active);
      }
    }
  }

  @override
  Widget build(BuildContext context) {
    return GestureDetector(
      key: const ValueKey('ptilo_workspace_switcher_anchor'),
      behavior: HitTestBehavior.opaque,
      onTap: () => _openPopover(context),
      onLongPress: () {
        HapticFeedback.mediumImpact();
        showPtiloWorkspaceManagerDialog(
          context,
          registry: registry,
          workspaceController: workspaceController,
        );
      },
      onSecondaryTap: () => showPtiloWorkspaceManagerDialog(
        context,
        registry: registry,
        workspaceController: workspaceController,
      ),
      child: child,
    );
  }
}

/// 1:1 Flutter port of CMP `PtiloWorkspaceManagerDialog` backed by FRB `workspace.*`
/// (supports reorder up/down, pin, duplicate, edit, create, and reset presets).
Future<void> showPtiloWorkspaceManagerDialog(
  BuildContext context, {
  required PtiloWorkspaceRegistryController registry,
  required PtiloWorkspaceController workspaceController,
}) async {
  if (registry.workspaces.isEmpty) {
    await registry.refresh();
  }
  if (!context.mounted) return;
  await showDialog<void>(
    context: context,
    builder: (dialogCtx) {
      return ListenableBuilder(
        listenable: registry,
        builder: (context, _) {
          final scheme = Theme.of(context).colorScheme;
          final textTheme = Theme.of(context).textTheme;
          return AlertDialog(
            key: const ValueKey('ptilo_workspace_manager_dialog'),
            title: Text(t.ptilo.ws_manage_title),
            content: SizedBox(
              width: 500,
              child: SingleChildScrollView(
                child: Column(
                  mainAxisSize: MainAxisSize.min,
                  crossAxisAlignment: CrossAxisAlignment.start,
                  children: [
                    Text(
                      t.ptilo.ws_manage_desc,
                      style: textTheme.bodySmall?.copyWith(
                        color: scheme.onSurfaceVariant,
                      ),
                    ),
                    const SizedBox(height: 12),
                    for (var i = 0; i < registry.workspaces.length; i++) ...[
                      if (i > 0) const SizedBox(height: 8),
                      _WorkspaceManagerRow(
                        ws: registry.workspaces[i],
                        isActive:
                            registry.workspaces[i].id ==
                            registry.activeWorkspaceId,
                        onMoveUp: i > 0 ? () => registry.move(i, i - 1) : null,
                        onMoveDown: i < registry.workspaces.length - 1
                            ? () => registry.move(i, i + 1)
                            : null,
                        onTogglePin: () =>
                            registry.togglePin(registry.workspaces[i].id),
                        onDuplicate: () =>
                            registry.duplicateWorkspace(registry.workspaces[i].id),
                        onEdit: () => showPtiloWorkspaceEditorDialog(
                          context,
                          registry: registry,
                          workspaceController: workspaceController,
                          initial: registry.workspaces[i],
                          isNew: false,
                        ),
                      ),
                    ],
                  ],
                ),
              ),
            ),
            actions: [
              TextButton(
                key: const ValueKey('ptilo_ws_reset_presets_btn'),
                onPressed: registry.resetPresets,
                child: const Text('恢复预设'),
              ),
              TextButton(
                key: const ValueKey('ptilo_ws_create_btn'),
                onPressed: () {
                  final fresh = PtiloWorkspaceDef(
                    id: 'ws_custom_${DateTime.now().millisecondsSinceEpoch}',
                    name: '',
                    icon: 'CS',
                    subtitle: '',
                    providers: const [
                      {
                        'providerId': 'pixiv',
                        'instanceId': 'pixiv',
                        'enabled': true,
                      },
                    ],
                    features: PtiloWorkspaceFeatureIds.defaultCustom,
                    defaultSearchInstanceId: 'pixiv',
                  );
                  showPtiloWorkspaceEditorDialog(
                    context,
                    registry: registry,
                    workspaceController: workspaceController,
                    initial: fresh,
                    isNew: true,
                  );
                },
                child: Text(t.ptilo.ws_create_new),
              ),
              FilledButton.tonal(
                onPressed: () => Navigator.of(dialogCtx).pop(),
                child: Text(t.ptilo.done),
              ),
            ],
          );
        },
      );
    },
  );
}

class _WorkspaceManagerRow extends StatelessWidget {
  const _WorkspaceManagerRow({
    required this.ws,
    required this.isActive,
    required this.onMoveUp,
    required this.onMoveDown,
    required this.onTogglePin,
    required this.onDuplicate,
    required this.onEdit,
  });

  final PtiloWorkspaceDef ws;
  final bool isActive;
  final VoidCallback? onMoveUp;
  final VoidCallback? onMoveDown;
  final VoidCallback onTogglePin;
  final VoidCallback onDuplicate;
  final VoidCallback onEdit;

  @override
  Widget build(BuildContext context) {
    final scheme = Theme.of(context).colorScheme;
    final textTheme = Theme.of(context).textTheme;
    final accent = ws.resolvedAccentColor ?? scheme.primary;
    return Material(
      color: isActive
          ? accent.withValues(alpha: 0.14)
          : scheme.surfaceContainerHigh,
      borderRadius: BorderRadius.circular(16),
      child: Padding(
        padding: const EdgeInsets.symmetric(horizontal: 12, vertical: 10),
        child: Row(
          children: [
            CircleAvatar(
              radius: 16,
              backgroundColor: isActive
                  ? accent
                  : accent.withValues(alpha: 0.2),
              child: Text(
                ws.icon.substring(0, ws.icon.length.clamp(0, 2)).toUpperCase(),
                style: TextStyle(
                  fontSize: 11,
                  fontWeight: FontWeight.w700,
                  color: isActive ? scheme.onPrimary : accent,
                ),
              ),
            ),
            const SizedBox(width: 10),
            Expanded(
              child: Column(
                crossAxisAlignment: CrossAxisAlignment.start,
                children: [
                  Text(
                    '${ws.name}${ws.pinned ? ' ★' : ''}',
                    maxLines: 1,
                    overflow: TextOverflow.ellipsis,
                    style: textTheme.titleSmall?.copyWith(
                      fontWeight: FontWeight.w700,
                    ),
                  ),
                  Text(
                    '${t.ptilo.ws_provider_count(ph1: ws.enabledInstanceIds.length)} · ${PtiloWorkspaceGalleryScopes.labelOf(ws.defaultGalleryScope)}${ws.subtitle.isNotEmpty ? ' · ${ws.subtitle}' : ''}',
                    maxLines: 1,
                    overflow: TextOverflow.ellipsis,
                    style: textTheme.labelSmall?.copyWith(
                      color: scheme.onSurfaceVariant,
                    ),
                  ),
                ],
              ),
            ),
            if (onMoveUp != null)
              IconButton(
                tooltip: '上移',
                visualDensity: VisualDensity.compact,
                onPressed: onMoveUp,
                icon: const Icon(Icons.arrow_upward_rounded, size: 17),
              ),
            if (onMoveDown != null)
              IconButton(
                tooltip: '下移',
                visualDensity: VisualDensity.compact,
                onPressed: onMoveDown,
                icon: const Icon(Icons.arrow_downward_rounded, size: 17),
              ),
            IconButton(
              key: ValueKey('ptilo_ws_duplicate_${ws.id}'),
              tooltip: '复制空间',
              visualDensity: VisualDensity.compact,
              onPressed: onDuplicate,
              icon: const Icon(Icons.copy_rounded, size: 16),
            ),
            TextButton(
              onPressed: onTogglePin,
              child: Text(ws.pinned ? t.ptilo.ws_unpin : t.ptilo.ws_pin),
            ),
            TextButton(onPressed: onEdit, child: Text(t.ptilo.ws_edit)),
          ],
        ),
      ),
    );
  }
}

/// 1:1 Flutter port of CMP `PtiloWorkspaceEditorDialog` covering all 4 CMP dimensions:
/// identity + accent color, provider bindings, SourceScope + home tab, FeatureId & visible tabs.
Future<void> showPtiloWorkspaceEditorDialog(
  BuildContext context, {
  required PtiloWorkspaceRegistryController registry,
  required PtiloWorkspaceController workspaceController,
  required PtiloWorkspaceDef initial,
  required bool isNew,
}) async {
  final nameCtrl = TextEditingController(text: initial.name);
  final iconCtrl = TextEditingController(text: initial.icon);
  final subtitleCtrl = TextEditingController(text: initial.subtitle);
  final selectedIds = initial.enabledInstanceIds.toSet();
  final selectedFeatures = (initial.features.isNotEmpty
          ? initial.features
          : PtiloWorkspaceFeatureIds.defaultCustom)
      .toSet();
  final selectedVisibleTabs = initial.visibleTabNames
      .map((e) => e.toUpperCase())
      .toSet();
  var selectedAccentArgb = initial.accentColorArgb;
  var selectedScope = initial.defaultGalleryScope;
  var selectedHomeTab = initial.homeTabName.toUpperCase();
  var selectedSearchSource = initial.resolveDefaultSearchInstanceId();

  final available = <({String providerId, String instanceId, String label})>[
    (providerId: 'pixiv', instanceId: 'pixiv', label: 'Pixiv'),
    for (final src in workspaceController.inheritedExternalSources)
      (
        providerId: src.descriptor.id,
        instanceId: src.descriptor.id,
        label: src.descriptor.displayName,
      ),
  ];
  final knownIds = {for (final p in available) p.instanceId};
  for (final existingId in initial.enabledInstanceIds) {
    if (knownIds.add(existingId)) {
      available.add((
        providerId: existingId,
        instanceId: existingId,
        label: existingId,
      ));
    }
  }

  await showDialog<void>(
    context: context,
    builder: (dialogCtx) {
      return StatefulBuilder(
        builder: (context, setState) {
          final scheme = Theme.of(context).colorScheme;
          final enabledChoices = [
            for (final p in available)
              if (selectedIds.contains(p.instanceId)) p,
          ];
          if (selectedSearchSource == null ||
              !selectedIds.contains(selectedSearchSource)) {
            selectedSearchSource = enabledChoices.firstOrNull?.instanceId;
          }
          final canSave =
              nameCtrl.text.trim().isNotEmpty && selectedIds.isNotEmpty;

          return AlertDialog(
            key: const ValueKey('ptilo_workspace_editor_dialog'),
            title: Text(
              isNew
                  ? t.ptilo.ws_create_new
                  : '${t.ptilo.ws_edit_title}: ${initial.name}',
            ),
            content: SizedBox(
              width: 480,
              child: SingleChildScrollView(
                child: Column(
                  mainAxisSize: MainAxisSize.min,
                  crossAxisAlignment: CrossAxisAlignment.start,
                  children: [
                    TextField(
                      key: const ValueKey('ptilo_ws_editor_name'),
                      controller: nameCtrl,
                      onChanged: (_) => setState(() {}),
                      decoration: InputDecoration(
                        labelText: t.ptilo.ws_name_label,
                        border: const OutlineInputBorder(),
                      ),
                    ),
                    const SizedBox(height: 10),
                    Row(
                      children: [
                        Expanded(
                          flex: 2,
                          child: TextField(
                            controller: iconCtrl,
                            maxLength: 2,
                            decoration: InputDecoration(
                              labelText: t.ptilo.ws_icon_label,
                              counterText: '',
                              border: const OutlineInputBorder(),
                            ),
                          ),
                        ),
                        const SizedBox(width: 8),
                        Expanded(
                          flex: 5,
                          child: TextField(
                            controller: subtitleCtrl,
                            decoration: InputDecoration(
                              labelText: t.ptilo.ws_subtitle_label,
                              border: const OutlineInputBorder(),
                            ),
                          ),
                        ),
                      ],
                    ),
                    const SizedBox(height: 12),
                    Text(
                      '空间强调色',
                      style: Theme.of(context).textTheme.labelLarge,
                    ),
                    const SizedBox(height: 6),
                    Wrap(
                      spacing: 8,
                      runSpacing: 6,
                      children: [
                        for (final sw in kPtiloWorkspaceAccentSwatches)
                          ChoiceChip(
                            key: ValueKey('ptilo_ws_accent_${sw.argb}'),
                            selected: selectedAccentArgb == sw.argb,
                            shape: const StadiumBorder(),
                            avatar: CircleAvatar(
                              radius: 8,
                              backgroundColor: sw.argb == 0
                                  ? scheme.primary
                                  : Color(sw.argb),
                            ),
                            label: Text(sw.label),
                            onSelected: (_) =>
                                setState(() => selectedAccentArgb = sw.argb),
                          ),
                      ],
                    ),
                    const SizedBox(height: 12),
                    Text(
                      t.ptilo.ws_bind_providers,
                      style: Theme.of(context).textTheme.labelLarge,
                    ),
                    const SizedBox(height: 6),
                    Wrap(
                      spacing: 6,
                      runSpacing: 6,
                      children: [
                        for (final p in available)
                          FilterChip(
                            label: Text(p.label),
                            selected: selectedIds.contains(p.instanceId),
                            shape: const StadiumBorder(),
                            onSelected: (checked) => setState(() {
                              if (checked) {
                                selectedIds.add(p.instanceId);
                              } else {
                                selectedIds.remove(p.instanceId);
                              }
                            }),
                          ),
                      ],
                    ),
                    const SizedBox(height: 12),
                    Text(
                      '默认图库作用域（SourceScope）',
                      style: Theme.of(context).textTheme.labelLarge,
                    ),
                    const SizedBox(height: 6),
                    Wrap(
                      spacing: 6,
                      runSpacing: 6,
                      children: [
                        for (final scope in PtiloWorkspaceGalleryScopes.all)
                          ChoiceChip(
                            selected: selectedScope == scope,
                            shape: const StadiumBorder(),
                            label: Text(
                              PtiloWorkspaceGalleryScopes.labelOf(scope),
                            ),
                            onSelected: (_) =>
                                setState(() => selectedScope = scope),
                          ),
                      ],
                    ),
                    if (enabledChoices.isNotEmpty) ...[
                      const SizedBox(height: 12),
                      Text(
                        '默认搜索图源与首页入口',
                        style: Theme.of(context).textTheme.labelLarge,
                      ),
                      const SizedBox(height: 6),
                      Row(
                        children: [
                          Expanded(
                            child: DropdownButtonFormField<String>(
                              initialValue: selectedSearchSource,
                              decoration: const InputDecoration(
                                labelText: '默认搜索图源',
                                border: OutlineInputBorder(),
                                isDense: true,
                              ),
                              items: [
                                for (final p in enabledChoices)
                                  DropdownMenuItem(
                                    value: p.instanceId,
                                    child: Text(p.label),
                                  ),
                              ],
                              onChanged: (v) =>
                                  setState(() => selectedSearchSource = v),
                            ),
                          ),
                          const SizedBox(width: 8),
                          Expanded(
                            child: DropdownButtonFormField<String>(
                              initialValue: PtiloTab.values.any(
                                    (t) =>
                                        t.name.toUpperCase() == selectedHomeTab,
                                  )
                                  ? selectedHomeTab
                                  : 'DISCOVER',
                              decoration: const InputDecoration(
                                labelText: '默认首页 Tab',
                                border: OutlineInputBorder(),
                                isDense: true,
                              ),
                              items: [
                                for (final tab in const [
                                  PtiloTab.recommend,
                                  PtiloTab.discover,
                                  PtiloTab.search,
                                  PtiloTab.ranking,
                                  PtiloTab.following,
                                  PtiloTab.library,
                                ])
                                  DropdownMenuItem(
                                    value: tab.name.toUpperCase(),
                                    child: Text(tab.labelT),
                                  ),
                              ],
                              onChanged: (v) {
                                if (v != null) {
                                  setState(() => selectedHomeTab = v);
                                }
                              },
                            ),
                          ),
                        ],
                      ),
                    ],
                    const SizedBox(height: 12),
                    Text(
                      '空间功能模块（FeatureId）',
                      style: Theme.of(context).textTheme.labelLarge,
                    ),
                    const SizedBox(height: 6),
                    Wrap(
                      spacing: 6,
                      runSpacing: 6,
                      children: [
                        for (final fid in PtiloWorkspaceFeatureIds.all)
                          FilterChip(
                            label: Text(PtiloWorkspaceFeatureIds.labelOf(fid)),
                            selected: selectedFeatures.contains(fid),
                            shape: const StadiumBorder(),
                            onSelected: (checked) => setState(() {
                              if (checked) {
                                selectedFeatures.add(fid);
                              } else {
                                selectedFeatures.remove(fid);
                              }
                            }),
                          ),
                      ],
                    ),
                    const SizedBox(height: 12),
                    Text(
                      '专属导航 Tab 白名单（留空则沿用全局侧栏配置）',
                      style: Theme.of(context).textTheme.labelLarge,
                    ),
                    const SizedBox(height: 6),
                    Wrap(
                      spacing: 6,
                      runSpacing: 6,
                      children: [
                        for (final tab in PtiloTab.values)
                          FilterChip(
                            label: Text(tab.labelT),
                            selected: selectedVisibleTabs.contains(
                              tab.name.toUpperCase(),
                            ),
                            shape: const StadiumBorder(),
                            onSelected: (checked) => setState(() {
                              final key = tab.name.toUpperCase();
                              if (checked) {
                                selectedVisibleTabs.add(key);
                              } else {
                                selectedVisibleTabs.remove(key);
                              }
                            }),
                          ),
                      ],
                    ),
                  ],
                ),
              ),
            ),
            actions: [
              if (!initial.builtIn && !isNew)
                TextButton(
                  onPressed: () async {
                    await registry.delete(initial.id);
                    if (dialogCtx.mounted) Navigator.of(dialogCtx).pop();
                  },
                  child: Text(
                    t.ptilo.ws_delete,
                    style: TextStyle(color: scheme.error),
                  ),
                ),
              TextButton(
                onPressed: () => Navigator.of(dialogCtx).pop(),
                child: Text(t.ptilo.cancel),
              ),
              FilledButton(
                key: const ValueKey('ptilo_ws_editor_save_btn'),
                onPressed: !canSave
                    ? null
                    : () async {
                        final bindings = [
                          for (final p in available)
                            if (selectedIds.contains(p.instanceId))
                              {
                                'providerId': p.providerId,
                                'instanceId': p.instanceId,
                                'enabled': true,
                              },
                        ];
                        final trimmedName = nameCtrl.text.trim();
                        final saved = PtiloWorkspaceDef(
                          id: initial.id,
                          name: trimmedName,
                          icon: iconCtrl.text.trim().isEmpty
                              ? trimmedName.substring(
                                  0,
                                  trimmedName.length.clamp(0, 2),
                                )
                              : iconCtrl.text.trim(),
                          subtitle: subtitleCtrl.text.trim(),
                          providers: bindings,
                          features: selectedFeatures.isNotEmpty
                              ? selectedFeatures.toList(growable: false)
                              : PtiloWorkspaceFeatureIds.defaultCustom,
                          visibleTabNames: selectedVisibleTabs.toList(
                            growable: false,
                          ),
                          homeTabName: selectedHomeTab,
                          defaultGalleryScope: selectedScope,
                          defaultSearchInstanceId:
                              selectedSearchSource ??
                              (bindings.isNotEmpty
                                  ? bindings.first['instanceId']?.toString()
                                  : null),
                          accentColorArgb: selectedAccentArgb,
                          builtIn: initial.builtIn,
                          pinned: initial.pinned,
                          lastUsedAt: initial.lastUsedAt,
                        );
                        await registry.upsert(saved);
                        if (dialogCtx.mounted) Navigator.of(dialogCtx).pop();
                      },
                child: Text(t.ptilo.ws_save),
              ),
            ],
          );
        },
      );
    },
  );
  nameCtrl.dispose();
  iconCtrl.dispose();
  subtitleCtrl.dispose();
}
