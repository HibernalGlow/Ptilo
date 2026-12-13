part of 'ptilo_download_path_planner_card.dart';

class _PreviewSegmentPill extends StatelessWidget {
  const _PreviewSegmentPill({
    required this.icon,
    required this.label,
    required this.bg,
    required this.fg,
    this.bold = false,
  });

  final IconData icon;
  final String label;
  final Color bg;
  final Color fg;
  final bool bold;

  @override
  Widget build(BuildContext context) {
    final tt = Theme.of(context).textTheme;
    return Container(
      padding: const EdgeInsets.symmetric(horizontal: 8, vertical: 4),
      decoration: BoxDecoration(
        color: bg,
        borderRadius: BorderRadius.circular(10),
      ),
      child: Row(
        mainAxisSize: MainAxisSize.min,
        children: [
          VenireAutoGlyphIcon.fromIconData(icon, size: 13, color: fg),
          const SizedBox(width: 4),
          Flexible(
            child: Text(
              label,
              maxLines: 1,
              overflow: TextOverflow.ellipsis,
              style: tt.labelSmall?.copyWith(
                color: fg,
                fontWeight: bold ? FontWeight.w800 : FontWeight.w700,
              ),
            ),
          ),
        ],
      ),
    );
  }
}

class _PresetPillButton extends StatelessWidget {
  const _PresetPillButton({
    required this.preset,
    required this.selected,
    required this.onTap,
  });

  final PtiloPathPreset preset;
  final bool selected;
  final VoidCallback onTap;

  @override
  Widget build(BuildContext context) {
    final scheme = Theme.of(context).colorScheme;
    final tt = Theme.of(context).textTheme;
    final bg = selected ? scheme.primaryContainer : scheme.surfaceContainerHigh;
    final fg = selected ? scheme.onPrimaryContainer : scheme.onSurfaceVariant;
    final motion = context.venireMotionRole(VenireMotionRole.microEffect);

    return AnimatedContainer(
      duration: motion.duration,
      curve: motion.curve,
      decoration: BoxDecoration(
        color: bg,
        borderRadius: BorderRadius.circular(selected ? 14 : 999),
      ),
      child: Material(
        type: MaterialType.transparency,
        child: InkWell(
          borderRadius: BorderRadius.circular(selected ? 14 : 999),
          onTap: onTap,
          child: Padding(
            padding: const EdgeInsets.symmetric(horizontal: 12, vertical: 7),
            child: Row(
              mainAxisSize: MainAxisSize.min,
              children: [
                VenireAutoGlyphIcon.fromIconData(
                  preset.icon,
                  size: 14,
                  color: fg,
                ),
                const SizedBox(width: 5),
                Text(
                  preset.label(context),
                  style: tt.labelMedium?.copyWith(
                    color: fg,
                    fontWeight: selected ? FontWeight.w800 : FontWeight.w600,
                  ),
                ),
              ],
            ),
          ),
        ),
      ),
    );
  }
}

class _ComposerTokenChip extends StatelessWidget {
  const _ComposerTokenChip({
    super.key,
    required this.token,
    required this.selected,
    required this.onTap,
    required this.onDelete,
  });

  final PtiloPathToken token;
  final bool selected;
  final VoidCallback onTap;
  final VoidCallback onDelete;

