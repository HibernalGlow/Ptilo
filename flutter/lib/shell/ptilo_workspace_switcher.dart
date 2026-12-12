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
                style: Theme.of(context).textTheme.labelMedium
                    ?.copyWith(color: accent, fontWeight: FontWeight.w700),
              ),
              const SizedBox(width: 2),
              GlyphIcon(AppGlyphs.unfold, size: 14, color: accent),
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
    Rect? anchorRect;
    final box = context.findRenderObject() as RenderBox?;
    if (box != null && box.hasSize) {
      anchorRect = box.localToGlobal(Offset.zero) & box.size;
    }

    final ordered = registry.orderedWorkspaces.isNotEmpty
        ? registry.orderedWorkspaces
        : registry.workspaces;
    final active = registry.activeWorkspace;
    final useBrandLogo = active == null || active.id == 'ptilo';

    final result = await showVenireWorkspaceSwitcher(
      context,
      workspaces: [
        for (final ws in ordered)
          VenireSidebarWorkspaceItem(
            id: ws.id,
            name: ws.name,
            iconText: ws.icon,
            subtitle: ws.subtitle.isNotEmpty
                ? ws.subtitle
                : t.ptilo.ws_provider_count(
                    ph1: ws.enabledInstanceIds.length,
                  ),
            badgeText: '${ws.enabledInstanceIds.length}源',
            accentColor: ws.resolvedAccentColor,
            pinned: ws.pinned,
          ),
      ],
      activeWorkspaceId: registry.activeWorkspaceId,
      initialMode: VenireWorkspaceSwitcherMode.fullscreen,
      anchorRect: anchorRect,
      menuTitle: t.ptilo.ws_switch_title,
      manageLabel: t.ptilo.ws_manage_entry,
      currentBadgeLabel: t.ptilo.ws_current_badge,
      showManageAction: true,
      activeLeading: useBrandLogo ? const PtiloBrandLogo(size: 36) : null,
    );

    if (!context.mounted || result == null) return;
    if (result.manageRequested) {
      await showPtiloWorkspaceManagerDialog(
        context,
        registry: registry,
        workspaceController: workspaceController,
      );
      return;
    }
    final targetId = result.selectedWorkspaceId;
    if (targetId != null) {
      if (targetId == registry.activeWorkspaceId) return;
      await registry.switchTo(
        targetId,
        currentSessionSnapshot: {
          'searchQuery': workspaceController.searchQuery,
          'activeSearchSourceId': workspaceController.activeSearchSourceId,
        },
      );
      final switched = registry.activeWorkspace;
      if (switched != null && onWorkspaceSwitched != null) {
        await onWorkspaceSwitched!(switched);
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

/// 将工作空间注册表与切换回调注入整个 Ptilo 交互树，供任意页面标题栏及设置入口使用。
class PtiloWorkspaceSwitcherScope extends InheritedWidget {
  const PtiloWorkspaceSwitcherScope({
    super.key,
    required this.registry,
    required this.workspaceController,
    required this.onSwitchWorkspace,
    required this.onWorkspaceSwitched,
    required super.child,
  });

  final PtiloWorkspaceRegistryController registry;
  final PtiloWorkspaceController workspaceController;
  final Future<void> Function(String targetWorkspaceId) onSwitchWorkspace;
  final Future<void> Function(PtiloWorkspaceDef active) onWorkspaceSwitched;

  static PtiloWorkspaceSwitcherScope? maybeOf(BuildContext context) =>
      context.dependOnInheritedWidgetOfExactType<PtiloWorkspaceSwitcherScope>();

  @override
  bool updateShouldNotify(PtiloWorkspaceSwitcherScope oldWidget) =>
      registry != oldWidget.registry ||
      workspaceController != oldWidget.workspaceController;
}

/// 将任意页面标题包装为工作空间切换锚点（单击弹出切换菜单，长按/右键打开管理弹窗）。
/// 若当前上下文未注入 [PtiloWorkspaceSwitcherScope]（例如独立预览或单页测试），则原样返回 [child]。
class PtiloWorkspaceTitleAnchor extends StatelessWidget {
  const PtiloWorkspaceTitleAnchor({
    super.key,
    required this.child,
    this.anchorKey,
    this.enabled = true,
  });

  final Widget child;
  final Key? anchorKey;
  final bool enabled;

  @override
  Widget build(BuildContext context) {
    if (!enabled) return child;
    final scope = PtiloWorkspaceSwitcherScope.maybeOf(context);
    if (scope == null) return child;
    return MouseRegion(
      cursor: SystemMouseCursors.click,
      child: PtiloWorkspaceSwitcherAnchor(
        key: anchorKey,
        registry: scope.registry,
        workspaceController: scope.workspaceController,
        onWorkspaceSwitched: scope.onWorkspaceSwitched,
        child: child,
      ),
    );
  }
}

/// 设置内「工作空间切换与预设恢复」保底入口卡片（导航与气泡 / 关于 Ptilo 共用）。
class PtiloSettingsWorkspaceCard extends StatelessWidget {
  const PtiloSettingsWorkspaceCard({super.key});

  @override
  Widget build(BuildContext context) {
    final scope = PtiloWorkspaceSwitcherScope.maybeOf(context);
    if (scope == null) return const SizedBox.shrink();
    final registry = scope.registry;
    final scheme = Theme.of(context).colorScheme;
    final tt = Theme.of(context).textTheme;

    return ListenableBuilder(
      listenable: registry,
      builder: (context, _) {
        final ordered = registry.orderedWorkspaces.isNotEmpty
            ? registry.orderedWorkspaces
            : registry.workspaces;
        final active = registry.activeWorkspace;

        return Container(
          key: const ValueKey('ptilo_settings_workspace_card'),
          padding: const EdgeInsets.all(16),
          decoration: BoxDecoration(
            color: scheme.surfaceContainerHigh,
            borderRadius: BorderRadius.circular(24),
          ),
          child: Column(
            crossAxisAlignment: CrossAxisAlignment.start,
            children: [
              Row(
                children: [
                  GlyphIcon(AppGlyphs.apps, fill: 1.0, size: 18, color: scheme.primary),
                  const SizedBox(width: 8),
                  Expanded(
                    child: Column(
                      crossAxisAlignment: CrossAxisAlignment.start,
                      children: [
                        Text(
                          '工作空间切换与恢复预设',
                          style: tt.titleSmall?.copyWith(
                            fontWeight: FontWeight.w800,
                            color: scheme.primary,
                          ),
                        ),
                        const SizedBox(height: 2),
                        Text(
                          active != null
                              ? '当前空间：${active.name}${active.subtitle.isNotEmpty ? ' · ${active.subtitle}' : ''}'
                              : '切换 Ptilo 内部工作空间，或一键恢复默认预设',
                          style: tt.bodySmall?.copyWith(
                            color: scheme.onSurfaceVariant,
                          ),
                        ),
                      ],
                    ),
                  ),
                ],
              ),
              const SizedBox(height: 12),
              for (final ws in ordered)
                Padding(
                  padding: const EdgeInsets.only(bottom: 8),
                  child: _SettingsWorkspaceTile(
                    ws: ws,
                    isActive: ws.id == registry.activeWorkspaceId,
                    onSelect: () => scope.onSwitchWorkspace(ws.id),
                  ),
                ),
              const SizedBox(height: 4),
              Wrap(
                spacing: 8,
                runSpacing: 8,
                children: [
                  FilledButton.icon(
                    key: const ValueKey('settings_ws_open_portal_btn'),
                    onPressed: () async {
                      final activeWs = registry.activeWorkspace;
                      final useBrandLogo =
                          activeWs == null || activeWs.id == 'ptilo';
                      final result = await showVenireWorkspaceSwitcher(
                        context,
                        workspaces: [
                          for (final ws in ordered)
                            VenireSidebarWorkspaceItem(
                              id: ws.id,
                              name: ws.name,
                              iconText: ws.icon,
                              subtitle: ws.subtitle.isNotEmpty
                                  ? ws.subtitle
                                  : t.ptilo.ws_provider_count(
                                      ph1: ws.enabledInstanceIds.length,
                                    ),
                              badgeText: '${ws.enabledInstanceIds.length}源',
                              accentColor: ws.resolvedAccentColor,
                              pinned: ws.pinned,
                            ),
                        ],
                        activeWorkspaceId: registry.activeWorkspaceId,
                        initialMode: VenireWorkspaceSwitcherMode.fullscreen,
                        menuTitle: t.ptilo.ws_switch_title,
                        manageLabel: t.ptilo.ws_manage_entry,
                        currentBadgeLabel: t.ptilo.ws_current_badge,
                        activeLeading: useBrandLogo
                            ? const PtiloBrandLogo(size: 36)
                            : null,
                      );
                      if (!context.mounted || result == null) return;
                      if (result.manageRequested) {
                        await showPtiloWorkspaceManagerDialog(
                          context,
                          registry: registry,
                          workspaceController: scope.workspaceController,
                        );
                        return;
                      }
                      final nextId = result.selectedWorkspaceId;
                      if (nextId != null &&
                          nextId != registry.activeWorkspaceId) {
                        await scope.onSwitchWorkspace(nextId);
                      }
                    },
                    icon: const GlyphIcon(AppGlyphs.fullscreen, size: 16),
                    label: const Text('全屏切换舞台'),
                  ),
                  FilledButton.tonalIcon(
                    key: const ValueKey('settings_ws_manage_btn'),
                    onPressed: () => showPtiloWorkspaceManagerDialog(
                      context,
                      registry: registry,
                      workspaceController: scope.workspaceController,
                    ),
                    icon: const GlyphIcon(AppGlyphs.sliders, size: 16),
                    label: Text(t.ptilo.ws_manage_title),
                  ),
                  OutlinedButton.icon(
                    key: const ValueKey('settings_ws_reset_presets_btn'),
                    onPressed: () async {
                      await registry.resetPresets();
                      final targetId =
                          registry.workspaces.any((w) => w.id == 'ptilo')
                          ? 'ptilo'
                          : registry.activeWorkspaceId;
                      await scope.onSwitchWorkspace(targetId);
                      if (context.mounted) {
                        VenireToast.show(
                          context,
                          '已恢复默认工作空间预设并切换至 Ptilo',
                          tone: VenireTone.success,
                        );
                      }
                    },
                    icon: const GlyphIcon(AppGlyphs.reset, size: 16),
                    label: const Text('恢复默认工作空间'),
                  ),
                ],
              ),
            ],
          ),
        );
      },
    );
  }
}

/// 独立可嵌入的 Ptilo 工作空间切换小组件（自动读取 [PtiloWorkspaceSwitcherScope]），
/// 支持 1×1 / 2×1 / 2×2 / 4×2 多密度自适应布局与一键唤起全屏 Expressive 舞台。
class PtiloWorkspaceSwitcherWidget extends StatelessWidget {
  const PtiloWorkspaceSwitcherWidget({
    super.key,
    this.density = VenireWorkspaceWidgetDensity.auto,
    this.isEditing = false,
    this.borderless = false,
  });

  final VenireWorkspaceWidgetDensity density;
  final bool isEditing;
  final bool borderless;

  @override
  Widget build(BuildContext context) {
    final scope = PtiloWorkspaceSwitcherScope.maybeOf(context);
    if (scope == null) return const SizedBox.shrink();
    final registry = scope.registry;

    return ListenableBuilder(
      listenable: registry,
      builder: (context, _) {
        final ordered = registry.orderedWorkspaces.isNotEmpty
            ? registry.orderedWorkspaces
            : registry.workspaces;
        final active = registry.activeWorkspace;
        final useBrandLogo = active == null || active.id == 'ptilo';

        return VenireWorkspaceSwitcherWidget(
          workspaces: [
            for (final ws in ordered)
              VenireSidebarWorkspaceItem(
                id: ws.id,
                name: ws.name,
                iconText: ws.icon,
                subtitle: ws.subtitle.isNotEmpty
                    ? ws.subtitle
                    : t.ptilo.ws_provider_count(
                        ph1: ws.enabledInstanceIds.length,
                      ),
                badgeText: '${ws.enabledInstanceIds.length}源',
                accentColor: ws.resolvedAccentColor,
                pinned: ws.pinned,
              ),
          ],
          activeWorkspaceId: registry.activeWorkspaceId,
          density: density,
          title: t.ptilo.ws_switch_title,
          manageLabel: t.ptilo.ws_manage_entry,
          currentBadgeLabel: t.ptilo.ws_current_badge,
          activeLeading: useBrandLogo ? const PtiloBrandLogo(size: 30) : null,
          isEditing: isEditing,
          borderless: borderless,
          onSelectWorkspace: (id) {
            if (id != registry.activeWorkspaceId) {
              scope.onSwitchWorkspace(id);
            }
          },
          onManageWorkspaces: () => showPtiloWorkspaceManagerDialog(
            context,
            registry: registry,
            workspaceController: scope.workspaceController,
          ),
        );
      },
    );
  }
}

class _SettingsWorkspaceTile extends StatelessWidget {
  const _SettingsWorkspaceTile({
    required this.ws,
    required this.isActive,
    required this.onSelect,
  });

  final PtiloWorkspaceDef ws;
  final bool isActive;
  final VoidCallback onSelect;

  @override
  Widget build(BuildContext context) {
    final scheme = Theme.of(context).colorScheme;
    final tt = Theme.of(context).textTheme;
    final accent = ws.resolvedAccentColor ?? scheme.primary;
    final shortIcon = ws.icon
        .substring(0, ws.icon.length.clamp(0, 2))
        .toUpperCase();

    return Material(
      key: ValueKey('settings_ws_tile_${ws.id}'),
      color: isActive ? scheme.primaryContainer : scheme.surfaceContainerLow,
      borderRadius: BorderRadius.circular(14),
      clipBehavior: Clip.antiAlias,
      child: InkWell(
        onTap: isActive ? null : onSelect,
        child: Padding(
          padding: const EdgeInsets.symmetric(horizontal: 12, vertical: 10),
          child: Row(
            children: [
              CircleAvatar(
                radius: 15,
                backgroundColor: isActive
                    ? accent
                    : accent.withValues(alpha: 0.2),
                child: Text(
                  shortIcon,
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
                      style: tt.bodyMedium?.copyWith(
                        fontWeight: isActive ? FontWeight.w800 : FontWeight.w600,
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
                      style: tt.labelSmall?.copyWith(
                        color: scheme.onSurfaceVariant,
                      ),
                    ),
                  ],
                ),
              ),
              if (isActive)
                Chip(label: Text(t.ptilo.current))
              else
                FilledButton.tonal(
                  key: ValueKey('settings_ws_switch_${ws.id}'),
                  onPressed: onSelect,
                  child: Text(t.ptilo.s_switch),
                ),
            ],
          ),
        ),
      ),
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
  await showVenireOverlay<void>(
    context: context,
    builder: (dialogCtx) {
      return ListenableBuilder(
        listenable: registry,
        builder: (context, _) {
          return VenireDialogShell(
            key: const ValueKey('ptilo_workspace_manager_dialog'),
            icon: Icons.workspaces_outline,
            title: t.ptilo.ws_manage_title,
            subtitle: t.ptilo.ws_manage_desc,
            maxWidth: 540,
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
            child: Column(
              mainAxisSize: MainAxisSize.min,
              crossAxisAlignment: CrossAxisAlignment.start,
              children: [
                for (var i = 0; i < registry.workspaces.length; i++) ...[
                  if (i > 0) const SizedBox(height: 8),
                  _WorkspaceManagerRow(
                    ws: registry.workspaces[i],
                    isActive:
                        registry.workspaces[i].id == registry.activeWorkspaceId,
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
                icon: const GlyphIcon(AppGlyphs.arrowUp, size: 17),
              ),
            if (onMoveDown != null)
              IconButton(
                tooltip: '下移',
                visualDensity: VisualDensity.compact,
                onPressed: onMoveDown,
                icon: const GlyphIcon(AppGlyphs.arrowDown, size: 17),
              ),
            IconButton(
              key: ValueKey('ptilo_ws_duplicate_${ws.id}'),
              tooltip: '复制空间',
              visualDensity: VisualDensity.compact,
              onPressed: onDuplicate,
              icon: const GlyphIcon(AppGlyphs.copy, size: 16),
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
  final selectedFeatures =
      (initial.features.isNotEmpty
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

  await showVenireOverlay<void>(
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

          return VenireDialogShell(
            key: const ValueKey('ptilo_workspace_editor_dialog'),
            icon: isNew ? Icons.add_box_outlined : Icons.tune_rounded,
            title: isNew
                ? t.ptilo.ws_create_new
                : '${t.ptilo.ws_edit_title}: ${initial.name}',
            maxWidth: 520,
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
                            ),
                          ),
                        ),
                      ],
                    ),
                    _ptiloWsSection(
                      title: '空间强调色',
                      icon: Icons.palette_outlined,
                      child: _ptiloWsPills([
                        for (final sw in kPtiloWorkspaceAccentSwatches)
                          VenireSelectablePill(
                            key: ValueKey('ptilo_ws_accent_${sw.argb}'),
                            selected: selectedAccentArgb == sw.argb,
                            label: sw.label,
                            icon: selectedAccentArgb == sw.argb
                                ? Icons.check_rounded
                                : null,
                            trailing: CircleAvatar(
                              radius: 7,
                              backgroundColor: sw.argb == 0
                                  ? scheme.primary
                                  : Color(sw.argb),
                            ),
                            onTap: () =>
                                setState(() => selectedAccentArgb = sw.argb),
                          ),
                      ]),
                    ),
                    _ptiloWsSection(
                      title: t.ptilo.ws_bind_providers,
                      icon: Icons.hub_outlined,
                      subtitle: '已选 ${selectedIds.length} 个',
                      child: _ptiloWsPills([
                        for (final p in available)
                          _ptiloWsToggle(
                            label: p.label,
                            selected: selectedIds.contains(p.instanceId),
                            onTap: () => setState(() {
                              if (!selectedIds.remove(p.instanceId)) {
                                selectedIds.add(p.instanceId);
                              }
                            }),
                          ),
                      ]),
                    ),
                    _ptiloWsSection(
                      title: '默认图库作用域',
                      icon: Icons.layers_outlined,
                      child: VenireSegmentedTabs<String>(
                        expand: true,
                        compact: true,
                        selected: selectedScope,
                        items: [
                          for (final scope in PtiloWorkspaceGalleryScopes.all)
                            VenireSegmentItem(
                              value: scope,
                              label: PtiloWorkspaceGalleryScopes.labelOf(scope)
                                  .split('（')
                                  .first,
                            ),
                        ],
                        onSelected: (scope) =>
                            setState(() => selectedScope = scope),
                      ),
                    ),
                    if (enabledChoices.isNotEmpty) ...[
                      const SizedBox(height: 16),
                      Row(
                        children: [
                          Expanded(
                            child: _PtiloWsSelectField(
                              label: '默认搜索图源',
                              valueLabel: enabledChoices
                                      .where(
                                        (p) =>
                                            p.instanceId ==
                                            selectedSearchSource,
                                      )
                                      .firstOrNull
                                      ?.label ??
                                  (selectedSearchSource ?? ''),
                              itemsBuilder: (_) => [
                                for (final p in enabledChoices)
                                  VenireMoreMenuItem(
                                    label: p.label,
                                    checked:
                                        p.instanceId == selectedSearchSource,
                                    onPressed: () => setState(
                                      () => selectedSearchSource = p.instanceId,
                                    ),
                                  ),
                              ],
                            ),
                          ),
                          const SizedBox(width: 8),
                          Expanded(
                            child: _PtiloWsSelectField(
                              label: '默认首页 Tab',
                              valueLabel: const [
                                    PtiloTab.recommend,
                                    PtiloTab.discover,
                                    PtiloTab.search,
                                    PtiloTab.ranking,
                                    PtiloTab.following,
                                    PtiloTab.library,
                                  ]
                                      .where(
                                        (t) =>
                                            t.name.toUpperCase() ==
                                            selectedHomeTab,
                                      )
                                      .firstOrNull
                                      ?.labelT ??
                                  PtiloTab.discover.labelT,
                              itemsBuilder: (_) => [
                                for (final tab in const [
                                  PtiloTab.recommend,
                                  PtiloTab.discover,
                                  PtiloTab.search,
                                  PtiloTab.ranking,
                                  PtiloTab.following,
                                  PtiloTab.library,
                                ])
                                  VenireMoreMenuItem(
                                    label: tab.labelT,
                                    checked:
                                        tab.name.toUpperCase() ==
                                        (PtiloTab.values.any(
                                          (t) =>
                                              t.name.toUpperCase() ==
                                              selectedHomeTab,
                                        )
                                            ? selectedHomeTab
                                            : 'DISCOVER'),
                                    onPressed: () => setState(
                                      () => selectedHomeTab =
                                          tab.name.toUpperCase(),
                                    ),
                                  ),
                              ],
                            ),
                          ),
                        ],
                      ),
                    ],
                    _ptiloWsSection(
                      title: '空间功能模块',
                      icon: Icons.widgets_outlined,
                      child: _ptiloWsPills([
                        for (final fid in PtiloWorkspaceFeatureIds.all)
                          _ptiloWsToggle(
                            label: PtiloWorkspaceFeatureIds.labelOf(fid),
                            selected: selectedFeatures.contains(fid),
                            onTap: () => setState(() {
                              if (!selectedFeatures.remove(fid)) {
                                selectedFeatures.add(fid);
                              }
                            }),
                          ),
                      ]),
                    ),
                    _ptiloWsSection(
                      title: '专属导航 Tab',
                      subtitle: '留空则沿用全局侧栏配置',
                      icon: Icons.view_week_outlined,
                      child: _ptiloWsPills([
                        for (final tab in PtiloTab.values)
                          _ptiloWsToggle(
                            label: tab.labelT,
                            selected: selectedVisibleTabs.contains(
                              tab.name.toUpperCase(),
                            ),
                            onTap: () => setState(() {
                              final key = tab.name.toUpperCase();
                              if (!selectedVisibleTabs.remove(key)) {
                                selectedVisibleTabs.add(key);
                              }
                            }),
                          ),
                      ]),
                    ),
              ],
            ),
          );
        },
      );
    },
  );
  nameCtrl.dispose();
  iconCtrl.dispose();
  subtitleCtrl.dispose();
}

/// 编辑器分组：Venire 色调卡片 + 分组标题（ADR-0016 复用公共组件）。
Widget _ptiloWsSection({
  required String title,
  required IconData icon,
  String? subtitle,
  required Widget child,
}) {
  return Padding(
    padding: const EdgeInsets.only(top: 12),
    child: VenireSurfaceCard(
      padding: const EdgeInsets.fromLTRB(12, 6, 12, 12),
      child: Column(
        mainAxisSize: MainAxisSize.min,
        crossAxisAlignment: CrossAxisAlignment.stretch,
        children: [
          VenireSectionHeader(
            title: title,
            subtitle: subtitle,
            icon: icon,
            padding: const EdgeInsets.only(bottom: 8, top: 4),
          ),
          child,
        ],
      ),
    ),
  );
}

Widget _ptiloWsPills(List<Widget> children) =>
    Wrap(spacing: 6, runSpacing: 6, children: children);

/// 多选胶囊：选中时形变为大圆角并显示 ✓。
Widget _ptiloWsToggle({
  required String label,
  required bool selected,
  required VoidCallback onTap,
}) {
  return VenireSelectablePill(
    selected: selected,
    label: label,
    icon: selected ? Icons.check_rounded : null,
    onTap: onTap,
  );
}

/// 统一工作区编辑器的弹出选择字段（替代原生 DropdownButtonFormField）。
class _PtiloWsSelectField extends StatelessWidget {
  const _PtiloWsSelectField({
    required this.label,
    required this.valueLabel,
    required this.itemsBuilder,
  });

  final String label;
  final String valueLabel;
  final List<VenireMoreMenuItem> Function(BuildContext context) itemsBuilder;

  @override
  Widget build(BuildContext context) {
    final scheme = Theme.of(context).colorScheme;
    final textTheme = Theme.of(context).textTheme;
    return VenireMoreMenuButton(
      itemsBuilder: itemsBuilder,
      child: Container(
        padding: const EdgeInsets.symmetric(horizontal: 12, vertical: 8),
        decoration: BoxDecoration(
          color: scheme.surfaceContainerHigh,
          borderRadius: BorderRadius.circular(14),
          border: Border.all(
            color: scheme.outlineVariant.withValues(alpha: 0.55),
          ),
        ),
        child: Row(
          children: [
            Expanded(
              child: Column(
                mainAxisSize: MainAxisSize.min,
                crossAxisAlignment: CrossAxisAlignment.start,
                children: [
                  Text(
                    label,
                    maxLines: 1,
                    overflow: TextOverflow.ellipsis,
                    style: textTheme.labelSmall?.copyWith(
                      color: scheme.onSurfaceVariant,
                    ),
                  ),
                  const SizedBox(height: 2),
                  Text(
                    valueLabel,
                    maxLines: 1,
                    overflow: TextOverflow.ellipsis,
                    style: textTheme.bodyMedium?.copyWith(
                      fontWeight: FontWeight.w600,
                    ),
                  ),
                ],
              ),
            ),
            const SizedBox(width: 6),
            GlyphIcon(
              AppGlyphs.chevronDown,
              size: 16,
              color: scheme.onSurfaceVariant,
            ),
          ],
        ),
      ),
    );
  }
}
