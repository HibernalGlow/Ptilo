import 'dart:async';

import 'package:flutter/material.dart';
import 'package:flutter/services.dart';
import 'package:ptilo_flutter/features/settings/ptilo_settings_store.dart';
import 'package:ptilo_flutter/features/settings/ptilo_site_network_editor.dart';
import 'package:ptilo_flutter/features/telegram/telegram_strings.dart'
    show telegramStrings;
import 'package:ptilo_flutter/features/x/x_strings.dart' show xStrings;
import 'package:ptilo_flutter/i18n/strings.g.dart';
import 'package:venire_design_system/venire_design_system.dart';
import 'package:venire_shell_ui/venire_shell_ui.dart';

import 'package:ptilo_flutter/shell/ptilo_direct_site_catalog.dart';
import 'package:ptilo_flutter/shell/ptilo_host_module_switcher.dart';
import 'package:ptilo_flutter/shell/ptilo_site_archetype.dart';
import 'package:ptilo_flutter/shell/ptilo_site_logo.dart';
import 'package:ptilo_flutter/shell/ptilo_workspace_editor_dialog.dart';
import 'package:ptilo_flutter/shell/ptilo_workspace_switcher_state.dart';
import 'package:ptilo_flutter/shell/ptilo_window_startup_scheduler.dart';
import 'package:ptilo_flutter/workspace/ptilo_breeze_site_adapter.dart';
import 'package:ptilo_flutter/workspace/ptilo_workspace_controller.dart';
import 'package:venire_source_contracts/venire_source_contracts.dart';

export 'package:ptilo_flutter/shell/ptilo_host_module_switcher.dart';
export 'package:ptilo_flutter/shell/ptilo_workspace_editor_dialog.dart'
    show showPtiloWorkspaceEditorDialog;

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

Widget? _activeLogo(PtiloWorkspaceDef? active, double size) {
  if (active == null || !active.isSingleSite) return null;
  final key = ptiloCanonicalSiteKey(
    active.resolveDefaultSearchInstanceId() ?? active.id,
  );
  return ptiloSiteLogo(key, size: size);
}

List<VenireSidebarWorkspaceItem> _directSiteSwitcherItems({
  required BuildContext context,
  required List<PtiloDirectSiteEntry> entries,
  required PtiloWorkspaceRegistryController registry,
  required PtiloWorkspaceController workspaceController,
  PtiloSettingsStore? settingsStore,
  double logoSize = 24,
}) {
  final windowService = VenireShellScope.maybeOf(context)?.windowService;
  final hostModules = buildPtiloHostModuleSwitcherItems(
    context,
    logoSize: logoSize,
  );
  final directItems = [
    for (final entry in entries)
      entry.toSidebarItem(
        context: context,
        logoSize: logoSize,
        onToggle: entry.isCustomMultiSource
            ? null
            : () => unawaited(
                workspaceController.setSaveWhileReadingEnabled(
                  entry.canonicalKey,
                  !workspaceController.isSaveWhileReadingEnabled(
                    entry.canonicalKey,
                  ),
                  settingsStore: settingsStore,
                ),
              ),
        toggleActive: workspaceController.isSaveWhileReadingEnabled(
          entry.canonicalKey,
        ),
        toggleTooltip:
            workspaceController.isSaveWhileReadingEnabled(entry.canonicalKey)
            ? '关闭边看边存'
            : '开启边看边存',
        onEditNetwork: entry.siteNetworkSourceId == null
            ? null
            : () => unawaited(
                _showPtiloSiteNetworkEditor(
                  context,
                  workspaceController: workspaceController,
                  siteId: entry.siteNetworkSourceId!,
                ),
              ),
        editNetworkTooltip: entry.siteNetworkSourceId == null
            ? null
            : t.ptilo.site_network_title,
        onOpenInNewWindow:
            windowService?.supportsWindowInstances == true &&
                !entry.isCustomMultiSource
            ? () => unawaited(
                openPtiloSiteInWindow(
                  context,
                  entry: entry,
                  registry: registry,
                  workspaceController: workspaceController,
                  windowService: windowService!,
                ),
              )
            : null,
        openInNewWindowTooltip: '在新窗口打开',
      ),
  ];
  if (hostModules.isEmpty) return directItems;
  if (directItems.isEmpty) return hostModules;
  return [directItems.first, ...hostModules, ...directItems.skip(1)];
}

