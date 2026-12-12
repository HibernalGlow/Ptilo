import 'package:flutter/material.dart';
import 'package:ptilo_flutter/features/discover/ptilo_masonry_grid.dart';
import 'package:venire_design_system/venire_design_system.dart';

/// Material 3 Expressive 紧凑视觉切换胶囊（替代冗长的垂直 SwitchListTile）。
class PtiloExpressiveToggleChip extends StatelessWidget {
  const PtiloExpressiveToggleChip({
    super.key,
    this.label,
    required this.selected,
    required this.onTap,
    this.leading,
    this.icon,
    this.activeColor,
    this.accentColor,
  });

  final String? label;
  final bool selected;
  final VoidCallback onTap;
  final Widget? leading;
  final IconData? icon;
  final Color? activeColor;
  final Color? accentColor;

  @override
  Widget build(BuildContext context) {
    final scheme = Theme.of(context).colorScheme;
    final tt = Theme.of(context).textTheme;
    final accent = activeColor ?? accentColor ?? scheme.primary;
    final hasLabel = label != null && label!.isNotEmpty;
    final effectiveLeading =
        leading ??
        (icon != null
            ? VenireAutoGlyphIcon.fromIconData(
                icon!,
                size: 13,
                color: selected ? accent : scheme.onSurfaceVariant,
              )
            : null);
    final bg = selected
        ? accent.withValues(alpha: 0.20)
        : scheme.surfaceContainerHighest.withValues(alpha: 0.55);
    final border = selected
        ? accent.withValues(alpha: 0.72)
        : scheme.outlineVariant.withValues(alpha: 0.45);
    return Material(
      type: MaterialType.transparency,
      child: InkWell(
        borderRadius: BorderRadius.circular(selected ? 14 : 999),
        onTap: onTap,
        child: AnimatedContainer(
          duration: VenireMotion.defaultEffects,
          padding: const EdgeInsets.symmetric(horizontal: 8, vertical: 4.5),
          decoration: BoxDecoration(
            color: bg,
            borderRadius: BorderRadius.circular(selected ? 14 : 999),
            border: Border.all(color: border, width: selected ? 1.3 : 1),
          ),
          child: Row(
            mainAxisSize: MainAxisSize.min,
            children: [
              if (effectiveLeading != null) ...[
                effectiveLeading,
                if (hasLabel) const SizedBox(width: 4),
              ],
              if (hasLabel)
                Text(
                  label!,
                  maxLines: 1,
                  overflow: TextOverflow.ellipsis,
                  style: tt.labelSmall?.copyWith(
                    fontWeight: selected ? FontWeight.w700 : FontWeight.w600,
                    color: selected
                        ? scheme.onSurface
                        : scheme.onSurfaceVariant,
                  ),
                ),
              if (selected) ...[
                const SizedBox(width: 4),
                VenireAutoGlyphIcon.fromIconData(
                  Icons.check_rounded,
                  size: 12,
                  color: accent,
                ),
              ],
            ],
          ),
        ),
      ),
    );
  }
}

/// 紧凑微缩数值滑块（标题 + Expressive 数值胶囊 + 26dp 精简轨道，支持双列并排）。
class PtiloCompactSlider extends StatelessWidget {
  const PtiloCompactSlider({
    super.key,
    required this.label,
    required this.valueText,
    required this.value,
    required this.min,
    required this.max,
    required this.divisions,
    required this.onChanged,
  });

  final String label;
  final String valueText;
  final double value;
  final double min;
  final double max;
  final int divisions;
  final ValueChanged<double> onChanged;

