import 'package:flutter/material.dart';
import 'package:venire_design_system/venire_design_system.dart';

import 'package:ptilo_flutter/features/settings/ptilo_settings_l10n.dart';
import 'package:ptilo_flutter/features/settings/ptilo_settings_sections.dart';
import 'package:ptilo_flutter/features/settings/ptilo_settings_store.dart';
import 'package:ptilo_flutter/workspace/ptilo_card_settings_scope.dart';

/// 作品详情媒体聚光灯（Detail Media Spotlight）配置与实时演练舞台：
/// 替代原 `cards.detailMediaSpotlight*` / `cards.detailPanelCollapsedByDefault` 等残留 Kotlin 原始字段。
class PtiloSpotlightPreviewStage extends StatefulWidget {
  const PtiloSpotlightPreviewStage({super.key, required this.settingsStore});

  final PtiloSettingsStore settingsStore;

  @override
  State<PtiloSpotlightPreviewStage> createState() =>
      _PtiloSpotlightPreviewStageState();
}

class _PtiloSpotlightPreviewStageState
    extends State<PtiloSpotlightPreviewStage> {
  static const _contexts = <({String id, String zh, String en})>[
    (id: 'DISCOVER', zh: '发现与排行', en: 'Discover'),
    (id: 'FOLLOWING', zh: '关注动态', en: 'Following'),
    (id: 'QUICK_REVIEW', zh: '快速回顾', en: 'Quick Review'),
    (id: 'ARTIST_WORKSPACE', zh: '画师主页', en: 'Artist'),
    (id: 'SEARCH', zh: '搜索结果', en: 'Search'),
  ];

  bool _spotlightActive = true;
  String _activeContext = 'FOLLOWING';
  String? _debugLog;

  PtiloSettingsStore get _store => widget.settingsStore;

  @override
  Widget build(BuildContext context) {
    final scheme = Theme.of(context).colorScheme;
    final tt = Theme.of(context).textTheme;
    final defaultExpanded = _store.boolValue(
      'cards.detailMediaSpotlightDefault',
      false,
    );
    final overflowSidebar = _store.boolValue(
      'cards.detailMediaSpotlightOverflowSidebar',
      false,
    );
    final showToolbar = _store.boolValue(
      'cards.detailMediaSpotlightShowToolbar',
      true,
    );
    final toolbarDock = _store.stringValue(
      'cards.detailMediaSpotlightToolbarDock',
      'ABOVE_RESTORE',
    );
    final hoverToRestore = _store.boolValue(
      'cards.detailMediaSpotlightHoverToRestore',
      false,
    );
    final hoverDelayMs = _store.intValue(
      'cards.detailMediaSpotlightHoverRestoreDelayMs',
      450,
    );
    final seamlessExit = _store.boolValue(
      'cards.detailMediaSpotlightSeamlessExit',
      true,
    );
    final collapsedDefault = _store.boolValue(
      'cards.detailPanelCollapsedByDefault',
      false,
    );
    final gridSpacing = _store.intValue('cards.cardGridSpacingDp', 12);
    final tagDisplayMode = PtiloCardTagDisplayMode.fromStore(_store);
    final showTags = tagDisplayMode != PtiloCardTagDisplayMode.off;
    final showBadges = _store.boolValue('cards.cardShowBadges', true);

    Widget buildToolbarPill() {
      return Container(
        padding: const EdgeInsets.symmetric(horizontal: 8, vertical: 4),
        decoration: ShapeDecoration(
          color: scheme.inverseSurface.withValues(alpha: 0.84),
          shape: VenireShapes.pillShape,
        ),
        child: Row(
          mainAxisSize: MainAxisSize.min,
          children: [
            GlyphIcon(AppGlyphs.heart, fill: 1.0, size: 12, color: scheme.onInverseSurface),
            const SizedBox(width: 6),
            GlyphIcon(AppGlyphs.download, size: 12, color: scheme.onInverseSurface),
            const SizedBox(width: 6),
            GlyphIcon(AppGlyphs.fullscreenExit, size: 12, color: scheme.onInverseSurface),
          ],
        ),
      );
    }

    final stage = Column(
      crossAxisAlignment: CrossAxisAlignment.start,
      children: [
        Wrap(
          spacing: 6,
          runSpacing: 6,
          children: [
            VenireStageStatusChip(
              label: _spotlightActive
                  ? ptiloL10n(context, '聚光灯展开态', 'Spotlight On')
                  : ptiloL10n(context, '常规详情态', 'Normal Detail'),
              icon: Icons.center_focus_strong_rounded,
              emphasized: _spotlightActive,
            ),
            VenireStageStatusChip(
              label: toolbarDock,
              icon: Icons.dock_rounded,
            ),
            if (hoverToRestore)
              VenireStageStatusChip(
                label: 'Hover ${hoverDelayMs}ms',
                icon: Icons.mouse_rounded,
              ),
          ],
        ),
        const SizedBox(height: 10),
        SizedBox(
          height: 132,
          child: Row(
            children: [
              Expanded(
                flex: _spotlightActive && overflowSidebar ? 10 : 7,
                child: GestureDetector(
                  key: const ValueKey('spotlight_stage_canvas'),
                  onTap: () => setState(() {
                    _spotlightActive = !_spotlightActive;
                    _debugLog = _spotlightActive
                        ? ptiloL10n(
                            context,
                            '进入聚光灯（上下文：$_activeContext）',
                            'Entered spotlight ($_activeContext)',
                          )
                        : ptiloL10n(
                            context,
                            seamlessExit ? '无缝退出聚光灯' : '退出聚光灯并返回详情栏',
                            seamlessExit ? 'Seamless exit' : 'Exited spotlight',
                          );
                  }),
                  child: Stack(
                    fit: StackFit.expand,
                    children: [
                      const VenireStageArtworkTile(seed: 4, radius: 16),
                      if (_spotlightActive && showToolbar)
                        Align(
                          alignment: switch (toolbarDock) {
                            'LEFT' => Alignment.centerLeft,
                            'RIGHT' => Alignment.centerRight,
                            _ => Alignment.bottomCenter,
                          },
                          child: Padding(
                            padding: const EdgeInsets.all(8),
                            child: buildToolbarPill(),
                          ),
                        ),
                    ],
                  ),
                ),
              ),
              if (!(_spotlightActive && overflowSidebar)) ...[
                const SizedBox(width: 8),
                AnimatedContainer(
                  duration: VenireMotion.defaultEffects,
                  width: _spotlightActive ? 42 : 96,
                  padding: const EdgeInsets.all(8),
                  decoration: BoxDecoration(
                    color: scheme.surfaceContainerHighest,
                    borderRadius: BorderRadius.circular(14),
                  ),
                  child: Column(
                    crossAxisAlignment: CrossAxisAlignment.start,
                    children: [
                      Container(
                        height: 8,
                        width: 44,
                        decoration: BoxDecoration(
                          color: scheme.primary.withValues(alpha: 0.55),
                          borderRadius: BorderRadius.circular(999),
                        ),
                      ),
                      const SizedBox(height: 6),
                      Container(
                        height: 6,
                        width: double.infinity,
                        decoration: BoxDecoration(
                          color: scheme.outlineVariant,
                          borderRadius: BorderRadius.circular(999),
                        ),
                      ),
                      const Spacer(),
                      Text(
                        _spotlightActive
                            ? (collapsedDefault ? '折叠' : '缩窄')
                            : ptiloL10n(context, '详情栏', 'Panel'),
                        maxLines: 1,
                        overflow: TextOverflow.ellipsis,
                        style: tt.labelSmall?.copyWith(fontSize: 9),
                      ),
                    ],
                  ),
                ),
              ],
            ],
          ),
        ),
        if (_debugLog != null) ...[
          const SizedBox(height: 6),
          Text(
            _debugLog!,
            key: const ValueKey('spotlight_stage_debug_log'),
            style: tt.labelSmall?.copyWith(
              color: scheme.primary,
              fontWeight: FontWeight.w700,
            ),
          ),
        ],
      ],
    );

    final controls = Column(
      crossAxisAlignment: CrossAxisAlignment.start,
      children: [
        Text(
          ptiloL10n(context, '聚光灯工具栏停靠位置', 'Spotlight Toolbar Dock'),
          style: tt.labelLarge?.copyWith(fontWeight: FontWeight.w800),
        ),
        const SizedBox(height: 6),
        PtiloConnectedPillGroup<String>(
          keyPrefix: 'spotlight_dock',
          selectedValue: toolbarDock,
          onSelected: (v) =>
              _store.setValue('cards.detailMediaSpotlightToolbarDock', v),
          options: [
            (
              value: 'ABOVE_RESTORE',
              label: ptiloL10n(context, '图片正下方', 'Bottom Center'),
              icon: null,
            ),
            (
              value: 'LEFT',
              label: ptiloL10n(context, '左侧边', 'Left'),
              icon: null,
            ),
            (
              value: 'RIGHT',
              label: ptiloL10n(context, '右侧边', 'Right'),
              icon: null,
            ),
          ],
        ),
        const SizedBox(height: 10),
        PtiloSegmentedSwitchTile(
          tileKey: const ValueKey('spotlight_default_switch'),
          index: 0,
          count: 6,
          icon: Icons.center_focus_strong_rounded,
          title: ptiloL10n(context, '默认启用媒体聚光灯', 'Enable Spotlight by Default'),
          value: defaultExpanded,
          onChanged: (v) =>
              _store.setValue('cards.detailMediaSpotlightDefault', v),
        ),
        PtiloSegmentedSwitchTile(
          index: 1,
          count: 6,
          icon: Icons.fullscreen_rounded,
          title: ptiloL10n(context, '展开时越过侧栏铺满舞台', 'Overflow Over Sidebar'),
          value: overflowSidebar,
          onChanged: (v) =>
              _store.setValue('cards.detailMediaSpotlightOverflowSidebar', v),
        ),
        PtiloSegmentedSwitchTile(
          index: 2,
          count: 6,
          icon: Icons.tune_rounded,
          title: ptiloL10n(context, '显示快捷工具条', 'Show Floating Toolbar'),
          value: showToolbar,
          onChanged: (v) =>
              _store.setValue('cards.detailMediaSpotlightShowToolbar', v),
        ),
        PtiloSegmentedSwitchTile(
          index: 3,
          count: 6,
          icon: Icons.mouse_rounded,
          title: ptiloL10n(context, '悬停自动恢复侧栏', 'Hover to Restore Panel'),
          value: hoverToRestore,
          onChanged: (v) =>
              _store.setValue('cards.detailMediaSpotlightHoverToRestore', v),
        ),
        PtiloSegmentedSwitchTile(
          index: 4,
          count: 6,
          icon: Icons.exit_to_app_rounded,
          title: ptiloL10n(context, '无缝退出聚光灯', 'Seamless Spotlight Exit'),
          value: seamlessExit,
          onChanged: (v) =>
              _store.setValue('cards.detailMediaSpotlightSeamlessExit', v),
        ),
        PtiloSegmentedSwitchTile(
          index: 5,
          count: 6,
          icon: Icons.view_sidebar_outlined,
          title: ptiloL10n(context, '默认折叠详情侧栏', 'Collapse Detail Panel by Default'),
          value: collapsedDefault,
          onChanged: (v) =>
              _store.setValue('cards.detailPanelCollapsedByDefault', v),
        ),
        if (hoverToRestore) ...[
          const SizedBox(height: 8),
          PtiloLabeledSliderRow(
            label: ptiloL10n(context, '悬停恢复延迟', 'Hover Restore Delay'),
            valueText: '${hoverDelayMs}ms',
            value: hoverDelayMs.toDouble(),
            min: 150,
            max: 1200,
            divisions: 21,
            onChanged: (v) => _store.setValue(
              'cards.detailMediaSpotlightHoverRestoreDelayMs',
              v.round(),
            ),
          ),
        ],
        const SizedBox(height: 8),
        PtiloLabeledSliderRow(
          label: ptiloL10n(context, '卡片网格间距', 'Card Grid Spacing'),
          valueText: '${gridSpacing}dp',
          value: gridSpacing.toDouble(),
          min: 4,
          max: 24,
          divisions: 10,
          onChanged: (v) =>
              _store.setValue('cards.cardGridSpacingDp', v.round()),
        ),
        const SizedBox(height: 6),
        Wrap(
          spacing: 6,
          runSpacing: 6,
          children: [
            VenireAnimatedPill(
              label: switch (tagDisplayMode) {
                PtiloCardTagDisplayMode.off => ptiloL10n(
                  context,
                  '卡片标签：关闭',
                  'Card Tags: Off',
                ),
                PtiloCardTagDisplayMode.favoritesOnly => ptiloL10n(
                  context,
                  '卡片标签：仅已收藏',
                  'Card Tags: Favorites',
                ),
                PtiloCardTagDisplayMode.all => ptiloL10n(
                  context,
                  '卡片标签：全部',
                  'Card Tags: All',
                ),
              },
              selected: showTags,
              onTap: () {
                final next = switch (tagDisplayMode) {
                  PtiloCardTagDisplayMode.off =>
                    PtiloCardTagDisplayMode.favoritesOnly,
                  PtiloCardTagDisplayMode.favoritesOnly =>
                    PtiloCardTagDisplayMode.all,
                  PtiloCardTagDisplayMode.all => PtiloCardTagDisplayMode.off,
                };
                savePtiloCardTagDisplayMode(_store, next);
              },
            ),
            VenireAnimatedPill(
              label: ptiloL10n(context, '卡片显示角标', 'Show Card Badges'),
              selected: showBadges,
              onTap: () => _store.setValue('cards.cardShowBadges', !showBadges),
            ),
            for (final ctx in _contexts)
              VenireAnimatedPill(
                label: ptiloL10n(context, ctx.zh, ctx.en),
                selected: _activeContext == ctx.id,
                onTap: () => setState(() => _activeContext = ctx.id),
              ),
          ],
        ),
      ],
    );

    return VenirePreviewStage(
      key: const ValueKey('spotlight_preview_stage'),
      title: ptiloL10n(
        context,
        '详情媒体聚光灯与卡片细节工坊',
        'Detail Media Spotlight & Card Polish Studio',
      ),
      subtitle: ptiloL10n(
        context,
        '点击画布可实时演练聚光灯展开/收起、工具栏停靠与越栏铺满',
        'Tap canvas to test spotlight expand/collapse, toolbar dock & sidebar overflow',
      ),
      icon: Icons.center_focus_strong_rounded,
      stage: stage,
      controls: controls,
      actions: [
        FilledButton.tonalIcon(
          key: const ValueKey('spotlight_stage_toggle_btn'),
          onPressed: () => setState(() => _spotlightActive = !_spotlightActive),
          icon: VenireAutoGlyphIcon.fromIconData(_spotlightActive
                ? Icons.close_fullscreen_rounded
                : Icons.open_in_full_rounded, size: 15),
          label: Text(
            _spotlightActive
                ? ptiloL10n(context, '退出聚光灯预览', 'Exit Spotlight')
                : ptiloL10n(context, '进入聚光灯预览', 'Enter Spotlight'),
          ),
        ),
      ],
    );
  }
}

