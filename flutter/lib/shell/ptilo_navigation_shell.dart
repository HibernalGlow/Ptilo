import 'ptilo_site_strings.dart';

import 'package:flutter/material.dart';
import 'package:ptilo_flutter/i18n/strings.g.dart';
import 'package:venire_design_system/venire_design_system.dart';
import 'package:venire_shell_ui/venire_shell_ui.dart';
import 'package:venire_window_chrome/venire_window_chrome.dart';
import 'package:venire_workspace_bubbles/venire_workspace_bubbles.dart';

import 'package:ptilo_flutter/features/dialogs/ptilo_dock_customization_dialog.dart';
import 'package:ptilo_flutter/features/settings/ptilo_settings_store.dart';
import 'package:ptilo_flutter/core/ptilo_vector_icons.dart';
import 'package:ptilo_flutter/shell/ptilo_bottom_dock_suppression.dart';
import 'package:ptilo_flutter/shell/ptilo_site_archetype.dart';
import 'package:ptilo_flutter/shell/ptilo_workspace_switcher_state.dart';

part 'ptilo_floating_bottom_dock.dart';

/// 1:1 对齐 Ptilo `SidebarMetrics` 几何常量，并兼容第 3 种 Fushi Expressive 侧栏。
abstract final class PtiloSidebarMetrics {
  static const double edge = 16.0;
  static const double collapsedWidth = 64.0;
  static const double expandedTabletWidth = 200.0;
  static const double expandedDesktopWidth = 220.0;
  static const double iconTarget = 48.0;
  static const double cornerRadius = 24.0;
  static const double elevation = 2.0;

  static double width({required bool expanded, required bool isTablet}) =>
      expanded
      ? (isTablet ? expandedTabletWidth : expandedDesktopWidth)
      : collapsedWidth;

  static double contentInset({
    required bool expanded,
    required bool isTablet,
  }) => edge + width(expanded: expanded, isTablet: isTablet) + 8.0;
}

/// 1:1 对齐原版 `PtiloNavigationDock.kt` 的全部 Tab 与原生 XML 矢量图标。
enum PtiloTab {
  recommend('推荐', PtiloVectorIconData.recommend),
  discover('发现', PtiloVectorIconData.gridView),
  ranking(
    '榜单',
    PtiloVectorIconData.leaderboard,
    PtiloVectorIconData.leaderboardFilled,
  ),
  following('动态', PtiloVectorIconData.viewDay),
  search('搜索', PtiloVectorIconData.search),
  library('收藏', PtiloVectorIconData.favorite),
  keep('留存', PtiloVectorIconData.localKeep),
  watchLater('收件', PtiloVectorIconData.watchLater),
  quickReview('回顾', PtiloVectorIconData.play),
  stats(
    '数据',
    PtiloVectorIconData.monitoring,
    PtiloVectorIconData.monitoringFilled,
  ),
  me('我的', PtiloVectorIconData.person, PtiloVectorIconData.personFilled),
  downloads('下载', PtiloVectorIconData.download),
  settings(
    '设置',
    PtiloVectorIconData.settings,
    PtiloVectorIconData.settingsFilled,
  ),
  browser('浏览器', PtiloVectorIconData.browser);

  const PtiloTab(this.label, this.icon, [PtiloVectorIconData? selectedIcon])
    : selectedIcon = selectedIcon ?? icon;

  final String label;
  final PtiloVectorIconData icon;
  final PtiloVectorIconData selectedIcon;

  /// 对应的共享 FlClash Glyph（原生支持未选中描边 / 选中填充双态）。
  Glyph get glyph => icon.glyph!;

  /// 本地化标签（运行时解析，供 UI 显示；enum 常量本身不能是翻译）。
  String get labelT => switch (this) {
    PtiloTab.recommend => t.ptilo.tab_recommend,
    PtiloTab.discover => t.ptilo.tab_discover,
    PtiloTab.ranking => t.ptilo.tab_ranking,
    PtiloTab.following => t.ptilo.tab_following,
    PtiloTab.search => t.ptilo.tab_search,
    PtiloTab.library => t.ptilo.tab_library,
    PtiloTab.keep => t.ptilo.local_keep,
    PtiloTab.watchLater => t.ptilo.watch_later,
    PtiloTab.quickReview => t.ptilo.tab_review,
    PtiloTab.stats => t.ptilo.tab_data,
    PtiloTab.me => t.ptilo.tab_me,
    PtiloTab.downloads => t.ptilo.tab_downloads,
    PtiloTab.settings => t.ptilo.tab_settings,
    PtiloTab.browser => t.ptilo.tab_browser,
  };

  bool get isPrimaryIsland =>
      this == recommend ||
      this == discover ||
      this == ranking ||
      this == following ||
      this == search ||
      this == library;

  bool get isBrowseGroup =>
      this == recommend ||
      this == discover ||
      this == ranking ||
      this == search;

  bool get isLibraryGroup =>
      this == following ||
      this == library ||
      this == keep ||
      this == watchLater ||
      this == quickReview ||
      this == stats ||
      this == me;

