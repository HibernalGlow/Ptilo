part of 'ptilo_settings_panes_visual.dart';

extension _PtiloVisualSettingsNavPane on _PtiloVisualSettingsDetailPaneState {
  List<Widget> _buildNavigationPane(
    BuildContext context, {
    required int navTabIndex,
    required ValueChanged<int> onNavTabChanged,
    required String targetPlatform,
    required ValueChanged<String> onTargetPlatformChanged,
  }) {
    final scheme = Theme.of(context).colorScheme;
    final tt = Theme.of(context).textTheme;
    final strings = ptiloSettingTranslations(context).ptilo;
    final searchInBubble = settingsStore.boolValue(
      'navigation.searchInBubble',
      false,
    );
    final quickReviewInBubble = settingsStore.boolValue(
      'navigation.quickReviewInBubble',
      true,
    );
    final recommendedArtistsInBubble = settingsStore.boolValue(
      'navigation.recommendedArtistsInBubble',
      false,
    );
    final settingsInBubble = settingsStore.boolValue(
      'navigation.settingsInBubble',
      false,
    );
    final tagSearchInBubble = settingsStore.boolValue(
      'navigation.tagSearchInBubble',
      true,
    );
    final restoreBubblesOnStartup = settingsStore.boolValue(
      'navigation.restoreBubblesOnStartup',
      true,
    );
    final predictiveBack = settingsStore.boolValue(
      'navigation.predictiveBackEnabled',
      true,
    );
    final floatingStageStyle = settingsStore.stringValue(
      'navigation.floatingStageStyle',
      'floating',
    );
    final dockStyle = PtiloDockStyle.fromStorage(
      settingsStore.stringValue('navigation.dock.style', 'FLOATING_BOTTOM'),
    );
    final compactTopBar = settingsStore.boolValue(
      'navigation.compactTopBar',
      false,
    );
    final mobileBubblePlacement = MobileBubblePlacement.fromSetting(
      settingsStore.stringValue(
        'navigation.mobileBubblePlacement',
        MobileBubblePlacement.floatingAboveDock.settingValue,
      ),
    );

    final platformLabel = targetPlatform == 'mobile'
        ? ptiloL10n(context, '移动端', 'Mobile')
        : ptiloL10n(context, '桌面端', 'Desktop');
    final visibleCount = resolvePtiloDockVisibleTabs(settingsStore).length;
    final railStyle = settingsStore.stringValue(
      'navigation.sideRailStyle',
      'FLOATING_ISLAND',
    );
    final dockBadge =
        '${railStyle == 'CLASSIC_RAIL' ? ptiloL10n(context, '经典侧栏', 'Classic Rail') : ptiloL10n(context, '悬浮导航岛', 'Floating Island')} · $visibleCount ${ptiloL10n(context, '入口', 'items')} · ${quickReviewInBubble ? ptiloL10n(context, '气泡开', 'Bubbles On') : ptiloL10n(context, '气泡关', 'Bubbles Off')}';

    return [
      VenireSettingsWideSlot(
        child: PtiloNavigationLiveStage(
          settingsStore: settingsStore,
          sidebarExpanded: sidebarExpanded,
          onToggleSidebarExpanded: onToggleSidebarExpanded,
        ),
      ),
      // 实时结构线框预览卡（1:1 对齐 baseline_31）
      M3ECard(
        variant: M3ECardVariant.filled,
        color: ptiloSettingsCardBackground(scheme),
        borderRadius: BorderRadius.circular(24),
        elevation: 0,
        padding: const EdgeInsets.all(14),
        child: Material(
          type: MaterialType.transparency,
          child: Column(
            crossAxisAlignment: CrossAxisAlignment.start,
            children: [
              Row(
                children: [
                  Expanded(
                    child: Text(
                      '${ptiloL10n(context, '实时结构预览', 'Live Structure Preview')} · $platformLabel',
                      style: tt.labelLarge?.copyWith(
                        color: scheme.primary,
                        fontWeight: FontWeight.w800,
                      ),
                    ),
                  ),
                  Container(
                    padding: const EdgeInsets.symmetric(
                      horizontal: 10,
                      vertical: 4,
                    ),
                    decoration: BoxDecoration(
                      color: scheme.surfaceContainerHigh,
                      borderRadius: BorderRadius.circular(999),
                    ),
                    child: Text(
                      dockBadge,
                      style: tt.labelSmall?.copyWith(
                        color: scheme.onSurfaceVariant,
                        fontWeight: FontWeight.w700,
                      ),
                    ),
                  ),
                ],
              ),
              const SizedBox(height: 10),
              _NavLiveStructureWireframe(
                scheme: scheme,
                tt: tt,
                isMobile: targetPlatform == 'mobile',
                dockStyle: dockStyle,
                railStyle: railStyle,
                sidebarExpanded: sidebarExpanded,
                bubblesOn: quickReviewInBubble,
              ),
            ],
          ),
        ),
      ),

      // 4 Tab 连通切换条
      PtiloConnectedPillGroup<int>(
        keyPrefix: 'nav_tab',
        selectedValue: navTabIndex,
        onSelected: onNavTabChanged,
        options: [
          (
            value: 0,
            label: ptiloL10n(context, 'Dock 与形态', 'Dock & Shape'),
            icon: null,
          ),
          (value: 1, label: ptiloL10n(context, '顶部标题栏', 'Top Bar'), icon: null),
          (value: 2, label: ptiloL10n(context, '第三种气泡', 'Bubbles'), icon: null),
          (
            value: 3,
            label: ptiloL10n(context, 'Tab 与手势', 'Tabs & Gestures'),
            icon: null,
          ),
        ],
      ),

      if (navTabIndex == 0) ...[
        PtiloSettingsSectionHeading(
          title: ptiloL10n(context, '目标平台', 'Target Platform'),
          trailing: TextButton(
            onPressed: () {
              settingsStore.setValue(
                'navigation.dock.style',
                PtiloDockStyle.floatingBottom.storageValue,
              );
              settingsStore.setValue('navigation.labelDisplayMode', 'always');
            },
            child: Text(
              targetPlatform == 'mobile'
                  ? ptiloL10n(context, '重置移动端', 'Reset Mobile')
                  : ptiloL10n(context, '重置桌面端', 'Reset Desktop'),
            ),
          ),
        ),
        PtiloConnectedPillGroup<String>(
          keyPrefix: 'nav_platform',
          selectedValue: targetPlatform,
          onSelected: onTargetPlatformChanged,
          options: [
            (
              value: 'mobile',
              label: ptiloL10n(context, '移动端', 'Mobile'),
              icon: null,
            ),
            (
              value: 'desktop',
              label: ptiloL10n(context, '桌面端（当前）', 'Desktop (Active)'),
              icon: null,
            ),
          ],
        ),
        PtiloSettingsSectionHeading(
          title: ptiloL10n(context, 'Dock 形态（左右滑动预览）', 'Dock Morphology'),
        ),
        IntrinsicHeight(
          child: Row(
            crossAxisAlignment: CrossAxisAlignment.stretch,
            children: [
              Expanded(
                child: _DockMorphCard(
                  key: const ValueKey('nav_morph_floating_pill'),
                  title: ptiloL10n(context, '底部悬浮胶囊', 'Floating Pill'),
                  subtitle: ptiloL10n(
                    context,
                    '漂浮在内容上方，轻盈不遮挡边角',
                    'Floating capsule over content',
                  ),
                  selected: targetPlatform == 'mobile'
                      ? dockStyle == PtiloDockStyle.floatingBottom
                      : dockStyle == PtiloDockStyle.floatingBottom &&
                            settingsStore.stringValue(
                                  'navigation.dock.desktopStyle',
                                  'SIDE_RAIL',
                                ) ==
                                'FLOATING_BOTTOM',
                  morphKind: _DockMorphKind.floatingPill,
                  onTap: () {
                    settingsStore.setValue(
                      'navigation.dock.style',
                      PtiloDockStyle.floatingBottom.storageValue,
                    );
                    settingsStore.setValue(
                      'navigation.dock.desktopStyle',
                      'FLOATING_BOTTOM',
                    );
                  },
                ),
              ),
              const SizedBox(width: 8),
              Expanded(
                child: _DockMorphCard(
                  key: const ValueKey('nav_morph_bottom_bar'),
                  title: ptiloL10n(context, '底部通栏', 'Bottom Bar'),
                  subtitle: ptiloL10n(
                    context,
                    '全宽贴底停靠，单手点击命中率最高',
                    'Full-width docked bar',
                  ),
                  selected: dockStyle == PtiloDockStyle.dockedBottom,
                  morphKind: _DockMorphKind.bottomBar,
                  onTap: () {
                    settingsStore.setValue(
                      'navigation.dock.style',
                      PtiloDockStyle.dockedBottom.storageValue,
                    );
                    settingsStore.setValue(
                      'navigation.dock.desktopStyle',
                      'DOCKED_BOTTOM',
                    );
                  },
                ),
              ),
              const SizedBox(width: 8),
              Expanded(
                child: _DockMorphCard(
                  key: const ValueKey('nav_morph_side_island'),
                  title: ptiloL10n(context, '悬浮导航岛', 'Floating Island'),
                  subtitle: ptiloL10n(
                    context,
                    '平板/桌面左侧独立悬浮岛',
                    'Floating left navigation island',
                  ),
                  selected: targetPlatform == 'desktop'
                      ? dockStyle != PtiloDockStyle.dockedBottom &&
                            settingsStore.stringValue(
                                  'navigation.dock.desktopStyle',
                                  'SIDE_RAIL',
                                ) ==
                                'SIDE_RAIL'
                      : dockStyle == PtiloDockStyle.sideRail,
                  morphKind: _DockMorphKind.sideIsland,
                  onTap: () {
                    settingsStore.setValue(
                      'navigation.dock.style',
                      PtiloDockStyle.sideRail.storageValue,
                    );
                    settingsStore.setValue(
                      'navigation.dock.desktopStyle',
                      'SIDE_RAIL',
                    );
                  },
                ),
              ),
            ],
          ),
        ),
        PtiloSettingsGroupCard(
          title: ptiloL10n(context, '悬浮导航岛样式', 'Navigation Island Style'),
          child: Column(
            crossAxisAlignment: CrossAxisAlignment.start,
            children: [
              PtiloConnectedPillGroup<String>(
                keyPrefix: 'nav_rail_style',
                selectedValue: railStyle,
                onSelected: (v) =>
                    settingsStore.setValue('navigation.sideRailStyle', v),
                options: [
                  (
                    value: 'FLOATING_ISLAND',
                    label: ptiloL10n(context, '悬浮导航岛', 'Floating Island'),
                    icon: null,
                  ),
                  (
                    value: 'CLASSIC_RAIL',
                    label: ptiloL10n(context, '经典侧栏', 'Classic Rail'),
                    icon: null,
                  ),
                ],
              ),
              const SizedBox(height: 10),
              PtiloSegmentedSwitchTile(
                index: 0,
                count: 1,
                title: ptiloL10n(
                  context,
                  '默认展开导航文字',
                  'Expand Navigation Labels',
                ),
                value: sidebarExpanded,
                onChanged: (_) {
                  onToggleSidebarExpanded();
                  settingsStore.setValue(
                    'navigation.sidebarExpanded',
                    !sidebarExpanded,
                  );
                },
              ),
              const SizedBox(height: 10),
              FilledButton.tonalIcon(
                key: const ValueKey('settings_open_dock_customize'),
                onPressed: () => showPtiloDockCustomizeDialog(
                  context,
                  expanded: sidebarExpanded,
                  settingsStore: settingsStore,
                  onToggleExpanded: () {
                    onToggleSidebarExpanded();
                    settingsStore.setValue(
                      'navigation.sidebarExpanded',
                      !sidebarExpanded,
                    );
                  },
                ),
                icon: const GlyphIcon(AppGlyphs.layoutTabs, size: 16),
                label: Text(
                  ptiloL10n(
                    context,
                    '自定义侧栏与 Tab 顺序',
                    'Customize Sidebar & Tab Order',
                  ),
                ),
              ),
            ],
          ),
        ),
      ] else if (navTabIndex == 1) ...[
        PtiloSettingsGroupCard(
          title: ptiloL10n(context, '顶部功能区与气泡虚位', 'Top Action Zone & Bubble Slot'),
          subtitle: ptiloL10n(
            context,
            '统一管理顶栏搜索框、按钮排序与各页面独立覆盖；选择「嵌入顶栏」时工作区气泡会自动填充顶栏虚位',
            'Configure top-bar search box, action ordering, per-page overrides, and the inline workspace bubble slot',
          ),
          child: Column(
            crossAxisAlignment: CrossAxisAlignment.start,
            children: [
              PtiloSegmentedSwitchTile(
                index: 0,
                count: 1,
                icon: Icons.view_headline_rounded,
                title: ptiloL10n(context, '紧凑顶栏样式', 'Compact Top Bar'),
                subtitle: ptiloL10n(
                  context,
                  '收紧主界面顶部标签栏与搜索条高度',
                  'Compact height for main top bar',
                ),
                value: compactTopBar,
                onChanged: (v) =>
                    settingsStore.setValue('navigation.compactTopBar', v),
              ),
              const SizedBox(height: 12),
              Text(
                ptiloL10n(context, '移动端气泡摆位', 'Mobile Bubble Placement'),
                style: tt.labelLarge?.copyWith(fontWeight: FontWeight.w700),
              ),
              const SizedBox(height: 6),
              PtiloConnectedPillGroup<MobileBubblePlacement>(
                keyPrefix: 'nav_topbar_bubble_placement',
                selectedValue: mobileBubblePlacement,
                onSelected: (v) => settingsStore.setValue(
                  'navigation.mobileBubblePlacement',
                  v.settingValue,
                ),
                options: [
                  (
                    value: MobileBubblePlacement.inTopBar,
                    label: ptiloL10n(context, '嵌入顶部功能区', 'In Top Bar'),
                    icon: Icons.vertical_align_top_rounded,
                  ),
                  (
                    value: MobileBubblePlacement.inBottomDock,
                    label: ptiloL10n(context, '嵌入底部导航栏', 'In Bottom Dock'),
                    icon: Icons.dock_rounded,
                  ),
                  (
                    value: MobileBubblePlacement.floatingAboveDock,
                    label: ptiloL10n(context, '底栏右上方悬浮', 'Floating Above Dock'),
                    icon: Icons.bubble_chart_rounded,
                  ),
                ],
              ),
              const SizedBox(height: 12),
              FilledButton.tonalIcon(
                key: const ValueKey('settings_open_top_bar_customize'),
                onPressed: () => PtiloVirtualTopBarSettingsPage.open(
                  context,
                  settingsStore: settingsStore,
                ),
                icon: const GlyphIcon(AppGlyphs.sliders, size: 16),
                label: Text(
                  ptiloL10n(
                    context,
                    '打开虚拟顶部功能区（全局默认设置）',
                    'Open Virtual Top Bar (Global Defaults)',
                  ),
                ),
              ),
            ],
          ),
        ),
      ] else if (navTabIndex == 2) ...[
        PtiloSettingsGroupCard(
          title: t.ptilo.third_bubble_special_surface_back_gesture,
          subtitle: t
              .ptilo
              .control_search_quick_review_and_other_special_panels_opening_as_single_instance_floating_bubbles,
          child: Column(
            crossAxisAlignment: CrossAxisAlignment.start,
            children: [
              Text(
                ptiloL10n(context, '移动端气泡摆位', 'Mobile Bubble Placement'),
                style: tt.labelLarge?.copyWith(fontWeight: FontWeight.w700),
              ),
              const SizedBox(height: 6),
              PtiloConnectedPillGroup<MobileBubblePlacement>(
                keyPrefix: 'settings_mobile_bubble_placement',
                selectedValue: mobileBubblePlacement,
                onSelected: (v) => settingsStore.setValue(
                  'navigation.mobileBubblePlacement',
                  v.settingValue,
                ),
                options: [
                  (
                    value: MobileBubblePlacement.inTopBar,
                    label: ptiloL10n(context, '嵌入顶栏', 'In Top Bar'),
                    icon: Icons.vertical_align_top_rounded,
                  ),
                  (
                    value: MobileBubblePlacement.inBottomDock,
                    label: ptiloL10n(context, '嵌入底栏', 'In Bottom Dock'),
                    icon: Icons.dock_rounded,
                  ),
                  (
                    value: MobileBubblePlacement.floatingAboveDock,
                    label: ptiloL10n(context, '底栏右上方悬浮', 'Floating Above Dock'),
                    icon: Icons.bubble_chart_rounded,
                  ),
                ],
              ),
              const SizedBox(height: 10),
              PtiloConnectedPillGroup<String>(
                keyPrefix: 'settings_floating_stage',
                selectedValue: floatingStageStyle,
                onSelected: (v) =>
                    settingsStore.setValue('navigation.floatingStageStyle', v),
                options: [
                  (
                    value: 'floating',
                    label: ptiloL10n(
                      context,
                      '悬浮卡片舞台 (Floating)',
                      'Floating Card Stage',
                    ),
                    icon: null,
                  ),
                  (
                    value: 'fused',
                    label: ptiloL10n(context, '无缝融合舞台 (Fused)', 'Fused Stage'),
                    icon: null,
                  ),
                ],
              ),
              const SizedBox(height: 10),
              PtiloSegmentedSwitchTile(
                key: const ValueKey('settings_restore_bubbles_on_startup'),
                index: 0,
                count: 6,
                title: ptiloL10n(
                  context,
                  '启动时恢复工作区气泡',
                  'Restore workspace bubbles on startup',
                ),
                subtitle: ptiloL10n(
                  context,
                  '下次启动自动恢复未关闭的画师、小说与特殊面板气泡',
                  'Automatically restore open artist, novel, and special panel bubbles on next launch',
                ),
                value: restoreBubblesOnStartup,
                onChanged: (v) => settingsStore.setValue(
                  'navigation.restoreBubblesOnStartup',
                  v,
                ),
              ),
              PtiloSegmentedSwitchTile(
                index: 1,
                count: 6,
                title:
                    t.ptilo.quick_review_opens_in_a_floating_bubble_by_default,
                value: quickReviewInBubble,
                onChanged: (v) =>
                    settingsStore.setValue('navigation.quickReviewInBubble', v),
              ),
              PtiloSegmentedSwitchTile(
                index: 2,
                count: 6,
                title: t
                    .ptilo
                    .allow_the_search_panel_to_open_as_a_bubble_workspace,
                value: searchInBubble,
                onChanged: (v) =>
                    settingsStore.setValue('navigation.searchInBubble', v),
              ),
              PtiloSegmentedSwitchTile(
                index: 3,
                count: 6,
                title: ptiloL10n(
                  context,
                  '推荐画师面板以气泡打开',
                  'Open recommended artists in bubble',
                ),
                value: recommendedArtistsInBubble,
                onChanged: (v) => settingsStore.setValue(
                  'navigation.recommendedArtistsInBubble',
                  v,
                ),
              ),
              PtiloSegmentedSwitchTile(
                index: 4,
                count: 6,
                title: ptiloL10n(
                  context,
                  '设置中心以气泡打开',
                  'Open settings in bubble',
                ),
                value: settingsInBubble,
                onChanged: (v) =>
                    settingsStore.setValue('navigation.settingsInBubble', v),
              ),
              PtiloSegmentedSwitchTile(
                index: 5,
                count: 6,
                title: ptiloL10n(
                  context,
                  '标签菜单搜索以浮动气泡打开',
                  'Open tag menu search in floating bubble',
                ),
                value: tagSearchInBubble,
                onChanged: (v) =>
                    settingsStore.setValue('navigation.tagSearchInBubble', v),
              ),
            ],
          ),
        ),
      ] else ...[
        Column(
          children: [
            PtiloSegmentedSwitchTile(
              index: 0,
              count: 2,
              icon: Icons.gesture_rounded,
              title: t.ptilo.enable_predictive_back_gesture_predictive_back,
              value: predictiveBack,
              onChanged: (v) =>
                  settingsStore.setValue('navigation.predictiveBackEnabled', v),
            ),
            PtiloSegmentedSwitchTile(
              index: 1,
              count: 2,
              icon: Icons.exit_to_app_rounded,
              title: strings.confirm_exit_setting,
              subtitle: strings.confirm_exit_setting_description,
              value: settingsStore.boolValue(
                'navigation.confirmExitEnabled',
                true,
              ),
              onChanged: (v) =>
                  settingsStore.setValue('navigation.confirmExitEnabled', v),
            ),
          ],
        ),
        const SizedBox(height: 12),
        PtiloQuickReviewControlDialCustomizer(
          key: const ValueKey('settings_nav_control_dial_customizer'),
          keyPrefix: 'settings_nav_dial',
          title: ptiloL10n(context, '悬浮操控轮盘自定义', 'Floating Control Dial'),
          subtitle: ptiloL10n(
            context,
            'Venire 公共径向轮盘：自定义停靠形态、扇叶半径/尺寸与 5 个方向快捷动作',
            'Shared Venire radial dial: customize placement, petal sizing, and 5 directional bindings',
          ),
        ),
      ],
      const PtiloSettingsWorkspaceCard(),
      VenireSettingsWideSlot(child: PtiloNavigationChromeStage(settingsStore: settingsStore)),
    ];
  }
}