Future<void> openPtiloSiteInWindow(
  BuildContext context, {
  required PtiloDirectSiteEntry entry,
  required PtiloWorkspaceRegistryController registry,
  required PtiloWorkspaceController workspaceController,
  required VenireWindowService windowService,
}) async {
  if (!windowService.supportsWindowInstances) return;
  PtiloWindowStartupScheduler.instance.prioritizeSite(entry.canonicalKey);
  final workspaceId = await ensurePtiloWorkspaceForTarget(
    entry.targetId,
    registry: registry,
    workspaceController: workspaceController,
    preserveActiveWorkspace: true,
  );
  if (workspaceId == null || !context.mounted) return;
  await windowService.openWindow(ptiloSiteWindowTarget(entry.canonicalKey));
}

/// Routes a site selection from a site window to its own target window.
Future<bool> openPtiloWorkspaceInSiteWindow(
  BuildContext context, {
  required String targetWorkspaceId,
  required PtiloWorkspaceRegistryController registry,
  required PtiloWorkspaceController workspaceController,
  required VenireWindowService windowService,
}) async {
  if (!windowService.supportsWindowInstances) return false;
  final canonicalKey = targetWorkspaceId.startsWith(kPtiloDirectSitePrefix)
      ? ptiloCanonicalSiteKey(
          targetWorkspaceId.substring(kPtiloDirectSitePrefix.length),
        )
      : ptiloCanonicalSiteKey(targetWorkspaceId);
  final entry =
      buildPtiloDirectSiteCatalog(
            registry: registry,
            workspaceController: workspaceController,
            includeHidden: true,
          )
          .where(
            (candidate) =>
                candidate.targetId == targetWorkspaceId ||
                candidate.canonicalKey == canonicalKey,
          )
          .firstOrNull;
  if (entry == null || entry.isCustomMultiSource) return false;
  await openPtiloSiteInWindow(
    context,
    entry: entry,
    registry: registry,
    workspaceController: workspaceController,
    windowService: windowService,
  );
  return true;
}

Future<void> _showPtiloSiteNetworkEditor(
  BuildContext context, {
  required PtiloWorkspaceController workspaceController,
  required String siteId,
}) async {
  final settingsStore = PtiloSettingsStore(client: workspaceController.client);
  try {
    await settingsStore.hydrate();
    if (!context.mounted) return;
    await showPtiloSiteNetworkEditorDialog(
      context,
      controller: workspaceController,
      settingsStore: settingsStore,
      siteId: siteId,
    );
  } finally {
    settingsStore.dispose();
  }
}