  bool get isUtilityGroup =>
      this == downloads || this == settings || this == browser;

  /// EnergyUI 主题下各功能区默认认领的多色能量家族（同应用内按功能语义多色共存）。
  VenireEnergyAccentFamily get energyFamily => switch (this) {
    PtiloTab.recommend => VenireEnergyAccentFamily.blue,
    PtiloTab.discover => VenireEnergyAccentFamily.red,
    PtiloTab.ranking => VenireEnergyAccentFamily.yellow,
    PtiloTab.following => VenireEnergyAccentFamily.cyan,
    PtiloTab.search => VenireEnergyAccentFamily.yellow,
    PtiloTab.library => VenireEnergyAccentFamily.violet,
    PtiloTab.keep => VenireEnergyAccentFamily.green,
    PtiloTab.watchLater => VenireEnergyAccentFamily.yellow,
    PtiloTab.quickReview => VenireEnergyAccentFamily.red,
    PtiloTab.stats => VenireEnergyAccentFamily.cyan,
    PtiloTab.me => VenireEnergyAccentFamily.violet,
    PtiloTab.downloads => VenireEnergyAccentFamily.green,
    PtiloTab.settings => VenireEnergyAccentFamily.blue,
    PtiloTab.browser => VenireEnergyAccentFamily.cyan,
  };

  /// Stable silhouettes, shared by the live navigation and its editor.
  VenireNavigationLayers get defaultLayers => _tabLayers[this]!;
}

final _tabLayers = {
  for (final tab in PtiloTab.values) tab: switch (tab) {
    PtiloTab.recommend => const VenireNavigationLayers(
      M3EShapeKind.square, M3EShapeKind.circle),
    PtiloTab.discover => const VenireNavigationLayers(
      M3EShapeKind.clover4Leaf, M3EShapeKind.cookie6Sided),
    PtiloTab.search => const VenireNavigationLayers(
      M3EShapeKind.diamond, M3EShapeKind.circle),
    PtiloTab.following => const VenireNavigationLayers(
      M3EShapeKind.arch, M3EShapeKind.flower),
    PtiloTab.me => const VenireNavigationLayers(
      M3EShapeKind.softBurst, M3EShapeKind.circle),
    _ => VenireNavigationLayers.forId(tab.name),
  },
};

/// 1:1 对齐原版 `DockStyle`（`core/domain/.../Models.kt`）。
///
/// 注意：`navigation.dockStyle` 键在 schema 里声明为 `DockStyle`，
/// 历史上却被写入 [PtiloSidebarStyle] 值 —— 语义错位。
/// 现在拆成两个键：`navigation.dock.style` 存本枚举，
/// `navigation.sidebar.style` 存 [PtiloSidebarStyle]。
enum PtiloDockStyle {
  floatingBottom('FLOATING_BOTTOM'),
  dockedBottom('DOCKED_BOTTOM'),
  sideRail('SIDE_RAIL');

  const PtiloDockStyle(this.storageValue);

  /// 原版 `DockStyle` 枚举名（写入 `navigation.dock.style`）。
  final String storageValue;

  static PtiloDockStyle fromStorage(String raw) => values.firstWhere(
    (s) => s.storageValue == raw || s.name == raw,
    orElse: () => PtiloDockStyle.floatingBottom,
  );

  /// 映射到共享底栏风格（`SIDE_RAIL` 在手机端按原版降级为悬浮胶囊）。
  VenireDockStyle toVenireStyle({required bool isPhone}) => switch (this) {
    PtiloDockStyle.floatingBottom => VenireDockStyle.expressiveFloating,
    PtiloDockStyle.dockedBottom => VenireDockStyle.expressiveDocked,
    PtiloDockStyle.sideRail =>
      isPhone
          ? VenireDockStyle.expressiveFloating
          : VenireDockStyle.expressiveFloating,
  };
}

/// 从 [PtiloSettingsStore] 解析出的侧栏 / Dock 单源配置快照。
@immutable
final class PtiloDockConfig {
  const PtiloDockConfig({
    required this.visibleTabs,
    required this.hasCustomOrder,
    required this.sidebarExpanded,
    required this.labelDisplayMode,
    this.dockStyle = PtiloDockStyle.floatingBottom,
    this.mainEntryIds = const [],
    this.desktopActionIds = kDefaultPtiloDesktopActionIds,
    this.mobileVisibleTabs = const [],
    this.layers = const {},
    this.layeredIcons = false,
  });

  final List<PtiloTab> visibleTabs;
  final bool hasCustomOrder;
  final bool sidebarExpanded;
  final String labelDisplayMode;

  /// 底栏风格（原版 `DockStyle`）。
  final PtiloDockStyle dockStyle;

  final List<String> mainEntryIds;
  final List<String> desktopActionIds;
  final List<PtiloTab> mobileVisibleTabs;
  final Map<String, VenireNavigationLayers> layers;
  final bool layeredIcons;