  @override
  Widget build(BuildContext context) {
    final scheme = Theme.of(context).colorScheme;
    final tt = Theme.of(context).textTheme;
    return Padding(
      padding: const EdgeInsets.symmetric(horizontal: 4),
      child: Column(
        mainAxisSize: MainAxisSize.min,
        crossAxisAlignment: CrossAxisAlignment.stretch,
        children: [
          Row(
            children: [
              Expanded(
                child: Text(
                  label,
                  maxLines: 1,
                  overflow: TextOverflow.ellipsis,
                  style: tt.labelSmall?.copyWith(
                    color: scheme.onSurfaceVariant,
                    fontWeight: FontWeight.w600,
                  ),
                ),
              ),
              const SizedBox(width: 4),
              Container(
                padding: const EdgeInsets.symmetric(horizontal: 6, vertical: 1),
                decoration: BoxDecoration(
                  color: scheme.secondaryContainer.withValues(alpha: 0.72),
                  borderRadius: BorderRadius.circular(999),
                ),
                child: Text(
                  valueText,
                  style: tt.labelSmall?.copyWith(
                    fontSize: 10,
                    fontWeight: FontWeight.w800,
                    color: scheme.onSecondaryContainer,
                  ),
                ),
              ),
            ],
          ),
          const SizedBox(height: 3),
          SizedBox(
            height: 22,
            child: SliderTheme(
              data: SliderTheme.of(context).copyWith(
                trackHeight: 5,
                thumbShape: const RoundSliderThumbShape(enabledThumbRadius: 7),
                overlayShape: const RoundSliderOverlayShape(overlayRadius: 10),
              ),
              child: VenireSlider(
                value: value.clamp(min, max),
                min: min,
                max: max,
                divisions: divisions,
                compact: true,
                onChanged: onChanged,
              ),
            ),
          ),
        ],
      ),
    );
  }
}

/// 真实微缩角标徽章（用于在「角标显示」卡片中替代 4 行 SwitchListTile）。
class PtiloMiniBadgePill extends StatelessWidget {
  const PtiloMiniBadgePill({
    super.key,
    required this.text,
    required this.bg,
    required this.fg,
  });

  final String text;
  final Color bg;
  final Color fg;

  @override
  Widget build(BuildContext context) {
    final tt = Theme.of(context).textTheme;
    return Container(
      padding: const EdgeInsets.symmetric(horizontal: 5, vertical: 1.5),
      decoration: BoxDecoration(
        color: bg,
        borderRadius: BorderRadius.circular(6),
      ),
      child: Text(
        text,
        style: tt.labelSmall?.copyWith(
          fontSize: 9.5,
          fontWeight: FontWeight.w800,
          color: fg,
          height: 1.1,
        ),
      ),
    );
  }
}

/// Material 3 Expressive 可视化画框信息栏选择器：
/// 三枚内置实时缩略画框骨架（图下栏 / 叠层 / 纯图），实时同步圆角、边框与阴影质感。
class PtiloFrameStyleTileGroup extends StatelessWidget {
  const PtiloFrameStyleTileGroup({
    super.key,
    required this.selected,
    required this.cornerRadiusDp,
    required this.borderWidthDp,
    required this.elevationDp,
    required this.belowLabel,
    required this.overlayLabel,
    required this.minimalLabel,
    required this.onSelected,
  });

  final PtiloCardInfoStyle selected;
  final int cornerRadiusDp;
  final int borderWidthDp;
  final int elevationDp;
  final String belowLabel;
  final String overlayLabel;
  final String minimalLabel;
  final ValueChanged<PtiloCardInfoStyle> onSelected;

  @override
  Widget build(BuildContext context) {
    final items = [
      (style: PtiloCardInfoStyle.below, label: belowLabel),
      (style: PtiloCardInfoStyle.overlay, label: overlayLabel),
      (style: PtiloCardInfoStyle.minimal, label: minimalLabel),
    ];
    return Row(
      children: [
        for (var i = 0; i < items.length; i++) ...[
          if (i > 0) const SizedBox(width: 6),
          Expanded(
            child: _PtiloFrameStyleTile(
              style: items[i].style,
              label: items[i].label,
              selected: selected == items[i].style,
              cornerRadiusDp: cornerRadiusDp,
              borderWidthDp: borderWidthDp,
              elevationDp: elevationDp,
              onTap: () => onSelected(items[i].style),
            ),
          ),
        ],
      ],
    );
  }
}

class _PtiloFrameStyleTile extends StatelessWidget {
  const _PtiloFrameStyleTile({
    required this.style,
    required this.label,
    required this.selected,
    required this.cornerRadiusDp,
    required this.borderWidthDp,
    required this.elevationDp,
    required this.onTap,
  });