  @override
  Widget build(BuildContext context) {
    final scheme = Theme.of(context).colorScheme;
    final tt = Theme.of(context).textTheme;

    late final Color bg;
    late final Color fg;
    IconData? icon;
    late final String title;
    String? subTag;

    switch (token.kind) {
      case PtiloPathTokenKind.variable:
        final spec = findPtiloPathVariableSpec(token.raw);
        icon = spec?.icon ?? Icons.data_object_rounded;
        title = spec?.label(context) ?? token.raw;
        subTag = spec != null ? token.raw : null;
        if (selected) {
          bg = scheme.primary;
          fg = scheme.onPrimary;
        } else {
          switch (spec?.toneIndex ?? 0) {
            case 1:
              bg = scheme.secondaryContainer;
              fg = scheme.onSecondaryContainer;
            case 2:
              bg = scheme.tertiaryContainer;
              fg = scheme.onTertiaryContainer;
            default:
              bg = scheme.primaryContainer;
              fg = scheme.onPrimaryContainer;
          }
        }
      case PtiloPathTokenKind.folder:
        icon = Icons.folder_open_rounded;
        title = '/';
        bg = selected ? scheme.tertiary : scheme.tertiaryContainer;
        fg = selected ? scheme.onTertiary : scheme.onTertiaryContainer;
      case PtiloPathTokenKind.separator:
        title = token.raw;
        bg = selected ? scheme.primary : scheme.surfaceContainerHigh;
        fg = selected ? scheme.onPrimary : scheme.onSurface;
      case PtiloPathTokenKind.literal:
        title = token.raw;
        bg = selected ? scheme.secondary : scheme.surfaceContainerHighest;
        fg = selected ? scheme.onSecondary : scheme.onSurface;
    }

    // M3E 选中形态变形：pill -> squircle (12px)
    final radius = BorderRadius.circular(
      selected
          ? 12
          : token.kind == PtiloPathTokenKind.separator
          ? 10
          : 999,
    );

    final motion = context.venireMotionRole(VenireMotionRole.microEffect);
    return AnimatedContainer(
      duration: motion.duration,
      curve: motion.curve,
      decoration: BoxDecoration(color: bg, borderRadius: radius),
      child: Material(
        type: MaterialType.transparency,
        child: InkWell(
          borderRadius: radius,
          onTap: onTap,
          child: Padding(
            padding: EdgeInsets.symmetric(
              horizontal: token.kind == PtiloPathTokenKind.separator ? 10 : 11,
              vertical: 8,
            ),
            child: Row(
              mainAxisSize: MainAxisSize.min,
              children: [
                if (icon != null) ...[
                  VenireAutoGlyphIcon.fromIconData(icon, size: 14, color: fg),
                  const SizedBox(width: 5),
                ],
                Text(
                  title,
                  style: tt.labelMedium?.copyWith(
                    color: fg,
                    fontWeight: FontWeight.w800,
                  ),
                ),
                if (subTag != null) ...[
                  const SizedBox(width: 4),
                  Text(
                    subTag,
                    style: tt.labelSmall?.copyWith(
                      color: fg.withValues(alpha: 0.72),
                      fontSize: 10,
                      fontWeight: FontWeight.w600,
                    ),
                  ),
                ],
                if (selected) ...[
                  const SizedBox(width: 6),
                  GestureDetector(
                    behavior: HitTestBehavior.opaque,
                    onTap: onDelete,
                    child: GlyphIcon(AppGlyphs.close, size: 14, color: fg),
                  ),
                ],
              ],
            ),
          ),
        ),
      ),
    );
  }
}

class _ActionPill extends StatelessWidget {
  const _ActionPill({
    super.key,
    required this.icon,
    required this.label,
    required this.onTap,
    this.enabled = true,
    this.destructive = false,
  });

  final IconData icon;
  final String label;
  final VoidCallback onTap;
  final bool enabled;
  final bool destructive;

  @override
  Widget build(BuildContext context) {
    final scheme = Theme.of(context).colorScheme;
    final tt = Theme.of(context).textTheme;
    final bg = !enabled
        ? scheme.surfaceContainerHigh.withValues(alpha: 0.45)
        : destructive
        ? scheme.errorContainer
        : scheme.surfaceContainerLowest;
    final fg = !enabled
        ? scheme.onSurfaceVariant.withValues(alpha: 0.45)
        : destructive
        ? scheme.onErrorContainer
        : scheme.onSurface;

    return Material(
      color: bg,
      shape: const StadiumBorder(),
      clipBehavior: Clip.antiAlias,
      child: InkWell(
        onTap: enabled ? onTap : null,
        child: Padding(
          padding: const EdgeInsets.symmetric(horizontal: 11, vertical: 7),
          child: Row(
            mainAxisSize: MainAxisSize.min,
            children: [
              VenireAutoGlyphIcon.fromIconData(icon, size: 14, color: fg),
              const SizedBox(width: 4),
              Text(
                label,
                style: tt.labelSmall?.copyWith(
                  color: fg,
                  fontWeight: FontWeight.w700,
                ),
              ),
            ],
          ),
        ),
      ),
    );
  }
}