  factory PtiloDockConfig.fromSettings(
    PtiloSettingsStore store, {
    PtiloWorkspaceDef? workspace,
    bool fallbackExpanded = true,
  }) {
    final allowedTabs = allowedPtiloTabsForWorkspace(workspace);
    final ordered = resolvePtiloDockTabOrder(store, workspace: workspace);
    var hasCustomOrder = false;
    for (var i = 0; i < allowedTabs.length && i < ordered.length; i++) {
      if (ordered[i] != allowedTabs[i]) {
        hasCustomOrder = true;
        break;
      }
    }

    final visibleTabs = resolvePtiloDockVisibleTabs(
      store,
      workspace: workspace,
    );
    final legacyRaw = store.stringValue('navigation.dockStyle', '');
    // 底栏风格读新键；旧键若存的是 DockStyle 值则作为迁移回退。
    final dockRaw = store.hasKey('navigation.dock.style')
        ? store.stringValue('navigation.dock.style', '')
        : (PtiloDockStyle.values.any((s) => s.storageValue == legacyRaw)
              ? legacyRaw
              : '');
    final expanded = store.hasKey('navigation.sidebarExpanded')
        ? store.boolValue('navigation.sidebarExpanded', fallbackExpanded)
        : fallbackExpanded;
    final rawDockLabelMode = store.stringValue('navigation.dockLabelMode', '');
    final labelMode = switch (rawDockLabelMode) {
      'ALWAYS' => 'always',
      'SELECTED_ONLY' => 'selected',
      'ICON_ONLY' => 'none',
      _ => store.stringValue('navigation.labelDisplayMode', 'always'),
    };
    final mainEntryIds = resolvePtiloDesktopMainEntryIds(
      store,
      workspace: workspace,
    );
    final desktopActionIds = resolvePtiloDesktopActionIds(
      store,
      workspace: workspace,
    );
    final mobileVisibleTabs = resolvePtiloMobileVisibleTabs(
      store,
      workspace: workspace,
    );

    return PtiloDockConfig(
      layers: resolvePtiloNavigationLayers(store, workspace: workspace),
      layeredIcons: store.boolValue('navigation.layeredIcons', false),
      visibleTabs: visibleTabs,
      hasCustomOrder: hasCustomOrder,
      sidebarExpanded: expanded,
      labelDisplayMode: labelMode,
      dockStyle: PtiloDockStyle.fromStorage(dockRaw),
      mainEntryIds: mainEntryIds,
      desktopActionIds: desktopActionIds,
      mobileVisibleTabs: mobileVisibleTabs,
    );
  }
}

/// 参考原版 Ptilo 判定移动端底栏是否应当显示：
/// - 详情页、聚焦工作区气泡、快捷中枢遮罩、气泡栏展开时自动隐藏；
/// - 设置页以及未放入底栏的二级页面（如下载、快速回顾、统计、未固定到 Dock 的搜索等）自动隐藏。
bool shouldShowPtiloBottomDock({
  required PtiloTab activeTab,
  required List<PtiloTab> bottomDockTabs,
  required bool hasModalDetail,
  required bool isWorkspaceFocused,
  required bool isQuickHubOpen,
  required bool hideForExpandedBubbles,
}) {
  if (hasModalDetail ||
      isWorkspaceFocused ||
      isQuickHubOpen ||
      hideForExpandedBubbles) {
    return false;
  }
  if (activeTab == PtiloTab.settings) {
    return false;
  }
  return bottomDockTabs.contains(activeTab);
}

/// Ptilo 导航外壳：桌面/平板直接使用共享库 [VenireSidebar]（融合 Rossi 自定义侧栏与
/// FlClash `prism_ui` 侧栏），移动端使用共享 [VenireFloatingNavigation]。
class PtiloNavigationShell extends StatelessWidget {
  const PtiloNavigationShell({
    super.key,
    required this.activeTab,
    required this.sidebarExpanded,
    required this.bubbleController,
    this.settingsStore,
    required this.onTabSelect,
    required this.onToggleSidebarExpand,
    required this.onCustomizeNavigation,
    required this.onSelectBubble,
    required this.onDismissBubble,
    required this.body,
    this.visibleTabs = PtiloTab.values,
    this.hasCustomTabOrder = false,
    this.labelDisplayMode = 'auto',
    this.embedded = false,
    this.reduceDockMotion = false,
    this.mainEntryIds,
    this.bottomActionIds,
    this.mobileVisibleTabs,
    this.layers = const {},
    this.layeredIcons = false,
    this.onInvokeAction,
    this.dockStyle = PtiloDockStyle.floatingBottom,
    this.bottomDockVisible = true,
    this.hideBottomDockOnScroll = false,
    this.showBottomDockBubble = false,
    this.useTactileDockCluster = false,
    this.showWorkspaceDockEntry = false,
    this.embedBubblesInSidebar = false,
    this.sidebarMaterialEnabled = false,
    this.sidebarMaterialOpacity = 0.5,
    this.autoCompactNav = false,
    this.onToggleAutoCompactNav,
    this.bubbleImageBuilder,
    this.brandLabel,
    this.brandWrapper,
    this.workspaceConfig,
    this.activeArchetype = PtiloSiteArchetype.pixiv,
  });

