import 'package:flutter/material.dart';
import 'package:venire_bento_detail/venire_bento_detail.dart';
import 'package:venire_design_system/venire_design_system.dart';

import 'package:ptilo_flutter/features/detail/ptilo_danmaku_overlay.dart';
import 'package:ptilo_flutter/features/detail/ptilo_detail_presentation.dart';
import 'package:ptilo_flutter/features/settings/ptilo_settings_l10n.dart';
import 'package:ptilo_flutter/features/settings/ptilo_settings_sections.dart';
import 'package:ptilo_flutter/features/settings/ptilo_settings_store.dart';
import 'package:ptilo_flutter/workspace/ptilo_workspace_controller.dart';

/// 详情页顶部悬浮按钮与覆盖层自定义配置（读写 `PtiloSettingsStore` 持久化）。
class PtiloDetailOverlayConfig {
  const PtiloDetailOverlayConfig({
    this.placement = 'TOP_RIGHT',
    this.showBubbleButton = true,
    this.showStyleButton = true,
    this.hideCloseButton = false,
    this.compactButtons = false,
    this.buttonOpacity = 0.92,
  });

  /// `TOP_RIGHT` | `TOP_LEFT` | `QUICK_STRIP` | `MORE_MENU` | `HIDDEN`
  final String placement;
  final bool showBubbleButton;
  final bool showStyleButton;
  final bool hideCloseButton;
  final bool compactButtons;
  final double buttonOpacity;

  bool get showOnCanvas => placement == 'TOP_RIGHT' || placement == 'TOP_LEFT';
  bool get showInQuickStrip => placement == 'QUICK_STRIP';
  bool get routeToMoreMenu => placement == 'MORE_MENU';
  bool get showCloseButton => !hideCloseButton;

  factory PtiloDetailOverlayConfig.fromStore(PtiloSettingsStore? store) {
    if (store == null) return const PtiloDetailOverlayConfig();
    return PtiloDetailOverlayConfig(
      placement: store.stringValue(
        'cards.detailOverlayActionsPlacement',
        'TOP_RIGHT',
      ),
      showBubbleButton: store.boolValue('cards.detailShowBubbleButton', true),
      showStyleButton: store.boolValue('cards.detailShowStyleButton', true),
      hideCloseButton: store.boolValue('cards.detailHideTopCloseButton', false),
      compactButtons: store.boolValue(
        'cards.detailOverlayCompactButtons',
        false,
      ),
      buttonOpacity: store
          .doubleValue('cards.detailOverlayButtonOpacity', 0.92)
          .clamp(0.35, 1.0),
    );
  }
}

/// 在作品详情页内直接从「⋮ 更多」菜单打开的实时可视化设置面板：
/// - 每一项调整均实时写入 `PtiloSettingsStore`，后方真实详情页与面板内预览舞台同步变化；
/// - 支持一键开/关弹幕、弹幕样式/区域/透明度/数据源；
/// - 支持自定义右上角 3 枚按钮位置（右上/左上/下方快捷条/收纳至更多菜单/隐藏）、单个按钮显隐、紧凑尺寸与不透明度。
Future<void> showPtiloDetailLiveSettingsSheet(
  BuildContext context, {
  required PtiloWorkspaceController controller,
  required PtiloSettingsStore settingsStore,
  required PtiloDetailPresentationStyle presentationStyle,
  required PtiloDetailSidebarSide sidebarSide,
  required void Function(PtiloDetailPresentationStyle, PtiloDetailSidebarSide)
  onChangeStyle,
}) {
  return VenireAdaptiveSheet.show<void>(
    context: context,
    detents: const [0.58, 0.92],
    builder: (ctx, scrollController) => _PtiloDetailLiveSettingsBody(
      controller: controller,
      settingsStore: settingsStore,
      presentationStyle: presentationStyle,
      sidebarSide: sidebarSide,
      onChangeStyle: onChangeStyle,
      scrollController: scrollController,
    ),
  );
}