class _VariablePaletteChip extends StatelessWidget {
  const _VariablePaletteChip({
    super.key,
    required this.spec,
    required this.compact,
    required this.onTap,
  });

  final PtiloPathVariableSpec spec;
  final bool compact;
  final VoidCallback onTap;

  @override
  Widget build(BuildContext context) {
    final scheme = Theme.of(context).colorScheme;
    final tt = Theme.of(context).textTheme;
    final (bg, fg) = switch (spec.toneIndex) {
      1 => (
        scheme.secondaryContainer.withValues(alpha: 0.72),
        scheme.onSecondaryContainer,
      ),
      2 => (
        scheme.tertiaryContainer.withValues(alpha: 0.72),
        scheme.onTertiaryContainer,
      ),
      _ => (
        scheme.primaryContainer.withValues(alpha: 0.72),
        scheme.onPrimaryContainer,
      ),
    };

    return Material(
      color: bg,
      shape: const StadiumBorder(),
      clipBehavior: Clip.antiAlias,
      child: InkWell(
        onTap: onTap,
        child: Padding(
          padding: EdgeInsets.symmetric(
            horizontal: compact ? 11 : 12,
            vertical: compact ? 8 : 7,
          ),
          child: Row(
            mainAxisSize: MainAxisSize.min,
            children: [
              GlyphIcon(AppGlyphs.add, size: 14, color: fg),
              const SizedBox(width: 3),
              Text(
                spec.label(context),
                style: tt.labelMedium?.copyWith(
                  color: fg,
                  fontWeight: FontWeight.w800,
                ),
              ),
              const SizedBox(width: 4),
              Text(
                spec.raw,
                style: tt.labelSmall?.copyWith(
                  color: fg.withValues(alpha: 0.72),
                  fontSize: 10,
                  fontWeight: FontWeight.w600,
                ),
              ),
            ],
          ),
        ),
      ),
    );
  }
}

class _SeparatorPaletteChip extends StatelessWidget {
  const _SeparatorPaletteChip({
    super.key,
    required this.label,
    required this.onTap,
    this.icon,
    this.emphasized = false,
  });

  final String label;
  final VoidCallback onTap;
  final IconData? icon;
  final bool emphasized;

  @override
  Widget build(BuildContext context) {
    final scheme = Theme.of(context).colorScheme;
    final tt = Theme.of(context).textTheme;
    final bg = emphasized
        ? scheme.tertiaryContainer
        : scheme.surfaceContainerHigh;
    final fg = emphasized ? scheme.onTertiaryContainer : scheme.onSurface;

    return Material(
      color: bg,
      shape: RoundedRectangleBorder(borderRadius: BorderRadius.circular(14)),
      clipBehavior: Clip.antiAlias,
      child: InkWell(
        onTap: onTap,
        child: Padding(
          padding: const EdgeInsets.symmetric(horizontal: 12, vertical: 8),
          child: Row(
            mainAxisSize: MainAxisSize.min,
            children: [
              if (icon != null) ...[
                VenireAutoGlyphIcon.fromIconData(icon!, size: 14, color: fg),
                const SizedBox(width: 5),
              ],
              Text(
                label,
                style: tt.labelMedium?.copyWith(
                  color: fg,
                  fontWeight: FontWeight.w800,
                ),
              ),
            ],
          ),
        ),
      ),
    );
  }
}