  final PtiloCardInfoStyle style;
  final String label;
  final bool selected;
  final int cornerRadiusDp;
  final int borderWidthDp;
  final int elevationDp;
  final VoidCallback onTap;

  @override
  Widget build(BuildContext context) {
    final scheme = Theme.of(context).colorScheme;
    final tt = Theme.of(context).textTheme;
    final outerRadius = selected ? 14.0 : 10.0;
    final bg = selected
        ? scheme.primaryContainer.withValues(alpha: 0.72)
        : scheme.surfaceContainerHighest.withValues(alpha: 0.50);
    final borderColor = selected
        ? scheme.primary.withValues(alpha: 0.85)
        : scheme.outlineVariant.withValues(alpha: 0.42);

    return Material(
      type: MaterialType.transparency,
      child: InkWell(
        borderRadius: BorderRadius.circular(outerRadius),
        onTap: onTap,
        child: AnimatedContainer(
          duration: VenireMotion.defaultEffects,
          height: 44,
          padding: const EdgeInsets.symmetric(horizontal: 8, vertical: 6),
          decoration: BoxDecoration(
            color: bg,
            borderRadius: BorderRadius.circular(outerRadius),
            border: Border.all(
              color: borderColor,
              width: selected ? 1.4 : 1.0,
            ),
          ),
          child: Row(
            mainAxisAlignment: MainAxisAlignment.center,
            children: [
              _MiniArtworkFrameGlyph(
                style: style,
                selected: selected,
                cornerRadiusDp: cornerRadiusDp,
                borderWidthDp: borderWidthDp,
                elevationDp: elevationDp,
              ),
              const SizedBox(width: 7),
              Flexible(
                child: Text(
                  label,
                  maxLines: 1,
                  overflow: TextOverflow.ellipsis,
                  style: tt.labelMedium?.copyWith(
                    fontWeight: selected ? FontWeight.w800 : FontWeight.w600,
                    color: selected
                        ? scheme.onPrimaryContainer
                        : scheme.onSurfaceVariant,
                  ),
                ),
              ),
              if (selected) ...[
                const SizedBox(width: 4),
                Container(
                  width: 5,
                  height: 5,
                  decoration: BoxDecoration(
                    color: scheme.primary,
                    shape: BoxShape.circle,
                  ),
                ),
              ],
            ],
          ),
        ),
      ),
    );
  }
}

class _MiniArtworkFrameGlyph extends StatelessWidget {
  const _MiniArtworkFrameGlyph({
    required this.style,
    required this.selected,
    required this.cornerRadiusDp,
    required this.borderWidthDp,
    required this.elevationDp,
  });

  final PtiloCardInfoStyle style;
  final bool selected;
  final int cornerRadiusDp;
  final int borderWidthDp;
  final int elevationDp;