class _PtiloDetailLiveSettingsBody extends StatelessWidget {
  const _PtiloDetailLiveSettingsBody({
    required this.controller,
    required this.settingsStore,
    required this.presentationStyle,
    required this.sidebarSide,
    required this.onChangeStyle,
    required this.scrollController,
  });

  final PtiloWorkspaceController controller;
  final PtiloSettingsStore settingsStore;
  final PtiloDetailPresentationStyle presentationStyle;
  final PtiloDetailSidebarSide sidebarSide;
  final void Function(PtiloDetailPresentationStyle, PtiloDetailSidebarSide)
  onChangeStyle;
  final ScrollController? scrollController;

  @override
  Widget build(BuildContext context) {
    final scheme = Theme.of(context).colorScheme;
    final tt = Theme.of(context).textTheme;

    return VenireExpressiveThemeBridge(
      child: ListenableBuilder(
        listenable: Listenable.merge([settingsStore, controller]),
        builder: (context, _) {
          final overlay = PtiloDetailOverlayConfig.fromStore(settingsStore);
          final danmaku = PtiloDanmakuConfig.fromStore(settingsStore);
          final danmakuActive = danmaku.enabled && danmaku.showInDetail;

          return Material(
            key: const ValueKey('ptilo_detail_live_settings_sheet'),
            color: ptiloSettingsPaneBackground(scheme),
            child: ListView(
              controller: scrollController,
              padding: const EdgeInsets.fromLTRB(18, 12, 18, 36),
              children: [
                Row(
                  children: [
                    M3EShapeContainer(
                      kind: M3EShapeKind.cookie9Sided,
                      width: 34,
                      height: 34,
                      color: scheme.primaryContainer,
                      child: Icon(
                        Icons.tune_rounded,
                        size: 17,
                        color: scheme.onPrimaryContainer,
                      ),
                    ),
                    const SizedBox(width: 10),
                    Expanded(
                      child: Column(
                        crossAxisAlignment: CrossAxisAlignment.start,
                        children: [
                          Text(
                            ptiloL10n(
                              context,
                              '详情页实时自定义',
                              'Detail Page Live Customization',
                            ),
                            style: tt.titleMedium?.copyWith(
                              fontWeight: FontWeight.w800,
                            ),
                          ),
                          Text(
                            ptiloL10n(
                              context,
                              '调整立即生效 · 可关闭弹幕、移动或收纳右上角 3 个按钮防止遮挡',
                              'Applies live · toggle danmaku or relocate the 3 top buttons to prevent occlusion',
                            ),
                            style: tt.bodySmall?.copyWith(
                              color: scheme.onSurfaceVariant,
                            ),
                          ),
                        ],
                      ),
                    ),
                    IconButton.filledTonal(
                      onPressed: () => Navigator.of(context).pop(),
                      icon: const Icon(Icons.close_rounded, size: 18),
                      tooltip: ptiloL10n(context, '完成', 'Done'),
                    ),
                  ],
                ),
                const SizedBox(height: 12),

                // 1. 实时联动预览舞台（直观看到按钮位置与弹幕是否遮挡画面）
                VenirePreviewStage(
                  key: const ValueKey('detail_live_settings_preview'),
                  title: ptiloL10n(
                    context,
                    '画布遮挡实时预览',
                    'Live Canvas Occlusion Preview',
                  ),
                  subtitle: ptiloL10n(
                    context,
                    '上方画布与下方详情页实时同步更新',
                    'Synced live with the active detail page behind this sheet',
                  ),
                  icon: Icons.visibility_rounded,
                  stageMinHeight: 132,
                  showTestHint: false,
                  stage: _LiveDetailMiniPreview(
                    overlay: overlay,
                    danmaku: danmaku,
                    enabledSources: controller.danmakuSources,
                  ),
                  actions: [
                    FilledButton.tonalIcon(
                      key: const ValueKey('detail_live_preset_clean_canvas'),
                      onPressed: () => settingsStore.setValues({
                        'danmaku.enabled': false,
                        'cards.detailOverlayActionsPlacement': 'MORE_MENU',
                      }),
                      icon: const Icon(Icons.cleaning_services_rounded, size: 15),
                      label: Text(
                        ptiloL10n(
                          context,
                          '一键纯净无遮挡画布',
                          'Clean Canvas Preset',
                        ),
                      ),
                    ),
                    TextButton.icon(
                      key: const ValueKey('detail_live_preset_restore'),
                      onPressed: () => settingsStore.setValues({
                        'danmaku.enabled': true,
                        'danmaku.showInDetail': true,
                        'cards.detailOverlayActionsPlacement': 'TOP_RIGHT',
                        'cards.detailShowBubbleButton': true,
                        'cards.detailShowStyleButton': true,
                        'cards.detailHideTopCloseButton': false,
                        'cards.detailOverlayCompactButtons': false,
                        'cards.detailOverlayButtonOpacity': 0.92,
                      }),
                      icon: const Icon(Icons.restart_alt_rounded, size: 15),
                      label: Text(ptiloL10n(context, '恢复默认', 'Reset')),
                    ),
                  ],
                ),
                const SizedBox(height: 14),

                // 2. 弹幕一键开关与快捷调优
                PtiloSettingsGroupCard(
                  title: ptiloL10n(context, '画布弹幕控制', 'Canvas Danmaku'),
                  subtitle: ptiloL10n(
                    context,
                    '点「关」立即移除画面上的弹幕浮层',
                    'Tap Off to hide danmaku on the artwork immediately',
                  ),
                  child: Column(
                    crossAxisAlignment: CrossAxisAlignment.start,
                    children: [
                      PtiloConnectedPillGroup<bool>(
                        keyPrefix: 'detail_live_danmaku_toggle',
                        selectedValue: danmakuActive,
                        onSelected: (enabled) => settingsStore.setValues({
                          'danmaku.enabled': enabled,
                          if (enabled) 'danmaku.showInDetail': true,
                        }),
                        options: [
                          (
                            value: false,
                            label: ptiloL10n(context, '关', 'Off'),
                            icon: Icons.subtitles_off_rounded,
                          ),
                          (
                            value: true,
                            label: ptiloL10n(context, '开', 'On'),
                            icon: Icons.subtitles_rounded,
                          ),
                        ],
                      ),
                      if (danmakuActive) ...[
                        const SizedBox(height: 10),
                        PtiloConnectedPillGroup<String>(
                          keyPrefix: 'detail_live_danmaku_area',
                          expand: false,
                          selectedValue: danmaku.displayArea,
                          onSelected: (v) =>
                              settingsStore.setValue('danmaku.displayArea', v),
                          options: [
                            (
                              value: 'TOP_QUARTER',
                              label: ptiloL10n(context, '顶部 25%', 'Top 25%'),
                              icon: null,
                            ),
                            (
                              value: 'TOP_HALF',
                              label: ptiloL10n(context, '上半屏', 'Top Half'),
                              icon: null,
                            ),
                            (
                              value: 'EDGE_BANDS',
                              label: ptiloL10n(context, '避让中心', 'Edge Bands'),
                              icon: null,
                            ),
                            (
                              value: 'FULL',
                              label: ptiloL10n(context, '全画幅', 'Full'),
                              icon: null,
                            ),
                          ],
                        ),
                        const SizedBox(height: 8),
                        PtiloLabeledSliderRow(
                          label: ptiloL10n(context, '弹幕透明度', 'Opacity'),
                          valueText: '${(danmaku.globalAlpha * 100).round()}%',
                          value: danmaku.globalAlpha,
                          min: 0.25,
                          max: 1.0,
                          divisions: 15,
                          onChanged: (v) =>
                              settingsStore.setValue('danmaku.globalAlpha', v),
                        ),
                        Wrap(
                          spacing: 6,
                          runSpacing: 6,
                          children: [
                            for (final src in DanmakuSource.values)
                              VenireAnimatedPill(
                                label: src.label,
                                selected: controller.danmakuSources.contains(
                                  src,
                                ),
                                onTap: () {
                                  final v = !controller.danmakuSources.contains(
                                    src,
                                  );
                                  controller.toggleDanmakuSource(src, v);
                                  settingsStore.setValue(
                                    'danmaku.source.${src.name}',
                                    v,
                                  );
                                },
                              ),
                          ],
                        ),
                      ],
                    ],
                  ),
                ),
                const SizedBox(height: 14),

                // 3. 右上角 3 个控制按钮自定义（位置 / 移入快捷条 / 收纳至更多菜单 / 独立显隐 / 透明度）
                PtiloSettingsGroupCard(
                  title: ptiloL10n(
                    context,
                    '右上角 3 枚控制按钮位置与显隐',
                    'Top 3 Action Buttons Placement & Visibility',
                  ),
                  subtitle: ptiloL10n(
                    context,
                    '可移到左上角、下方快捷操作条，或直接收纳进「⋮ 更多」菜单彻底避免遮挡画面',
                    'Move to top-left, quick strip, or More menu to keep the artwork unobstructed',
                  ),
                  child: Column(
                    crossAxisAlignment: CrossAxisAlignment.start,
                    children: [
                      PtiloConnectedPillGroup<String>(
                        keyPrefix: 'detail_live_overlay_pos',
                        expand: false,
                        selectedValue: overlay.placement,
                        onSelected: (v) => settingsStore.setValue(
                          'cards.detailOverlayActionsPlacement',
                          v,
                        ),
                        options: [
                          (
                            value: 'TOP_RIGHT',
                            label: ptiloL10n(context, '右上角', 'Top Right'),
                            icon: Icons.north_east_rounded,
                          ),
                          (
                            value: 'TOP_LEFT',
                            label: ptiloL10n(context, '左上角', 'Top Left'),
                            icon: Icons.north_west_rounded,
                          ),
                          (
                            value: 'QUICK_STRIP',
                            label: ptiloL10n(context, '下方快捷条', 'Quick Strip'),
                            icon: Icons.view_stream_rounded,
                          ),
                          (
                            value: 'MORE_MENU',
                            label: ptiloL10n(context, '收纳至更多菜单', 'More Menu'),
                            icon: Icons.more_vert_rounded,
                          ),
                          (
                            value: 'HIDDEN',
                            label: ptiloL10n(context, '隐藏', 'Hidden'),
                            icon: Icons.visibility_off_outlined,
                          ),
                        ],
                      ),
                      const SizedBox(height: 10),
                      PtiloSegmentedSwitchTile(
                        tileKey: const ValueKey('detail_live_show_bubble_btn'),
                        index: 0,
                        count: 4,
                        icon: Icons.picture_in_picture_alt_rounded,
                        title: ptiloL10n(
                          context,
                          '显示「悬浮气泡」按钮',
                          'Show Pop-Out Bubble Button',
                        ),
                        value: overlay.showBubbleButton,
                        onChanged: (v) => settingsStore.setValue(
                          'cards.detailShowBubbleButton',
                          v,
                        ),
                      ),
                      PtiloSegmentedSwitchTile(
                        tileKey: const ValueKey('detail_live_show_style_btn'),
                        index: 1,
                        count: 4,
                        icon: Icons.view_sidebar_rounded,
                        title: ptiloL10n(
                          context,
                          '显示「布局切换」按钮',
                          'Show Layout Switcher Button',
                        ),
                        value: overlay.showStyleButton,
                        onChanged: (v) => settingsStore.setValue(
                          'cards.detailShowStyleButton',
                          v,
                        ),
                      ),
                      PtiloSegmentedSwitchTile(
                        tileKey: const ValueKey('detail_live_show_close_btn'),
                        index: 2,
                        count: 4,
                        icon: Icons.close_rounded,
                        title: ptiloL10n(
                          context,
                          '显示「关闭详情」按钮',
                          'Show Close Detail Button',
                        ),
                        subtitle: ptiloL10n(
                          context,
                          '关闭后仍可通过系统返回键或「⋮ 更多 → 关闭作品详情」退出',
                          'System back or More -> Close Detail still exits',
                        ),
                        value: overlay.showCloseButton,
                        onChanged: (v) => settingsStore.setValue(
                          'cards.detailHideTopCloseButton',
                          !v,
                        ),
                      ),
                      PtiloSegmentedSwitchTile(
                        index: 3,
                        count: 4,
                        icon: Icons.compress_rounded,
                        title: ptiloL10n(
                          context,
                          '按钮紧凑小尺寸（减少画面占用）',
                          'Compact Button Size',
                        ),
                        value: overlay.compactButtons,
                        onChanged: (v) => settingsStore.setValue(
                          'cards.detailOverlayCompactButtons',
                          v,
                        ),
                      ),
                      if (overlay.showOnCanvas) ...[
                        const SizedBox(height: 8),
                        PtiloLabeledSliderRow(
                          label: ptiloL10n(
                            context,
                            '画布悬浮按钮透明度',
                            'Canvas Button Opacity',
                          ),
                          valueText: '${(overlay.buttonOpacity * 100).round()}%',
                          value: overlay.buttonOpacity,
                          min: 0.35,
                          max: 1.0,
                          divisions: 13,
                          onChanged: (v) => settingsStore.setValue(
                            'cards.detailOverlayButtonOpacity',
                            v,
                          ),
                        ),
                      ],
                    ],
                  ),
                ),
                const SizedBox(height: 14),

                // 4. 详情页展开方式实时切换
                PtiloSettingsGroupCard(
                  title: ptiloL10n(context, '详情页展开方式', 'Detail Presentation'),
                  child: PtiloConnectedPillGroup<PtiloDetailPresentationStyle>(
                    keyPrefix: 'detail_live_presentation',
                    selectedValue: presentationStyle,
                    onSelected: (style) {
                      onChangeStyle(style, sidebarSide);
                      final stored = switch (style) {
                        PtiloDetailPresentationStyle.floatingCenter =>
                          'floating_center',
                        PtiloDetailPresentationStyle.domeSheet => 'dome_expand',
                        PtiloDetailPresentationStyle.sidePanel => 'docked_right',
                      };
                      settingsStore.setValue(
                        'cards.detailPresentationStyle',
                        stored,
                      );
                    },
                    options: [
                      (
                        value: PtiloDetailPresentationStyle.floatingCenter,
                        label: ptiloL10n(context, '悬浮居中', 'Floating'),
                        icon: null,
                      ),
                      (
                        value: PtiloDetailPresentationStyle.sidePanel,
                        label: ptiloL10n(context, '停靠侧栏', 'Side Panel'),
                        icon: null,
                      ),
                      (
                        value: PtiloDetailPresentationStyle.domeSheet,
                        label: ptiloL10n(context, '穹顶展开', 'Dome'),
                        icon: null,
                      ),
                    ],
                  ),
                ),
              ],
            ),
          );
        },
      ),
    );
  }
}

