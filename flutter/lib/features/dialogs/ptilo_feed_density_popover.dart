import 'package:flutter/material.dart';
import 'package:venire_design_system/venire_design_system.dart';

import 'package:ptilo_flutter/features/discover/ptilo_masonry_grid.dart';
import 'package:ptilo_flutter/features/settings/ptilo_settings_l10n.dart';
import 'package:ptilo_flutter/features/settings/ptilo_settings_store.dart';
import 'package:ptilo_flutter/workspace/ptilo_card_settings_scope.dart';
import 'package:ptilo_flutter/workspace/ptilo_workspace_controller.dart';

/// 对齐原版 `PtiloFeedDensityPopover.kt` 常量。
const kWaterfallMinWidthMin = 140;
const kWaterfallMinWidthMax = 320;
const kWaterfallMinWidthDefault = 210;
const kWaterfallSpacingMin = 4;
const kWaterfallSpacingMax = 24;
const kWaterfallSpacingDefault = 12;
const kSocialMinWidthMin = 220;
const kSocialMinWidthMax = 760;
const kSocialMinWidthDefault = 460;
const kSocialMultiColumnMin = 320;
const kSocialMultiColumnMax = 1200;
const kSocialMultiColumnDefault = 600;

enum _SocialArrangement { single, double, merged }

/// 长按布局切换按钮：锚定在按钮旁的「形态与显示样式」浮层（无全屏遮罩式弹层）。
/// 推荐页 / 发现页 / 移动端推荐流统一走此入口。
Future<void> showPtiloFeedDensityPopover({
  required BuildContext context,
  required Rect? Function() anchorOf,
  required PtiloWorkspaceController controller,
  required PtiloSettingsStore store,
  String? destination,
  bool showTimeline = true,
}) {
  return showVenireAnchoredPopover<void>(
    context: context,
    anchorOf: anchorOf,
    builder: (_) => ListenableBuilder(
      listenable: Listenable.merge([controller, store]),
      builder: (ctx, _) => PtiloFeedDensityPanel(
        controller: controller,
        store: store,
        destination: destination,
        showTimeline: showTimeline,
      ),
    ),
  );
}

class PtiloFeedDensityPanel extends StatelessWidget {
  const PtiloFeedDensityPanel({
    super.key,
    required this.controller,
    required this.store,
    this.destination,
    this.showTimeline = true,
  });

  final PtiloWorkspaceController controller;
  final PtiloSettingsStore store;
  final String? destination;
  final bool showTimeline;

  String _tierWaterfall(BuildContext c, int w) => w <= 170
      ? ptiloL10n(c, '紧凑', 'Compact')
      : w <= 240
      ? ptiloL10n(c, '适中', 'Medium')
      : ptiloL10n(c, '宽松', 'Loose');

  String _tierSocial(BuildContext c, int w) => w <= 380
      ? ptiloL10n(c, '紧凑', 'Compact')
      : w <= 540
      ? ptiloL10n(c, '适中', 'Medium')
      : ptiloL10n(c, '宽松', 'Loose');

  void _reset() {
    store.setValues({
      'cards.cardAspectMode': 'MASONRY',
      'cards.cardMinWidthDp': kWaterfallMinWidthDefault,
      'cards.cardGridSpacingDp': kWaterfallSpacingDefault,
      'cards.masonryMultiImageCarousel': true,
      'cards.masonrySwipeStepScroll': false,
      'cards.socialSwipeStepScroll': false,
      'cards.socialFeedMinWidthDp': kSocialMinWidthDefault,
      'cards.socialMultiColumnThresholdDp': kSocialMultiColumnDefault,
      'cards.socialPostColumnMode': 'SINGLE',
      'cards.mergeSingleImagePosts': false,
      'cards.cardTagDisplayMode': PtiloCardTagDisplayMode.off.storageValue,
      'cards.cardShowTags': false,
      'cards.masonryHorizontalMode': false,
      'cards.masonryHoverMagnifier': false,
      'cards.socialHorizontalMode': false,
    });
    controller.setCardAspectMode(PtiloCardAspectMode.masonry);
    controller.setMasonryMultiImageCarousel(true);
    if (showTimeline && destination != null) {
      controller.setTimelineConfigFor(
        destination!,
        VenireTimelineConfig.disabled,
      );
    }
  }