/// 将 [PtiloWorkspaceRegistryController] 转换为共享 Rossi 侧栏组件 [VenireSidebar]
/// 的原生 [VenireSidebarWorkspaceConfig] 配置，使桌面侧栏与 CMP 工作空间系统深度融合。
VenireSidebarWorkspaceConfig buildPtiloSidebarWorkspaceConfig({
  required BuildContext context,
  required PtiloWorkspaceRegistryController registry,
  required PtiloWorkspaceController workspaceController,
  required Future<void> Function(String targetWorkspaceId) onSwitchWorkspace,
  PtiloSettingsStore? settingsStore,
  bool showQuickSwitchStrip = true,
  bool showHeader = true,
}) {
  final directEntries = buildPtiloDirectSiteCatalog(
    registry: registry,
    workspaceController: workspaceController,
  );
  final resolvedActiveId = resolveActiveDirectSiteId(directEntries, registry);
  return VenireSidebarWorkspaceConfig(
    workspaces: [
      ..._directSiteSwitcherItems(
        context: context,
        entries: directEntries,
        registry: registry,
        workspaceController: workspaceController,
        settingsStore: settingsStore,
        logoSize: 22,
      ),
    ],
    activeWorkspaceId: resolvedActiveId,
    menuTitle: '切换站点',
    manageLabel: t.ptilo.ws_manage_entry,
    currentBadgeLabel: t.ptilo.ws_current_badge,
    showQuickSwitchStrip: showQuickSwitchStrip,
    showHeader: showHeader,
    activeLeading: _activeLogo(registry.activeWorkspace, 30),
    onSelectWorkspace: (targetId) {
      if (targetId == resolvedActiveId) return;
      if (isPtiloHostModuleTarget(targetId)) {
        unawaited(handlePtiloHostModuleTarget(context, targetId));
        return;
      }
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
    final isDark = scheme.brightness == Brightness.dark;
    final accent = active.resolvedAccentColor ?? scheme.primary;
    final ordered = registry.orderedWorkspaces.isNotEmpty
        ? registry.orderedWorkspaces
        : registry.workspaces;
    final activeIndex = ordered.indexWhere((w) => w.id == active.id);
    final badge =
        _activeLogo(active, 22) ??
        VenireWorkspaceEmblem(
          id: active.id,
          iconText: active.icon,
          accentColor: accent,
          index: activeIndex < 0 ? 0 : activeIndex,
          size: 22,
          isActive: true,
        );

    return PtiloWorkspaceSwitcherAnchor(
      registry: registry,
      workspaceController: workspaceController,
      onWorkspaceSwitched: (ws) => onSwitchWorkspace(ws.id),
      child: Material(
        key: const ValueKey('ptilo_mobile_workspace_pill'),
        color: Color.alphaBlend(
          accent.withValues(alpha: isDark ? 0.22 : 0.14),
          scheme.surfaceContainerHigh,
        ),
        shape: const StadiumBorder(),
        child: Padding(
          padding: const EdgeInsets.fromLTRB(5, 4, 10, 4),
          child: Row(
            mainAxisSize: MainAxisSize.min,
            children: [
              SizedBox(width: 22, height: 22, child: Center(child: badge)),
              const SizedBox(width: 6),
              Flexible(
                child: Text(
                  active.name,
                  maxLines: 1,
                  overflow: TextOverflow.ellipsis,
                  style: Theme.of(context).textTheme.labelMedium
                      ?.copyWith(color: accent, fontWeight: FontWeight.w800),
                ),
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

    final directEntries = buildPtiloDirectSiteCatalog(
      registry: registry,
      workspaceController: workspaceController,
    );
    final resolvedActiveId = resolveActiveDirectSiteId(directEntries, registry);
    final active = registry.activeWorkspace;
    final items = _directSiteSwitcherItems(
      context: context,
      entries: directEntries,
      registry: registry,
      workspaceController: workspaceController,
      settingsStore: PtiloWorkspaceSwitcherScope.maybeOf(context)
          ?.settingsStore,
    );
    final isPhone = MediaQuery.sizeOf(context).width < 600;
    final result = isPhone
        ? await showVenireMobileWorkspaceSheet(
            context,
            workspaces: items,
            activeWorkspaceId: resolvedActiveId,
            menuTitle: '切换站点',
            manageLabel: t.ptilo.ws_manage_entry,
            currentBadgeLabel: t.ptilo.ws_current_badge,
            showManageAction: true,
            activeLeading: _activeLogo(active, 32),
          )
        : await showVenireWorkspaceSwitcher(
            context,
            workspaces: items,
            activeWorkspaceId: resolvedActiveId,
            initialMode: VenireWorkspaceSwitcherMode.fullscreen,
            anchorRect: anchorRect,
            menuTitle: '切换站点',
            manageLabel: t.ptilo.ws_manage_entry,
            currentBadgeLabel: t.ptilo.ws_current_badge,
            showManageAction: true,
            activeLeading: _activeLogo(active, 36),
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
      if (targetId == resolvedActiveId) return;
      if (isPtiloHostModuleTarget(targetId)) {
        await handlePtiloHostModuleTarget(context, targetId);
        return;
      }
      final scope = PtiloWorkspaceSwitcherScope.maybeOf(context);
      if (scope != null) {
        await scope.onSwitchWorkspace(targetId);
        return;
      }
      final materializedId = await ensurePtiloWorkspaceForTarget(
        targetId,
        registry: registry,
        workspaceController: workspaceController,
      );
      if (materializedId == null) return;
      await registry.switchTo(
        materializedId,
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
    this.settingsStore,
    this.onCrossSiteReSearch,
    required super.child,
  });

  final PtiloWorkspaceRegistryController registry;
  final PtiloWorkspaceController workspaceController;
  final PtiloSettingsStore? settingsStore;
  final Future<void> Function(String targetWorkspaceId) onSwitchWorkspace;
  final Future<void> Function(PtiloWorkspaceDef active) onWorkspaceSwitched;
  final Future<void> Function(String targetWorkspaceId, String query)?
  onCrossSiteReSearch;

  static PtiloWorkspaceSwitcherScope? maybeOf(BuildContext context) =>
      context.dependOnInheritedWidgetOfExactType<PtiloWorkspaceSwitcherScope>();

  @override
  bool updateShouldNotify(PtiloWorkspaceSwitcherScope oldWidget) =>
      registry != oldWidget.registry ||
      workspaceController != oldWidget.workspaceController ||
      settingsStore != oldWidget.settingsStore;
}

/// 工作空间入口摆位作用域：让页面标题锚点跟随设置开关，
/// 关闭「顶栏标签」入口后标题恢复为纯文本（仍可通过底栏悬浮球切换）。
class PtiloWorkspaceEntryScope extends InheritedWidget {
  const PtiloWorkspaceEntryScope({
    super.key,
    required this.showHeaderEntry,
    required super.child,
  });

  /// 是否启用顶栏 / 侧栏标题入口。
  final bool showHeaderEntry;

  /// 未注入作用域时默认启用（保持独立预览与单页测试的既有行为）。
  static bool headerEntryEnabledOf(BuildContext context) =>
      context
          .dependOnInheritedWidgetOfExactType<PtiloWorkspaceEntryScope>()
          ?.showHeaderEntry ??
      true;

  @override
  bool updateShouldNotify(PtiloWorkspaceEntryScope oldWidget) =>
      oldWidget.showHeaderEntry != showHeaderEntry;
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
    if (!enabled || !PtiloWorkspaceEntryScope.headerEntryEnabledOf(context)) {
      return child;
    }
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

class _RossiBreezeSitesToggleTile extends StatelessWidget {
  const _RossiBreezeSitesToggleTile({required this.settingsStore});

  final PtiloSettingsStore settingsStore;

  @override
  Widget build(BuildContext context) {
    final scheme = Theme.of(context).colorScheme;
    final tt = Theme.of(context).textTheme;
    final enabled = isPtiloRossiBreezeSitesEnabled(settingsStore);
    final bridgeReady = VenireBreezePluginBridgeRegistry.instance.isAvailable;
    return Material(
      key: const ValueKey('ptilo_settings_rossi_breeze_toggle_card'),
      color: scheme.surfaceContainerLow,
      borderRadius: BorderRadius.circular(14),
      clipBehavior: Clip.antiAlias,
      child: SwitchListTile(
        key: const ValueKey('ptilo_settings_rossi_breeze_toggle'),
        value: enabled,
        onChanged: (next) => settingsStore.setValue(
          kPtiloEnableRossiBreezeSitesKey,
          next,
        ),
        secondary: const Icon(Icons.extension_outlined),
        title: Text(
          '读取 Rossi · Breeze 插件作为站点',
          style: tt.bodyMedium?.copyWith(fontWeight: FontWeight.w700),
        ),
        subtitle: Text(
          bridgeReady
              ? '开启后将 Rossi 已启用的 Breeze 漫画插件映射为 Ptilo 原生站点，并复用 Rossi 取图与反混淆'
              : '开启后可在集成 Rossi 运行时时读取已启用的 Breeze 漫画插件（当前未连接 Rossi 桥接器）',
          style: tt.labelSmall?.copyWith(color: scheme.onSurfaceVariant),
        ),
      ),
    );
  }
}

/// Workspace controls expanded from Navigation settings.
class PtiloSettingsWorkspaceCard extends StatelessWidget {
  const PtiloSettingsWorkspaceCard({super.key});

  @override
  Widget build(BuildContext context) {
    final scope = PtiloWorkspaceSwitcherScope.maybeOf(context);
    if (scope == null) return const SizedBox.shrink();
    final registry = scope.registry;
    final settingsStore = scope.settingsStore;
    final listenable = settingsStore == null
        ? registry
        : Listenable.merge([registry, settingsStore]);
    return ListenableBuilder(
      listenable: listenable,
      builder: (context, _) {
        final ordered = registry.orderedWorkspaces.isNotEmpty
            ? registry.orderedWorkspaces
            : registry.workspaces;
        return Column(
          key: const ValueKey('ptilo_settings_workspace_card'),
          crossAxisAlignment: CrossAxisAlignment.stretch,
          spacing: 8,
          children: [
            if (settingsStore != null)
              _RossiBreezeSitesToggleTile(settingsStore: settingsStore),
            LayoutBuilder(
              builder: (context, box) {
                final paired =
                    box.maxWidth >= 560 &&
                    MediaQuery.textScalerOf(context).scale(14) <= 18;
                return Wrap(
                  spacing: 8,
                  runSpacing: 6,
                  children: [
                    for (final ws in ordered)
                      SizedBox(
                        width: paired ? (box.maxWidth - 8) / 2 : box.maxWidth,
                        child: _SettingsWorkspaceTile(
                          ws: ws,
                          isActive: ws.id == registry.activeWorkspaceId,
                          onSelect: () => scope.onSwitchWorkspace(ws.id),
                        ),
                      ),
                  ],
                );
              },
            ),
            Wrap(
              spacing: 8,
              runSpacing: 8,
              children: [
                FilledButton.icon(
                  key: const ValueKey('settings_ws_open_portal_btn'),
                  onPressed: () async {
                    final directEntries = buildPtiloDirectSiteCatalog(
                      registry: registry,
                      workspaceController: scope.workspaceController,
                    );
                    final resolvedActiveId = resolveActiveDirectSiteId(
                      directEntries,
                      registry,
                    );
                    final result = await showVenireWorkspaceSwitcher(
                      context,
                      workspaces: [
                        ..._directSiteSwitcherItems(
                          context: context,
                          entries: directEntries,
                          registry: scope.registry,
                          workspaceController: scope.workspaceController,
                          settingsStore: scope.settingsStore,
                        ),
                      ],
                      activeWorkspaceId: resolvedActiveId,
                      initialMode: VenireWorkspaceSwitcherMode.fullscreen,
                      menuTitle: t.ptilo.ws_switch_title,
                      manageLabel: t.ptilo.ws_manage_entry,
                      currentBadgeLabel: t.ptilo.ws_current_badge,
                      activeLeading: _activeLogo(registry.activeWorkspace, 36),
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
                    if (nextId != null && nextId != resolvedActiveId) {
                      if (await handlePtiloHostModuleTarget(context, nextId)) {
                        return;
                      }
                      await scope.onSwitchWorkspace(nextId);
                    }
                  },
                  icon: const GlyphIcon(AppGlyphs.fullscreen, size: 16),
                  label: Text(t.ptilo.ws_switch_title),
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
                        t.ptilo.current_widget_currentbinding(
                          ph1: registry.activeWorkspace?.name ?? targetId,
                        ),
                        tone: VenireTone.success,
                      );
                    }
                  },
                  icon: const GlyphIcon(AppGlyphs.reset, size: 16),
                  label: Text(t.ptilo.restore_defaults),
                ),
              ],
            ),
          ],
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
        final directEntries = buildPtiloDirectSiteCatalog(
          registry: registry,
          workspaceController: scope.workspaceController,
        );
        final resolvedActiveId = resolveActiveDirectSiteId(
          directEntries,
          registry,
        );
        return VenireWorkspaceSwitcherWidget(
          workspaces: [
            ..._directSiteSwitcherItems(
              context: context,
              entries: directEntries,
              registry: scope.registry,
              workspaceController: scope.workspaceController,
              settingsStore: scope.settingsStore,
              logoSize: 22,
            ),
          ],
          activeWorkspaceId: resolvedActiveId,
          density: density,
          title: '切换站点',
          manageLabel: t.ptilo.ws_manage_entry,
          currentBadgeLabel: t.ptilo.ws_current_badge,
          activeLeading: _activeLogo(registry.activeWorkspace, 30),
          isEditing: isEditing,
          borderless: borderless,
          onSelectWorkspace: (id) {
            if (id == resolvedActiveId) return;
            if (isPtiloHostModuleTarget(id)) {
              unawaited(handlePtiloHostModuleTarget(context, id));
              return;
            }
            scope.onSwitchWorkspace(id);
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
                        fontWeight: isActive
                            ? FontWeight.w800
                            : FontWeight.w600,
                      ),
                    ),
                    Text(
                      ws.isTelegram
                          ? telegramStrings(context).subtitle
                          : ws.isX
                          ? xStrings(context).subtitle
                          : ws.subtitle.isNotEmpty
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
          final duplicateIds = findDuplicateSingleSiteWorkspaceIds(registry);
          return VenireDialogShell(
            key: const ValueKey('ptilo_workspace_manager_dialog'),
            icon: Icons.workspaces_outline,
            title: t.ptilo.ws_manage_title,
            subtitle: t.ptilo.ws_manage_desc,
            maxWidth: 540,
            actions: [
              if (duplicateIds.isNotEmpty)
                TextButton(
                  key: const ValueKey('ptilo_ws_dedupe_btn'),
                  onPressed: () async {
                    for (final dupId in duplicateIds) {
                      await registry.delete(dupId);
                    }
                    if (context.mounted) {
                      VenireToast.show(
                        context,
                        '已清理 ${duplicateIds.length} 个重复单站空间',
                        tone: VenireTone.success,
                      );
                    }
                  },
                  child: Text('清理重复空间 (${duplicateIds.length})'),
                ),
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
                if (kPtiloQuickSiteTemplates.any(
                  (tpl) => !registry.workspaces.any((w) => w.id == tpl.id),
                )) ...[
                  Text(
                    '一键添加站点（零配置）',
                    style: Theme.of(context).textTheme.labelMedium?.copyWith(
                      fontWeight: FontWeight.w700,
                      color: Theme.of(context).colorScheme.onSurfaceVariant,
                    ),
                  ),
                  const SizedBox(height: 6),
                  Wrap(
                    spacing: 6,
                    runSpacing: 6,
                    children: [
                      for (final tpl in kPtiloQuickSiteTemplates)
                        if (!registry.workspaces.any((w) => w.id == tpl.id))
                          VenireSelectablePill(
                            key: ValueKey('ptilo_ws_quick_add_${tpl.id}'),
                            selected: false,
                            icon: Icons.add_rounded,
                            label: '${tpl.name} · ${tpl.archetype.shortBadge}',
                            onTap: () => registry.upsert(
                              PtiloWorkspaceDef.fromSiteTemplate(tpl),
                            ),
                          ),
                    ],
                  ),
                  const SizedBox(height: 12),
                ],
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
                    onDelete:
                        registry.workspaces[i].id != 'ptilo' &&
                            registry.workspaces.length > 1
                        ? () => registry.delete(registry.workspaces[i].id)
                        : null,
                  ),
                ],
                const SizedBox(height: 14),
                Text(
                  '站点分类模块排序',
                  key: const ValueKey('ptilo_ws_category_order_section'),
                  style: Theme.of(context).textTheme.labelMedium?.copyWith(
                    fontWeight: FontWeight.w700,
                    color: Theme.of(context).colorScheme.onSurfaceVariant,
                  ),
                ),
                const SizedBox(height: 6),
                for (
                  var i = 0;
                  i < registry.effectiveCategoryOrder.length;
                  i++
                ) ...[
                  if (i > 0) const SizedBox(height: 6),
                  Material(
                    key: ValueKey(
                      'ptilo_cat_row_${registry.effectiveCategoryOrder[i]}',
                    ),
                    color: Theme.of(context).colorScheme.surfaceContainerHigh,
                    borderRadius: BorderRadius.circular(14),
                    child: Padding(
                      padding: const EdgeInsets.symmetric(
                        horizontal: 12,
                        vertical: 4,
                      ),
                      child: Row(
                        children: [
                          Expanded(
                            child: Text(
                              ptiloSiteCategoryLabel(
                                registry.effectiveCategoryOrder[i],
                              ),
                              style: Theme.of(context).textTheme.bodyMedium
                                  ?.copyWith(fontWeight: FontWeight.w700),
                            ),
                          ),
                          if (i > 0)
                            IconButton(
                              key: ValueKey(
                                'ptilo_cat_up_${registry.effectiveCategoryOrder[i]}',
                              ),
                              tooltip: '上移分类',
                              visualDensity: VisualDensity.compact,
                              onPressed: () => registry.moveCategory(i, i - 1),
                              icon: const GlyphIcon(
                                AppGlyphs.arrowUp,
                                size: 17,
                              ),
                            ),
                          if (i < registry.effectiveCategoryOrder.length - 1)
                            IconButton(
                              key: ValueKey(
                                'ptilo_cat_down_${registry.effectiveCategoryOrder[i]}',
                              ),
                              tooltip: '下移分类',
                              visualDensity: VisualDensity.compact,
                              onPressed: () => registry.moveCategory(i, i + 1),
                              icon: const GlyphIcon(
                                AppGlyphs.arrowDown,
                                size: 17,
                              ),
                            ),
                        ],
                      ),
                    ),
                  ),
                ],
                const SizedBox(height: 14),
                Text(
                  '显示 / 隐藏不常用站点',
                  key: const ValueKey('ptilo_ws_hidden_sites_section'),
                  style: Theme.of(context).textTheme.labelMedium?.copyWith(
                    fontWeight: FontWeight.w700,
                    color: Theme.of(context).colorScheme.onSurfaceVariant,
                  ),
                ),
                const SizedBox(height: 6),
                Wrap(
                  spacing: 6,
                  runSpacing: 6,
                  children: [
                    for (final entry in buildPtiloDirectSiteCatalog(
                      registry: registry,
                      workspaceController: workspaceController,
                      includeHidden: true,
                    ))
                      if (entry.targetId != registry.activeWorkspaceId)
                        VenireSelectablePill(
                          key: ValueKey(
                            'ptilo_site_toggle_hide_${entry.canonicalKey}',
                          ),
                          selected: !registry.isSiteHidden(entry.canonicalKey),
                          icon: registry.isSiteHidden(entry.canonicalKey)
                              ? Icons.visibility_off_outlined
                              : Icons.visibility_outlined,
                          label: registry.isSiteHidden(entry.canonicalKey)
                              ? '${entry.name}（已隐藏）'
                              : entry.name,
                          onTap: () =>
                              registry.toggleSiteHidden(entry.canonicalKey),
                        ),
                  ],
                ),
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
    required this.onDelete,
  });

  final PtiloWorkspaceDef ws;
  final bool isActive;
  final VoidCallback? onMoveUp;
  final VoidCallback? onMoveDown;
  final VoidCallback onTogglePin;
  final VoidCallback onDuplicate;
  final VoidCallback onEdit;
  final VoidCallback? onDelete;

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
                    '${ws.switcherBadgeText}${ws.subtitle.isNotEmpty ? ' · ${ws.subtitle}' : ''}',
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
            if (!ws.isStandaloneSite)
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
            if (!ws.isStandaloneSite)
              TextButton(onPressed: onEdit, child: Text(t.ptilo.ws_edit)),
            if (onDelete != null)
              IconButton(
                key: ValueKey('ptilo_ws_delete_${ws.id}'),
                tooltip: t.ptilo.ws_delete,
                visualDensity: VisualDensity.compact,
                onPressed: onDelete,
                icon: GlyphIcon(
                  AppGlyphs.delete,
                  size: 17,
                  color: scheme.error,
                ),
              ),
          ],
        ),
      ),
    );
  }
}
