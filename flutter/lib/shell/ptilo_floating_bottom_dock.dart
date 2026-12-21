part of 'ptilo_navigation_shell.dart';

/// Ptilo 底栏：把原版 `DockStyle` 交给共享 [VenireFloatingNavigation] 的
/// 多风格渲染器（`expressiveFloating` 复刻 `HorizontalFloatingToolbar`
/// 饱满悬浮胶囊，`expressiveDocked` 复刻 `DOCKED_BOTTOM` 24dp 通栏），
/// 并在多站点启用时紧邻底栏挂载 Arc 风格 × M3E 单手站点切换球。
class _PtiloFloatingBottomDock extends StatelessWidget {
  const _PtiloFloatingBottomDock({
    required this.layers,
    required this.layeredIcons,
    required this.activeTab,
    required this.visibleTabs,
    required this.hasCustomTabOrder,
    required this.reduceMotion,
    required this.onTabSelect,
    this.visible = true,
    this.style = VenireDockStyle.expressiveFloating,
    this.labelMode = VenireDockLabelMode.selectedOnly,
    this.activeArchetype = PtiloSiteArchetype.pixiv,
    this.workspaceConfig,
    this.showWorkspaceDockEntry = false,
  });

  final PtiloTab activeTab;
  final Map<String, VenireNavigationLayers> layers;
  final bool layeredIcons;
  final List<PtiloTab> visibleTabs;
  final bool hasCustomTabOrder;
  final bool reduceMotion;
  final bool visible;
  final ValueChanged<PtiloTab> onTabSelect;
  final VenireDockStyle style;
  final VenireDockLabelMode labelMode;
  final PtiloSiteArchetype activeArchetype;
  final VenireSidebarWorkspaceConfig? workspaceConfig;
  final bool showWorkspaceDockEntry;

  static const _defaultMobileTabs = [
    PtiloTab.recommend,
    PtiloTab.discover,
    PtiloTab.following,
    PtiloTab.me,
  ];

  List<PtiloTab> get _preferredMobileTabs => switch (activeArchetype) {
    PtiloSiteArchetype.messaging ||
    PtiloSiteArchetype.social => const <PtiloTab>[],
    PtiloSiteArchetype.pixiv => _defaultMobileTabs,
    PtiloSiteArchetype.creatorArchive => const [
      PtiloTab.recommend,
      PtiloTab.search,
      PtiloTab.following,
      PtiloTab.library,
      PtiloTab.me,
    ],
    PtiloSiteArchetype.booru || PtiloSiteArchetype.comic => const [
      PtiloTab.recommend,
      PtiloTab.search,
      PtiloTab.library,
      PtiloTab.downloads,
      PtiloTab.me,
    ],
  };

  @override
  Widget build(BuildContext context) {
    final List<PtiloTab> finalTabs;
    if (hasCustomTabOrder) {
      finalTabs = visibleTabs.take(5).toList(growable: false);
    } else {
      final preferred = _preferredMobileTabs;
      final mobileTabs = [
        for (final tab in preferred)
          if (visibleTabs.contains(tab)) tab,
      ];
      finalTabs = mobileTabs.isNotEmpty
          ? mobileTabs
          : (visibleTabs.isNotEmpty ? visibleTabs.take(4).toList() : preferred);
    }
    final selected = finalTabs.indexOf(activeTab);
    final showSpaceOrb =
        showWorkspaceDockEntry &&
        workspaceConfig != null &&
        workspaceConfig!.workspaces.length >= 2;
    final isDocked = style == VenireDockStyle.expressiveDocked;
    return VenireFloatingNavigation(
      reduceMotion: reduceMotion,
      visible: visible,
      selectedIndex: selected < 0 ? null : selected,
      style: style,
      labelMode: labelMode,
      hub: showSpaceOrb
          ? VenireMobileWorkspaceDockButton(
              config: workspaceConfig!,
              compact: isDocked,
            )
          : null,
      hubAnchor: isDocked
          ? VenireDockAnchor.bottomEnd
          : VenireDockAnchor.floatingBeside,
      onDestinationSelected: (index) => onTabSelect(finalTabs[index]),
      destinations: [
        for (final tab in finalTabs)
          VenireFloatingDestination(
            energyFamily: tab.energyFamily,
            layers: layers[tab.name] ?? tab.defaultLayers,
            layeredIcon: layeredIcons,
            label:
                tab == PtiloTab.recommend &&
                    activeArchetype != PtiloSiteArchetype.pixiv
                ? siteStrings(context).home
                : activeArchetype.tabLabel(tab),
            glyph: tab.glyph,
            icon: PtiloVectorIcon(tab.icon, size: 24, filled: false),
            selectedIcon: PtiloVectorIcon(
              tab.selectedIcon,
              size: 24,
              filled: true,
            ),
          ),
      ],
    );
  }
}
