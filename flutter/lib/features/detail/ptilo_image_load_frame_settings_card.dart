import 'package:flutter/material.dart';
import 'package:venire_design_system/venire_design_system.dart';

import 'package:ptilo_flutter/features/detail/ptilo_side_detail_settings.dart';
import 'package:ptilo_flutter/features/settings/ptilo_settings_l10n.dart';
import 'package:ptilo_flutter/features/settings/ptilo_settings_sections.dart';
import 'package:ptilo_flutter/features/settings/ptilo_settings_store.dart';

/// 详情页「图片加载边框动画」配置卡片（可选内置实时预览）。
///
/// 在「自定义详情页与工具区」中可直接联动顶部预览舞台（`showPreview: false`）。
class PtiloImageLoadFrameSettingsCard extends StatelessWidget {
  const PtiloImageLoadFrameSettingsCard({
    super.key,
    required this.store,
    this.showPreview = true,
  });

  final PtiloSettingsStore store;
  final bool showPreview;

  @override
  Widget build(BuildContext context) {
    return ListenableBuilder(
      listenable: store,
      builder: (context, _) {
        final config = loadPtiloImageLoadFrameConfig(store);
        final scheme = Theme.of(context).colorScheme;
        final tt = Theme.of(context).textTheme;

        return PtiloSettingsGroupCard(
          key: const ValueKey('ptilo_image_load_frame_settings_card'),
          title: ptiloL10n(
            context,
            '图片加载边框动画',
            'Image Loading Border Animation',
          ),
          subtitle: ptiloL10n(
            context,
            '原图下载与解码期间在图片四周显示的进度/循环边框动效',
            'Animated border effect around detail images while loading',
          ),
          child: Column(
            crossAxisAlignment: CrossAxisAlignment.start,
            children: [
              if (showPreview) ...[
                // 实时效果预览舞台
                Container(
                  width: double.infinity,
                  padding: const EdgeInsets.symmetric(
                    horizontal: 14,
                    vertical: 12,
                  ),
                  decoration: BoxDecoration(
                    color: scheme.surfaceContainerLowest,
                    borderRadius: BorderRadius.circular(16),
                  ),
                  child: Row(
                    children: [
                      SizedBox(
                        width: 136,
                        height: 82,
                        child: VenireImageLoadFrame(
                          key: const ValueKey('ptilo_image_load_frame_preview'),
                          enabled: config.enabled,
                          style: config.style,
                          showCenterIndicator: config.showCenterIndicator,
                          indicatorStyle: config.indicatorStyle,
                          showPercentage: config.showPercentage,
                          progress: 0.68,
                          borderRadius: 14,
                          child: DecoratedBox(
                            decoration: BoxDecoration(
                              color: scheme.surfaceContainerHigh,
                              borderRadius: BorderRadius.circular(14),
                            ),
                            child: config.enabled && config.showCenterIndicator
                                ? const SizedBox.expand()
                                : Center(
                                    child: Icon(
                                      Icons.image_outlined,
                                      size: 22,
                                      color: scheme.onSurfaceVariant.withValues(
                                        alpha: 0.72,
                                      ),
                                    ),
                                  ),
                          ),
                        ),
                      ),
                      const SizedBox(width: 14),
                      Expanded(
                        child: Column(
                          crossAxisAlignment: CrossAxisAlignment.start,
                          children: [
                            Text(
                              config.enabled
                                  ? ptiloL10n(context, '实时预览', 'Live Preview')
                                  : ptiloL10n(
                                      context,
                                      '边框动画已关闭',
                                      'Border Animation Off',
                                    ),
                              style: tt.labelLarge?.copyWith(
                                fontWeight: FontWeight.w700,
                                color: config.enabled
                                    ? scheme.primary
                                    : scheme.onSurfaceVariant,
                              ),
                            ),
                            const SizedBox(height: 4),
                            Text(
                              _describeConfig(context, config),
                              style: tt.bodySmall?.copyWith(
                                color: scheme.onSurfaceVariant,
                              ),
                            ),
                          ],
                        ),
                      ),
                    ],
                  ),
                ),
                const SizedBox(height: 10),
              ],
              // 总开关
              PtiloConnectedPillGroup<bool>(
                keyPrefix: 'detail_image_load_frame_toggle',
                selectedValue: config.enabled,
                onSelected: (enabled) => store.setValue(
                  kPtiloDetailImageLoadFrameEnabledKey,
                  enabled,
                ),
                options: [
                  (
                    value: false,
                    label: ptiloL10n(context, '关', 'Off'),
                    icon: Icons.hide_image_outlined,
                  ),
                  (
                    value: true,
                    label: ptiloL10n(context, '开', 'On'),
                    icon: Icons.auto_awesome_rounded,
                  ),
                ],
              ),
              if (config.enabled) ...[
                const SizedBox(height: 10),
                Text(
                  ptiloL10n(context, '边框动画模式', 'Border Animation Style'),
                  style: tt.labelMedium?.copyWith(
                    color: scheme.onSurfaceVariant,
                    fontWeight: FontWeight.w700,
                  ),
                ),
                const SizedBox(height: 6),
                PtiloConnectedPillGroup<VenireImageLoadFrameStyle>(
                  keyPrefix: 'detail_image_load_frame_style',
                  expand: false,
                  selectedValue: config.style,
                  onSelected: (style) => store.setValue(
                    kPtiloDetailImageLoadFrameStyleKey,
                    encodePtiloImageLoadFrameStyle(style),
                  ),
                  options: [
                    (
                      value: VenireImageLoadFrameStyle.auto,
                      label: ptiloL10n(context, '跟随主题', 'Auto'),
                      icon: null,
                    ),
                    (
                      value: VenireImageLoadFrameStyle.energy,
                      label: ptiloL10n(context, '能量流光', 'Energy'),
                      icon: null,
                    ),
                    (
                      value: VenireImageLoadFrameStyle.expressive,
                      label: ptiloL10n(context, 'M3E 波浪', 'M3E Wavy'),
                      icon: null,
                    ),
                    (
                      value: VenireImageLoadFrameStyle.staticBorder,
                      label: ptiloL10n(context, '静态描边', 'Static'),
                      icon: null,
                    ),
                  ],
                ),
                const SizedBox(height: 8),
                PtiloSegmentedSwitchTile(
                  key: const ValueKey('detail_image_load_frame_center_switch'),
                  index: 0,
                  count: config.showCenterIndicator ? 2 : 1,
                  title: ptiloL10n(
                    context,
                    '叠加加载进度指示器',
                    'Show Loading Progress Overlay',
                  ),
                  subtitle: ptiloL10n(
                    context,
                    '默认叠加波浪进度条、环形进度条与数字百分比',
                    'Defaults to wavy bar, circular ring, and numeric percentage',
                  ),
                  value: config.showCenterIndicator,
                  onChanged: (v) => store.setValue(
                    kPtiloDetailImageLoadFrameCenterIndicatorKey,
                    v,
                  ),
                ),
                if (config.showCenterIndicator) ...[
                  PtiloSegmentedSwitchTile(
                    key: const ValueKey(
                      'detail_image_load_frame_percent_switch',
                    ),
                    index: 1,
                    count: 2,
                    title: ptiloL10n(context, '显示数字百分比', 'Show Percentage'),
                    subtitle: ptiloL10n(
                      context,
                      '实时展示原图加载百分比数字',
                      'Display numeric loading percentage alongside progress',
                    ),
                    value: config.showPercentage,
                    onChanged: (v) => store.setValue(
                      kPtiloDetailImageLoadFrameShowPercentageKey,
                      v,
                    ),
                  ),
                  const SizedBox(height: 8),
                  Text(
                    ptiloL10n(context, '进度指示器样式', 'Progress Indicator Style'),
                    style: tt.labelMedium?.copyWith(
                      color: scheme.onSurfaceVariant,
                      fontWeight: FontWeight.w700,
                    ),
                  ),
                  const SizedBox(height: 6),
                  PtiloConnectedPillGroup<VenireImageLoadIndicatorStyle>(
                    keyPrefix: 'detail_image_load_indicator_style',
                    expand: false,
                    selectedValue: config.indicatorStyle,
                    onSelected: (style) => store.setValue(
                      kPtiloDetailImageLoadFrameIndicatorStyleKey,
                      encodePtiloImageLoadIndicatorStyle(style),
                    ),
                    options: [
                      (
                        value: VenireImageLoadIndicatorStyle
                            .wavyAndCircularPercent,
                        label: ptiloL10n(context, '波浪 + 环形', 'Wavy + Ring'),
                        icon: null,
                      ),
                      (
                        value: VenireImageLoadIndicatorStyle.wavyBar,
                        label: ptiloL10n(context, '波浪进度条', 'Wavy Bar'),
                        icon: null,
                      ),
                      (
                        value: VenireImageLoadIndicatorStyle.circularRing,
                        label: ptiloL10n(context, '环形进度条', 'Circular'),
                        icon: null,
                      ),
                      (
                        value: VenireImageLoadIndicatorStyle.percentOnly,
                        label: ptiloL10n(context, '仅百分比', 'Percent Only'),
                        icon: null,
                      ),
                      (
                        value: VenireImageLoadIndicatorStyle.morphShape,
                        label: ptiloL10n(context, '循环形状', 'Morph Shape'),
                        icon: null,
                      ),
                    ],
                  ),
                ],
              ],
            ],
          ),
        );
      },
    );
  }