  @override
  Widget build(BuildContext context) {
    final scheme = Theme.of(context).colorScheme;
    final r = ((cornerRadiusDp / 32.0) * 7.0).clamp(1.5, 7.5);
    final bw = borderWidthDp > 0
        ? (0.8 + borderWidthDp * 0.45).clamp(1.0, 2.4)
        : 0.9;
    final bColor = borderWidthDp > 0
        ? (selected ? scheme.primary : scheme.onSurfaceVariant)
        : scheme.outline.withValues(alpha: selected ? 0.55 : 0.35);
    final artTop = selected
        ? scheme.primary.withValues(alpha: 0.72)
        : scheme.onSurfaceVariant.withValues(alpha: 0.38);
    final artBottom = selected
        ? scheme.tertiary.withValues(alpha: 0.48)
        : scheme.onSurfaceVariant.withValues(alpha: 0.18);
    final shadowAlpha = (elevationDp / 12.0 * 0.42).clamp(0.0, 0.42);

    return AnimatedContainer(
      duration: VenireMotion.defaultEffects,
      width: 24,
      height: 30,
      decoration: BoxDecoration(
        color: scheme.surfaceContainerLow,
        borderRadius: BorderRadius.circular(r),
        border: Border.all(color: bColor, width: bw),
        boxShadow: elevationDp > 0
            ? [
                BoxShadow(
                  color: Colors.black.withValues(alpha: shadowAlpha),
                  blurRadius: 2 + elevationDp * 0.45,
                  offset: Offset(0, (elevationDp * 0.25).clamp(0.5, 3.0)),
                ),
              ]
            : null,
      ),
      clipBehavior: Clip.antiAlias,
      child: switch (style) {
        PtiloCardInfoStyle.below => Column(
            children: [
              Expanded(
                flex: 62,
                child: DecoratedBox(
                  decoration: BoxDecoration(
                    gradient: LinearGradient(
                      begin: Alignment.topLeft,
                      end: Alignment.bottomRight,
                      colors: [artTop, artBottom],
                    ),
                  ),
                  child: const SizedBox.expand(),
                ),
              ),
              Expanded(
                flex: 38,
                child: Container(
                  color: scheme.surfaceContainerHighest,
                  padding: const EdgeInsets.symmetric(
                    horizontal: 3,
                    vertical: 2,
                  ),
                  child: Column(
                    mainAxisAlignment: MainAxisAlignment.center,
                    crossAxisAlignment: CrossAxisAlignment.start,
                    children: [
                      Container(
                        height: 2,
                        width: 13,
                        decoration: BoxDecoration(
                          color: scheme.onSurface.withValues(alpha: 0.72),
                          borderRadius: BorderRadius.circular(1),
                        ),
                      ),
                      const SizedBox(height: 1.5),
                      Container(
                        height: 1.5,
                        width: 8,
                        decoration: BoxDecoration(
                          color: scheme.onSurfaceVariant.withValues(
                            alpha: 0.55,
                          ),
                          borderRadius: BorderRadius.circular(1),
                        ),
                      ),
                    ],
                  ),
                ),
              ),
            ],
          ),
        PtiloCardInfoStyle.overlay => Stack(
            fit: StackFit.expand,
            children: [
              DecoratedBox(
                decoration: BoxDecoration(
                  gradient: LinearGradient(
                    begin: Alignment.topLeft,
                    end: Alignment.bottomRight,
                    colors: [artTop, artBottom],
                  ),
                ),
              ),
              Align(
                alignment: Alignment.bottomCenter,
                child: Container(
                  height: 12,
                  padding: const EdgeInsets.symmetric(
                    horizontal: 3,
                    vertical: 2,
                  ),
                  decoration: BoxDecoration(
                    gradient: LinearGradient(
                      begin: Alignment.topCenter,
                      end: Alignment.bottomCenter,
                      colors: [
                        Colors.transparent,
                        Colors.black.withValues(alpha: 0.62),
                      ],
                    ),
                  ),
                  child: Column(
                    mainAxisAlignment: MainAxisAlignment.end,
                    crossAxisAlignment: CrossAxisAlignment.start,
                    children: [
                      Container(
                        height: 2,
                        width: 13,
                        decoration: BoxDecoration(
                          color: Colors.white.withValues(alpha: 0.9),
                          borderRadius: BorderRadius.circular(1),
                        ),
                      ),
                      const SizedBox(height: 1.5),
                      Container(
                        height: 1.5,
                        width: 8,
                        decoration: BoxDecoration(
                          color: Colors.white.withValues(alpha: 0.6),
                          borderRadius: BorderRadius.circular(1),
                        ),
                      ),
                    ],
                  ),
                ),
              ),
            ],
          ),
        PtiloCardInfoStyle.minimal => Stack(
            fit: StackFit.expand,
            children: [
              DecoratedBox(
                decoration: BoxDecoration(
                  gradient: LinearGradient(
                    begin: Alignment.topLeft,
                    end: Alignment.bottomRight,
                    colors: [artTop, artBottom],
                  ),
                ),
              ),
              Positioned(
                top: 3,
                right: 3,
                child: Container(
                  width: 3.5,
                  height: 3.5,
                  decoration: BoxDecoration(
                    color: Colors.white.withValues(alpha: 0.72),
                    shape: BoxShape.circle,
                  ),
                ),
              ),
            ],
          ),
      },
    );
  }
}