enum _DockMorphKind { floatingPill, bottomBar, sideIsland }

class _NavLiveStructureWireframe extends StatelessWidget {
  const _NavLiveStructureWireframe({
    required this.scheme,
    required this.tt,
    required this.isMobile,
    required this.dockStyle,
    required this.railStyle,
    required this.sidebarExpanded,
    required this.bubblesOn,
  });

  final ColorScheme scheme;
  final TextTheme tt;
  final bool isMobile;
  final PtiloDockStyle dockStyle;
  final String railStyle;
  final bool sidebarExpanded;
  final bool bubblesOn;

  @override
  Widget build(BuildContext context) {
    final showSideRail = !isMobile && dockStyle == PtiloDockStyle.sideRail ||
        (!isMobile && dockStyle != PtiloDockStyle.dockedBottom && dockStyle != PtiloDockStyle.floatingBottom);
    final isDockedBottom = dockStyle == PtiloDockStyle.dockedBottom;
    final isFloatingBottom = !showSideRail && !isDockedBottom;

    final contentGrid = Expanded(
      child: Row(
        children: [
          for (var i = 0; i < (isMobile ? 2 : 3); i++) ...[
            if (i > 0) const SizedBox(width: 6),
            Expanded(
              child: VenireStageArtworkTile(
                seed: i + 1,
                radius: 10,
              ),
            ),
          ],
        ],
      ),
    );

    final frame = Container(
      height: 122,
      width: isMobile ? 210 : double.infinity,
      padding: const EdgeInsets.all(10),
      decoration: BoxDecoration(
        color: scheme.surfaceContainerLow,
        borderRadius: BorderRadius.circular(18),
      ),
      child: Stack(
        children: [
          Column(
            children: [
              Row(
                children: [
                  const PtiloBrandLogo(size: 16),
                  const SizedBox(width: 8),
                  Expanded(
                    child: Container(
                      height: 20,
                      padding: const EdgeInsets.symmetric(horizontal: 10),
                      decoration: BoxDecoration(
                        color: scheme.surfaceBright,
                        borderRadius: BorderRadius.circular(999),
                      ),
                      alignment: Alignment.centerLeft,
                      child: Text(
                        ptiloL10n(
                          context,
                          '搜索作品或画师',
                          'Search artworks or artists',
                        ),
                        maxLines: 1,
                        overflow: TextOverflow.ellipsis,
                        style: tt.labelSmall?.copyWith(
                          fontSize: 9,
                          color: scheme.onSurfaceVariant,
                        ),
                      ),
                    ),
                  ),
                  const SizedBox(width: 6),
                  CircleAvatar(
                    radius: 6,
                    backgroundColor: scheme.secondaryContainer,
                  ),
                  const SizedBox(width: 4),
                  CircleAvatar(
                    radius: 6,
                    backgroundColor: scheme.surfaceContainerHigh,
                  ),
                ],
              ),
              const SizedBox(height: 8),
              Expanded(
                child: Row(
                  children: [
                    if (showSideRail) ...[
                      Container(
                        width: sidebarExpanded ? 46 : 26,
                        padding: const EdgeInsets.symmetric(
                          horizontal: 4,
                          vertical: 5,
                        ),
                        decoration: BoxDecoration(
                          color: scheme.primaryContainer,
                          borderRadius: BorderRadius.circular(
                            railStyle == 'CLASSIC_RAIL' ? 8 : 14,
                          ),
                        ),
                        child: Column(
                          mainAxisAlignment: MainAxisAlignment.spaceBetween,
                          children: [
                            Container(
                              width: double.infinity,
                              padding: const EdgeInsets.symmetric(vertical: 1.5),
                              decoration: BoxDecoration(
                                color: scheme.primary,
                                borderRadius: BorderRadius.circular(999),
                              ),
                              alignment: Alignment.center,
                              child: Text(
                                sidebarExpanded
                                    ? ptiloL10n(context, '推荐', 'Rec')
                                    : '•',
                                style: tt.labelSmall?.copyWith(
                                  fontSize: 8,
                                  color: scheme.onPrimary,
                                  fontWeight: FontWeight.w800,
                                ),
                              ),
                            ),
                            for (final lbl in [
                              ptiloL10n(context, '发现', 'Disc'),
                              ptiloL10n(context, '搜索', 'Find'),
                              ptiloL10n(context, '回顾', 'Rev'),
                            ])
                              Text(
                                sidebarExpanded ? lbl : '·',
                                maxLines: 1,
                                overflow: TextOverflow.ellipsis,
                                style: tt.labelSmall?.copyWith(
                                  fontSize: 8,
                                  color: scheme.onPrimaryContainer,
                                ),
                              ),
                          ],
                        ),
                      ),
                      const SizedBox(width: 8),
                    ],
                    contentGrid,
                  ],
                ),
              ),
              if (isDockedBottom) ...[
                const SizedBox(height: 6),
                Container(
                  height: 16,
                  width: double.infinity,
                  padding: const EdgeInsets.symmetric(horizontal: 14),
                  decoration: BoxDecoration(
                    color: scheme.primaryContainer,
                    borderRadius: BorderRadius.circular(8),
                  ),
                  child: Row(
                    mainAxisAlignment: MainAxisAlignment.spaceEvenly,
                    children: [
                      Container(
                        width: 18,
                        height: 6,
                        decoration: BoxDecoration(
                          color: scheme.primary,
                          borderRadius: BorderRadius.circular(999),
                        ),
                      ),
                      for (var i = 0; i < 3; i++)
                        Container(
                          width: 6,
                          height: 6,
                          decoration: BoxDecoration(
                            color: scheme.onPrimaryContainer.withValues(alpha: 0.45),
                            shape: BoxShape.circle,
                          ),
                        ),
                    ],
                  ),
                ),
              ],
            ],
          ),
          if (isFloatingBottom)
            Align(
              alignment: Alignment.bottomCenter,
              child: Container(
                height: 18,
                padding: const EdgeInsets.symmetric(horizontal: 12),
                decoration: BoxDecoration(
                  color: scheme.primaryContainer,
                  borderRadius: BorderRadius.circular(999),
                  boxShadow: [
                    BoxShadow(
                      color: scheme.shadow.withValues(alpha: 0.12),
                      blurRadius: 6,
                      offset: const Offset(0, 2),
                    ),
                  ],
                ),
                child: Row(
                  mainAxisSize: MainAxisSize.min,
                  children: [
                    Container(
                      width: 16,
                      height: 6,
                      decoration: BoxDecoration(
                        color: scheme.primary,
                        borderRadius: BorderRadius.circular(999),
                      ),
                    ),
                    for (var i = 0; i < 3; i++) ...[
                      const SizedBox(width: 7),
                      Container(
                        width: 6,
                        height: 6,
                        decoration: BoxDecoration(
                          color: scheme.onPrimaryContainer.withValues(alpha: 0.45),
                          shape: BoxShape.circle,
                        ),
                      ),
                    ],
                  ],
                ),
              ),
            ),
          if (bubblesOn)
            Positioned(
              right: 4,
              bottom: isFloatingBottom || isDockedBottom ? 22 : 4,
              child: M3EShapeContainer(
                kind: M3EShapeKind.sunny,
                width: 18,
                height: 18,
                color: scheme.tertiary,
              ),
            ),
        ],
      ),
    );

    return Center(child: frame);
  }
}

