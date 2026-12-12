import 'package:flutter/material.dart';
import 'package:venire_design_system/venire_design_system.dart';

/// Material 3 Expressive 紧凑视觉切换胶囊（替代冗长的垂直 SwitchListTile）。
class PtiloExpressiveToggleChip extends StatelessWidget {
  const PtiloExpressiveToggleChip({
    super.key,
    this.label,
    required this.selected,
    required this.onTap,
    this.leading,
    this.activeColor,
  });

  final String? label;
  final bool selected;
  final VoidCallback onTap;
  final Widget? leading;
  final Color? activeColor;

  @override
  Widget build(BuildContext context) {
    final scheme = Theme.of(context).colorScheme;
    final tt = Theme.of(context).textTheme;
    final accent = activeColor ?? scheme.primary;
    final hasLabel = label != null && label!.isNotEmpty;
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
              if (leading != null) ...[
                leading!,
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
    return Column(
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
        const SizedBox(height: 2),
        SizedBox(
          height: 26,
          child: SliderTheme(
            data: SliderTheme.of(context).copyWith(
              trackHeight: 5,
              thumbShape: const RoundSliderThumbShape(enabledThumbRadius: 7),
              overlayShape: const RoundSliderOverlayShape(overlayRadius: 12),
            ),
            child: VenireSlider(
              value: value.clamp(min, max),
              min: min,
              max: max,
              divisions: divisions,
              onChanged: onChanged,
            ),
          ),
        ),
      ],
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
