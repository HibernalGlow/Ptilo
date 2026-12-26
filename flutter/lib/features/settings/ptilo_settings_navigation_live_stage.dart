import 'dart:async';

import 'package:flutter/material.dart';
import 'package:ptilo_flutter/core/ptilo_vector_icons.dart';
import 'package:ptilo_flutter/features/dialogs/ptilo_dock_customization_dialog.dart';
import 'package:ptilo_flutter/features/settings/ptilo_cards_setting_controls.dart';
import 'package:ptilo_flutter/features/settings/ptilo_cards_setting_entries.dart';
import 'package:ptilo_flutter/features/settings/ptilo_settings_l10n.dart';
import 'package:ptilo_flutter/features/settings/ptilo_settings_outline_catalog.dart';
import 'package:ptilo_flutter/features/settings/ptilo_settings_store.dart';
import 'package:ptilo_flutter/shell/ptilo_navigation_shell.dart';
import 'package:ptilo_flutter/shell/ptilo_site_logo.dart';
import 'package:ptilo_flutter/shell/ptilo_ui_layout_mode.dart';
import 'package:ptilo_flutter/shell/ptilo_virtual_top_bar_settings_page.dart';
import 'package:ptilo_flutter/shell/ptilo_workspace_entry_placement.dart';
import 'package:ptilo_flutter/shell/ptilo_workspace_switcher.dart';
import 'package:venire_design_system/venire_design_system.dart';
import 'package:venire_settings_kit/venire_settings_kit.dart';
import 'package:venire_shell_ui/venire_shell_ui.dart';
import 'package:venire_workspace_bubbles/venire_workspace_bubbles.dart';

part 'ptilo_settings_navigation_glyphs.dart';
part 'ptilo_settings_navigation_workspaces.dart';

/// 导航与 Dock 实时预览舞台：
/// 直接复用真实底栏组件 [VenireFloatingNavigation]、真实品牌标识 [PtiloBrandLogo]
/// 与真实信息流作品卡 [PtiloRealArtworkPreviewCard] 预览顶栏、Dock/侧栏与工作区气泡。
class PtiloNavigationLiveStage extends StatefulWidget {
  const PtiloNavigationLiveStage({
    super.key,
    required this.settingsStore,
    required this.sidebarExpanded,
    required this.onToggleSidebarExpanded,
  });

  final PtiloSettingsStore settingsStore;
  final bool sidebarExpanded;
  final VoidCallback onToggleSidebarExpanded;

  @override
  State<PtiloNavigationLiveStage> createState() =>
      _PtiloNavigationLiveStageState();
}

class _PtiloNavigationLiveStageState extends State<PtiloNavigationLiveStage> {
  PtiloSettingsStore get _store => widget.settingsStore;

  PtiloNavigationEntry? _openEntry;

  VenireSettingPageScrollSpyController? _spy;

  @override
  void didChangeDependencies() {
    super.didChangeDependencies();
    final spy = VenireSettingScrollSpyScope.maybeOf(context);
    if (identical(spy, _spy)) return;
    _spy?.highlightedSectionId.removeListener(_jumpToEntry);
    _spy = spy;
    _spy?.highlightedSectionId.addListener(_jumpToEntry);
    _openEntry = _highlightedEntry ?? _openEntry;
  }

  PtiloNavigationEntry? get _highlightedEntry {
    final id = _spy?.highlightedSectionId.value;
    return PtiloNavigationEntry.values.where((e) => e.id == id).firstOrNull;
  }

  void _jumpToEntry() {
    final entry = _highlightedEntry;
    if (entry != null) setState(() => _openEntry = entry);
  }

  void _toggleEntry(PtiloNavigationEntry id) {
    setState(() => _openEntry = _openEntry == id ? null : id);
  }

  @override
  void dispose() {
    _spy?.highlightedSectionId.removeListener(_jumpToEntry);
    super.dispose();
  }

  @override
  Widget build(BuildContext context) {
    final workspace = PtiloWorkspaceSwitcherScope.maybeOf(context);
    return ListenableBuilder(
      listenable: Listenable.merge([_store, workspace?.registry]),
      builder: (context, _) => _buildStage(context, workspace),
    );
  }

