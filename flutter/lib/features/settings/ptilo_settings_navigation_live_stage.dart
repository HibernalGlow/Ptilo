import 'dart:async';

import 'package:flutter/material.dart';
import 'package:ptilo_flutter/core/ptilo_vector_icons.dart';
import 'package:ptilo_flutter/features/dialogs/ptilo_dock_customization_dialog.dart';
import 'package:ptilo_flutter/features/settings/ptilo_cards_setting_entries.dart';
import 'package:ptilo_flutter/features/settings/ptilo_settings_l10n.dart';
import 'package:ptilo_flutter/features/settings/ptilo_settings_sections.dart';
import 'package:ptilo_flutter/features/settings/ptilo_settings_store.dart';
import 'package:ptilo_flutter/i18n/strings.g.dart';
import 'package:ptilo_flutter/shell/ptilo_navigation_shell.dart';
import 'package:ptilo_flutter/shell/ptilo_virtual_top_bar_settings_page.dart';
import 'package:venire_design_system/venire_design_system.dart';
import 'package:venire_settings_kit/venire_settings_kit.dart';
import 'package:venire_workspace_bubbles/venire_workspace_bubbles.dart';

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

  void _onChanged() {
    if (mounted) setState(() {});
  }

  @override
  void initState() {
    super.initState();
    _store.addListener(_onChanged);
  }

  @override
  void didUpdateWidget(PtiloNavigationLiveStage oldWidget) {
    super.didUpdateWidget(oldWidget);
    if (!identical(oldWidget.settingsStore, widget.settingsStore)) {
      oldWidget.settingsStore.removeListener(_onChanged);
      widget.settingsStore.addListener(_onChanged);
    }
  }

  @override
  void dispose() {
    _store.removeListener(_onChanged);
    super.dispose();
  }

  @override
  Widget build(BuildContext context) {
    final scheme = Theme.of(context).colorScheme;
    final tt = Theme.of(context).textTheme;
    final strings = ptiloSettingTranslations(context).ptilo;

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
    final restoreBubbles = _store.boolValue(
      'navigation.restoreBubblesOnStartup',
      true,
    );
    final predictiveBack = _store.boolValue(
      'navigation.predictiveBackEnabled',
      true,
    );
    final confirmExit = _store.boolValue('navigation.confirmExitEnabled', true);

    final isSideRail = dockStyle == PtiloDockStyle.sideRail;
    final isDockedBottom = dockStyle == PtiloDockStyle.dockedBottom;

    const sampleTabs = [
      PtiloTab.recommend,
      PtiloTab.discover,
      PtiloTab.following,
      PtiloTab.me,
    ];

    final realBottomDock = IgnorePointer(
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
    );

    final stageCanvas = SizedBox(
      height: 238,
      child: Stack(
        children: [
          Column(
            children: [
              VenirePreviewTarget(
                id: 'top_bar',
                child: Container(
                  height: compactTopBar ? 28 : 36,
                  padding: const EdgeInsets.symmetric(horizontal: 10),
                  decoration: ShapeDecoration(
                    color: scheme.surfaceBright,
                    shape: RoundedSuperellipseBorder(
                      borderRadius: BorderRadius.circular(14),
                      side: BorderSide(
                        color: scheme.outlineVariant.withValues(alpha: 0.35),
                      ),
                    ),
                  ),
                  child: Row(
                    children: [
                      PtiloBrandLogo(size: compactTopBar ? 18 : 22),
                      const SizedBox(width: 6),
                      Expanded(
                        child: Text(
                          compactTopBar
                              ? ptiloL10n(
                                  context,
                                  'Ptilo · 紧凑顶栏',
                                  'Ptilo · Compact',
                                )
                              : ptiloL10n(
                                  context,
                                  'Ptilo · 标准顶栏',
                                  'Ptilo · Standard',
                                ),
                          maxLines: 1,
                          overflow: TextOverflow.ellipsis,
                          style: tt.labelMedium?.copyWith(
                            fontWeight: FontWeight.w700,
                          ),
                        ),
                      ),
                      if (mobileBubblePlacement ==
                          MobileBubblePlacement.inTopBar)
                        Container(
                          width: 14,
                          height: 14,
                          decoration: BoxDecoration(
                            color: scheme.tertiary,
                            shape: BoxShape.circle,
                          ),
                        ),
                    ],
                  ),
                ),
              ),
              const SizedBox(height: 8),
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
                            mainAxisAlignment: MainAxisAlignment.spaceEvenly,
                            children: [
                              for (var i = 0; i < 3; i++)
                                Row(
                                  mainAxisAlignment: MainAxisAlignment.center,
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
                VenirePreviewTarget(id: 'dock_style', child: realBottomDock),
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
        VenireLivePreviewItem(
          id: 'dock_style',
          label: ptiloL10n(context, 'Dock 与侧栏形态', 'Dock & Rail Morphology'),
          visible: true,
          editorBuilder: (_) => Column(
            mainAxisSize: MainAxisSize.min,
            crossAxisAlignment: CrossAxisAlignment.start,
            children: [
              const SizedBox(height: 6),
              PtiloConnectedPillGroup<PtiloDockStyle>(
                expand: false,
                selectedValue: dockStyle,
                onSelected: (style) {
                  unawaited(
                    _store.setValue(
                      'navigation.dock.style',
                      style.storageValue,
                    ),
                  );
                  unawaited(
                    _store.setValue(
                      'navigation.dock.desktopStyle',
                      style.storageValue,
                    ),
                  );
                },
                options: [
                  (
                    value: PtiloDockStyle.floatingBottom,
                    label: ptiloL10n(context, '悬浮胶囊', 'Floating'),
                    icon: null,
                  ),
                  (
                    value: PtiloDockStyle.dockedBottom,
                    label: ptiloL10n(context, '底部通栏', 'Docked'),
                    icon: null,
                  ),
                  (
                    value: PtiloDockStyle.sideRail,
                    label: ptiloL10n(context, '侧边栏', 'Side Rail'),
                    icon: null,
                  ),
                ],
              ),
              const SizedBox(height: 6),
              VenireSwitchListTile(
                dense: true,
                contentPadding: EdgeInsets.zero,
                title: Text(
                  ptiloL10n(context, '展开导航文字', 'Expand Rail Labels'),
                  maxLines: 1,
                  overflow: TextOverflow.ellipsis,
                ),
                value: widget.sidebarExpanded,
                onChanged: (_) {
                  widget.onToggleSidebarExpanded();
                  unawaited(
                    _store.setValue(
                      'navigation.sidebarExpanded',
                      !widget.sidebarExpanded,
                    ),
                  );
                },
              ),
              const SizedBox(height: 6),
              Builder(
                builder: (btnCtx) => FilledButton.tonalIcon(
                  key: const ValueKey('stage_jump_dock_customize'),
                  style: FilledButton.styleFrom(
                    visualDensity: VisualDensity.compact,
                    padding: const EdgeInsets.symmetric(
                      horizontal: 10,
                      vertical: 6,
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
        ),
        VenireLivePreviewItem(
          id: 'top_bar',
          label: ptiloL10n(context, '紧凑顶栏样式', 'Compact Top Bar'),
          visible: compactTopBar,
          interaction: VenireLivePreviewInteraction.toggle,
          onVisibleChanged: (v) =>
              unawaited(_store.setValue('navigation.compactTopBar', v)),
          editorBuilder: (editorCtx) => Padding(
            padding: const EdgeInsets.only(top: 6),
            child: OutlinedButton.icon(
              key: const ValueKey('stage_jump_virtual_top_bar'),
              style: OutlinedButton.styleFrom(
                visualDensity: VisualDensity.compact,
                padding: const EdgeInsets.symmetric(
                  horizontal: 10,
                  vertical: 6,
                ),
              ),
              onPressed: () => PtiloVirtualTopBarSettingsPage.open(
                editorCtx,
                settingsStore: _store,
              ),
              icon: const GlyphIcon(AppGlyphs.sliders, size: 14),
              label: Text(ptiloL10n(context, '自定义顶部功能区', 'Customize Top Bar')),
            ),
          ),
        ),
        VenireLivePreviewItem(
          id: 'bubbles',
          label: ptiloL10n(context, '工作区气泡与摆位', 'Workspace Bubbles'),
          visible: quickReviewInBubble,
          onVisibleChanged: (v) =>
              unawaited(_store.setValue('navigation.quickReviewInBubble', v)),
          editorBuilder: (_) => Column(
            mainAxisSize: MainAxisSize.min,
            crossAxisAlignment: CrossAxisAlignment.start,
            children: [
              const SizedBox(height: 6),
              PtiloConnectedPillGroup<MobileBubblePlacement>(
                expand: false,
                selectedValue: mobileBubblePlacement,
                onSelected: (v) => unawaited(
                  _store.setValue(
                    'navigation.mobileBubblePlacement',
                    v.settingValue,
                  ),
                ),
                options: [
                  (
                    value: MobileBubblePlacement.inTopBar,
                    label: ptiloL10n(context, '顶栏', 'Top'),
                    icon: null,
                  ),
                  (
                    value: MobileBubblePlacement.inBottomDock,
                    label: ptiloL10n(context, '底栏', 'Dock'),
                    icon: null,
                  ),
                  (
                    value: MobileBubblePlacement.floatingAboveDock,
                    label: ptiloL10n(context, '悬浮', 'Float'),
                    icon: null,
                  ),
                ],
              ),
              const SizedBox(height: 6),
              PtiloConnectedPillGroup<String>(
                expand: false,
                selectedValue: floatingStageStyle,
                onSelected: (v) => unawaited(
                  _store.setValue('navigation.floatingStageStyle', v),
                ),
                options: [
                  (
                    value: 'floating',
                    label: ptiloL10n(context, '悬浮卡片', 'Floating'),
                    icon: null,
                  ),
                  (
                    value: 'fused',
                    label: ptiloL10n(context, '无缝融合', 'Fused'),
                    icon: null,
                  ),
                ],
              ),
            ],
          ),
        ),
        VenireLivePreviewItem(
          id: 'restore_bubbles',
          label: ptiloL10n(context, '启动时恢复工作区气泡', 'Restore Bubbles on Startup'),
          visible: restoreBubbles,
          placement: VenireLivePreviewPlacement.callout,
          onVisibleChanged: (v) => unawaited(
            _store.setValue('navigation.restoreBubblesOnStartup', v),
          ),
          editorBuilder: (_) => const SizedBox.shrink(),
        ),
        VenireLivePreviewItem(
          id: 'predictive_back',
          label: t.ptilo.enable_predictive_back_gesture_predictive_back,
          visible: predictiveBack,
          placement: VenireLivePreviewPlacement.callout,
          onVisibleChanged: (v) =>
              unawaited(_store.setValue('navigation.predictiveBackEnabled', v)),
          editorBuilder: (_) => const SizedBox.shrink(),
        ),
        VenireLivePreviewItem(
          id: 'confirm_exit',
          label: strings.confirm_exit_setting,
          visible: confirmExit,
          placement: VenireLivePreviewPlacement.callout,
          onVisibleChanged: (v) =>
              unawaited(_store.setValue('navigation.confirmExitEnabled', v)),
          editorBuilder: (_) => const SizedBox.shrink(),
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
}