  @override
  Widget build(BuildContext context) {
    final theme = Theme.of(context);
    final waterfallWidth = store
        .intValue('cards.cardMinWidthDp', kWaterfallMinWidthDefault)
        .clamp(kWaterfallMinWidthMin, kWaterfallMinWidthMax);
    final spacing = store
        .intValue('cards.cardGridSpacingDp', kWaterfallSpacingDefault)
        .clamp(kWaterfallSpacingMin, kWaterfallSpacingMax);
    final socialWidth = store
        .intValue('cards.socialFeedMinWidthDp', kSocialMinWidthDefault)
        .clamp(kSocialMinWidthMin, kSocialMinWidthMax);
    final threshold = store
        .intValue(
          'cards.socialMultiColumnThresholdDp',
          kSocialMultiColumnDefault,
        )
        .clamp(kSocialMultiColumnMin, kSocialMultiColumnMax);
    final arrangement = store.boolValue('cards.mergeSingleImagePosts', false)
        ? _SocialArrangement.merged
        : store.stringValue('cards.socialPostColumnMode', 'SINGLE') == 'DOUBLE'
        ? _SocialArrangement.double
        : _SocialArrangement.single;
    final activeLayout = destination != null
        ? controller.layoutModeFor(destination!)
        : controller.layoutMode;
    final isSocial = activeLayout == PtiloFeedLayoutMode.stream;
    final tagDisplayMode = PtiloCardTagDisplayMode.fromStore(store);

    return SizedBox(
      width: 308,
      child: ConstrainedBox(
        constraints: const BoxConstraints(maxHeight: 560),
        child: SingleChildScrollView(
          padding: const EdgeInsets.symmetric(horizontal: 14, vertical: 10),
          child: Column(
            crossAxisAlignment: CrossAxisAlignment.stretch,
            children: [
              Row(
                children: [
                  Expanded(
                    child: Text(
                      ptiloL10n(context, '形态与显示样式', 'Layout & Style'),
                      style: theme.textTheme.titleSmall?.copyWith(
                        fontWeight: FontWeight.w700,
                      ),
                    ),
                  ),
                  TextButton(
                    key: const ValueKey('ptilo_density_reset'),
                    onPressed: _reset,
                    child: Text(ptiloL10n(context, '重置', 'Reset')),
                  ),
                ],
              ),
              const SizedBox(height: 6),
              ConnectedButtonGroup.singleSelect<PtiloFeedLayoutMode>(
                key: const ValueKey('ptilo_density_layout_tabs'),
                size: ConnectedButtonSize.s,
                selected: isSocial
                    ? PtiloFeedLayoutMode.stream
                    : PtiloFeedLayoutMode.masonry,
                onChanged: (mode) {
                  if (destination != null) {
                    controller.setLayoutModeFor(destination!, mode);
                  } else {
                    controller.setLayoutMode(mode);
                  }
                },
                options: [
                  ConnectedButtonOption(
                    value: PtiloFeedLayoutMode.masonry,
                    label: Text(ptiloL10n(context, '瀑布流', 'Masonry')),
                  ),
                  ConnectedButtonOption(
                    value: PtiloFeedLayoutMode.stream,
                    label: Text(ptiloL10n(context, '信息流', 'Feed')),
                  ),
                ],
              ),
              const SizedBox(height: 10),
              _Section(
                title: ptiloL10n(
                  context,
                  '瀑布流样式与密度',
                  'Masonry Style & Density',
                ),
                active: !isSocial,
                children: [
                  _SliderRow(
                    label: ptiloL10n(context, '卡片列宽', 'Card Width'),
                    valueText:
                        '${_tierWaterfall(context, waterfallWidth)} · $waterfallWidth dp',
                    value: waterfallWidth.toDouble(),
                    min: kWaterfallMinWidthMin.toDouble(),
                    max: kWaterfallMinWidthMax.toDouble(),
                    onChanged: (v) =>
                        store.setValue('cards.cardMinWidthDp', v.round()),
                  ),
                  _SliderRow(
                    label: ptiloL10n(context, '网格间距', 'Grid Spacing'),
                    valueText: '$spacing dp',
                    value: spacing.toDouble(),
                    min: kWaterfallSpacingMin.toDouble(),
                    max: kWaterfallSpacingMax.toDouble(),
                    onChanged: (v) =>
                        store.setValue('cards.cardGridSpacingDp', v.round()),
                  ),
                  Text(
                    ptiloL10n(context, '画幅宽高比', 'Aspect Ratio'),
                    style: theme.textTheme.bodySmall,
                  ),
                  const SizedBox(height: 4),
                  ConnectedButtonGroup.singleSelect<PtiloCardAspectMode>(
                    size: ConnectedButtonSize.xs,
                    selected: controller.cardAspectMode,
                    onChanged: (m) {
                      controller.setCardAspectMode(m);
                      store.setValue(
                        'cards.cardAspectMode',
                        m.name.toUpperCase(),
                      );
                    },
                    options: [
                      for (final (m, l) in [
                        (
                          PtiloCardAspectMode.masonry,
                          ptiloL10n(context, '原比例', 'Original'),
                        ),
                        (PtiloCardAspectMode.square, '1:1'),
                        (PtiloCardAspectMode.portrait, '3:4'),
                        (PtiloCardAspectMode.landscape, '4:3'),
                      ])
                        ConnectedButtonOption(value: m, label: Text(l)),
                    ],
                  ),
                  _SwitchRow(
                    title: ptiloL10n(context, '多图轮播预览', 'Multi-image Carousel'),
                    subtitle: ptiloL10n(
                      context,
                      '多图作品使用 Expressive 轮播展示',
                      'Show multi-page works in an Expressive carousel',
                    ),
                    value: controller.masonryMultiImageCarousel,
                    onChanged: (v) {
                      controller.setMasonryMultiImageCarousel(v);
                      store.setValue('cards.masonryMultiImageCarousel', v);
                    },
                  ),
                  _SwitchRow(
                    title: ptiloL10n(context, '横向翻页模式', 'Horizontal Paging'),
                    subtitle: ptiloL10n(
                      context,
                      '移动端左右滑动，桌面端滚轮上下切页',
                      'Swipe on mobile; mouse wheel turns pages on desktop',
                    ),
                    value: store.boolValue(
                      'cards.masonryHorizontalMode',
                      false,
                    ),
                    onChanged: (v) =>
                        store.setValue('cards.masonryHorizontalMode', v),
                  ),
                  if (isVenireDesktopPlatform)
                    _SwitchRow(
                      title: ptiloL10n(
                        context,
                        '悬停磁力放大镜',
                        'Hover Magnetic Lens',
                      ),
                      subtitle: ptiloL10n(
                        context,
                        '悬停卡片磁力波浪放大并展示更多信息',
                        'Magnetic wave zoom with extra artwork details on hover',
                      ),
                      value: store.boolValue(
                        'cards.masonryHoverMagnifier',
                        false,
                      ),
                      onChanged: (v) =>
                          store.setValue('cards.masonryHoverMagnifier', v),
                    ),
                  _SwitchRow(
                    title: ptiloL10n(context, '轻滑平滑翻项', 'Swipe Step Scroll'),
                    subtitle: ptiloL10n(
                      context,
                      '上滑一定距离平滑滚到下一项，下滑返回上一项',
                      'Short swipe scrolls to the next / previous item',
                    ),
                    value: store.boolValue(
                      'cards.masonrySwipeStepScroll',
                      false,
                    ),
                    onChanged: (v) =>
                        store.setValue('cards.masonrySwipeStepScroll', v),
                  ),
                ],
              ),
              const SizedBox(height: 10),
              _Section(
                title: ptiloL10n(context, '信息流密度', 'Feed Density'),
                active: isSocial,
                children: [
                  _SliderRow(
                    label: ptiloL10n(context, '帖子列宽', 'Post Width'),
                    valueText:
                        '${_tierSocial(context, socialWidth)} · $socialWidth dp',
                    value: socialWidth.toDouble(),
                    min: kSocialMinWidthMin.toDouble(),
                    max: kSocialMinWidthMax.toDouble(),
                    onChanged: (v) =>
                        store.setValue('cards.socialFeedMinWidthDp', v.round()),
                  ),
                  _SliderRow(
                    label: ptiloL10n(
                      context,
                      '外层多列阈值',
                      'Multi-column Threshold',
                    ),
                    valueText: '$threshold dp',
                    value: threshold.toDouble(),
                    min: kSocialMultiColumnMin.toDouble(),
                    max: kSocialMultiColumnMax.toDouble(),
                    onChanged: (v) => store.setValue(
                      'cards.socialMultiColumnThresholdDp',
                      v.round(),
                    ),
                  ),
                  ConnectedButtonGroup.singleSelect<_SocialArrangement>(
                    size: ConnectedButtonSize.xs,
                    selected: arrangement,
                    onChanged: (a) => store.setValues(switch (a) {
                      _SocialArrangement.single => {
                        'cards.mergeSingleImagePosts': false,
                        'cards.socialPostColumnMode': 'SINGLE',
                      },
                      _SocialArrangement.double => {
                        'cards.mergeSingleImagePosts': false,
                        'cards.socialPostColumnMode': 'DOUBLE',
                      },
                      _SocialArrangement.merged => {
                        'cards.mergeSingleImagePosts': true,
                      },
                    }),
                    options: [
                      ConnectedButtonOption(
                        value: _SocialArrangement.single,
                        label: Text(ptiloL10n(context, '单列', 'Single')),
                      ),
                      ConnectedButtonOption(
                        value: _SocialArrangement.double,
                        label: Text(ptiloL10n(context, '双列', 'Double')),
                      ),
                      ConnectedButtonOption(
                        value: _SocialArrangement.merged,
                        label: Text(ptiloL10n(context, '合并', 'Merged')),
                      ),
                    ],
                  ),
                  _SwitchRow(
                    title: ptiloL10n(context, '横向翻页模式', 'Horizontal Paging'),
                    subtitle: ptiloL10n(
                      context,
                      '移动端左右滑动，桌面端滚轮上下切页',
                      'Swipe on mobile; mouse wheel turns pages on desktop',
                    ),
                    value: store.boolValue(
                      'cards.socialHorizontalMode',
                      false,
                    ),
                    onChanged: (v) =>
                        store.setValue('cards.socialHorizontalMode', v),
                  ),
                  _SwitchRow(
                    title: ptiloL10n(context, '轻滑平滑翻项', 'Swipe Step Scroll'),
                    subtitle: ptiloL10n(
                      context,
                      '上滑一定距离平滑滚到下一条，下滑返回上一条',
                      'Short swipe scrolls to the next / previous post',
                    ),
                    value: store.boolValue(
                      'cards.socialSwipeStepScroll',
                      false,
                    ),
                    onChanged: (v) =>
                        store.setValue('cards.socialSwipeStepScroll', v),
                  ),
                ],
              ),
              const SizedBox(height: 10),
              _Section(
                title: ptiloL10n(context, '卡片标签显示', 'Card Tag Display'),
                active: tagDisplayMode != PtiloCardTagDisplayMode.off,
                children: [
                  ConnectedButtonGroup.singleSelect<PtiloCardTagDisplayMode>(
                    key: const ValueKey('ptilo_density_tag_display_mode'),
                    size: ConnectedButtonSize.xs,
                    selected: tagDisplayMode,
                    onChanged: (mode) =>
                        savePtiloCardTagDisplayMode(store, mode),
                    options: [
                      ConnectedButtonOption(
                        value: PtiloCardTagDisplayMode.off,
                        label: Text(ptiloL10n(context, '不显示', 'Off')),
                      ),
                      ConnectedButtonOption(
                        value: PtiloCardTagDisplayMode.favoritesOnly,
                        label: Text(ptiloL10n(context, '仅已收藏', 'Favorites')),
                      ),
                      ConnectedButtonOption(
                        value: PtiloCardTagDisplayMode.all,
                        label: Text(ptiloL10n(context, '全部', 'All')),
                      ),
                    ],
                  ),
                ],
              ),
              if (showTimeline && destination != null) ...[
                const SizedBox(height: 10),
                _TimelineConfigSection(
                  destination: destination!,
                  controller: controller,
                ),
              ],
            ],
          ),
        ),
      ),
    );
  }
}

