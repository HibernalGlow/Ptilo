part of 'ptilo_following_view.dart';

class _LayoutModeSwitchButton extends StatelessWidget {
  const _LayoutModeSwitchButton({
    required this.layoutMode,
    required this.compact,
    required this.onToggle,
    this.onOpenPopover,
  });

  final PtiloFeedLayoutMode layoutMode;
  final bool compact;
  final VoidCallback onToggle;
  final void Function([Rect? Function()? anchorOf])? onOpenPopover;

  @override
  Widget build(BuildContext context) {
    final open = onOpenPopover;
    if (open == null) return _buildButton(context, null);
    Rect? anchorOf() {
      if (!context.mounted) return null;
      final box = context.findRenderObject() as RenderBox?;
      if (box == null || !box.hasSize || !box.attached) return null;
      return box.localToGlobal(Offset.zero) & box.size;
    }

    void show() => open(anchorOf);
    return GestureDetector(
      behavior: HitTestBehavior.deferToChild,
      onSecondaryTap: show,
      child: _buildButton(context, show),
    );
  }

  Widget _buildButton(BuildContext context, VoidCallback? onLongPress) {
    final scheme = Theme.of(context).colorScheme;
    final isMasonry = layoutMode == PtiloFeedLayoutMode.masonry;
    final icon = isMasonry
        ? Icons.view_agenda_rounded
        : Icons.dashboard_rounded;
    final label = isMasonry ? t.ptilo.feed : t.ptilo.waterfall;
    final hint = t.ptilo.switch_to_label(ph1: label);

    return M3EButton.tonal(
      key: const ValueKey('following_layout_mode_toggle'),
      shape: M3EButtonShape.square,
      size: compact
          ? M3EButtonSize.sm.copyWith(
              height: kPtiloActionButtonSize,
              width: kPtiloActionButtonSize,
              hPadding: 0,
            )
          : M3EButtonSize.sm.copyWith(
              height: kPtiloActionButtonSize,
              hPadding: 14,
              iconGap: 6,
            ),
      tooltip: hint,
      semanticLabel: hint,
      onPressed: onToggle,
      onLongPress: onLongPress,
      decoration: M3EButtonDecoration(
        backgroundColor: WidgetStatePropertyAll(
          scheme.secondaryContainer.withValues(alpha: 0.72),
        ),
        foregroundColor: WidgetStatePropertyAll(scheme.onSecondaryContainer),
        textStyle: Theme.of(context).textTheme.labelLarge
            ?.copyWith(fontWeight: FontWeight.w700),
        padding: compact
            ? EdgeInsets.zero
            : const EdgeInsets.symmetric(horizontal: 14),
        minimumSize: compact
            ? const Size.square(kPtiloActionButtonSize)
            : const Size(0, kPtiloActionButtonSize),
        fixedSize: compact ? const Size.square(kPtiloActionButtonSize) : null,
        borderRadius: 13,
        tapTargetSize: venireCompactM3ETapTarget,
      ),
      icon: compact ? null : PtiloGlyphIcon.fromIconData(icon, size: 18),
      label: compact ? null : Text(label, maxLines: 1),
      child: compact
          ? PtiloGlyphIcon.fromIconData(icon, size: kPtiloActionIconSize)
          : null,
    );
  }
}
