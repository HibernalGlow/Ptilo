import 'dart:math' as math;

import 'package:flutter/material.dart';
import 'package:ptilo_flutter/features/dialogs/ptilo_dock_customization_dialog.dart';
import 'package:ptilo_flutter/features/settings/ptilo_settings_store.dart';
import 'package:ptilo_flutter/i18n/strings.g.dart';
import 'package:ptilo_flutter/shell/ptilo_bottom_dock_suppression.dart';
import 'package:ptilo_flutter/shell/ptilo_navigation_shell.dart';
import 'package:ptilo_flutter/shell/ptilo_workspace_switcher_state.dart';
import 'package:venire_design_system/venire_design_system.dart';
import 'package:venire_shell_ui/venire_shell_ui.dart';
import 'package:venire_window_chrome/venire_window_chrome.dart';
import 'package:venire_workspace_bubbles/venire_workspace_bubbles.dart';

/// X 与 Telegram 等独立站点的统一导航外壳：
/// 与 [PtiloNavigationShell] 共享完全一致的桌面端 [VenireSidebar]（含窗口标题栏融合、
/// 圆角内容面板、底部站点 Dock、定制与收起按钮、侧栏材质、随机双层图标与气泡插槽）
/// 以及移动端 [VenireFloatingNavigation] 悬浮/停靠底栏 Dock。
class PtiloStandaloneSiteShell extends StatelessWidget {
  const PtiloStandaloneSiteShell({
    super.key,
    required this.activeId,
    required this.settingsStore,
    required this.workspace,
    required this.sidebarExpanded,
    required this.bubbleController,
    required this.onSelectId,
    required this.onInvokeAction,
    required this.onToggleSidebarExpand,
    required this.onCustomizeNavigation,
    required this.onSelectBubble,
    required this.onDismissBubble,
    required this.body,
    this.workspaceConfig,
    this.embedded = false,
    this.reduceDockMotion = false,
    this.bottomDockVisible = true,
    this.hideBottomDockOnScroll = true,
    this.showBottomDockBubble = false,
    this.showWorkspaceDockEntry = false,
    this.embedBubblesInSidebar = false,
    this.autoCompactNav = false,
    this.onToggleAutoCompactNav,
    this.bubbleImageBuilder,
  });

  final String? activeId;
  final PtiloSettingsStore settingsStore;
  final PtiloWorkspaceDef? workspace;
  final bool sidebarExpanded;
  final WorkspaceBubbleController bubbleController;
  final ValueChanged<String> onSelectId;
  final ValueChanged<String> onInvokeAction;
  final VoidCallback onToggleSidebarExpand;
  final VoidCallback onCustomizeNavigation;
  final ValueChanged<String> onSelectBubble;
  final ValueChanged<String> onDismissBubble;
  final Widget body;
  final VenireSidebarWorkspaceConfig? workspaceConfig;
  final bool embedded;
  final bool reduceDockMotion;
  final bool bottomDockVisible;
  final bool hideBottomDockOnScroll;
  final bool showBottomDockBubble;
  final bool showWorkspaceDockEntry;
  final bool embedBubblesInSidebar;
  final bool autoCompactNav;
  final VoidCallback? onToggleAutoCompactNav;
  final BubbleAvatarImageBuilder? bubbleImageBuilder;

  PtiloDockStyle _resolveDockStyle() {
    final legacyRaw = settingsStore.stringValue('navigation.dockStyle', '');
    final dockRaw = settingsStore.hasKey('navigation.dock.style')
        ? settingsStore.stringValue('navigation.dock.style', '')
        : (PtiloDockStyle.values.any((s) => s.storageValue == legacyRaw)
              ? legacyRaw
              : '');
    return PtiloDockStyle.fromStorage(dockRaw);
  }

  String _resolveLabelDisplayMode() {
    final rawDockLabelMode = settingsStore.stringValue(
      'navigation.dockLabelMode',
      '',
    );
    return switch (rawDockLabelMode) {
      'ALWAYS' => 'always',
      'SELECTED_ONLY' => 'selected',
      'ICON_ONLY' => 'none',
      _ => settingsStore.stringValue('navigation.labelDisplayMode', 'always'),
    };
  }