class _TimelineConfigSection extends StatelessWidget {
  const _TimelineConfigSection({
    required this.destination,
    required this.controller,
  });

  final String destination;
  final PtiloWorkspaceController controller;

  void _update(VenireTimelineConfig next) {
    controller.setTimelineConfigFor(destination, next);
  }

  @override
  Widget build(BuildContext context) {
    final theme = Theme.of(context);
    final caps = controller.timelineCapabilitiesFor(destination);
    final config = controller.timelineConfigFor(destination);
    final matchedPreset = config.matchedPreset;

    return _Section(
      title: ptiloL10n(context, '时间线分组', 'Timeline Grouping'),
      active: config.enabled,
      children: [
        _SwitchRow(
          title: ptiloL10n(context, '启用时间线模式', 'Enable Timeline Mode'),
          subtitle: ptiloL10n(
            context,
            '按时间切片分组展示，可叠加二次分类',
            'Slice feed into chronological sections with optional sub-groups',
          ),
          value: config.enabled,
          onChanged: (enabled) {
            if (!enabled) {
              _update(config.copyWith(enabled: false));
            } else {
              final preset = caps.defaultPreset == VenireTimelinePreset.off
                  ? VenireTimelinePreset.artistChronicle
                  : caps.defaultPreset;
              _update(
                VenireTimelineConfig.fromPreset(preset).normalizeFor(caps),
              );
            }
          },
        ),
        const SizedBox(height: 4),
        Text(
          ptiloL10n(context, '快捷预设', 'Quick Presets'),
          style: theme.textTheme.bodySmall,
        ),
        const SizedBox(height: 4),
        Wrap(
          spacing: 6,
          runSpacing: 6,
          children: [
            _MiniChoiceChip(
              key: const ValueKey('ptilo_timeline_preset_off'),
              label: ptiloL10n(context, '关闭', 'Off'),
              selected: !config.enabled,
              onSelected: () => _update(VenireTimelineConfig.disabled),
            ),
            if (caps.allowedSubGroups.contains(VenireTimelineSubGroup.artist))
              _MiniChoiceChip(
                key: const ValueKey('ptilo_timeline_preset_daily'),
                label: ptiloL10n(context, '追更日报', 'Daily Follow'),
                selected: matchedPreset == VenireTimelinePreset.dailyFollow,
                onSelected: () => _update(
                  VenireTimelineConfig.fromPreset(
                    VenireTimelinePreset.dailyFollow,
                  ).normalizeFor(caps),
                ),
              ),
            _MiniChoiceChip(
              key: const ValueKey('ptilo_timeline_preset_chronicle'),
              label: ptiloL10n(context, '按月编年', 'Chronicle'),
              selected: matchedPreset == VenireTimelinePreset.artistChronicle,
              onSelected: () => _update(
                VenireTimelineConfig.fromPreset(
                  VenireTimelinePreset.artistChronicle,
                ).normalizeFor(caps),
              ),
            ),
            _MiniChoiceChip(
              key: const ValueKey('ptilo_timeline_preset_highlights'),
              label: ptiloL10n(context, '月度精选', 'Highlights'),
              selected:
                  matchedPreset == VenireTimelinePreset.monthlyHighlights,
              onSelected: () => _update(
                VenireTimelineConfig.fromPreset(
                  VenireTimelinePreset.monthlyHighlights,
                ).normalizeFor(caps),
              ),
            ),
          ],
        ),
        if (config.enabled) ...[
          if (caps.allowedAxes.length > 1) ...[
            const SizedBox(height: 10),
            Text(
              ptiloL10n(context, '时间轴依据', 'Time Axis'),
              style: theme.textTheme.bodySmall,
            ),
            const SizedBox(height: 4),
            ConnectedButtonGroup.singleSelect<VenireTimelineAxis>(
              size: ConnectedButtonSize.xs,
              selected: config.axis,
              onChanged: (axis) => _update(config.copyWith(axis: axis)),
              options: [
                if (caps.allowedAxes.contains(VenireTimelineAxis.publishedAt))
                  ConnectedButtonOption(
                    value: VenireTimelineAxis.publishedAt,
                    label: Text(ptiloL10n(context, '发布时间', 'Published')),
                  ),
                if (caps.allowedAxes.contains(VenireTimelineAxis.bookmarkedAt))
                  ConnectedButtonOption(
                    value: VenireTimelineAxis.bookmarkedAt,
                    label: Text(ptiloL10n(context, '加入时间', 'Saved')),
                  ),
                if (caps.allowedAxes.contains(VenireTimelineAxis.ingestedAt))
                  ConnectedButtonOption(
                    value: VenireTimelineAxis.ingestedAt,
                    label: Text(ptiloL10n(context, '收录时间', 'Ingested')),
                  ),
              ],
            ),
          ],
          const SizedBox(height: 10),
          Text(
            ptiloL10n(context, '时间粒度', 'Granularity'),
            style: theme.textTheme.bodySmall,
          ),
          const SizedBox(height: 4),
          Wrap(
            spacing: 6,
            runSpacing: 6,
            children: [
              for (final (g, zh, en) in const [
                (VenireTimelineGranularity.smartRelative, '智能相对', 'Smart'),
                (VenireTimelineGranularity.day, '按日', 'Day'),
                (VenireTimelineGranularity.week, '按周', 'Week'),
                (VenireTimelineGranularity.month, '按月', 'Month'),
                (VenireTimelineGranularity.quarter, '按季', 'Quarter'),
                (VenireTimelineGranularity.year, '按年', 'Year'),
                (VenireTimelineGranularity.burst, '爆发聚类', 'Burst'),
              ])
                _MiniChoiceChip(
                  label: ptiloL10n(context, zh, en),
                  selected: config.granularity == g,
                  onSelected: () => _update(config.copyWith(granularity: g)),
                ),
            ],
          ),
          const SizedBox(height: 10),
          Text(
            ptiloL10n(context, '时间方向', 'Order'),
            style: theme.textTheme.bodySmall,
          ),
          const SizedBox(height: 4),
          ConnectedButtonGroup.singleSelect<VenireTimelineOrder>(
            size: ConnectedButtonSize.xs,
            selected: config.order,
            onChanged: (order) => _update(config.copyWith(order: order)),
            options: [
              ConnectedButtonOption(
                value: VenireTimelineOrder.descending,
                label: Text(ptiloL10n(context, '最新在前', 'Newest')),
              ),
              ConnectedButtonOption(
                value: VenireTimelineOrder.ascending,
                label: Text(ptiloL10n(context, '最早在前', 'Oldest')),
              ),
            ],
          ),
          if (caps.allowedSubGroups.length > 1) ...[
            const SizedBox(height: 10),
            Text(
              ptiloL10n(context, '组内二次分类', 'Secondary Group'),
              style: theme.textTheme.bodySmall,
            ),
            const SizedBox(height: 4),
            Wrap(
              spacing: 6,
              runSpacing: 6,
              children: [
                for (final (sg, zh, en) in const [
                  (VenireTimelineSubGroup.none, '不分组', 'None'),
                  (VenireTimelineSubGroup.artist, '按画师', 'Artist'),
                  (VenireTimelineSubGroup.source, '按来源', 'Source'),
                  (VenireTimelineSubGroup.mediaKind, '按类型', 'Media'),
                  (VenireTimelineSubGroup.series, '按系列', 'Series'),
                ])
                  if (caps.allowedSubGroups.contains(sg))
                    _MiniChoiceChip(
                      label: ptiloL10n(context, zh, en),
                      selected: config.subGroup == sg,
                      onSelected: () => _update(config.copyWith(subGroup: sg)),
                    ),
              ],
            ),
          ],
          if (config.subGroup != VenireTimelineSubGroup.none) ...[
            const SizedBox(height: 10),
            Text(
              ptiloL10n(context, '子分组形态', 'Sub-group Layout'),
              style: theme.textTheme.bodySmall,
            ),
            const SizedBox(height: 4),
            ConnectedButtonGroup.singleSelect<VenireTimelineSubGroupLayout>(
              size: ConnectedButtonSize.xs,
              selected: config.subGroupLayout,
              onChanged: (layout) =>
                  _update(config.copyWith(subGroupLayout: layout)),
              options: [
                ConnectedButtonOption(
                  value: VenireTimelineSubGroupLayout.inheritFeed,
                  label: Text(ptiloL10n(context, '跟随主布局', 'Inherit')),
                ),
                ConnectedButtonOption(
                  value: VenireTimelineSubGroupLayout.horizontalSwimlane,
                  label: Text(ptiloL10n(context, '横向泳道', 'Swimlane')),
                ),
              ],
            ),
            const SizedBox(height: 10),
            Text(
              ptiloL10n(context, '每组默认展开数', 'Collapse Cap'),
              style: theme.textTheme.bodySmall,
            ),
            const SizedBox(height: 4),
            ConnectedButtonGroup.singleSelect<int>(
              size: ConnectedButtonSize.xs,
              selected: config.collapseAfter ?? 0,
              onChanged: (cap) => _update(
                cap <= 0
                    ? config.copyWith(clearCollapseAfter: true)
                    : config.copyWith(collapseAfter: cap),
              ),
              options: [
                ConnectedButtonOption(
                  value: 0,
                  label: Text(ptiloL10n(context, '全部', 'All')),
                ),
                const ConnectedButtonOption(value: 4, label: Text('4')),
                const ConnectedButtonOption(value: 6, label: Text('6')),
                const ConnectedButtonOption(value: 8, label: Text('8')),
              ],
            ),
          ],
          const SizedBox(height: 10),
          Text(
            ptiloL10n(context, '组内排序', 'Intra-section Sort'),
            style: theme.textTheme.bodySmall,
          ),
          const SizedBox(height: 4),
          Wrap(
            spacing: 6,
            runSpacing: 6,
            children: [
              for (final (s, zh, en) in const [
                (VenireTimelineIntraSort.preserveOrder, '保持原序', 'Default'),
                (VenireTimelineIntraSort.timeDesc, '时间倒序', 'Newest'),
                (VenireTimelineIntraSort.timeAsc, '时间正序', 'Oldest'),
                (VenireTimelineIntraSort.popularityDesc, '热度优先', 'Popular'),
              ])
                _MiniChoiceChip(
                  label: ptiloL10n(context, zh, en),
                  selected: config.intraSort == s,
                  onSelected: () => _update(config.copyWith(intraSort: s)),
                ),
            ],
          ),
        ],
      ],
    );
  }
}