class _DockMorphCard extends StatelessWidget {
  const _DockMorphCard({
    super.key,
    required this.title,
    required this.subtitle,
    required this.selected,
    required this.morphKind,
    required this.onTap,
  });

  final String title;
  final String subtitle;
  final bool selected;
  final _DockMorphKind morphKind;
  final VoidCallback onTap;

  @override
  Widget build(BuildContext context) {
    final scheme = Theme.of(context).colorScheme;
    final tt = Theme.of(context).textTheme;
    final accent = selected
        ? scheme.primary
        : scheme.onSurfaceVariant.withValues(alpha: 0.45);
    return M3ECard(
      variant: M3ECardVariant.filled,
      color: selected
          ? scheme.primaryContainer
          : ptiloSettingsCardBackground(scheme),
      borderRadius: BorderRadius.circular(20),
      border: selected ? BorderSide(color: scheme.primary, width: 2) : null,
      elevation: 0,
      padding: const EdgeInsets.all(10),
      onPressed: onTap,
      child: Material(
        type: MaterialType.transparency,
        child: Column(
          crossAxisAlignment: CrossAxisAlignment.start,
          children: [
            Container(
              height: 46,
              width: double.infinity,
              padding: morphKind == _DockMorphKind.bottomBar
                  ? EdgeInsets.zero
                  : const EdgeInsets.all(6),
              clipBehavior: Clip.antiAlias,
              decoration: BoxDecoration(
                color: scheme.surfaceContainerHigh,
                borderRadius: BorderRadius.circular(12),
              ),
              child: switch (morphKind) {
                _DockMorphKind.floatingPill => Align(
                  alignment: Alignment.bottomCenter,
                  child: Container(
                    height: 11,
                    width: 48,
                    decoration: BoxDecoration(
                      color: accent,
                      borderRadius: BorderRadius.circular(999),
                    ),
                  ),
                ),
                _DockMorphKind.bottomBar => Align(
                  alignment: Alignment.bottomCenter,
                  child: Container(
                    height: 13,
                    width: double.infinity,
                    color: accent,
                  ),
                ),
                _DockMorphKind.sideIsland => Align(
                  alignment: Alignment.centerLeft,
                  child: Container(
                    width: 11,
                    height: double.infinity,
                    decoration: BoxDecoration(
                      color: accent,
                      borderRadius: BorderRadius.circular(999),
                    ),
                  ),
                ),
              },
            ),
            const SizedBox(height: 8),
            Text(
              title,
              maxLines: 1,
              overflow: TextOverflow.ellipsis,
              style: tt.labelMedium?.copyWith(fontWeight: FontWeight.w800),
            ),
            const SizedBox(height: 2),
            Text(
              subtitle,
              maxLines: 2,
              overflow: TextOverflow.ellipsis,
              style: tt.labelSmall?.copyWith(
                fontSize: 10,
                color: scheme.onSurfaceVariant,
              ),
            ),
          ],
        ),
      ),
    );
  }
}
