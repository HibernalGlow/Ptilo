import 'package:flutter/material.dart';
import 'package:venire_bento_detail/venire_bento_detail.dart';

import 'package:ptilo_flutter/features/settings/ptilo_settings_store.dart';

/// 弹幕渲染配置（与 Kotlin `DanmakuSettings` 1:1 对齐，从 `PtiloSettingsStore` 实时读取）。
class PtiloDanmakuConfig {
  const PtiloDanmakuConfig({
    this.enabled = true,
    this.showInDetail = true,
    this.showInViewer = false,
    this.allowInteraction = true,
    this.loopPlayback = true,
    this.displayArea = 'EDGE_BANDS',
    this.customAreaStart = 0.08,
    this.customAreaEnd = 0.64,
    this.stylePreset = 'TRANSLUCENT_PILL',
    this.colorMode = 'SOURCE_ACCENT',
    this.fontScale = 1.0,
    this.globalAlpha = 0.88,
    this.globalSpeed = 1.0,
    this.maxOnScreen = 18,
    this.filterSpamComments = true,
    this.filterEmptyComments = true,
    this.autoTranslateComments = true,
  });

  final bool enabled;
  final bool showInDetail;
  final bool showInViewer;
  final bool allowInteraction;
  final bool loopPlayback;
  final String displayArea;
  final double customAreaStart;
  final double customAreaEnd;
  final String stylePreset;
  final String colorMode;
  final double fontScale;
  final double globalAlpha;
  final double globalSpeed;
  final int maxOnScreen;
  final bool filterSpamComments;
  final bool filterEmptyComments;
  final bool autoTranslateComments;

  factory PtiloDanmakuConfig.fromStore(PtiloSettingsStore store) {
    final start = store.doubleValue('danmaku.customAreaStart', 0.08).clamp(
      0.0,
      0.86,
    );
    final end = store.doubleValue('danmaku.customAreaEnd', 0.64).clamp(
      start + 0.14,
      1.0,
    );
    return PtiloDanmakuConfig(
      enabled: store.boolValue('danmaku.enabled', true),
      showInDetail: store.boolValue('danmaku.showInDetail', true),
      showInViewer: store.boolValue('danmaku.showInViewer', false),
      allowInteraction: store.boolValue('danmaku.allowInteraction', true),
      loopPlayback: store.boolValue('danmaku.loopPlayback', true),
      displayArea: store.stringValue('danmaku.displayArea', 'EDGE_BANDS'),
      customAreaStart: start,
      customAreaEnd: end,
      stylePreset: store.stringValue('danmaku.stylePreset', 'TRANSLUCENT_PILL'),
      colorMode: store.stringValue('danmaku.colorMode', 'SOURCE_ACCENT'),
      fontScale: store.doubleValue('danmaku.fontScale', 1.0).clamp(0.75, 1.5),
      globalAlpha: store.doubleValue('danmaku.globalAlpha', 0.88).clamp(
        0.2,
        1.0,
      ),
      globalSpeed: store.doubleValue('danmaku.globalSpeed', 1.0).clamp(
        0.5,
        2.0,
      ),
      maxOnScreen: store.intValue('danmaku.maxOnScreen', 18).clamp(4, 48),
      filterSpamComments: store.boolValue('danmaku.filterSpamComments', true),
      filterEmptyComments: store.boolValue('danmaku.filterEmptyComments', true),
      autoTranslateComments: store.boolValue(
        'danmaku.autoTranslateComments',
        true,
      ),
    );
  }

  /// 过滤空评论与 Shaft 风格垃圾/纯符号/重复刷屏评论。
  List<({String text, DanmakuSource source})> filterItems(
    List<({String text, DanmakuSource source})> items,
    Set<DanmakuSource> enabledSources,
  ) {
    final spamRe = RegExp(
      r'^(?:[!\?\.。，、~～\-_=+*\s]+|(.)\1{4,}|https?://\S+|.*(?:加微|vx|代充|刷赞).*)$',
      caseSensitive: false,
    );
    final out = <({String text, DanmakuSource source})>[];
    for (final item in items) {
      if (!enabledSources.contains(item.source)) continue;
      final trimmed = item.text.trim();
      if (filterEmptyComments && trimmed.isEmpty) continue;
      if (filterSpamComments &&
          item.source == DanmakuSource.comments &&
          spamRe.hasMatch(trimmed)) {
        continue;
      }
      out.add(item);
      if (out.length >= maxOnScreen) break;
    }
    return out;
  }

  /// 返回当前显示区域的垂直比例区间 `(topFraction, bottomFraction)` 列表。
  List<(double, double)> resolvedVerticalBands() => switch (displayArea) {
    'TOP_QUARTER' => const [(0.0, 0.28)],
    'TOP_HALF' => const [(0.0, 0.52)],
    'EDGE_BANDS' => const [(0.0, 0.32), (0.68, 1.0)],
    'FULL' => const [(0.0, 1.0)],
    'CUSTOM' => [(customAreaStart, customAreaEnd)],
    _ => const [(0.0, 0.52)],
  };
}

/// 1:1 复刻原版 `danmaku/` 多源弹幕覆盖层与实时预览条：
/// 支持评论、标签、画师作品、相关推荐 4 类数据源独立过滤、3 种视觉样式、
/// 5 种显示区域、字号/透明度/配色模式与垃圾评论过滤。
class PtiloDanmakuOverlay extends StatelessWidget {
  const PtiloDanmakuOverlay({
    super.key,
    required this.items,
    required this.enabledSources,
    this.opacity = 0.85,
    this.maxLanes = 3,
    this.config,
    this.onTapItem,
  });