  Widget _buildStage(
    BuildContext context,
    PtiloWorkspaceSwitcherScope? workspace,
  ) {
    final shell = VenireShellScope.maybeOf(context);
    final switcher = shell != null && shell.modules.length > 1 ? shell : null;
    final host = VenireHostSettings.maybeBuild(context);
    final showVenire = switcher != null || host != null;
    final scheme = Theme.of(context).colorScheme;
    final tt = Theme.of(context).textTheme;
    final strings = ptiloSettingTranslations(context).ptilo;

    final uiLayoutMode = PtiloUiLayoutMode.fromStorage(
      _store.stringValue(kPtiloUiLayoutModeKey, 'AUTO'),
    );
    final dockStyle = PtiloDockStyle.fromStorage(
      _store.stringValue('navigation.dock.style', 'FLOATING_BOTTOM'),
    );
    final railStyle = _store.stringValue(
      'navigation.sideRailStyle',
      'FLOATING_ISLAND',
    );
    final compactTopBar = _store.boolValue('navigation.compactTopBar', false);
    final quickReviewInBubble = _store.boolValue(
      'navigation.quickReviewInBubble',
      true,
    );
    final mobileBubblePlacement = MobileBubblePlacement.fromSetting(
      _store.stringValue(
        'navigation.mobileBubblePlacement',
        MobileBubblePlacement.floatingAboveDock.settingValue,
      ),
    );
    final floatingStageStyle = _store.stringValue(
      'navigation.floatingStageStyle',
      'floating',
    );
    final singleBubbleFullscreen =
        _store
            .stringValue('navigation.singleBubbleWindowMode', 'FULLSCREEN')
            .trim()
            .toUpperCase() !=
        'FLOATING';
    final restoreBubbles = _store.boolValue(
      'navigation.restoreBubblesOnStartup',
      true,
    );
    final predictiveBack = _store.boolValue(
      'navigation.predictiveBackEnabled',
      true,
    );
    final confirmExit = _store.boolValue('navigation.confirmExitEnabled', true);
    final useUnifiedSiteGlyphs = _store.boolValue(
      kPtiloUseUnifiedSiteGlyphIconsKey,
      true,
    );
    final tactileDockCluster = _store.boolValue(
      'navigation.tactileDockCluster',
      false,
    );
    final maxLiveSites = resolvePtiloMaxLiveSites(_store);

    final isSideRail = dockStyle == PtiloDockStyle.sideRail;
    final isDockedBottom = dockStyle == PtiloDockStyle.dockedBottom;

    const sampleTabs = [
      PtiloTab.recommend,
      PtiloTab.discover,
      PtiloTab.following,
      PtiloTab.me,
    ];

    final realBottomDock = FittedBox(
      fit: BoxFit.scaleDown,
      child: IgnorePointer(
        child: VenireFloatingNavigation(
          reduceMotion: true,
          visible: true,
          selectedIndex: 0,
          style: isDockedBottom
              ? VenireDockStyle.expressiveDocked
              : VenireDockStyle.expressiveFloating,
          labelMode: widget.sidebarExpanded
              ? VenireDockLabelMode.always
              : VenireDockLabelMode.selectedOnly,
          onDestinationSelected: (_) {},
          destinations: [
            for (final tab in sampleTabs)
              VenireFloatingDestination(
                label: tab.labelT,
                glyph: tab.glyph,
                icon: PtiloVectorIcon(tab.icon, size: 20, filled: false),
                selectedIcon: PtiloVectorIcon(
                  tab.selectedIcon,
                  size: 20,
                  filled: true,
                ),
              ),
          ],
        ),
      ),
    );

    final stageCanvas = Column(
      mainAxisSize: MainAxisSize.min,
      crossAxisAlignment: CrossAxisAlignment.stretch,
      spacing: 8,
      children: [
        if (showVenire) _venireTarget(context, switcher),
        _navigationHeader(
          context,
          workspace: workspace,
          compact: compactTopBar,
          showBubble: mobileBubblePlacement == MobileBubblePlacement.inTopBar,
        ),
        SizedBox(
          height: 194,
          child: Stack(
            children: [
              Column(
                children: [
                  Expanded(
                    child: Row(
                      crossAxisAlignment: CrossAxisAlignment.stretch,
                      children: [
                        if (isSideRail) ...[
                          VenirePreviewTarget(
                            id: 'dock_style',
                            child: Container(
                              width: widget.sidebarExpanded ? 76 : 40,
                              padding: const EdgeInsets.symmetric(
                                horizontal: 6,
                                vertical: 8,
                              ),
                              decoration: ShapeDecoration(
                                color: scheme.surfaceContainerHigh,
                                shape: RoundedSuperellipseBorder(
                                  borderRadius: BorderRadius.circular(
                                    railStyle == 'CLASSIC_RAIL' ? 10 : 18,
                                  ),
                                ),
                              ),
                              child: Column(
                                mainAxisAlignment:
                                    MainAxisAlignment.spaceEvenly,
                                children: [
                                  for (var i = 0; i < 3; i++)
                                    Row(
                                      mainAxisAlignment:
                                          MainAxisAlignment.center,
                                      children: [
                                        PtiloVectorIcon(
                                          sampleTabs[i].icon,
                                          size: 16,
                                          filled: i == 0,
                                          color: i == 0
                                              ? scheme.primary
                                              : scheme.onSurfaceVariant,
                                        ),
                                        if (widget.sidebarExpanded) ...[
                                          const SizedBox(width: 4),
                                          Flexible(
                                            child: Text(
                                              sampleTabs[i].labelT,
                                              maxLines: 1,
                                              overflow: TextOverflow.ellipsis,
                                              style: tt.labelSmall?.copyWith(
                                                fontSize: 10,
                                                fontWeight: i == 0
                                                    ? FontWeight.w800
                                                    : FontWeight.w500,
                                              ),
                                            ),
                                          ),
                                        ],
                                      ],
                                    ),
                                ],
                              ),
                            ),
                          ),
                          const SizedBox(width: 8),
                        ],
                        Expanded(
                          child: Row(
                            children: [
                              Expanded(
                                child: PtiloRealArtworkPreviewCard(
                                  store: _store,
                                  infoStyle: PtiloCardInfoStyle.minimal,
                                  aspectMode: PtiloCardAspectMode.square,
                                  artwork: ptiloSamplePreviewArtwork,
                                  maxWidth: 184,
                                  minWidth: 104,
                                  height: 140,
                                  centered: false,
                                ),
                              ),
                              const SizedBox(width: 8),
                              Expanded(
                                child: PtiloRealArtworkPreviewCard(
                                  store: _store,
                                  infoStyle: PtiloCardInfoStyle.minimal,
                                  aspectMode: PtiloCardAspectMode.square,
                                  artwork: ptiloSamplePreviewArtworkClean,
                                  bookmarked: false,
                                  maxWidth: 184,
                                  minWidth: 104,
                                  height: 140,
                                  centered: false,
                                ),
                              ),
                            ],
                          ),
                        ),
                      ],
                    ),
                  ),
                  if (isDockedBottom) ...[
                    const SizedBox(height: 6),
                    VenirePreviewTarget(
                      id: 'dock_style',
                      child: realBottomDock,
                    ),
                  ],
                ],
              ),
              if (!isSideRail && !isDockedBottom)
                Align(
                  alignment: Alignment.bottomCenter,
                  child: VenirePreviewTarget(
                    id: 'dock_style',
                    child: realBottomDock,
                  ),
                ),
              Positioned(
                right: 6,
                bottom: isSideRail ? 6 : 64,
                child: VenirePreviewTarget(
                  id: 'bubbles',
                  child: Container(
                    padding: const EdgeInsets.symmetric(
                      horizontal: 10,
                      vertical: 5,
                    ),
                    decoration: BoxDecoration(
                      color: quickReviewInBubble
                          ? scheme.tertiaryContainer
                          : scheme.surfaceContainerHighest,
                      borderRadius: BorderRadius.circular(999),
                    ),
                    child: Text(
                      quickReviewInBubble
                          ? ptiloL10n(context, '气泡开', 'Bubble On')
                          : ptiloL10n(context, '气泡关', 'Bubble Off'),
                      style: tt.labelSmall?.copyWith(
                        fontSize: 10,
                        color: quickReviewInBubble
                            ? scheme.onTertiaryContainer
                            : scheme.onSurfaceVariant,
                        fontWeight: FontWeight.w700,
                      ),
                    ),
                  ),
                ),
              ),
            ],
          ),
        ),
      ],
    );

    return VenireSettingsLivePreview(
      // 宽屏用彩色引线完整标注，窄屏自动切换为同色编号；真开关原位直操。
      overflow: VenireLivePreviewOverflow.callout,
      key: const ValueKey('navigation_live_preview'),
      strings: VenireLivePreviewStrings(
        show: ptiloL10n(context, '启用', 'Enable'),
        hidden: ptiloL10n(context, '关闭', 'Off'),
        close: ptiloL10n(context, '关闭', 'Close'),
        tapToToggle: ptiloL10n(context, '点击开关', 'Tap to toggle'),
      ),
      items: [
        if (workspace != null) _workspaceItem(context, workspace),
        if (showVenire) _venireItem(context, switcher, host),
        VenireLivePreviewItem(
          id: 'site_glyph_icons',
          label: ptiloL10n(context, '统一站点 Glyph 图标', 'Unified Site Glyph Icons'),
          importance: 3,
          bentoWeight: 1.8,
          visible: true,
          placement: VenireLivePreviewPlacement.callout,
          editorBuilder: (_) => Padding(
            padding: const EdgeInsets.only(top: 6),
            child: Column(
              mainAxisSize: MainAxisSize.min,
              crossAxisAlignment: CrossAxisAlignment.start,
              spacing: 8,
              children: [
                Wrap(
                  spacing: 6,
                  runSpacing: 6,
                  crossAxisAlignment: WrapCrossAlignment.center,
                  children: [
                    PtiloExpressiveToggleChip(
                      key: const ValueKey('stage_unified_site_glyph_toggle'),
                      label: useUnifiedSiteGlyphs
                          ? ptiloL10n(
                              context,
                              '统一 Glyph 图标（按原轮廓重绘）',
                              'Unified Glyph Icons',
                            )
                          : ptiloL10n(
                              context,
                              '使用网站原始图标',
                              'Original Site Icons',
                            ),
                      icon: Icons.auto_awesome_mosaic_rounded,
                      selected: useUnifiedSiteGlyphs,
                      accentColor: scheme.primary,
                      onTap: () => unawaited(
                        _store.setValue(
                          kPtiloUseUnifiedSiteGlyphIconsKey,
                          !useUnifiedSiteGlyphs,
                        ),
                      ),
                    ),
                  ],
                ),
                PtiloSiteIconStyleScope(
                  useUnifiedGlyph: useUnifiedSiteGlyphs,
                  child: Wrap(
                    spacing: 8,
                    runSpacing: 6,
                    children: [
                      for (final key in const [
                        'pixiv',
                        'danbooru',
                        'pawchive',
                        'e621',
                        'sankaku',
                        'arena',
                      ])
                        Container(
                          width: 28,
                          height: 28,
                          alignment: Alignment.center,
                          decoration: BoxDecoration(
                            color: scheme.surfaceContainerHigh,
                            borderRadius: BorderRadius.circular(8),
                          ),
                          child: IconTheme(
                            data: IconThemeData(color: scheme.onSurface),
                            child: PtiloSiteLogoMark(
                              siteKey: key,
                              size: 18,
                            ),
                          ),
                        ),
                    ],
                  ),
                ),
              ],
            ),
          ),
        ),
        VenireLivePreviewItem(
          id: 'ui_layout_mode',
          label: ptiloL10n(
            context,
            '界面布局模式（${PtiloUiLayoutMode.shortcutHint}）',
            'UI Layout (${PtiloUiLayoutMode.shortcutHint})',
          ),
          importance: 3,
          bentoWeight: 1.65,
          visible: true,
          placement: VenireLivePreviewPlacement.callout,
          editorBuilder: (_) => Padding(
            padding: const EdgeInsets.only(top: 6),
            child: ConnectedButtonGroup.singleSelect<PtiloUiLayoutMode>(
              key: const ValueKey('stage_ui_layout_mode_group'),
              size: ConnectedButtonSize.xs,
              selected: uiLayoutMode,
              options: [
                ConnectedButtonOption(
                  value: PtiloUiLayoutMode.auto,
                  icon: const GlyphIcon(AppGlyphs.devices, size: 15),
                  label: Text(ptiloL10n(context, '自动', 'Auto')),
                ),
                ConnectedButtonOption(
                  value: PtiloUiLayoutMode.mobile,
                  icon: const VenireAutoGlyphIcon.fromIconData(
                    Icons.smartphone_rounded,
                    size: 15,
                  ),
                  label: Text(ptiloL10n(context, '移动端', 'Mobile')),
                ),
                ConnectedButtonOption(
                  value: PtiloUiLayoutMode.desktop,
                  icon: const VenireAutoGlyphIcon.fromIconData(
                    Icons.desktop_windows_rounded,
                    size: 15,
                  ),
                  label: Text(ptiloL10n(context, '桌面端', 'Desktop')),
                ),
              ],
              onChanged: (mode) => unawaited(
                _store.setValue(kPtiloUiLayoutModeKey, mode.storageValue),
              ),
            ),
          ),
        ),
        VenireLivePreviewItem(
          id: 'dock_style',
          label: ptiloL10n(context, 'Dock 与侧栏形态', 'Dock & Rail Morphology'),
          importance: 3,
          bentoWeight: 2.15,
          visible: true,
          editorBuilder: (_) => Column(
            mainAxisSize: MainAxisSize.min,
            crossAxisAlignment: CrossAxisAlignment.start,
            children: [
              const SizedBox(height: 6),
              Wrap(
                spacing: 6,
                runSpacing: 6,
                children: [
                  for (final item in [
                    (
                      PtiloDockStyle.floatingBottom,
                      ptiloL10n(context, '悬浮胶囊', 'Floating'),
                    ),
                    (
                      PtiloDockStyle.dockedBottom,
                      ptiloL10n(context, '底部通栏', 'Docked'),
                    ),
                    (
                      PtiloDockStyle.sideRail,
                      ptiloL10n(context, '侧边栏', 'Side Rail'),
                    ),
                  ])
                    PtiloVisualOptionTile(
                      label: item.$2,
                      selected: dockStyle == item.$1,
                      glyph: _MiniDockMorphGlyph(
                        style: item.$1,
                        selected: dockStyle == item.$1,
                      ),
                      onTap: () {
                        unawaited(
                          _store.setValue(
                            'navigation.dock.style',
                            item.$1.storageValue,
                          ),
                        );
                        unawaited(
                          _store.setValue(
                            'navigation.dock.desktopStyle',
                            item.$1.storageValue,
                          ),
                        );
                      },
                    ),
                ],
              ),
              const SizedBox(height: 6),
              Wrap(
                spacing: 6,
                runSpacing: 6,
                crossAxisAlignment: WrapCrossAlignment.center,
                children: [
                  PtiloExpressiveToggleChip(
                    label: ptiloL10n(context, '展开导航文字', 'Expand Rail Labels'),
                    selected: widget.sidebarExpanded,
                    onTap: () {
                      widget.onToggleSidebarExpanded();
                      unawaited(
                        _store.setValue(
                          'navigation.sidebarExpanded',
                          !widget.sidebarExpanded,
                        ),
                      );
                    },
                  ),
                  PtiloExpressiveToggleChip(
                    key: const ValueKey('stage_sidebar_auto_compact_nav'),
                    label: ptiloL10n(
                      context,
                      '空间不足导航横排',
                      'Auto-Compact Nav Grid',
                    ),
                    icon: Icons.grid_view_rounded,
                    selected: _store.boolValue(
                      'navigation.sidebarAutoCompactNav',
                      false,
                    ),
                    accentColor: scheme.secondary,
                    onTap: () => unawaited(
                      _store.setValue(
                        'navigation.sidebarAutoCompactNav',
                        !_store.boolValue(
                          'navigation.sidebarAutoCompactNav',
                          false,
                        ),
                      ),
                    ),
                  ),
                  PtiloExpressiveToggleChip(
                    key: const ValueKey('stage_tactile_dock_cluster'),
                    label: ptiloL10n(
                      context,
                      '触感停靠积木',
                      'Tactile Dock Cluster',
                    ),
                    icon: Icons.widgets_rounded,
                    selected: tactileDockCluster,
                    accentColor: scheme.tertiary,
                    onTap: () => unawaited(
                      _store.setValue(
                        'navigation.tactileDockCluster',
                        !tactileDockCluster,
                      ),
                    ),
                  ),
                  Builder(
                    builder: (btnCtx) => FilledButton.tonalIcon(
                      key: const ValueKey('stage_jump_dock_customize'),
                      style: FilledButton.styleFrom(
                        visualDensity: VisualDensity.compact,
                        tapTargetSize: MaterialTapTargetSize.shrinkWrap,
                        padding: const EdgeInsets.symmetric(
                          horizontal: 10,
                          vertical: 5,
                        ),
                      ),
                      onPressed: () => showPtiloDockCustomizationDialog(
                        btnCtx,
                        settingsStore: _store,
                      ),
                      icon: const GlyphIcon(AppGlyphs.layoutTabs, size: 15),
                      label: Text(
                        ptiloL10n(
                          context,
                          '自定义侧栏与 Tab 顺序',
                          'Customize Dock & Tabs',
                        ),
                      ),
                    ),
                  ),
                ],
              ),
            ],
          ),
        ),
        VenireLivePreviewItem(
          id: 'top_bar',
          label: ptiloL10n(context, '紧凑顶栏样式', 'Compact Top Bar'),
          importance: 3,
          bentoWeight: 1.65,
          visible: true,
          editorBuilder: (editorCtx) => Padding(
            padding: const EdgeInsets.only(top: 6),
            child: Wrap(
              spacing: 6,
              runSpacing: 6,
              crossAxisAlignment: WrapCrossAlignment.center,
              children: [
                PtiloExpressiveToggleChip(
                  label: ptiloL10n(context, '紧凑顶栏', 'Compact'),
                  selected: compactTopBar,
                  onTap: () => unawaited(
                    _store.setValue('navigation.compactTopBar', !compactTopBar),
                  ),
                ),
                OutlinedButton.icon(
                  key: const ValueKey('stage_jump_virtual_top_bar'),
                  style: OutlinedButton.styleFrom(
                    visualDensity: VisualDensity.compact,
                    tapTargetSize: MaterialTapTargetSize.shrinkWrap,
                    padding: const EdgeInsets.symmetric(
                      horizontal: 10,
                      vertical: 5,
                    ),
                  ),
                  onPressed: () => PtiloVirtualTopBarSettingsPage.open(
                    editorCtx,
                    settingsStore: _store,
                  ),
                  icon: const GlyphIcon(AppGlyphs.sliders, size: 14),
                  label: Text(
                    ptiloL10n(context, '自定义顶部功能区', 'Customize Top Bar'),
                  ),
                ),
              ],
            ),
          ),
        ),
        VenireLivePreviewItem(
          id: 'bubbles',
          label: ptiloL10n(context, '工作区气泡与摆位', 'Workspace Bubbles'),
          importance: 2,
          bentoWeight: 2.3,
          visible: true,
          editorBuilder: (_) => Column(
            mainAxisSize: MainAxisSize.min,
            crossAxisAlignment: CrossAxisAlignment.start,
            children: [
              _workspaceIslandOptions(context),
              const SizedBox(height: 6),
              Wrap(
                spacing: 6,
                runSpacing: 6,
                crossAxisAlignment: WrapCrossAlignment.center,
                children: [
                  PtiloExpressiveToggleChip(
                    label: ptiloL10n(context, '启动恢复气泡', 'Restore on Startup'),
                    icon: Icons.restore_rounded,
                    selected: restoreBubbles,
                    accentColor: scheme.primary,
                    onTap: () => unawaited(
                      _store.setValue(
                        'navigation.restoreBubblesOnStartup',
                        !restoreBubbles,
                      ),
                    ),
                  ),
                  PtiloExpressiveToggleChip(
                    label: ptiloL10n(context, '气泡化快审', 'Bubble Review'),
                    icon: Icons.bolt_rounded,
                    selected: quickReviewInBubble,
                    accentColor: scheme.secondary,
                    onTap: () => unawaited(
                      _store.setValue(
                        'navigation.quickReviewInBubble',
                        !quickReviewInBubble,
                      ),
                    ),
                  ),
                  PtiloExpressiveToggleChip(
                    label: ptiloL10n(context, '搜索气泡', 'Search Bubble'),
                    selected: _store.boolValue(
                      'navigation.searchInBubble',
                      false,
                    ),
                    accentColor: scheme.tertiary,
                    onTap: () => unawaited(
                      _store.setValue(
                        'navigation.searchInBubble',
                        !_store.boolValue('navigation.searchInBubble', false),
                      ),
                    ),
                  ),
                  PtiloExpressiveToggleChip(
                    label: ptiloL10n(context, '标签搜索气泡', 'Tag Search'),
                    selected: _store.boolValue(
                      'navigation.tagSearchInBubble',
                      true,
                    ),
                    accentColor: scheme.primary,
                    onTap: () => unawaited(
                      _store.setValue(
                        'navigation.tagSearchInBubble',
                        !_store.boolValue('navigation.tagSearchInBubble', true),
                      ),
                    ),
                  ),
                  PtiloExpressiveToggleChip(
                    label: ptiloL10n(context, '单气泡全屏', 'Fullscreen Alone'),
                    icon: Icons.fullscreen_rounded,
                    selected: singleBubbleFullscreen,
                    accentColor: scheme.secondary,
                    onTap: () => unawaited(
                      _store.setValue(
                        'navigation.singleBubbleWindowMode',
                        singleBubbleFullscreen ? 'FLOATING' : 'FULLSCREEN',
                      ),
                    ),
                  ),
                ],
              ),
              const SizedBox(height: 6),
              Wrap(
                spacing: 6,
                runSpacing: 6,
                crossAxisAlignment: WrapCrossAlignment.center,
                children: [
                  for (final p in [
                    (
                      MobileBubblePlacement.inTopBar,
                      ptiloL10n(context, '顶栏', 'Top'),
                    ),
                    (
                      MobileBubblePlacement.inBottomDock,
                      ptiloL10n(context, '底栏', 'Dock'),
                    ),
                    (
                      MobileBubblePlacement.floatingAboveDock,
                      ptiloL10n(context, '悬浮', 'Float'),
                    ),
                  ])
                    PtiloVisualOptionTile(
                      height: 34,
                      label: p.$2,
                      selected: mobileBubblePlacement == p.$1,
                      accentColor: scheme.secondary,
                      glyph: _MiniBubblePlacementGlyph(
                        placement: p.$1,
                        selected: mobileBubblePlacement == p.$1,
                      ),
                      onTap: () => unawaited(
                        _store.setValue(
                          'navigation.mobileBubblePlacement',
                          p.$1.settingValue,
                        ),
                      ),
                    ),
                  for (final s in [
                    ('floating', ptiloL10n(context, '悬浮卡片', 'Floating')),
                    ('fused', ptiloL10n(context, '无缝融合', 'Fused')),
                    ('sidebar', ptiloL10n(context, '嵌入侧栏', 'In Sidebar')),
                  ])
                    PtiloVisualOptionTile(
                      height: 34,
                      label: s.$2,
                      selected: floatingStageStyle == s.$1,
                      accentColor: scheme.tertiary,
                      glyph: _MiniStageStyleGlyph(
                        mode: s.$1,
                        selected: floatingStageStyle == s.$1,
                      ),
                      onTap: () => unawaited(
                        _store.setValue('navigation.floatingStageStyle', s.$1),
                      ),
                    ),
                ],
              ),
            ],
          ),
        ),
        VenireLivePreviewItem(
          id: 'workspace_entry_mobile',
          label: ptiloL10n(context, '移动端工作空间入口', 'Mobile Workspace Entry'),
          importance: 2,
          bentoWeight: 2.0,
          visible: true,
          editorBuilder: (_) => Padding(
            padding: const EdgeInsets.only(top: 6),
            child: _buildWorkspaceEntryOptions(context, mobile: true),
          ),
        ),
        VenireLivePreviewItem(
          id: 'workspace_entry_desktop',
          label: ptiloL10n(context, '桌面端工作空间入口', 'Desktop Workspace Entry'),
          importance: 2,
          bentoWeight: 2.0,
          visible: true,
          editorBuilder: (_) => Padding(
            padding: const EdgeInsets.only(top: 6),
            child: _buildWorkspaceEntryOptions(context, mobile: false),
          ),
        ),
        VenireLivePreviewItem(
          id: 'site_live_retention',
          label: ptiloL10n(context, '后台保活站点上限', 'Background Live Sites'),
          importance: 2,
          bentoWeight: 1.55,
          visible: true,
          placement: VenireLivePreviewPlacement.callout,
          editorBuilder: (_) => Padding(
            padding: const EdgeInsets.only(top: 6),
            child: PtiloExpressiveScrubPill(
              key: const ValueKey('stage_max_live_sites_scrub'),
              label: ptiloL10n(
                context,
                '同时保活（超出自动墓碑）',
                'Live Limit (Auto-Tombstone)',
              ),
              valueText: ptiloL10n(context, '$maxLiveSites 个', '$maxLiveSites'),
              value: maxLiveSites.toDouble(),
              min: kPtiloMinLiveSites.toDouble(),
              max: kPtiloMaxLiveSites.toDouble(),
              divisions: kPtiloMaxLiveSites - kPtiloMinLiveSites,
              leading: VenireAutoGlyphIcon.fromIconData(
                Icons.layers_rounded,
                size: 14,
                color: scheme.primary,
              ),
              accentColor: scheme.primary,
              onChanged: (v) => unawaited(
                _store.setValue(kPtiloMaxLiveSitesKey, v.round()),
              ),
            ),
          ),
        ),
        VenireLivePreviewItem(
          id: 'gestures',
          label: ptiloL10n(context, '手势与退出保护', 'Gestures & Exit'),
          importance: 1,
          bentoWeight: 1.5,
          visible: true,
          placement: VenireLivePreviewPlacement.callout,
          editorBuilder: (_) => Padding(
            padding: const EdgeInsets.only(top: 6),
            child: Wrap(
              spacing: 6,
              runSpacing: 6,
              children: [
                PtiloExpressiveToggleChip(
                  label: ptiloL10n(context, '预测性返回', 'Predictive Back'),
                  icon: Icons.gesture_rounded,
                  selected: predictiveBack,
                  accentColor: scheme.primary,
                  onTap: () => unawaited(
                    _store.setValue(
                      'navigation.predictiveBackEnabled',
                      !predictiveBack,
                    ),
                  ),
                ),
                PtiloExpressiveToggleChip(
                  label: strings.confirm_exit_setting,
                  icon: Icons.exit_to_app_rounded,
                  selected: confirmExit,
                  accentColor: scheme.secondary,
                  onTap: () => unawaited(
                    _store.setValue(
                      'navigation.confirmExitEnabled',
                      !confirmExit,
                    ),
                  ),
                ),
              ],
            ),
          ),
        ),
      ],
      stageBuilder: (_) => VenirePreviewStage(
        key: const ValueKey('navigation_live_stage'),
        title: ptiloL10n(
          context,
          '导航与 Dock 实时舞台',
          'Navigation & Dock Live Stage',
        ),
        subtitle: ptiloL10n(
          context,
          '点击顶栏、Dock/侧栏或悬浮气泡原地调整形态；启动恢复与手势在侧边引线中',
          'Tap top bar, dock/rail or bubble chip to edit in place; extra toggles sit in callouts',
        ),
        icon: Icons.dock_rounded,
        stage: stageCanvas,
      ),
    );
  }