/// Material 3 Expressive 触感直拖数值胶囊（替代传统单调横向滑块）：
/// 整条胶囊即是进度填充容器，支持点击定位与左右滑动调节，左侧嵌入随数值实时形变的微型视觉图标。
class PtiloExpressiveScrubPill extends StatefulWidget {
  const PtiloExpressiveScrubPill({
    super.key,
    required this.label,
    required this.valueText,
    required this.value,
    required this.min,
    required this.max,
    required this.divisions,
    required this.onChanged,
    this.leading,
    this.accentColor,
    this.height = 34,
  });

  final String label;
  final String valueText;
  final double value;
  final double min;
  final double max;
  final int divisions;
  final ValueChanged<double> onChanged;
  final Widget? leading;
  final Color? accentColor;
  final double height;

  @override
  State<PtiloExpressiveScrubPill> createState() =>
      _PtiloExpressiveScrubPillState();
}

class _PtiloExpressiveScrubPillState extends State<PtiloExpressiveScrubPill> {
  bool _dragging = false;

  double get _range => widget.max - widget.min;

  double get _normalized => _range <= 0
      ? 0.0
      : ((widget.value - widget.min) / _range).clamp(0.0, 1.0);

  void _updateFromDx(double dx, double width) {
    if (width <= 0 || _range <= 0) return;
    final raw = (dx / width).clamp(0.0, 1.0);
    final snapped = widget.divisions > 0
        ? (raw * widget.divisions).round() / widget.divisions
        : raw;
    final next = widget.min + snapped * _range;
    if ((next - widget.value).abs() > 1e-6) {
      widget.onChanged(next);
    }
  }