  String _describeConfig(
    BuildContext context,
    VenireImageLoadFrameConfig config,
  ) {
    if (!config.enabled) {
      return ptiloL10n(
        context,
        '关闭后加载原图不再显示外框动画，保留右下角进度角标',
        'No animated frame while loading; falls back to bottom-right progress badge',
      );
    }
    final borderDesc = switch (config.style) {
      VenireImageLoadFrameStyle.auto => ptiloL10n(
        context,
        '能量主题流光拖尾 / Expressive 波浪边框',
        'Energy sweep on EnergyUI / M3E wavy border on Expressive',
      ),
      VenireImageLoadFrameStyle.energy => ptiloL10n(
        context,
        '全光谱能量流光环绕',
        'Directional energy sweep around the image',
      ),
      VenireImageLoadFrameStyle.expressive => ptiloL10n(
        context,
        'M3E 波浪进度描边',
        'Material 3 Expressive wavy progress stroke',
      ),
      VenireImageLoadFrameStyle.staticBorder => ptiloL10n(
        context,
        '静态圆角描边',
        'Static rounded border',
      ),
    };
    if (!config.showCenterIndicator) return borderDesc;
    final indicatorDesc = switch (config.indicatorStyle) {
      VenireImageLoadIndicatorStyle.wavyAndCircularPercent => ptiloL10n(
        context,
        '波浪 + 环形进度条',
        'Wavy + Circular progress',
      ),
      VenireImageLoadIndicatorStyle.wavyBar => ptiloL10n(
        context,
        '波浪进度条',
        'Wavy progress bar',
      ),
      VenireImageLoadIndicatorStyle.circularRing => ptiloL10n(
        context,
        '环形进度条',
        'Circular progress ring',
      ),
      VenireImageLoadIndicatorStyle.percentOnly => ptiloL10n(
        context,
        '数字百分比',
        'Numeric percentage',
      ),
      VenireImageLoadIndicatorStyle.morphShape => ptiloL10n(
        context,
        '循环形状',
        'Morph shape',
      ),
    };
    final pctSuffix =
        config.showPercentage &&
            config.indicatorStyle != VenireImageLoadIndicatorStyle.percentOnly
        ? ptiloL10n(context, ' + 百分比', ' + %')
        : '';
    return '$borderDesc · $indicatorDesc$pctSuffix';
  }
}