  final PtiloTab activeTab;
  final bool sidebarExpanded;
  final WorkspaceBubbleController bubbleController;
  final PtiloSettingsStore? settingsStore;
  final ValueChanged<PtiloTab> onTabSelect;
  final VoidCallback onToggleSidebarExpand;
  final VoidCallback onCustomizeNavigation;
  final ValueChanged<String> onSelectBubble;
  final ValueChanged<String> onDismissBubble;
  final Widget body;
  final List<PtiloTab> visibleTabs;
  final bool hasCustomTabOrder;
  final String labelDisplayMode;
  final bool embedded;
  final bool reduceDockMotion;
  final List<String>? mainEntryIds;
  final List<String>? bottomActionIds;
  final List<PtiloTab>? mobileVisibleTabs;
  final Map<String, VenireNavigationLayers> layers;
  final bool layeredIcons;
  final ValueChanged<String>? onInvokeAction;

  /// 底栏风格（原版 `DockStyle`）。
  final PtiloDockStyle dockStyle;

  /// 移动端底栏是否显示（详情页、设置页、聚焦工作区等场景下自动置为 false）。
  final bool bottomDockVisible;

  /// 是否随列表向下滚动自动收起底栏（对应 `navigation.bottomBarHideOnScroll`）。
  final bool hideBottomDockOnScroll;

  /// 手机端气泡配置为 `IN_BOTTOM_DOCK` 时在底栏旁嵌入紧凑气泡芯片。
  final bool showBottomDockBubble;

  /// 是否在手机端底栏气泡位启用新版 [VenireTactileDockCluster]（默认关闭以保留老版）。
  final bool useTactileDockCluster;

  /// 是否在底栏右侧（桌面端为右下角）显示工作空间切换入口。
  /// 默认关闭：左上角标题标签已能打开同一切换器，避免重复入口。
  final bool showWorkspaceDockEntry;

  /// 桌面/平板端是否将完整竖排气泡切页条与窗口动作组直接嵌入左侧导航栏。
  final bool embedBubblesInSidebar;

  final bool sidebarMaterialEnabled;

  /// 侧栏主题表面覆盖在系统材质上的不透明度。
  final double sidebarMaterialOpacity;

  /// 空间不足时是否自动将侧栏顶部竖排导航项压缩为横排 2 排图标网格。
  final bool autoCompactNav;

  /// 侧栏气泡标题栏快捷切换自动横排网格的回调。
  final VoidCallback? onToggleAutoCompactNav;

  /// 侧栏与底栏气泡头像真实图片构建器。
  final BubbleAvatarImageBuilder? bubbleImageBuilder;

  /// 顶部品牌名称（切换工作空间时实时显示当前 Workspace 名称，默认 `Ptilo`）。
  final String? brandLabel;

  /// 可选包装顶部品牌区域（用于挂载 CMP Arc 风格 `PtiloWorkspaceSwitcherAnchor`）。
  final Widget Function(BuildContext context, Widget brand)? brandWrapper;

  /// 融合 Rossi 侧栏组件与 CMP 工作空间能力的原生配置（传入后接管侧栏头部切换器与快捷空间条）。
  final VenireSidebarWorkspaceConfig? workspaceConfig;

  /// 当前站点所属的信息架构原型（用于「上站下库」分组与原型语义标签）。
  final PtiloSiteArchetype activeArchetype;

  VenireSidebarLabelMode get _labelMode => switch (labelDisplayMode) {
    'none' => VenireSidebarLabelMode.none,
    'selected' => VenireSidebarLabelMode.selected,
    _ => VenireSidebarLabelMode.always,
  };

  bool get _materialEnabled =>
      settingsStore?.boolValue(
        'appearance.sidebarMaterial',
        sidebarMaterialEnabled,
      ) ??
      sidebarMaterialEnabled;

  double get _materialOpacity {
    final store = settingsStore;
    if (store == null) return sidebarMaterialOpacity;
    return store.intValue('appearance.sidebarMaterialOpacity', 50).clamp(0, 100) /
        100;
  }

  /// 底栏标签模式（原版 `DockLabelMode`）。
  VenireDockLabelMode get _dockLabelMode => switch (labelDisplayMode) {
    'none' => VenireDockLabelMode.iconOnly,
    'selected' => VenireDockLabelMode.selectedOnly,
    _ => VenireDockLabelMode.always,
  };

  @override
  Widget build(BuildContext context) {
    Widget buildNavigation() => VenireNavigationLayerBuilder(
      activeId: activeTab.name,
      workspaceId: workspaceConfig?.activeWorkspaceId,
      layers: layers,
      builder: _buildNavigation,
    );

    final store = settingsStore;
    final Widget nav = store == null
        ? buildNavigation()
        : _PtiloSidebarMaterialListener(
            store: store,
            fallbackEnabled: sidebarMaterialEnabled,
            builder: (_) => buildNavigation(),
          );
    return VenireDesktopFeelScope(child: nav);
  }