  VenireSidebarLabelMode get _sidebarLabelMode =>
      switch (_resolveLabelDisplayMode()) {
        'none' => VenireSidebarLabelMode.none,
        'selected' => VenireSidebarLabelMode.selected,
        _ => VenireSidebarLabelMode.always,
      };

  VenireDockLabelMode get _dockLabelMode =>
      switch (_resolveLabelDisplayMode()) {
        'none' => VenireDockLabelMode.iconOnly,
        'selected' => VenireDockLabelMode.selectedOnly,
        _ => VenireDockLabelMode.always,
      };

  bool get _materialEnabled =>
      settingsStore.boolValue('appearance.sidebarMaterial', false);

  double get _materialOpacity =>
      settingsStore
          .intValue('appearance.sidebarMaterialOpacity', 50)
          .clamp(0, 100) /
      100;

  @override
  Widget build(BuildContext context) {
    return ListenableBuilder(
      listenable: settingsStore,
      builder: (context, _) {
        final layers = resolvePtiloNavigationLayers(
          settingsStore,
          workspace: workspace,
        );
        return VenireNavigationLayerBuilder(
          activeId: activeId ?? '',
          workspaceId: workspace?.id,
          layers: layers,
          builder: _buildNavigation,
        );
      },
    );
  }

  Widget _buildNavigation(
    BuildContext context,
    Map<String, VenireNavigationLayers> resolvedLayers,
  ) {
    final width = VenireViewportScope.widthOf(context);
    final isPhone = VenireViewportScope.isCompactOf(context);
    final isTablet = !isPhone && width < 1024;
    final effectiveExpanded = (embedded && isTablet) ? false : sidebarExpanded;
    final layeredIcons = settingsStore.boolValue(
      'navigation.layeredIcons',
      false,
    );
    final specs = buildPtiloNavigationEntrySpecs(
      workspace: workspace,
      context: context,
    );
    final specById = {for (final spec in specs) spec.id: spec};

    if (isPhone) {
      final mobileIds = [
        for (final id in resolvePtiloMobileMainEntryIds(
          settingsStore,
          workspace: workspace,
        ))
          if (specById.containsKey(id)) id,
      ].take(5).toList(growable: false);
      return _StandalonePhoneBottomDockScaffold(
        activeId: activeId,
        mobileIds: mobileIds,
        specById: specById,
        layers: resolvedLayers,
        layeredIcons: layeredIcons,
        reduceMotion: reduceDockMotion,
        style: _resolveDockStyle().toVenireStyle(isPhone: true),
        labelMode: _dockLabelMode,
        bottomDockVisible: bottomDockVisible,
        hideOnScroll: hideBottomDockOnScroll,
        showBottomDockBubble: showBottomDockBubble,
        showWorkspaceDockEntry: showWorkspaceDockEntry,
        bubbleController: bubbleController,
        bubbleImageBuilder: bubbleImageBuilder,
        onSelectBubble: onSelectBubble,
        onSelectEntry: (id) {
          final spec = specById[id];
          if (spec != null && spec.isAction) {
            onInvokeAction(id);
          } else {
            onSelectId(id);
          }
        },
        workspaceConfig: workspaceConfig,
        body: body,
      );
    }

    final scheme = Theme.of(context).colorScheme;
    final chrome = VenireWindowChromeScope.maybeOf(context);
    final chromeTopInset = chrome?.topInset ?? 0;
    final contentUnderTitleBar = chrome?.contentUnderTitleBar ?? false;
    final trafficLightsArea = chrome?.trafficLightsArea ?? Size.zero;
    final fuseIntoSidebar = chromeTopInset > 0 && contentUnderTitleBar;

    final mainIds = [
      for (final id in resolvePtiloDesktopMainEntryIds(
        settingsStore,
        workspace: workspace,
      ))
        if (specById.containsKey(id)) id,
    ];
    final destinations = [
      for (final id in mainIds)
        _toDestination(
          specById[id]!,
          resolvedLayers: resolvedLayers,
          layeredIcons: layeredIcons,
        ),
    ];
    final bottomActionIds = [
      for (final id in resolvePtiloDesktopActionIds(
        settingsStore,
        workspace: workspace,
      ))
        if (!mainIds.contains(id) && specById[id]?.isAction == true) id,
    ];
    final actions = [
      for (final id in bottomActionIds)
        VenireSidebarAction(
          id: id,
          label: specById[id]!.label,
          icon: specById[id]!.icon,
          tooltip: specById[id]!.effectiveTooltip,
          onTap: () => onInvokeAction(id),
        ),
    ];
    final selectedIndex = activeId == null ? -1 : mainIds.indexOf(activeId!);

    final sidebar = ListenableBuilder(
      listenable: bubbleController,
      builder: (context, _) {
        final bubbleCount = bubbleController.workspaces.length;
        final footerEstimatedHeight = bubbleCount == 0
            ? 0.0
            : 40.0 +
                  (embedBubblesInSidebar && bubbleController.isWorkspaceFocused
                      ? 36.0
                      : 0.0) +
                  bubbleCount * 54.0;
        final windowControls = fuseIntoSidebar ? trafficLightsArea : Size.zero;
        return VenireSidebar(
          destinations: destinations,
          selectedIndex: selectedIndex,
          expanded: effectiveExpanded,
          windowControls: windowControls,
          topSpacerBuilder: windowControls.height > 0
              ? (_, height) => VenireTrafficLightsSpacer(height: height)
              : null,
          compactWidth: PtiloSidebarMetrics.collapsedWidth,
          expandedWidth: isTablet
              ? PtiloSidebarMetrics.expandedTabletWidth
              : PtiloSidebarMetrics.expandedDesktopWidth,
          materialTranslucent: _materialEnabled,
          materialOpacity: _materialOpacity,
          labelMode: _sidebarLabelMode,
          reduceMotion: reduceDockMotion,
          autoCompactDestinations: autoCompactNav,
          footerEstimatedHeight: footerEstimatedHeight,
          toggleKey: const ValueKey('ptilo_sidebar_toggle'),
          togglePlacement: VenireSidebarTogglePlacement.bottom,
          toggleCollapseLabel: t.ptilo.collapse,
          toggleExpandLabel: t.ptilo.expand,
          toggleTooltip: effectiveExpanded ? t.ptilo.collapse : t.ptilo.expand,
          showToggleLabelWhenExpanded: true,
          onToggle: (embedded && isTablet) ? null : onToggleSidebarExpand,
          onCustomize: onCustomizeNavigation,
          customizeLabel: t.ptilo.nav_action_customize,
          onSelected: (index) {
            final id = mainIds[index];
            final spec = specById[id];
            if (spec != null && spec.isAction) {
              onInvokeAction(id);
            } else {
              onSelectId(id);
            }
          },
          actions: actions,
          workspaceConfig: workspaceConfig,
          footerBuilder: (_, progress) => SidebarWorkspaceBubbles(
            controller: bubbleController,
            sidebarExpanded: progress >= 0.5,
            embedFloatingStrip: embedBubblesInSidebar,
            autoCompactNavEnabled: autoCompactNav,
            onToggleAutoCompactNav: onToggleAutoCompactNav,
            onSelectWorkspace: onSelectBubble,
            onDismissWorkspace: onDismissBubble,
            imageBuilder: bubbleImageBuilder,
          ),
        );
      },
    );

    final workspaceConfigValue = workspaceConfig;
    final showDesktopWorkspaceOrb =
        showWorkspaceDockEntry &&
        workspaceConfigValue != null &&
        workspaceConfigValue.workspaces.length >= 2;
    final panelBody = showDesktopWorkspaceOrb
        ? Stack(
            children: [
              Positioned.fill(child: body),
              Positioned(
                right: 16,
                bottom: 16,
                child: SafeArea(
                  top: false,
                  left: false,
                  child: VenireMobileWorkspaceDockButton(
                    config: workspaceConfigValue,
                  ),
                ),
              ),
            ],
          )
        : body;
    final Widget rightPane = Padding(
      padding: const EdgeInsets.only(right: 10, bottom: 10),
      child: Material(
        color: scheme.surface,
        borderRadius: BorderRadius.circular(24),
        clipBehavior: Clip.antiAlias,
        child: panelBody,
      ),
    );
    final content = Row(
      children: [
        sidebar,
        Expanded(
          child: fuseIntoSidebar
              ? Stack(
                  children: [
                    Positioned.fill(child: rightPane),
                    Positioned(
                      top: 0,
                      left: 0,
                      right: 0,
                      height: chromeTopInset,
                      child: VenireTitleBarDragArea(
                        doubleTapEnabled: false,
                        child: const SizedBox.expand(),
                      ),
                    ),
                  ],
                )
              : rightPane,
        ),
      ],
    );
    return Scaffold(
      resizeToAvoidBottomInset: false,
      backgroundColor: venireWindowMaterialSupported && _materialEnabled
          ? Colors.transparent
          : scheme.surfaceContainer,
      body: (chromeTopInset <= 0 || fuseIntoSidebar)
          ? content
          : Column(
              children: [
                VenireTrafficLightsSpacer(height: chromeTopInset),
                Expanded(child: content),
              ],
            ),
    );
  }