  final List<({String text, DanmakuSource source})> items;
  final Set<DanmakuSource> enabledSources;
  final double opacity;
  final int maxLanes;
  final PtiloDanmakuConfig? config;
  final ValueChanged<({String text, DanmakuSource source})>? onTapItem;

  Color _accentFor(ColorScheme scheme, DanmakuSource source) {
    final mode = config?.colorMode ?? 'SOURCE_ACCENT';
    if (mode == 'THEME') return scheme.primary;
    if (mode == 'CUSTOM') return scheme.tertiary;
    return switch (source) {
      DanmakuSource.comments => scheme.primary,
      DanmakuSource.tags => scheme.secondary,
      DanmakuSource.artistWorks => scheme.tertiary,
      DanmakuSource.recommendations => scheme.error,
    };
  }

  Widget _buildChip(
    BuildContext context,
    ({String text, DanmakuSource source}) item,
  ) {
    final scheme = Theme.of(context).colorScheme;
    final style = config?.stylePreset ?? 'TRANSLUCENT_PILL';
    final scale = config?.fontScale ?? 1.0;
    final accent = _accentFor(scheme, item.source);
    final fontSize = 12.0 * scale;

    Widget content;
    switch (style) {
      case 'OUTLINED_TEXT':
        content = Container(
          margin: const EdgeInsets.only(right: 12),
          padding: const EdgeInsets.symmetric(horizontal: 4, vertical: 2),
          child: Text(
            item.text,
            style: TextStyle(
              color: Colors.white,
              fontSize: fontSize,
              fontWeight: FontWeight.w800,
              shadows: [
                Shadow(color: Colors.black.withValues(alpha: 0.9), blurRadius: 3),
                Shadow(color: accent.withValues(alpha: 0.65), blurRadius: 6),
              ],
            ),
          ),
        );
      case 'COMPACT_CARD':
        content = Container(
          margin: const EdgeInsets.only(right: 10),
          padding: const EdgeInsets.symmetric(horizontal: 10, vertical: 4),
          decoration: BoxDecoration(
            color: scheme.surfaceContainerHighest.withValues(alpha: 0.9),
            borderRadius: BorderRadius.circular(10),
            border: Border.all(color: accent.withValues(alpha: 0.65)),
          ),
          child: Row(
            mainAxisSize: MainAxisSize.min,
            children: [
              Container(
                width: 6,
                height: 6,
                decoration: BoxDecoration(color: accent, shape: BoxShape.circle),
              ),
              const SizedBox(width: 6),
              Text(
                item.text,
                style: TextStyle(
                  color: scheme.onSurface,
                  fontSize: fontSize,
                  fontWeight: FontWeight.w700,
                ),
              ),
            ],
          ),
        );
      default: // TRANSLUCENT_PILL
        content = Container(
          margin: const EdgeInsets.only(right: 12),
          padding: const EdgeInsets.symmetric(horizontal: 10, vertical: 3),
          decoration: BoxDecoration(
            color: Colors.black.withValues(alpha: 0.54),
            borderRadius: BorderRadius.circular(999),
            border: Border.all(color: accent.withValues(alpha: 0.55)),
          ),
          child: Text(
            item.text,
            style: TextStyle(
              color: Colors.white,
              fontSize: fontSize,
              fontWeight: FontWeight.w600,
            ),
          ),
        );
    }

    if (onTapItem != null && (config?.allowInteraction ?? true)) {
      return GestureDetector(onTap: () => onTapItem!(item), child: content);
    }
    return content;
  }

  @override
  Widget build(BuildContext context) {
    final effectiveConfig = config;
    if (effectiveConfig != null && !effectiveConfig.enabled) {
      return const SizedBox.shrink();
    }
    final filtered = effectiveConfig != null
        ? effectiveConfig.filterItems(items, enabledSources)
        : items
              .where((e) => enabledSources.contains(e.source))
              .toList(growable: false);
    if (filtered.isEmpty) return const SizedBox.shrink();

    final effectiveAlpha = (effectiveConfig?.globalAlpha ?? opacity).clamp(
      0.2,
      1.0,
    );
    final interactive =
        onTapItem != null && (effectiveConfig?.allowInteraction ?? true);

    final lanes = Column(
      crossAxisAlignment: CrossAxisAlignment.start,
      mainAxisSize: MainAxisSize.min,
      children: [
        for (var lane = 0; lane < maxLanes; lane++)
          if (lane < filtered.length)
            Padding(
              padding: const EdgeInsets.only(bottom: 4),
              child: SingleChildScrollView(
                scrollDirection: Axis.horizontal,
                physics: const NeverScrollableScrollPhysics(),
                child: Row(
                  children: [
                    for (var i = lane; i < filtered.length; i += maxLanes)
                      _buildChip(context, filtered[i]),
                  ],
                ),
              ),
            ),
      ],
    );

    final body = Opacity(
      opacity: effectiveAlpha,
      child: Container(
        key: const ValueKey('ptilo_danmaku_overlay'),
        padding: const EdgeInsets.symmetric(horizontal: 10, vertical: 6),
        child: lanes,
      ),
    );
    return interactive ? body : IgnorePointer(child: body);
  }
}