class _LiveDetailMiniPreview extends StatelessWidget {
  const _LiveDetailMiniPreview({
    required this.overlay,
    required this.danmaku,
    required this.enabledSources,
  });

  final PtiloDetailOverlayConfig overlay;
  final PtiloDanmakuConfig danmaku;
  final Set<DanmakuSource> enabledSources;

  Widget _miniActionDots(ColorScheme scheme) {
    final icons = <IconData>[
      if (overlay.showBubbleButton) Icons.picture_in_picture_alt_rounded,
      if (overlay.showStyleButton) Icons.view_sidebar_rounded,
      if (overlay.showCloseButton) Icons.close_rounded,
    ];
    if (icons.isEmpty) return const SizedBox.shrink();
    final size = overlay.compactButtons ? 18.0 : 22.0;
    return Opacity(
      opacity: overlay.showOnCanvas ? overlay.buttonOpacity : 1.0,
      child: Row(
        mainAxisSize: MainAxisSize.min,
        children: [
          for (var i = 0; i < icons.length; i++) ...[
            if (i > 0) const SizedBox(width: 3),
            Container(
              width: size,
              height: size,
              decoration: BoxDecoration(
                color: scheme.secondaryContainer,
                shape: BoxShape.circle,
              ),
              child: Icon(
                icons[i],
                size: overlay.compactButtons ? 10 : 12,
                color: scheme.onSecondaryContainer,
              ),
            ),
          ],
        ],
      ),
    );
  }