/// 顶栏元素、滚动隐藏、回顶按钮与平板分栏配置舞台：
/// 替代原 `navigation.topBar*` / `navigation.feedBackToTopFab` / `navigation.dockLabelMode` / `navigation.tablet*` 等残留 Kotlin 原始字段。
class PtiloNavigationChromeStage extends StatefulWidget {
  const PtiloNavigationChromeStage({super.key, required this.settingsStore});

  final PtiloSettingsStore settingsStore;

  @override
  State<PtiloNavigationChromeStage> createState() =>
      _PtiloNavigationChromeStageState();
}

class _PtiloNavigationChromeStageState
    extends State<PtiloNavigationChromeStage> {
  bool _simulatedScrolled = false;

  PtiloSettingsStore get _store => widget.settingsStore;

  @override
  Widget build(BuildContext context) {
    final scheme = Theme.of(context).colorScheme;
    final tt = Theme.of(context).textTheme;
    final topBarHide = _store.boolValue('navigation.topBarHideOnScroll', true);
    final bottomBarHide = _store.boolValue(
      'navigation.bottomBarHideOnScroll',
      false,
    );
    final backToTopFab = _store.boolValue('navigation.feedBackToTopFab', false);
    final showLogo = _store.boolValue('navigation.topBarShowLogo', true);
    final showSearch = _store.boolValue('navigation.topBarShowSearch', true);
    final showQuickReview = _store.boolValue(
      'navigation.topBarShowQuickReview',
      true,
    );
    final dockLabelMode = _store.stringValue(
      'navigation.dockLabelMode',
      'SELECTED_ONLY',
    );
    final dockVibrant = _store.boolValue('navigation.dockVibrant', true);
    final tabletSwap = _store.boolValue(
      'navigation.tabletDetailSwapSides',
      false,
    );
    final searchAsTab = _store.boolValue('navigation.searchAsTab', false);
    final downloadsAsTab = _store.boolValue('navigation.downloadsAsTab', false);
    final settingsAsTab = _store.boolValue('navigation.settingsAsTab', false);

    final topHidden = _simulatedScrolled && topBarHide;
    final bottomHidden = _simulatedScrolled && bottomBarHide;

    final stage = Column(
      crossAxisAlignment: CrossAxisAlignment.start,
      children: [
        Wrap(
          spacing: 6,
          runSpacing: 6,
          children: [
            VenireStageStatusChip(
              label: _simulatedScrolled
                  ? ptiloL10n(context, '已向下滚动', 'Scrolled Down')
                  : ptiloL10n(context, '位于顶部', 'At Top'),
              icon: Icons.swap_vert_rounded,
              emphasized: _simulatedScrolled,
            ),
            VenireStageStatusChip(
              label: dockLabelMode,
              icon: Icons.label_outline_rounded,
            ),
            if (tabletSwap)
              VenireStageStatusChip(
                label: ptiloL10n(context, '平板左右互换', 'Tablet Swapped'),
                icon: Icons.compare_arrows_rounded,
              ),
          ],
        ),
        const SizedBox(height: 10),
        Container(
          height: 138,
          decoration: BoxDecoration(
            color: scheme.surfaceContainerHighest.withValues(alpha: 0.45),
            borderRadius: BorderRadius.circular(16),
          ),
          clipBehavior: Clip.antiAlias,
          child: Stack(
            children: [
              Column(
                children: [
                  AnimatedContainer(
                    duration: VenireMotion.defaultEffects,
                    height: topHidden ? 0 : 34,
                    padding: const EdgeInsets.symmetric(horizontal: 10),
                    color: scheme.surfaceBright,
                    child: topHidden
                        ? const SizedBox.shrink()
                        : Row(
                            children: [
                              if (showLogo) ...[
                                GlyphIcon(AppGlyphs.sparkle, fill: 1.0, size: 14, color: scheme.primary),
                                const SizedBox(width: 6),
                              ],
                              if (showSearch)
                                Expanded(
                                  child: Container(
                                    height: 20,
                                    padding: const EdgeInsets.symmetric(
                                      horizontal: 8,
                                    ),
                                    decoration: BoxDecoration(
                                      color: scheme.surfaceContainerHigh,
                                      borderRadius: BorderRadius.circular(999),
                                    ),
                                    alignment: Alignment.centerLeft,
                                    child: Text(
                                      ptiloL10n(context, '搜索...', 'Search...'),
                                      style: tt.labelSmall?.copyWith(fontSize: 9),
                                    ),
                                  ),
                                )
                              else
                                const Spacer(),
                              if (showQuickReview) ...[
                                const SizedBox(width: 6),
                                GlyphIcon(AppGlyphs.bolt, size: 14, color: scheme.tertiary),
                              ],
                            ],
                          ),
                  ),
                  Expanded(
                    child: Padding(
                      padding: const EdgeInsets.all(8),
                      child: Row(
                        children: tabletSwap
                            ? [
                                Expanded(
                                  flex: 4,
                                  child: Container(
                                    decoration: BoxDecoration(
                                      color: scheme.secondaryContainer
                                          .withValues(alpha: 0.7),
                                      borderRadius: BorderRadius.circular(10),
                                    ),
                                    alignment: Alignment.center,
                                    child: Text(
                                      ptiloL10n(context, '详情', 'Detail'),
                                      style: tt.labelSmall?.copyWith(fontSize: 9),
                                    ),
                                  ),
                                ),
                                const SizedBox(width: 6),
                                const Expanded(
                                  flex: 6,
                                  child: VenireStageArtworkTile(
                                    seed: 1,
                                    radius: 10,
                                  ),
                                ),
                              ]
                            : [
                                const Expanded(
                                  flex: 6,
                                  child: VenireStageArtworkTile(
                                    seed: 1,
                                    radius: 10,
                                  ),
                                ),
                                const SizedBox(width: 6),
                                Expanded(
                                  flex: 4,
                                  child: Container(
                                    decoration: BoxDecoration(
                                      color: scheme.secondaryContainer
                                          .withValues(alpha: 0.7),
                                      borderRadius: BorderRadius.circular(10),
                                    ),
                                    alignment: Alignment.center,
                                    child: Text(
                                      ptiloL10n(context, '详情', 'Detail'),
                                      style: tt.labelSmall?.copyWith(fontSize: 9),
                                    ),
                                  ),
                                ),
                              ],
                      ),
                    ),
                  ),
                  AnimatedContainer(
                    duration: VenireMotion.defaultEffects,
                    height: bottomHidden ? 0 : 28,
                    margin: EdgeInsets.fromLTRB(
                      24,
                      0,
                      24,
                      bottomHidden ? 0 : 6,
                    ),
                    decoration: BoxDecoration(
                      color: dockVibrant
                          ? scheme.primaryContainer
                          : scheme.surfaceContainerHigh,
                      borderRadius: BorderRadius.circular(999),
                    ),
                    child: bottomHidden
                        ? const SizedBox.shrink()
                        : Row(
                            mainAxisAlignment: MainAxisAlignment.spaceEvenly,
                            children: [
                              _miniDockItem(
                                context,
                                Icons.explore_rounded,
                                ptiloL10n(context, '推荐', 'Home'),
                                selected: true,
                                labelMode: dockLabelMode,
                              ),
                              _miniDockItem(
                                context,
                                Icons.bookmark_rounded,
                                ptiloL10n(context, '收藏', 'Lib'),
                                selected: false,
                                labelMode: dockLabelMode,
                              ),
                              if (searchAsTab)
                                _miniDockItem(
                                  context,
                                  Icons.search_rounded,
                                  ptiloL10n(context, '搜索', 'Find'),
                                  selected: false,
                                  labelMode: dockLabelMode,
                                ),
                              if (downloadsAsTab)
                                _miniDockItem(
                                  context,
                                  Icons.download_rounded,
                                  ptiloL10n(context, '下载', 'DL'),
                                  selected: false,
                                  labelMode: dockLabelMode,
                                ),
                              if (settingsAsTab)
                                _miniDockItem(
                                  context,
                                  Icons.settings_rounded,
                                  ptiloL10n(context, '设置', 'Set'),
                                  selected: false,
                                  labelMode: dockLabelMode,
                                ),
                            ],
                          ),
                  ),
                ],
              ),
              if (backToTopFab && _simulatedScrolled)
                Positioned(
                  right: 10,
                  bottom: bottomHidden ? 10 : 40,
                  child: Container(
                    key: const ValueKey('nav_stage_back_to_top_fab'),
                    padding: const EdgeInsets.all(6),
                    decoration: BoxDecoration(
                      color: scheme.primary,
                      shape: BoxShape.circle,
                    ),
                    child: GlyphIcon(AppGlyphs.arrowUp, size: 13, color: scheme.onPrimary),
                  ),
                ),
            ],
          ),
        ),
      ],
    );

    final controls = Column(
      crossAxisAlignment: CrossAxisAlignment.start,
      children: [
        Text(
          ptiloL10n(context, 'Dock 标签显示策略', 'Dock Label Mode'),
          style: tt.labelLarge?.copyWith(fontWeight: FontWeight.w800),
        ),
        const SizedBox(height: 6),
        PtiloConnectedPillGroup<String>(
          keyPrefix: 'nav_dock_label_mode',
          selectedValue: dockLabelMode,
          onSelected: (v) => _store.setValue('navigation.dockLabelMode', v),
          options: [
            (
              value: 'ALWAYS',
              label: ptiloL10n(context, '始终显示', 'Always'),
              icon: null,
            ),
            (
              value: 'SELECTED_ONLY',
              label: ptiloL10n(context, '仅选中项', 'Selected'),
              icon: null,
            ),
            (
              value: 'ICON_ONLY',
              label: ptiloL10n(context, '纯图标', 'Icon Only'),
              icon: null,
            ),
          ],
        ),
        const SizedBox(height: 10),
        PtiloSegmentedSwitchTile(
          tileKey: const ValueKey('nav_topbar_hide_on_scroll'),
          index: 0,
          count: 5,
          icon: Icons.vertical_align_top_rounded,
          title: ptiloL10n(context, '滚动时自动隐藏顶栏', 'Hide Top Bar on Scroll'),
          value: topBarHide,
          onChanged: (v) => _store.setValue('navigation.topBarHideOnScroll', v),
        ),
        PtiloSegmentedSwitchTile(
          index: 1,
          count: 5,
          icon: Icons.vertical_align_bottom_rounded,
          title: ptiloL10n(context, '滚动时自动隐藏底栏', 'Hide Bottom Bar on Scroll'),
          value: bottomBarHide,
          onChanged: (v) =>
              _store.setValue('navigation.bottomBarHideOnScroll', v),
        ),
        PtiloSegmentedSwitchTile(
          tileKey: const ValueKey('nav_back_to_top_fab_switch'),
          index: 2,
          count: 5,
          icon: Icons.arrow_upward_rounded,
          title: ptiloL10n(context, '瀑布流显示一键回顶按钮', 'Show Back-to-Top FAB'),
          value: backToTopFab,
          onChanged: (v) => _store.setValue('navigation.feedBackToTopFab', v),
        ),
        PtiloSegmentedSwitchTile(
          index: 3,
          count: 5,
          icon: Icons.palette_outlined,
          title: ptiloL10n(context, 'Dock 启用高饱和主题容器色', 'Vibrant Dock Container'),
          value: dockVibrant,
          onChanged: (v) => _store.setValue('navigation.dockVibrant', v),
        ),
        PtiloSegmentedSwitchTile(
          index: 4,
          count: 5,
          icon: Icons.compare_arrows_rounded,
          title: ptiloL10n(context, '平板分栏左右互换', 'Swap Tablet Split Sides'),
          value: tabletSwap,
          onChanged: (v) =>
              _store.setValue('navigation.tabletDetailSwapSides', v),
        ),
        const SizedBox(height: 8),
        Wrap(
          spacing: 6,
          runSpacing: 6,
          children: [
            VenireAnimatedPill(
              label: ptiloL10n(context, '顶栏 Logo', 'Top Logo'),
              selected: showLogo,
              onTap: () =>
                  _store.setValue('navigation.topBarShowLogo', !showLogo),
            ),
            VenireAnimatedPill(
              label: ptiloL10n(context, '顶栏搜索', 'Top Search'),
              selected: showSearch,
              onTap: () =>
                  _store.setValue('navigation.topBarShowSearch', !showSearch),
            ),
            VenireAnimatedPill(
              label: ptiloL10n(context, '顶栏回顾', 'Top Review'),
              selected: showQuickReview,
              onTap: () => _store.setValue(
                'navigation.topBarShowQuickReview',
                !showQuickReview,
              ),
            ),
            VenireAnimatedPill(
              label: ptiloL10n(context, '搜索作为 Tab', 'Search Tab'),
              selected: searchAsTab,
              onTap: () =>
                  _store.setValue('navigation.searchAsTab', !searchAsTab),
            ),
            VenireAnimatedPill(
              label: ptiloL10n(context, '下载作为 Tab', 'Downloads Tab'),
              selected: downloadsAsTab,
              onTap: () =>
                  _store.setValue('navigation.downloadsAsTab', !downloadsAsTab),
            ),
            VenireAnimatedPill(
              label: ptiloL10n(context, '设置作为 Tab', 'Settings Tab'),
              selected: settingsAsTab,
              onTap: () =>
                  _store.setValue('navigation.settingsAsTab', !settingsAsTab),
            ),
          ],
        ),
      ],
    );

    return VenirePreviewStage(
      key: const ValueKey('navigation_chrome_stage'),
      title: ptiloL10n(
        context,
        '顶栏元素、滚动隐藏与平板布局演练台',
        'Top Bar, Scroll-Hide & Tablet Layout Simulator',
      ),
      subtitle: ptiloL10n(
        context,
        '点击「模拟滚动」可实时测试顶/底栏隐藏与回顶 FAB 触发',
        'Tap Simulate Scroll to verify bar auto-hide and Back-to-Top FAB live',
      ),
      icon: Icons.view_quilt_rounded,
      stage: stage,
      controls: controls,
      actions: [
        FilledButton.tonalIcon(
          key: const ValueKey('nav_stage_scroll_btn'),
          onPressed: () =>
              setState(() => _simulatedScrolled = !_simulatedScrolled),
          icon: VenireAutoGlyphIcon.fromIconData(_simulatedScrolled
                ? Icons.arrow_upward_rounded
                : Icons.arrow_downward_rounded, size: 15),
          label: Text(
            _simulatedScrolled
                ? ptiloL10n(context, '回到顶部', 'Scroll to Top')
                : ptiloL10n(context, '模拟向下滚动', 'Simulate Scroll'),
          ),
        ),
      ],
    );
  }

  Widget _miniDockItem(
    BuildContext context,
    IconData icon,
    String label, {
    required bool selected,
    required String labelMode,
  }) {
    final scheme = Theme.of(context).colorScheme;
    final showText =
        labelMode == 'ALWAYS' || (labelMode == 'SELECTED_ONLY' && selected);
    return Row(
      mainAxisSize: MainAxisSize.min,
      children: [
        VenireAutoGlyphIcon.fromIconData(icon, size: 12, color: selected ? scheme.primary : scheme.onSurfaceVariant),
        if (showText) ...[
          const SizedBox(width: 3),
          Text(
            label,
            style: Theme.of(context).textTheme.labelSmall?.copyWith(
              fontSize: 9,
              fontWeight: selected ? FontWeight.w800 : FontWeight.w500,
              color: selected ? scheme.primary : scheme.onSurfaceVariant,
            ),
          ),
        ],
      ],
    );
  }
}