  VenireSidebarDestination _toDestination(
    VenireNavigationEntrySpec spec, {
    required Map<String, VenireNavigationLayers> resolvedLayers,
    required bool layeredIcons,
  }) => VenireSidebarDestination(
    id: spec.id,
    label: spec.label,
    icon: spec.icon,
    selectedIcon: spec.selectedIcon,
    glyph: spec.glyph,
    energyFamily: spec.energyFamily,
    layers: spec.isAction ? null : (resolvedLayers[spec.id] ?? spec.defaultLayers),
    layeredIcon: layeredIcons,
    tooltip: spec.effectiveTooltip,
    isAction: spec.isAction,
  );
}

class _StandalonePhoneBottomDockScaffold extends StatefulWidget {
  const _StandalonePhoneBottomDockScaffold({
    required this.activeId,
    required this.mobileIds,
    required this.specById,
    required this.layers,
    required this.layeredIcons,
    required this.reduceMotion,
    required this.style,
    required this.labelMode,
    required this.bottomDockVisible,
    required this.hideOnScroll,
    required this.showBottomDockBubble,
    required this.showWorkspaceDockEntry,
    required this.bubbleController,
    required this.onSelectBubble,
    required this.onSelectEntry,
    required this.body,
    this.bubbleImageBuilder,
    this.workspaceConfig,
  });