  @override
  Widget build(BuildContext context) {
    final scheme = Theme.of(context).colorScheme;
    final tt = Theme.of(context).textTheme;
    final danmakuOn = danmaku.enabled && danmaku.showInDetail;

    return Column(
      children: [
        SizedBox(
          height: 84,
          width: double.infinity,
          child: ClipRRect(
            borderRadius: BorderRadius.circular(14),
            child: Stack(
              fit: StackFit.expand,
              children: [
                const VenireStageArtworkTile(seed: 1, radius: 14),
                if (danmakuOn)
                  Align(
                    alignment: Alignment.topCenter,
                    child: PtiloDanmakuOverlay(
                      items: const [
                        (text: '#白面鸮', source: DanmakuSource.tags),
                        (text: '构图好棒', source: DanmakuSource.comments),
                      ],
                      enabledSources: enabledSources.isEmpty
                          ? {DanmakuSource.comments, DanmakuSource.tags}
                          : enabledSources,
                      config: danmaku,
                      maxLanes: 2,
                    ),
                  ),
                if (overlay.showOnCanvas)
                  Positioned(
                    top: 6,
                    right: overlay.placement == 'TOP_RIGHT' ? 6 : null,
                    left: overlay.placement == 'TOP_LEFT' ? 6 : null,
                    child: _miniActionDots(scheme),
                  ),
              ],
            ),
          ),
        ),
        const SizedBox(height: 6),
        Container(
          height: 30,
          padding: const EdgeInsets.symmetric(horizontal: 8),
          decoration: BoxDecoration(
            color: scheme.surfaceBright,
            borderRadius: BorderRadius.circular(12),
          ),
          child: Row(
            children: [
              VenireStageStatusChip(
                label: ptiloL10n(context, '作者 ›', 'Artist ›'),
              ),
              const Spacer(),
              if (overlay.showInQuickStrip) ...[
                _miniActionDots(scheme),
                const SizedBox(width: 4),
              ],
              VenireStageStatusChip(
                label: ptiloL10n(context, '阅读', 'Read'),
                emphasized: true,
              ),
              const SizedBox(width: 4),
              Container(
                padding: const EdgeInsets.symmetric(horizontal: 6, vertical: 3),
                decoration: BoxDecoration(
                  color: overlay.routeToMoreMenu
                      ? scheme.primaryContainer
                      : scheme.surfaceContainerHigh,
                  borderRadius: BorderRadius.circular(999),
                ),
                child: Row(
                  mainAxisSize: MainAxisSize.min,
                  children: [
                    Icon(
                      Icons.more_vert_rounded,
                      size: 12,
                      color: overlay.routeToMoreMenu
                          ? scheme.onPrimaryContainer
                          : scheme.onSurfaceVariant,
                    ),
                    if (overlay.routeToMoreMenu)
                      Text(
                        '+3',
                        style: tt.labelSmall?.copyWith(
                          fontSize: 9,
                          fontWeight: FontWeight.w800,
                          color: scheme.onPrimaryContainer,
                        ),
                      ),
                  ],
                ),
              ),
            ],
          ),
        ),
      ],
    );
  }
}