  @override
  Widget build(BuildContext context) {
    final scheme = Theme.of(context).colorScheme;
    final tt = Theme.of(context).textTheme;
    final accent = widget.accentColor ?? scheme.primary;
    final radius = _dragging ? 15.0 : 12.0;
    final fraction = _normalized;

    return Semantics(
      slider: true,
      label: widget.label,
      value: widget.valueText,
      child: LayoutBuilder(
        builder: (context, constraints) {
          final width = constraints.maxWidth;
          final fillWidth = (width * fraction).clamp(0.0, width);
          return MouseRegion(
            cursor: SystemMouseCursors.resizeLeftRight,
            child: GestureDetector(
              behavior: HitTestBehavior.opaque,
              onTapDown: (d) {
                setState(() => _dragging = true);
                _updateFromDx(d.localPosition.dx, width);
              },
              onTapUp: (_) => setState(() => _dragging = false),
              onTapCancel: () => setState(() => _dragging = false),
              onHorizontalDragStart: (d) {
                setState(() => _dragging = true);
                _updateFromDx(d.localPosition.dx, width);
              },
              onHorizontalDragUpdate: (d) =>
                  _updateFromDx(d.localPosition.dx, width),
              onHorizontalDragEnd: (_) => setState(() => _dragging = false),
              onHorizontalDragCancel: () => setState(() => _dragging = false),
              child: AnimatedContainer(
                duration: _dragging
                    ? Duration.zero
                    : VenireMotion.defaultEffects,
                height: widget.height,
                decoration: BoxDecoration(
                  color: scheme.surfaceContainerHighest.withValues(alpha: 0.56),
                  borderRadius: BorderRadius.circular(radius),
                  border: Border.all(
                    color: _dragging
                        ? accent.withValues(alpha: 0.85)
                        : scheme.outlineVariant.withValues(alpha: 0.42),
                    width: _dragging ? 1.4 : 1.0,
                  ),
                ),
                clipBehavior: Clip.antiAlias,
                child: Stack(
                  fit: StackFit.expand,
                  children: [
                    if (widget.divisions > 0 && widget.divisions <= 14)
                      Positioned(
                        left: 10,
                        right: 10,
                        bottom: 3,
                        child: Row(
                          mainAxisAlignment: MainAxisAlignment.spaceBetween,
                          children: List.generate(
                            widget.divisions + 1,
                            (i) {
                              final t = i / widget.divisions;
                              final activeDot = t <= fraction + 0.001;
                              return Container(
                                width: 2.2,
                                height: 2.2,
                                decoration: BoxDecoration(
                                  color: activeDot
                                      ? accent.withValues(alpha: 0.55)
                                      : scheme.onSurfaceVariant.withValues(
                                          alpha: 0.24,
                                        ),
                                  shape: BoxShape.circle,
                                ),
                              );
                            },
                          ),
                        ),
                      ),
                    Align(
                      alignment: AlignmentDirectional.centerStart,
                      child: AnimatedContainer(
                        duration: _dragging
                            ? Duration.zero
                            : VenireMotion.defaultEffects,
                        width: fillWidth,
                        height: widget.height,
                        decoration: BoxDecoration(
                          color: accent.withValues(
                            alpha: _dragging ? 0.34 : 0.22,
                          ),
                        ),
                      ),
                    ),
                    AnimatedPositioned(
                      duration: _dragging
                          ? Duration.zero
                          : VenireMotion.defaultEffects,
                      left: (fillWidth - 4).clamp(
                        3.0,
                        (width - 7).clamp(3.0, double.infinity),
                      ),
                      top: 7,
                      bottom: 7,
                      child: Container(
                        width: 3,
                        decoration: BoxDecoration(
                          color: accent.withValues(
                            alpha: fillWidth > 8 && fillWidth < 30 && !_dragging
                                ? 0.28
                                : (fraction > 0.001 || _dragging ? 0.92 : 0.42),
                          ),
                          borderRadius: BorderRadius.circular(999),
                        ),
                      ),
                    ),
                    Padding(
                      padding: const EdgeInsets.symmetric(horizontal: 10),
                      child: Row(
                        children: [
                          if (widget.leading != null) ...[
                            widget.leading!,
                            const SizedBox(width: 6),
                          ],
                          Expanded(
                            child: Text(
                              widget.label,
                              maxLines: 1,
                              overflow: TextOverflow.ellipsis,
                              style: tt.labelSmall?.copyWith(
                                fontWeight: FontWeight.w700,
                                color: scheme.onSurface,
                              ),
                            ),
                          ),
                          const SizedBox(width: 6),
                          Container(
                            padding: const EdgeInsets.symmetric(
                              horizontal: 6,
                              vertical: 1.5,
                            ),
                            decoration: BoxDecoration(
                              color: scheme.surface.withValues(alpha: 0.72),
                              borderRadius: BorderRadius.circular(999),
                            ),
                            child: Text(
                              widget.valueText,
                              style: tt.labelSmall?.copyWith(
                                fontSize: 10.5,
                                fontWeight: FontWeight.w800,
                                fontFeatures: const [
                                  FontFeature.tabularFigures(),
                                ],
                                color: accent,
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
          );
        },
      ),
    );
  }
}

/// 随圆角数值实时形变的微型画角图标。
class PtiloCornerRadiusGlyph extends StatelessWidget {
  const PtiloCornerRadiusGlyph({
    super.key,
    required this.radiusDp,
    this.color,
  });

  final int radiusDp;
  final Color? color;

  @override
  Widget build(BuildContext context) {
    final c = color ?? Theme.of(context).colorScheme.primary;
    final r = ((radiusDp / 32.0) * 8.0).clamp(1.0, 8.0);
    return AnimatedContainer(
      duration: VenireMotion.defaultEffects,
      width: 15,
      height: 15,
      decoration: BoxDecoration(
        borderRadius: BorderRadius.only(
          topLeft: Radius.circular(r),
          topRight: const Radius.circular(2),
          bottomLeft: const Radius.circular(2),
          bottomRight: const Radius.circular(2),
        ),
        border: Border.all(color: c, width: 1.7),
        color: c.withValues(alpha: 0.14),
      ),
    );
  }
}

/// 随边框宽度实时加粗的微型画框描边图标。
class PtiloBorderStrokeGlyph extends StatelessWidget {
  const PtiloBorderStrokeGlyph({
    super.key,
    required this.borderDp,
    this.color,
  });

  final int borderDp;
  final Color? color;

  @override
  Widget build(BuildContext context) {
    final c = color ?? Theme.of(context).colorScheme.secondary;
    final stroke = (0.9 + borderDp * 0.65).clamp(0.9, 3.5);
    return AnimatedContainer(
      duration: VenireMotion.defaultEffects,
      width: 15,
      height: 15,
      decoration: BoxDecoration(
        borderRadius: BorderRadius.circular(4),
        border: Border.all(
          color: borderDp > 0 ? c : c.withValues(alpha: 0.45),
          width: stroke,
        ),
      ),
    );
  }
}

/// 随阴影高度实时浮起的双层微型卡片图标。
class PtiloElevationShadowGlyph extends StatelessWidget {
  const PtiloElevationShadowGlyph({
    super.key,
    required this.elevationDp,
    this.color,
  });

  final int elevationDp;
  final Color? color;

  @override
  Widget build(BuildContext context) {
    final c = color ?? Theme.of(context).colorScheme.tertiary;
    final shift = (elevationDp / 12.0 * 3.5).clamp(0.0, 3.5);
    return SizedBox(
      width: 16,
      height: 16,
      child: Stack(
        clipBehavior: Clip.none,
        children: [
          AnimatedPositioned(
            duration: VenireMotion.defaultEffects,
            left: 2 + shift,
            top: 2 + shift,
            child: Container(
              width: 10,
              height: 10,
              decoration: BoxDecoration(
                color: c.withValues(
                  alpha: elevationDp > 0 ? 0.34 : 0.10,
                ),
                borderRadius: BorderRadius.circular(3),
              ),
            ),
          ),
          Positioned(
            left: 1,
            top: 1,
            child: Container(
              width: 10,
              height: 10,
              decoration: BoxDecoration(
                color: c.withValues(alpha: 0.22),
                borderRadius: BorderRadius.circular(3),
                border: Border.all(color: c, width: 1.4),
              ),
            ),
          ),
        ],
      ),
    );
  }
}

/// Material 3 Expressive 可视化微缩示意磁贴（替代纯文字胶囊，用于形态/摆位/排版等空间类选项）。
class PtiloVisualOptionTile extends StatelessWidget {
  const PtiloVisualOptionTile({
    super.key,
    required this.label,
    required this.selected,
    required this.glyph,
    required this.onTap,
    this.accentColor,
    this.height = 38,
  });

  final String label;
  final bool selected;
  final Widget glyph;
  final VoidCallback onTap;
  final Color? accentColor;
  final double height;

  @override
  Widget build(BuildContext context) {
    final scheme = Theme.of(context).colorScheme;
    final tt = Theme.of(context).textTheme;
    final accent = accentColor ?? scheme.primary;
    final radius = selected ? 13.0 : 9.0;
    final bg = selected
        ? accent.withValues(alpha: 0.20)
        : scheme.surfaceContainerHighest.withValues(alpha: 0.50);
    final border = selected
        ? accent.withValues(alpha: 0.82)
        : scheme.outlineVariant.withValues(alpha: 0.42);

    return Material(
      type: MaterialType.transparency,
      child: InkWell(
        borderRadius: BorderRadius.circular(radius),
        onTap: onTap,
        child: AnimatedContainer(
          duration: VenireMotion.defaultEffects,
          height: height,
          padding: const EdgeInsets.symmetric(horizontal: 8, vertical: 5),
          decoration: BoxDecoration(
            color: bg,
            borderRadius: BorderRadius.circular(radius),
            border: Border.all(color: border, width: selected ? 1.4 : 1.0),
          ),
          child: Row(
            mainAxisSize: MainAxisSize.min,
            children: [
              glyph,
              const SizedBox(width: 6),
              Text(
                label,
                maxLines: 1,
                overflow: TextOverflow.ellipsis,
                style: tt.labelSmall?.copyWith(
                  fontWeight: selected ? FontWeight.w800 : FontWeight.w600,
                  color: selected ? scheme.onSurface : scheme.onSurfaceVariant,
                ),
              ),
              if (selected) ...[
                const SizedBox(width: 4),
                Container(
                  width: 5,
                  height: 5,
                  decoration: BoxDecoration(
                    color: accent,
                    shape: BoxShape.circle,
                  ),
                ),
              ],
            ],
          ),
        ),
      ),
    );
  }
}
