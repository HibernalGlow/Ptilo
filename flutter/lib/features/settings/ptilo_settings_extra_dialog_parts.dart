import 'package:flutter/material.dart';
import 'package:venire_design_system/venire_design_system.dart';
import 'package:venire_side_detail/venire_side_detail.dart';
import 'package:ptilo_flutter/i18n/strings.g.dart';
import 'package:ptilo_flutter/features/detail/ptilo_detail_tabs_l10n.dart';
import 'package:ptilo_flutter/features/detail/ptilo_side_detail_settings.dart';
import 'package:ptilo_flutter/features/settings/ptilo_settings_l10n.dart';
import 'package:ptilo_flutter/features/settings/ptilo_settings_sections.dart';
import 'package:ptilo_flutter/features/settings/ptilo_settings_store.dart';

/// 1:1 对齐 `63_dialog_thumbnail_customize` (`PtiloThumbnailBarCustomizeDialog.kt`)：
/// 实时可点击 P1..P4 + 1/16 预览条 + 数字按钮位置 + 容器风格 + 形状风格 + 基准大小滑块 + 数量限制 + 角标开关。
Future<void> showPtiloThumbnailBarCustomizeDialog(
  BuildContext context,
  PtiloSettingsStore store,
) {
  var activePage = 0;
  return showVenireOverlay<void>(
    context: context,
    builder: (context) => StatefulBuilder(
      builder: (context, setState) => ListenableBuilder(
        listenable: store,
        builder: (context, _) {
          final scheme = Theme.of(context).colorScheme;
          final tt = Theme.of(context).textTheme;
          final pos = store.stringValue(
            'appearance.thumbnailCounterPos',
            'right',
          );
          final containerStyle = store.stringValue(
            'appearance.thumbnailContainerStyle',
            'capsule',
          );
          final itemShape = store.stringValue(
            'appearance.thumbnailItemShape',
            'morph',
          );
          final thumbSize = store.intValue('appearance.thumbnailBaseSizeDp', 40);
          final visibleCount = store.intValue(
            'appearance.thumbnailStripCount',
            0,
          );
          final showCounterBtn = store.boolValue(
            'appearance.thumbnailShowCounter',
            true,
          );
          final wheelHorizontalScroll =
              loadPtiloDetailImageWheelHorizontalScroll(store);
          final carouselSwipe = loadPtiloDetailCarouselSwipeConfig(store);
          final detailTr = context.detailStrings;
          final mediaMode = store.stringValue(
            'appearance.detailMediaMode',
            'auto',
          );
          final tabsPlacement = store.stringValue(
            'appearance.detailTabsPlacement',
            'overlay',
          );

          final styleLabel = switch (containerStyle) {
            'card' => ptiloL10n(context, '圆角卡片', 'Rounded Card'),
            'glass' => ptiloL10n(context, '毛玻璃浮层', 'Frosted Glass'),
            'minimal' => ptiloL10n(context, '极简无底色', 'Minimal'),
            _ => ptiloL10n(context, '悬浮胶囊', 'Floating Capsule'),
          };
          final posLabel = pos == 'left'
              ? ptiloL10n(context, '左侧', 'Left')
              : ptiloL10n(context, '右侧（默认）', 'Right (Default)');

          return PtiloExpressiveDialogShell(
            key: const ValueKey('ptilo_thumbnail_bar_customize_dialog'),
            title: ptiloL10n(
              context,
              '多图缩略图底栏细节自定义',
              'Thumbnail Strip Customization',
            ),
            subtitle: ptiloL10n(
              context,
              '自由调整数字按钮位置、图片数量与尺寸、容器与形变风格',
              'Adjust counter position, size, container and shape style',
            ),
            showCloseButton: false,
            maxWidth: 560,
            footer: Row(
              mainAxisAlignment: MainAxisAlignment.end,
              children: [
                TextButton(
                  onPressed: () {
                    store.setValue('appearance.thumbnailCounterPos', 'right');
                    store.setValue(
                      'appearance.thumbnailContainerStyle',
                      'capsule',
                    );
                    store.setValue('appearance.thumbnailItemShape', 'morph');
                    store.setValue('appearance.thumbnailBaseSizeDp', 40);
                    store.setValue('appearance.thumbnailStripCount', 0);
                    store.setValue('appearance.thumbnailShowCounter', true);
                    store.setValue(kPtiloDetailImageWheelHorizontalScrollKey, true);
                    store.setValue(
                      kPtiloDetailCarouselDistancePagingKey,
                      false,
                    );
                    store.setValue(
                      kPtiloDetailCarouselDistanceThresholdPercentKey,
                      VenireCarouselSwipeConfig.defaultDistanceThresholdPercent,
                    );
                    store.setValue('appearance.detailMediaMode', 'auto');
                    store.setValue('appearance.detailTabsPlacement', 'overlay');
                  },
                  child: Text(
                    ptiloSettingTranslations(context).ptilo.restore_defaults,
                  ),
                ),
                const SizedBox(width: 8),
                FilledButton.tonal(
                  onPressed: () => Navigator.of(context).pop(),
                  child: Text(t.ptilo.done),
                ),
              ],
            ),
            child: Column(
              crossAxisAlignment: CrossAxisAlignment.start,
              children: [
                // 实时交互预览卡（1:1 对齐原版 P1..P9 + 1/16）
                Container(
                  padding: const EdgeInsets.all(14),
                  decoration: BoxDecoration(
                    color: scheme.surfaceContainerLowest,
                    borderRadius: BorderRadius.circular(18),
                  ),
                  child: Column(
                    children: [
                      Row(
                        children: [
                          Expanded(
                            child: Text(
                              ptiloL10n(
                                context,
                                '实时效果预览（可点击交互）',
                                'Live Preview (Interactive)',
                              ),
                              style: tt.labelMedium?.copyWith(
                                color: scheme.primary,
                                fontWeight: FontWeight.w700,
                              ),
                            ),
                          ),
                          Text(
                            '$posLabel · $styleLabel',
                            style: tt.labelSmall?.copyWith(
                              color: scheme.onSurfaceVariant,
                            ),
                          ),
                        ],
                      ),
                      const SizedBox(height: 10),
                      Center(
                        child: VenireDetailThumbnailStrip(
                          pageCount: 16,
                          activePage: activePage,
                          settings: loadPtiloThumbnailBarSettings(store),
                          onSelectPage: (i) => setState(() => activePage = i),
                        ),
                      ),
                    ],
                  ),
                ),
                const SizedBox(height: 12),
                Text(
                  ptiloL10n(context, '多图切换模式', 'Multi-Page Switch Mode'),
                  style: tt.labelLarge?.copyWith(
                    color: scheme.primary,
                    fontWeight: FontWeight.w800,
                  ),
                ),
                const SizedBox(height: 6),
                PtiloConnectedPillGroup<String>(
                  keyPrefix: 'detail_media_mode',
                  expand: true,
                  selectedValue: mediaMode,
                  onSelected: (v) =>
                      store.setValue('appearance.detailMediaMode', v),
                  options: [
                    (
                      value: 'auto',
                      label: ptiloL10n(context, '自动', 'Auto'),
                      icon: null,
                    ),
                    (
                      value: 'tabs',
                      label: ptiloL10n(context, '标签页', 'Tabs'),
                      icon: null,
                    ),
                    (
                      value: 'strip',
                      label: ptiloL10n(context, '缩略条', 'Strip'),
                      icon: null,
                    ),
                  ],
                ),
                const SizedBox(height: 10),
                Text(
                  ptiloL10n(context, '标签栏位置', 'Tabs Placement'),
                  style: tt.labelLarge?.copyWith(
                    color: scheme.primary,
                    fontWeight: FontWeight.w800,
                  ),
                ),
                const SizedBox(height: 6),
                PtiloConnectedPillGroup<String>(
                  keyPrefix: 'detail_tabs_placement',
                  expand: true,
                  selectedValue: tabsPlacement,
                  onSelected: (v) =>
                      store.setValue('appearance.detailTabsPlacement', v),
                  options: [
                    (
                      value: 'overlay',
                      label: ptiloL10n(context, '画布内嵌', 'Overlay'),
                      icon: null,
                    ),
                    (
                      value: 'outside',
                      label: ptiloL10n(context, '画布下方', 'Outside'),
                      icon: null,
                    ),
                  ],
                ),
                const SizedBox(height: 12),
                Text(
                  ptiloL10n(
                    context,
                    '数字按钮位置（推荐居右更符合操作流）',
                    'Counter Position',
                  ),
                  style: tt.labelLarge?.copyWith(
                    color: scheme.primary,
                    fontWeight: FontWeight.w800,
                  ),
                ),
                const SizedBox(height: 6),
                PtiloConnectedPillGroup<String>(
                  keyPrefix: 'thumb_pos',
                  selectedValue: pos,
                  onSelected: (v) =>
                      store.setValue('appearance.thumbnailCounterPos', v),
                  options: [
                    (
                      value: 'right',
                      label: ptiloL10n(context, '右侧（默认）', 'Right (Default)'),
                      icon: null,
                    ),
                    (
                      value: 'left',
                      label: ptiloL10n(context, '左侧', 'Left'),
                      icon: null,
                    ),
                  ],
                ),
                const SizedBox(height: 10),
                Text(
                  ptiloL10n(context, '底栏容器风格', 'Container Style'),
                  style: tt.labelLarge?.copyWith(
                    color: scheme.primary,
                    fontWeight: FontWeight.w800,
                  ),
                ),
                const SizedBox(height: 6),
                PtiloConnectedPillGroup<String>(
                  keyPrefix: 'thumb_container',
                  expand: true,
                  selectedValue: containerStyle,
                  onSelected: (v) =>
                      store.setValue('appearance.thumbnailContainerStyle', v),
                  options: [
                    (
                      value: 'capsule',
                      label: ptiloL10n(context, '悬浮胶囊', 'Floating Capsule'),
                      icon: null,
                    ),
                    (
                      value: 'card',
                      label: ptiloL10n(context, '圆角卡片', 'Rounded Card'),
                      icon: null,
                    ),
                    (
                      value: 'glass',
                      label: ptiloL10n(context, '毛玻璃浮层', 'Frosted Glass'),
                      icon: null,
                    ),
                    (
                      value: 'minimal',
                      label: ptiloL10n(context, '极简无底色', 'Minimal'),
                      icon: null,
                    ),
                  ],
                ),
                const SizedBox(height: 10),
                Text(
                  ptiloL10n(context, '缩略图形状风格', 'Item Shape Style'),
                  style: tt.labelLarge?.copyWith(
                    color: scheme.primary,
                    fontWeight: FontWeight.w800,
                  ),
                ),
                const SizedBox(height: 6),
                PtiloConnectedPillGroup<String>(
                  keyPrefix: 'thumb_shape',
                  expand: true,
                  selectedValue: itemShape,
                  onSelected: (v) =>
                      store.setValue('appearance.thumbnailItemShape', v),
                  options: [
                    (
                      value: 'morph',
                      label: ptiloL10n(context, '动态超椭圆形变', 'Dynamic Morph'),
                      icon: null,
                    ),
                    (
                      value: 'round',
                      label: ptiloL10n(context, '统一柔圆', 'Uniform Circle'),
                      icon: null,
                    ),
                    (
                      value: 'square',
                      label: ptiloL10n(context, '统一圆角方块', 'Rounded Square'),
                      icon: null,
                    ),
                  ],
                ),
                const SizedBox(height: 10),
                PtiloLabeledSliderRow(
                  label: ptiloL10n(context, '图片基准大小', 'Thumbnail Base Size'),
                  valueText: '$thumbSize dp',
                  value: thumbSize.toDouble(),
                  min: 32,
                  max: 56,
                  divisions: 12,
                  minLabel: ptiloL10n(context, '紧凑 32dp', 'Compact 32dp'),
                  midLabel: ptiloL10n(context, '标准 40dp', 'Standard 40dp'),
                  maxLabel: ptiloL10n(context, '宽大 56dp', 'Large 56dp'),
                  onChanged: (v) => store.setValue(
                    'appearance.thumbnailBaseSizeDp',
                    v.round(),
                  ),
                ),
                const SizedBox(height: 10),
                Text(
                  ptiloL10n(
                    context,
                    '单屏视窗图片数量限制',
                    'Max Thumbnails in Viewport',
                  ),
                  style: tt.labelLarge?.copyWith(
                    color: scheme.primary,
                    fontWeight: FontWeight.w800,
                  ),
                ),
                const SizedBox(height: 6),
                PtiloConnectedPillGroup<int>(
                  keyPrefix: 'thumb_limit',
                  expand: true,
                  selectedValue: visibleCount,
                  onSelected: (v) =>
                      store.setValue('appearance.thumbnailStripCount', v),
                  options: [
                    (
                      value: 0,
                      label: ptiloL10n(context, '全部滚动', 'Scroll All'),
                      icon: null,
                    ),
                    (
                      value: 5,
                      label: '5${ptiloL10n(context, '张', '')}',
                      icon: null,
                    ),
                    (
                      value: 7,
                      label: '7${ptiloL10n(context, '张', '')}',
                      icon: null,
                    ),
                    (
                      value: 9,
                      label: '9${ptiloL10n(context, '张', '')}',
                      icon: null,
                    ),
                    (
                      value: 11,
                      label: '11${ptiloL10n(context, '张', '')}',
                      icon: null,
                    ),
                  ],
                ),
                const SizedBox(height: 4),
                Text(
                  visibleCount == 0
                      ? ptiloL10n(
                          context,
                          '当前为全量滚动：加载全部页面供自由滑动切换',
                          'Scroll all pages freely',
                        )
                      : ptiloL10n(
                          context,
                          '当前单屏最多显示 $visibleCount 张缩略图',
                          'Show up to $visibleCount thumbnails per screen',
                        ),
                  style: tt.bodySmall?.copyWith(color: scheme.onSurfaceVariant),
                ),
                const SizedBox(height: 10),
                VenireDivider(
                  height: 1,
                  color: scheme.outlineVariant.withValues(alpha: 0.45),
                ),
                const SizedBox(height: 8),
                Row(
                  children: [
                    Expanded(
                      child: Column(
                        crossAxisAlignment: CrossAxisAlignment.start,
                        children: [
                          Text(
                            ptiloL10n(
                              context,
                              '显示数字角标按钮',
                              'Show Page Counter Button',
                            ),
                            style: tt.titleSmall?.copyWith(
                              fontWeight: FontWeight.w700,
                            ),
                          ),
                          const SizedBox(height: 2),
                          Text(
                            ptiloL10n(
                              context,
                              '显示当前所在页与总页数（如 1/31），点击快速展开全部画廊',
                              'Shows current/total page badge for quick gallery',
                            ),
                            style: tt.bodySmall?.copyWith(
                              color: scheme.onSurfaceVariant,
                            ),
                          ),
                        ],
                      ),
                    ),
                    const SizedBox(width: 12),
                    VenireSwitch(
                      value: showCounterBtn,
                      onChanged: (v) =>
                          store.setValue('appearance.thumbnailShowCounter', v),
                    ),
                  ],
                ),
                const SizedBox(height: 10),
                Row(
                  children: [
                    Expanded(
                      child: Column(
                        crossAxisAlignment: CrossAxisAlignment.start,
                        children: [
                          Text(
                            ptiloL10n(
                              context,
                              '图片上滚轮横向滚动',
                              'Horizontal Wheel Scroll on Image',
                            ),
                            style: tt.titleSmall?.copyWith(
                              fontWeight: FontWeight.w700,
                            ),
                          ),
                          const SizedBox(height: 2),
                          Text(
                            ptiloL10n(
                              context,
                              '在图片区域滚动滚轮时横向浏览多图；在图片外仍滚动详情页',
                              'Scroll wheel over the image scrolls horizontally; outside scrolls the detail page',
                            ),
                            style: tt.bodySmall?.copyWith(
                              color: scheme.onSurfaceVariant,
                            ),
                          ),
                        ],
                      ),
                    ),
                    const SizedBox(width: 12),
                    VenireSwitch(
                      key: const ValueKey(
                        'ptilo_detail_image_wheel_horizontal_switch',
                      ),
                      value: wheelHorizontalScroll,
                      onChanged: (v) => store.setValue(
                        kPtiloDetailImageWheelHorizontalScrollKey,
                        v,
                      ),
                    ),
                  ],
                ),
                const SizedBox(height: 10),
                Row(
                  children: [
                    Expanded(
                      child: Column(
                        crossAxisAlignment: CrossAxisAlignment.start,
                        children: [
                          Text(
                            detailTr.carouselDistancePaging,
                            style: tt.titleSmall?.copyWith(
                              fontWeight: FontWeight.w700,
                            ),
                          ),
                          const SizedBox(height: 2),
                          Text(
                            detailTr.carouselDistancePagingHint,
                            style: tt.bodySmall?.copyWith(
                              color: scheme.onSurfaceVariant,
                            ),
                          ),
                        ],
                      ),
                    ),
                    const SizedBox(width: 12),
                    VenireSwitch(
                      key: const ValueKey(
                        'ptilo_detail_carousel_distance_paging_switch',
                      ),
                      value: carouselSwipe.distancePaging,
                      onChanged: (v) => store.setValue(
                        kPtiloDetailCarouselDistancePagingKey,
                        v,
                      ),
                    ),
                  ],
                ),
                if (carouselSwipe.distancePaging) ...[
                  const SizedBox(height: 10),
                  PtiloLabeledSliderRow(
                    sliderKey: const ValueKey(
                      'ptilo_detail_carousel_distance_threshold_slider',
                    ),
                    label: detailTr.carouselDistanceThreshold,
                    valueText: detailTr.carouselDistanceThresholdValue(
                      percent: carouselSwipe.distanceThresholdPercent,
                    ),
                    value: carouselSwipe.distanceThresholdPercent.toDouble(),
                    min: VenireCarouselSwipeConfig.minDistanceThresholdPercent
                        .toDouble(),
                    max: VenireCarouselSwipeConfig.maxDistanceThresholdPercent
                        .toDouble(),
                    divisions: 18,
                    minLabel: detailTr.carouselDistanceFast,
                    midLabel: detailTr.carouselDistanceDefault,
                    maxLabel: detailTr.carouselDistanceOnePerScreen,
                    onChanged: (v) => store.setValue(
                      kPtiloDetailCarouselDistanceThresholdPercentKey,
                      v.round(),
                    ),
                  ),
                ],
              ],
            ),
          );
        },
      ),
    ),
  );
}
