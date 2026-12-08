import 'package:flutter/material.dart';
import 'package:venire_design_system/venire_design_system.dart';
import 'package:ptilo_flutter/i18n/strings.g.dart';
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
                      Container(
                        padding: const EdgeInsets.symmetric(
                          horizontal: 10,
                          vertical: 8,
                        ),
                        decoration: BoxDecoration(
                          color: containerStyle == 'minimal'
                              ? Colors.transparent
                              : scheme.surfaceContainerHigh,
                          borderRadius: BorderRadius.circular(
                            containerStyle == 'card' ? 16 : 999,
                          ),
                        ),
                        child: Row(
                          children: [
                            if (showCounterBtn && pos == 'left') ...[
                              _ThumbCounterPill('${activePage + 1}/16'),
                              const SizedBox(width: 6),
                            ],
                            Expanded(
                              child: SingleChildScrollView(
                                scrollDirection: Axis.horizontal,
                                child: Row(
                                  children: [
                                    for (var i = 0; i < 9; i++) ...[
                                      if (i > 0) const SizedBox(width: 6),
                                      GestureDetector(
                                        onTap: () =>
                                            setState(() => activePage = i),
                                        child: Container(
                                          width: thumbSize
                                              .toDouble()
                                              .clamp(30, 52),
                                          height: thumbSize
                                              .toDouble()
                                              .clamp(30, 52),
                                          decoration: BoxDecoration(
                                            color: i == activePage
                                                ? scheme.primaryContainer
                                                : scheme.surfaceContainerHighest,
                                            borderRadius: BorderRadius.circular(
                                              itemShape == 'square'
                                                  ? 8
                                                  : (itemShape == 'round'
                                                      ? 26
                                                      : (i == activePage
                                                          ? 12
                                                          : 20)),
                                            ),
                                            border: i == activePage
                                                ? Border.all(
                                                    color: scheme.primary,
                                                    width: 2,
                                                  )
                                                : null,
                                          ),
                                          alignment: Alignment.center,
                                          child: Text(
                                            'P${i + 1}',
                                            style: tt.labelSmall?.copyWith(
                                              fontWeight: FontWeight.w800,
                                              color: i == activePage
                                                  ? scheme.onPrimaryContainer
                                                  : scheme.onSurfaceVariant,
                                            ),
                                          ),
                                        ),
                                      ),
                                    ],
                                  ],
                                ),
                              ),
                            ),
                            if (showCounterBtn && pos == 'right') ...[
                              const SizedBox(width: 6),
                              _ThumbCounterPill('${activePage + 1}/16'),
                            ],
                          ],
                        ),
                      ),
                    ],
                  ),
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
                Divider(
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
              ],
            ),
          );
        },
      ),
    ),
  );
}

class _ThumbCounterPill extends StatelessWidget {
  const _ThumbCounterPill(this.text);

  final String text;

  @override
  Widget build(BuildContext context) {
    final scheme = Theme.of(context).colorScheme;
    return Container(
      padding: const EdgeInsets.symmetric(horizontal: 10, vertical: 6),
      decoration: BoxDecoration(
        color: scheme.primaryContainer,
        borderRadius: BorderRadius.circular(999),
      ),
      child: Text(
        text,
        style: Theme.of(context).textTheme.labelSmall?.copyWith(
          color: scheme.onPrimaryContainer,
          fontWeight: FontWeight.w800,
        ),
      ),
    );
  }
}