  /// 工作空间入口摆位：移动端 / 桌面端分开配置。
  Widget _buildWorkspaceEntryOptions(
    BuildContext context, {
    required bool mobile,
  }) {
    final scheme = Theme.of(context).colorScheme;
    final selected = resolvePtiloWorkspaceEntryPlacement(
      _store,
      mobile: mobile,
    );
    final key = mobile
        ? kPtiloWorkspaceEntryPlacementMobileKey
        : kPtiloWorkspaceEntryPlacementDesktopKey;
    final options = [
      (
        PtiloWorkspaceEntryPlacement.header,
        mobile
            ? ptiloL10n(context, '左上标签', 'Title Tag')
            : ptiloL10n(context, '侧栏头部', 'Sidebar'),
      ),
      (
        PtiloWorkspaceEntryPlacement.dock,
        mobile
            ? ptiloL10n(context, '底栏右侧', 'Dock Right')
            : ptiloL10n(context, '右下角', 'Corner'),
      ),
      (PtiloWorkspaceEntryPlacement.both, ptiloL10n(context, '两者', 'Both')),
      (PtiloWorkspaceEntryPlacement.hidden, ptiloL10n(context, '关闭', 'Off')),
    ];
    return Wrap(
      spacing: 6,
      runSpacing: 6,
      crossAxisAlignment: WrapCrossAlignment.center,
      children: [
        for (final option in options)
          PtiloVisualOptionTile(
            height: 34,
            label: option.$2,
            selected: selected == option.$1,
            accentColor: scheme.primary,
            glyph: _MiniWorkspaceEntryGlyph(
              placement: option.$1,
              selected: selected == option.$1,
            ),
            onTap: () =>
                unawaited(_store.setValue(key, option.$1.storageValue)),
          ),
      ],
    );
  }
}