  final String? activeId;
  final List<String> mobileIds;
  final Map<String, VenireNavigationEntrySpec> specById;
  final Map<String, VenireNavigationLayers> layers;
  final bool layeredIcons;
  final bool reduceMotion;
  final VenireDockStyle style;
  final VenireDockLabelMode labelMode;
  final bool bottomDockVisible;
  final bool hideOnScroll;
  final bool showBottomDockBubble;
  final bool showWorkspaceDockEntry;
  final WorkspaceBubbleController bubbleController;
  final BubbleAvatarImageBuilder? bubbleImageBuilder;
  final ValueChanged<String> onSelectBubble;
  final ValueChanged<String> onSelectEntry;
  final VenireSidebarWorkspaceConfig? workspaceConfig;
  final Widget body;

  @override
  State<_StandalonePhoneBottomDockScaffold> createState() =>
      _StandalonePhoneBottomDockScaffoldState();
}

class _StandalonePhoneBottomDockScaffoldState
    extends State<_StandalonePhoneBottomDockScaffold> {
  final PtiloBottomDockSuppressionController _dockSuppression =
      PtiloBottomDockSuppressionController();
  bool _scrollHidden = false;

  @override
  void dispose() {
    _dockSuppression.dispose();
    super.dispose();
  }

  @override
  void didUpdateWidget(covariant _StandalonePhoneBottomDockScaffold oldWidget) {
    super.didUpdateWidget(oldWidget);
    if (oldWidget.activeId != widget.activeId || !widget.bottomDockVisible) {
      _scrollHidden = false;
    }
  }

  bool _onScrollUpdate(ScrollUpdateNotification notification) {
    if (!widget.hideOnScroll ||
        !widget.bottomDockVisible ||
        _dockSuppression.isSuppressed) {
      return false;
    }
    if (notification.metrics.axis != Axis.vertical) return false;
    final delta = notification.scrollDelta ?? 0.0;
    if (notification.metrics.pixels <= 0 && _scrollHidden) {
      setState(() => _scrollHidden = false);
    } else if (delta > 10 && !_scrollHidden) {
      setState(() => _scrollHidden = true);
    } else if (delta < -10 && _scrollHidden) {
      setState(() => _scrollHidden = false);
    }
    return false;
  }

  @override
  Widget build(BuildContext context) {
    final mq = MediaQuery.of(context);
    final keyboardOpen = mq.viewInsets.bottom > 0;
    final selected = widget.activeId == null
        ? -1
        : widget.mobileIds.indexOf(widget.activeId!);
    final showSpaceOrb =
        widget.showWorkspaceDockEntry &&
        widget.workspaceConfig != null &&
        widget.workspaceConfig!.workspaces.length >= 2;
    final isDocked = widget.style == VenireDockStyle.expressiveDocked;
    final dockHeight = isDocked ? 72.0 : 74.0;
    final chromeTopInset = VenireWindowChromeScope.topInsetOf(context);

    final stack = ListenableBuilder(
      listenable: _dockSuppression,
      child: widget.body,
      builder: (context, bodyChild) {
        final effectiveVisible =
            !keyboardOpen &&
            widget.bottomDockVisible &&
            !_dockSuppression.isSuppressed &&
            widget.mobileIds.isNotEmpty &&
            (!widget.hideOnScroll || !_scrollHidden);
        final effectiveBottomPadding = effectiveVisible
            ? math.max(mq.padding.bottom, mq.viewPadding.bottom + dockHeight)
            : mq.padding.bottom;
        return Stack(
          children: [
            Positioned.fill(
              child: MediaQuery(
                data: mq.copyWith(
                  padding: mq.padding.copyWith(bottom: effectiveBottomPadding),
                ),
                child: SafeArea(
                  top: chromeTopInset <= 0,
                  bottom: false,
                  child: PtiloBottomDockSuppressionScope(
                    controller: _dockSuppression,
                    child: NotificationListener<ScrollUpdateNotification>(
                      onNotification: _onScrollUpdate,
                      child: bodyChild!,
                    ),
                  ),
                ),
              ),
            ),
            Positioned(
              left: 0,
              right: 0,
              bottom: 0,
              child: VenireFloatingNavigation(
                reduceMotion: widget.reduceMotion,
                visible: effectiveVisible,
                selectedIndex: selected < 0 ? null : selected,
                style: widget.style,
                labelMode: widget.labelMode,
                hub: showSpaceOrb
                    ? VenireMobileWorkspaceDockButton(
                        config: widget.workspaceConfig!,
                        compact: isDocked,
                      )
                    : null,
                hubAnchor: isDocked
                    ? VenireDockAnchor.bottomEnd
                    : VenireDockAnchor.floatingBeside,
                onDestinationSelected: (index) =>
                    widget.onSelectEntry(widget.mobileIds[index]),
                destinations: [
                  for (final id in widget.mobileIds)
                    () {
                      final spec = widget.specById[id]!;
                      return VenireFloatingDestination(
                        energyFamily: spec.energyFamily,
                        layers: spec.isAction
                            ? null
                            : (widget.layers[id] ?? spec.defaultLayers),
                        layeredIcon: widget.layeredIcons,
                        label: spec.label,
                        glyph: spec.glyph,
                        icon: spec.icon,
                        selectedIcon: spec.selectedIcon,
                      );
                    }(),
                ],
              ),
            ),
            if (effectiveVisible && widget.showBottomDockBubble)
              Positioned(
                right: 12,
                bottom: showSpaceOrb ? 84 : 18,
                child: SafeArea(
                  top: false,
                  child: BottomBarWorkspaceChip(
                    controller: widget.bubbleController,
                    onSelectWorkspace: widget.onSelectBubble,
                    imageBuilder: widget.bubbleImageBuilder,
                  ),
                ),
              ),
          ],
        );
      },
    );

    return Scaffold(
      resizeToAvoidBottomInset: false,
      body: chromeTopInset <= 0
          ? stack
          : Column(
              children: [
                VenireTrafficLightsSpacer(height: chromeTopInset),
                Expanded(child: stack),
              ],
            ),
    );
  }
}