  Widget _buildNavigation(BuildContext context, Map<String, VenireNavigationLayers> resolvedLayers) {
    final width = VenireViewportScope.widthOf(context);
    final isPhone = VenireViewportScope.isCompactOf(context);
    final isTablet = !isPhone && width < 1024;
    final effectiveExpanded = (embedded && isTablet) ? false : sidebarExpanded;

    if (isPhone) {
      return _PhoneBottomDockScaffold(
        layers: resolvedLayers,
        layeredIcons: layeredIcons,
        activeTab: activeTab,
        visibleTabs: mobileVisibleTabs ?? visibleTabs,
        hasCustomTabOrder: mobileVisibleTabs != null || hasCustomTabOrder,
        reduceMotion: reduceDockMotion,
        style: dockStyle.toVenireStyle(isPhone: true),
        labelMode: _dockLabelMode,
        bottomDockVisible: bottomDockVisible,
        hideOnScroll: hideBottomDockOnScroll,
        showBottomDockBubble: showBottomDockBubble,
        useTactileDockCluster:
            settingsStore?.boolValue(
              'navigation.tactileDockCluster',
              useTactileDockCluster,
            ) ??
            useTactileDockCluster,
        showWorkspaceDockEntry: showWorkspaceDockEntry,
        bubbleController: bubbleController,
        bubbleImageBuilder: bubbleImageBuilder,
        onSelectBubble: onSelectBubble,
        onDismissBubble: onDismissBubble,
        onTabSelect: onTabSelect,
        activeArchetype: activeArchetype,
        workspaceConfig: workspaceConfig,
        body: body,
      );
    }

    // 唯一形态：Rossi 自定义侧栏（单栏 + 圆角内容面板），不再提供形态切换。
    final scheme = Theme.of(context).colorScheme;
    final chrome = VenireWindowChromeScope.maybeOf(context);
    final chromeTopInset = chrome?.topInset ?? 0;
    final contentUnderTitleBar = chrome?.contentUnderTitleBar ?? false;
    final trafficLightsArea = chrome?.trafficLightsArea ?? Size.zero;
    // 参考 FlClash：
    // - 内嵌标题栏（fused）：内容顶到窗口最上方，侧栏通过 `windowControls` 自行
    //   为红绿灯让位并补回顶部拖拽区，右侧内容区顶部也叠加透传拖拽条；
    // - 透明标题栏（transparent）：顶部保留一整行无底色的拖拽条，侧栏与内容区
    //   统一落在其下方；
    // - 原生标题栏（native）：不做任何让位。
    final fuseIntoSidebar = chromeTopInset > 0 && contentUnderTitleBar;

    final sidebar = _buildSharedSidebar(
      context,
      resolvedLayers: resolvedLayers,
      isTablet: isTablet,
      effectiveExpanded: effectiveExpanded,
      windowControls: fuseIntoSidebar ? trafficLightsArea : Size.zero,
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
    final useMaterial = venireWindowMaterialSupported && _materialEnabled;
    final shellMaterialTint = scheme.surfaceContainer.withValues(
      alpha: _materialOpacity.clamp(0.0, 1.0).toDouble(),
    );
    final isDark = scheme.brightness == Brightness.dark;
    final topRimColor = isDark
        ? Colors.white.withValues(alpha: 0.12)
        : Colors.black.withValues(alpha: 0.08);
    final Widget rightPane = useMaterial
        ? DecoratedBox(
            position: DecorationPosition.foreground,
            decoration: BoxDecoration(
              border: Border(
                top: BorderSide(color: topRimColor, width: 0.5),
              ),
            ),
            child: Material(
              color: scheme.surface,
              borderRadius: BorderRadius.zero,
              clipBehavior: Clip.antiAlias,
              child: panelBody,
            ),
          )
        : Padding(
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
                    // 内嵌标题栏下允许从内容面板最顶部边缘拖拽窗口，同时关闭双击
                    // 识别器以避免给顶栏按钮单击引入延迟。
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
    final Widget topSpacer = VenireTrafficLightsSpacer(height: chromeTopInset);
    return Scaffold(
      resizeToAvoidBottomInset: false,
      backgroundColor: useMaterial
          ? Colors.transparent
          : scheme.surfaceContainer,
      body: (chromeTopInset <= 0 || fuseIntoSidebar)
          ? content
          : Column(
              children: [
                // 透明标题栏的独立顶栏拖拽区：红绿灯落在其左侧，双击遵循系统偏好。
                if (useMaterial)
                  ColoredBox(color: shellMaterialTint, child: topSpacer)
                else
                  topSpacer,
                Expanded(child: content),
              ],
            ),
    );
  }

  Widget _buildSharedSidebar(
    BuildContext context, {
    required Map<String, VenireNavigationLayers> resolvedLayers,
    required bool isTablet,
    required bool effectiveExpanded,
    Size windowControls = Size.zero,
  }) {
    final specs = buildPtiloNavigationEntrySpecs();
    final specById = {for (final spec in specs) spec.id: spec};
    final tabByName = {for (final tab in PtiloTab.values) tab.name: tab};

    final fallbackTabs = visibleTabs.isNotEmpty ? visibleTabs : PtiloTab.values;
    final resolvedMainIds = (mainEntryIds != null && mainEntryIds!.isNotEmpty)
        ? [
            for (final id in mainEntryIds!)
              if (specById.containsKey(id)) id,
          ]
        : [for (final tab in fallbackTabs) tab.name];

    final hasMovedActionInMain = resolvedMainIds.any(
      (id) => specById[id]?.isAction ?? false,
    );
    final showSemanticGroups = !hasCustomTabOrder && !hasMovedActionInMain;

    String? resolveGroupFor(String id) {
      final spec = specById[id]!;
      if (activeArchetype == PtiloSiteArchetype.pixiv) return spec.group;
      final tab = tabByName[id];
      if (tab == null) return spec.group;
      if (activeArchetype.isSiteBrowseTab(tab) || tab == PtiloTab.recommend) {
        final siteTitle = (brandLabel != null && brandLabel!.trim().isNotEmpty)
            ? brandLabel!.trim()
            : activeArchetype.shortBadge;
        return '$siteTitle · 浏览';
      }
      if (tab.isLibraryGroup) return t.ptilo.personal_assets;
      return t.ptilo.tools;
    }

    // 默认顺序下各组入口交错（探索/个人资产交替），共享侧栏按「组变化即插标题」
    // 会重复插组标题；显示时按组首次出现顺序稳定聚合，存储顺序不变。
    final List<String> displayIds;
    if (showSemanticGroups) {
      final buckets = <String?, List<String>>{};
      for (final id in resolvedMainIds) {
        (buckets[resolveGroupFor(id)] ??= <String>[]).add(id);
      }
      displayIds = [for (final ids in buckets.values) ...ids];
    } else {
      displayIds = resolvedMainIds;
    }

    final destinations = [
      for (final id in displayIds)
        _toDestination(
          context,
          specById[id]!,
          resolvedLayers: resolvedLayers,
          tab: tabByName[id],
          resolvedGroup: resolveGroupFor(id),
          showGroup: showSemanticGroups,
        ),
    ];

    final resolvedBottomIds = [
      for (final id in (bottomActionIds ?? const <String>[]))
        if (!resolvedMainIds.contains(id) && specById[id]?.isAction == true) id,
    ];
    final actions = [
      for (final id in resolvedBottomIds)
        VenireSidebarAction(
          id: id,
          label: specById[id]!.label,
          icon: specById[id]!.icon,
          tooltip: specById[id]!.effectiveTooltip,
          onTap: () => onInvokeAction?.call(id),
        ),
    ];

    final selectedIndex = displayIds.indexOf(activeTab.name);

    return ListenableBuilder(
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
          labelMode: _labelMode,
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
          // Rossi：底部「定制」行打开自定义弹窗。
          onCustomize: onCustomizeNavigation,
          customizeLabel: t.ptilo.nav_action_customize,
          onSelected: (index) {
            final id = displayIds[index];
            final tab = tabByName[id];
            if (tab != null) {
              onTabSelect(tab);
            } else {
              onInvokeAction?.call(id);
            }
          },
          actions: actions,
          workspaceConfig: workspaceConfig,
          headerBuilder: (ctx, progress) {
            final brand = _PtiloSidebarBrand(
              progress: progress,
              isTablet: isTablet,
              expandedWidth: isTablet
                  ? PtiloSidebarMetrics.expandedTabletWidth
                  : PtiloSidebarMetrics.expandedDesktopWidth,
              label: brandLabel ?? 'Ptilo',
            );
            return brandWrapper?.call(ctx, brand) ?? brand;
          },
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
  }

  VenireSidebarDestination _toDestination(
    BuildContext context,
    VenireNavigationEntrySpec spec, {
    required Map<String, VenireNavigationLayers> resolvedLayers,
    PtiloTab? tab,
    String? resolvedGroup,
    required bool showGroup,
  }) {
    final displayLabel =
        tab == PtiloTab.recommend && activeArchetype != PtiloSiteArchetype.pixiv
        ? siteStrings(context).home
        : tab != null
        ? activeArchetype.tabLabel(tab)
        : spec.label;
    return VenireSidebarDestination(
      id: spec.id,
      label: displayLabel,
      icon: spec.icon,
      selectedIcon: spec.selectedIcon,
      glyph: spec.glyph,
      energyFamily: tab?.energyFamily,
      layers: tab == null ? null : resolvedLayers[tab.name] ?? tab.defaultLayers,
      layeredIcon: layeredIcons,
      group: showGroup ? (resolvedGroup ?? spec.group) : null,
      tooltip: displayLabel,
      isAction: spec.isAction,
    );
  }
}

class _PtiloSidebarBrand extends StatelessWidget {
  const _PtiloSidebarBrand({
    required this.progress,
    required this.isTablet,
    required this.expandedWidth,
    this.label = 'Ptilo',
  });

  final double progress;
  final bool isTablet;
  final double expandedWidth;
  final String label;

  @override
  Widget build(BuildContext context) {
    final scheme = Theme.of(context).colorScheme;
    final logoSize = isTablet ? 30.0 : 32.0;
    final leftInset = (PtiloSidebarMetrics.collapsedWidth - logoSize) / 2;
    final labelOpacity = ((progress - 0.4) / 0.6).clamp(0.0, 1.0);

    return Padding(
      padding: const EdgeInsets.only(top: 10, bottom: 6),
      child: SizedBox(
        height: logoSize + 4,
        child: ClipRect(
          child: OverflowBox(
            alignment: AlignmentDirectional.centerStart,
            minWidth: expandedWidth,
            maxWidth: expandedWidth,
            child: Padding(
              padding: EdgeInsetsDirectional.only(start: leftInset, end: 12),
              child: Row(
                children: [
                  PtiloBrandLogo(size: logoSize),
                  const SizedBox(width: 10),
                  Expanded(
                    child: labelOpacity <= 0
                        ? const SizedBox.shrink()
                        : Text(
                            label,
                            maxLines: 1,
                            overflow: TextOverflow.fade,
                            softWrap: false,
                            style: Theme.of(context).textTheme.titleLarge
                                ?.copyWith(
                                  color: scheme.primary.withValues(
                                    alpha: scheme.primary.a * labelOpacity,
                                  ),
                                  fontWeight: FontWeight.w800,
                                ),
                          ),
                  ),
                ],
              ),
            ),
          ),
        ),
      ),
    );
  }
}

/// 仅在 `appearance.sidebarMaterial` 或 `appearance.sidebarMaterialOpacity`
/// 实际变化时触发导航壳重建，避免其他设置写入波及整个导航与内容容器。
class _PtiloSidebarMaterialListener extends StatefulWidget {
  const _PtiloSidebarMaterialListener({
    required this.store,
    required this.fallbackEnabled,
    required this.builder,
  });

  final PtiloSettingsStore store;
  final bool fallbackEnabled;
  final WidgetBuilder builder;

  @override
  State<_PtiloSidebarMaterialListener> createState() =>
      _PtiloSidebarMaterialListenerState();
}

class _PtiloSidebarMaterialListenerState
    extends State<_PtiloSidebarMaterialListener> {
  late bool _enabled;
  late int _opacity;

  bool _readEnabled(PtiloSettingsStore store) =>
      store.boolValue('appearance.sidebarMaterial', widget.fallbackEnabled);

  int _readOpacity(PtiloSettingsStore store) =>
      store.intValue('appearance.sidebarMaterialOpacity', 50).clamp(0, 100);

  @override
  void initState() {
    super.initState();
    _enabled = _readEnabled(widget.store);
    _opacity = _readOpacity(widget.store);
    widget.store.addListener(_handleChange);
  }

  @override
  void didUpdateWidget(covariant _PtiloSidebarMaterialListener oldWidget) {
    super.didUpdateWidget(oldWidget);
    if (!identical(oldWidget.store, widget.store)) {
      oldWidget.store.removeListener(_handleChange);
      widget.store.addListener(_handleChange);
    }
    _enabled = _readEnabled(widget.store);
    _opacity = _readOpacity(widget.store);
  }

  @override
  void dispose() {
    widget.store.removeListener(_handleChange);
    super.dispose();
  }

  void _handleChange() {
    final nextEnabled = _readEnabled(widget.store);
    final nextOpacity = _readOpacity(widget.store);
    if ((nextEnabled != _enabled || nextOpacity != _opacity) && mounted) {
      setState(() {
        _enabled = nextEnabled;
        _opacity = nextOpacity;
      });
    }
  }

  @override
  Widget build(BuildContext context) => widget.builder(context);
}

class _PhoneBottomDockScaffold extends StatefulWidget {
  const _PhoneBottomDockScaffold({
    required this.layers,
    required this.layeredIcons,
    required this.activeTab,
    required this.visibleTabs,
    required this.hasCustomTabOrder,
    required this.reduceMotion,
    required this.style,
    required this.labelMode,
    required this.bottomDockVisible,
    required this.hideOnScroll,
    required this.showBottomDockBubble,
    required this.useTactileDockCluster,
    required this.showWorkspaceDockEntry,
    required this.bubbleController,
    this.bubbleImageBuilder,
    required this.onSelectBubble,
    required this.onDismissBubble,
    required this.onTabSelect,
    this.activeArchetype = PtiloSiteArchetype.pixiv,
    this.workspaceConfig,
    required this.body,
  });

  final PtiloTab activeTab;
  final List<PtiloTab> visibleTabs;
  final bool hasCustomTabOrder;
  final bool reduceMotion;
  final VenireDockStyle style;
  final VenireDockLabelMode labelMode;
  final bool bottomDockVisible;
  final bool hideOnScroll;
  final Map<String, VenireNavigationLayers> layers;
  final bool layeredIcons;
  final bool showBottomDockBubble;
  final bool useTactileDockCluster;
  final bool showWorkspaceDockEntry;
  final WorkspaceBubbleController bubbleController;
  final BubbleAvatarImageBuilder? bubbleImageBuilder;
  final ValueChanged<String> onSelectBubble;
  final ValueChanged<String> onDismissBubble;
  final ValueChanged<PtiloTab> onTabSelect;
  final PtiloSiteArchetype activeArchetype;
  final VenireSidebarWorkspaceConfig? workspaceConfig;
  final Widget body;

  @override
  State<_PhoneBottomDockScaffold> createState() =>
      _PhoneBottomDockScaffoldState();
}

class _PhoneBottomDockScaffoldState extends State<_PhoneBottomDockScaffold> {
  final PtiloBottomDockSuppressionController _dockSuppression =
      PtiloBottomDockSuppressionController();
  bool _scrollHidden = false;

  @override
  void dispose() {
    _dockSuppression.dispose();
    super.dispose();
  }

  @override
  void didUpdateWidget(covariant _PhoneBottomDockScaffold oldWidget) {
    super.didUpdateWidget(oldWidget);
    if (oldWidget.activeTab != widget.activeTab || !widget.bottomDockVisible) {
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
    final hasMobileSpaceOrb =
        widget.showWorkspaceDockEntry &&
        widget.workspaceConfig != null &&
        widget.workspaceConfig!.workspaces.length >= 2;
    final chromeTopInset = VenireWindowChromeScope.topInsetOf(context);
    final stack = ListenableBuilder(
      listenable: _dockSuppression,
      child: widget.body,
      builder: (context, bodyChild) {
        final effectiveVisible =
            widget.bottomDockVisible &&
            !_dockSuppression.isSuppressed &&
            (!widget.hideOnScroll || !_scrollHidden);
        return Stack(
          children: [
            Positioned.fill(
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
            Positioned(
              left: 0,
              right: 0,
              bottom: 0,
              child: _PtiloFloatingBottomDock(
                layers: widget.layers,
                layeredIcons: widget.layeredIcons,
                activeTab: widget.activeTab,
                visibleTabs: widget.visibleTabs,
                hasCustomTabOrder: widget.hasCustomTabOrder,
                reduceMotion: widget.reduceMotion,
                visible: effectiveVisible,
                style: widget.style,
                labelMode: widget.labelMode,
                activeArchetype: widget.activeArchetype,
                workspaceConfig: widget.workspaceConfig,
                showWorkspaceDockEntry: widget.showWorkspaceDockEntry,
                onTabSelect: widget.onTabSelect,
              ),
            ),
            if (effectiveVisible && widget.showBottomDockBubble)
              Positioned(
                right: 12,
                bottom: widget.useTactileDockCluster
                    ? (hasMobileSpaceOrb ? 92 : 84)
                    : (hasMobileSpaceOrb ? 84 : 18),
                child: SafeArea(
                  top: false,
                  child: widget.useTactileDockCluster
                      ? ListenableBuilder(
                          listenable: widget.bubbleController,
                          builder: (context, _) {
                            final spaces = widget.bubbleController.workspaces;
                            if (spaces.isEmpty) {
                              return const SizedBox.shrink();
                            }
                            final active = spaces.first;
                            final avatarUrl = active.avatarUrl;
                            final thumbnail =
                                (avatarUrl != null && avatarUrl.isNotEmpty
                                    ? widget.bubbleImageBuilder?.call(
                                        context,
                                        avatarUrl,
                                        BoxFit.cover,
                                      )
                                    : null) ??
                                DecoratedBox(
                                  decoration: BoxDecoration(
                                    color: Theme.of(context)
                                        .colorScheme
                                        .secondaryContainer,
                                  ),
                                  child: Center(
                                    child: Icon(
                                      Icons.bubble_chart_rounded,
                                      size: 22,
                                      color: Theme.of(context)
                                          .colorScheme
                                          .onSecondaryContainer,
                                    ),
                                  ),
                                );
                            return VenireTactileDockCluster(
                              mode: VenireTactileDockMode.compactFloating,
                              thumbnail: thumbnail,
                              thumbnailTooltip: active.displayTitle,
                              onThumbnailTap: () =>
                                  widget.onSelectBubble(active.workspaceId),
                              primaryAction: VenireTactileDockAction(
                                icon: Icons.open_in_full_rounded,
                                tooltip: active.displayTitle,
                                onPressed: () =>
                                    widget.onSelectBubble(active.workspaceId),
                              ),
                              leadingAction: VenireTactileDockAction(
                                icon: Icons.close_rounded,
                                tooltip: 'Close',
                                onPressed: () =>
                                    widget.onDismissBubble(active.workspaceId),
                              ),
                            );
                          },
                        )
                      : BottomBarWorkspaceChip(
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