class _MiniChoiceChip extends StatelessWidget {
  const _MiniChoiceChip({
    super.key,
    required this.label,
    required this.selected,
    required this.onSelected,
  });

  final String label;
  final bool selected;
  final VoidCallback onSelected;

  @override
  Widget build(BuildContext context) {
    return ChoiceChip(
      label: Text(label),
      selected: selected,
      visualDensity: VisualDensity.compact,
      materialTapTargetSize: MaterialTapTargetSize.shrinkWrap,
      onSelected: (_) => onSelected(),
    );
  }
}

class _Section extends StatelessWidget {
  const _Section({
    required this.title,
    required this.active,
    required this.children,
  });

  final String title;
  final bool active;
  final List<Widget> children;

  @override
  Widget build(BuildContext context) {
    final scheme = Theme.of(context).colorScheme;
    final text = Theme.of(context).textTheme;
    final card = M3ECard(
      variant: M3ECardVariant.filled,
      padding: EdgeInsets.zero,
      color: active
          ? Color.alphaBlend(
              scheme.secondaryContainer.withValues(alpha: 0.42),
              scheme.surfaceContainerHigh,
            )
          : scheme.surfaceContainer,
      borderRadius: BorderRadius.circular(16),
      child: Padding(
        padding: const EdgeInsets.symmetric(horizontal: 12, vertical: 10),
        child: Column(
          crossAxisAlignment: CrossAxisAlignment.stretch,
          children: [
            Row(
              children: [
                Expanded(
                  child: Text(
                    title,
                    style: text.labelLarge?.copyWith(
                      color: active ? scheme.primary : scheme.onSurfaceVariant,
                    ),
                  ),
                ),
                if (active)
                  Badge(
                    backgroundColor: scheme.primaryContainer,
                    textColor: scheme.onPrimaryContainer,
                    label: Text(ptiloL10n(context, '当前', 'Current')),
                  ),
              ],
            ),
            const SizedBox(height: 6),
            ...children,
          ],
        ),
      ),
    );
    if (!active) return card;
    return DecoratedBox(
      position: DecorationPosition.foreground,
      decoration: BoxDecoration(
        borderRadius: BorderRadius.circular(16),
        border: Border.all(color: scheme.primary.withValues(alpha: 0.35)),
      ),
      child: card,
    );
  }
}

class _SliderRow extends StatelessWidget {
  const _SliderRow({
    required this.label,
    required this.valueText,
    required this.value,
    required this.min,
    required this.max,
    required this.onChanged,
  });

  final String label;
  final String valueText;
  final double value;
  final double min;
  final double max;
  final ValueChanged<double> onChanged;

  @override
  Widget build(BuildContext context) {
    final theme = Theme.of(context);
    return Column(
      crossAxisAlignment: CrossAxisAlignment.stretch,
      children: [
        Row(
          children: [
            Expanded(child: Text(label, style: theme.textTheme.bodySmall)),
            Text(
              valueText,
              style: theme.textTheme.labelMedium?.copyWith(
                color: theme.colorScheme.primary,
              ),
            ),
          ],
        ),
        VenireSlider(value: value, min: min, max: max, onChanged: onChanged),
      ],
    );
  }
}

class _SwitchRow extends StatelessWidget {
  const _SwitchRow({
    required this.title,
    required this.subtitle,
    required this.value,
    required this.onChanged,
  });

  final String title;
  final String subtitle;
  final bool value;
  final ValueChanged<bool> onChanged;

  @override
  Widget build(BuildContext context) => Material(
    type: MaterialType.transparency,
    child: VenireSwitchListTile(
      contentPadding: EdgeInsets.zero,
      title: Text(title),
      subtitle: Text(subtitle, maxLines: 1, overflow: TextOverflow.ellipsis),
      value: value,
      onChanged: onChanged,
    ),
  );
}
