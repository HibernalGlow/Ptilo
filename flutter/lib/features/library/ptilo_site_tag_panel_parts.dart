part of 'ptilo_site_tag_panel.dart';

class _AllowlistRuleChipWrap extends StatelessWidget {
  const _AllowlistRuleChipWrap({
    required this.rules,
    required this.saving,
    required this.onToggle,
    required this.onRemove,
  });

  final List<PtiloAllowTagRule> rules;
  final bool saving;
  final ValueChanged<PtiloAllowTagRule> onToggle;
  final ValueChanged<PtiloAllowTagRule> onRemove;

  @override
  Widget build(BuildContext context) {
    final scheme = Theme.of(context).colorScheme;
    final tt = Theme.of(context).textTheme;
    return Wrap(
      spacing: 6,
      runSpacing: 6,
      children: [
        for (final rule in rules)
          InputChip(
            key: ValueKey('ptilo_allow_tag_chip_${rule.tagName}'),
            avatar: Icon(
              rule.enabled
                  ? Icons.verified_outlined
                  : Icons.pause_circle_outline_rounded,
              size: 15,
              color: rule.enabled ? scheme.primary : scheme.onSurfaceVariant,
            ),
            label: Row(
              mainAxisSize: MainAxisSize.min,
              children: [
                Flexible(
                  child: Text(
                    rule.tagName,
                    overflow: TextOverflow.ellipsis,
                    style: rule.enabled
                        ? null
                        : TextStyle(
                            color: scheme.onSurfaceVariant,
                            decoration: TextDecoration.lineThrough,
                          ),
                  ),
                ),
                if (rule.isRegex) ...[
                  const SizedBox(width: 5),
                  Container(
                    padding: const EdgeInsets.symmetric(
                      horizontal: 5,
                      vertical: 1,
                    ),
                    decoration: BoxDecoration(
                      color: scheme.tertiaryContainer,
                      borderRadius: BorderRadius.circular(999),
                    ),
                    child: Text(
                      '.*',
                      style: tt.labelSmall?.copyWith(
                        color: scheme.onTertiaryContainer,
                        fontWeight: FontWeight.w800,
                      ),
                    ),
                  ),
                ],
              ],
            ),
            deleteIcon: const Icon(Icons.close_rounded, size: 15),
            backgroundColor: rule.enabled
                ? scheme.primaryContainer.withValues(alpha: 0.36)
                : scheme.surfaceContainerHigh.withValues(alpha: 0.55),
            side: BorderSide(
              color: rule.enabled
                  ? scheme.primary.withValues(alpha: 0.35)
                  : scheme.outlineVariant.withValues(alpha: 0.38),
            ),
            shape: RoundedRectangleBorder(
              borderRadius: BorderRadius.circular(10),
            ),
            visualDensity: VisualDensity.compact,
            onPressed: saving ? null : () => onToggle(rule),
            onDeleted: saving ? null : () => onRemove(rule),
          ),
      ],
    );
  }
}

class _MuteSubListSegmentedToggle extends StatelessWidget {
  const _MuteSubListSegmentedToggle({
    required this.allowSelected,
    required this.blockCount,
    required this.allowCount,
    required this.enabled,
    required this.onChanged,
  });

  final bool allowSelected;
  final int blockCount;
  final int allowCount;
  final bool enabled;
  final ValueChanged<bool> onChanged;

  @override
  Widget build(BuildContext context) {
    final scheme = Theme.of(context).colorScheme;
    return Align(
      alignment: Alignment.centerLeft,
      child: Container(
        height: 34,
        padding: const EdgeInsets.all(3),
        decoration: BoxDecoration(
          color: scheme.surfaceContainerHigh.withValues(alpha: 0.65),
          borderRadius: BorderRadius.circular(999),
          border: Border.all(
            color: scheme.outlineVariant.withValues(alpha: 0.35),
          ),
        ),
        child: Row(
          mainAxisSize: MainAxisSize.min,
          children: [
            _pill(
              context,
              key: const ValueKey('site_tag_sub_block'),
              label: '${ptiloL10n(context, '黑名单', 'Blocklist')} ($blockCount)',
              icon: Icons.block_rounded,
              selected: !allowSelected,
              activeBg: scheme.errorContainer,
              activeFg: scheme.onErrorContainer,
              onTap: enabled ? () => onChanged(false) : null,
            ),
            const SizedBox(width: 2),
            _pill(
              context,
              key: const ValueKey('site_tag_sub_allow'),
              label: '${ptiloL10n(context, '白名单', 'Allowlist')} ($allowCount)',
              icon: Icons.verified_outlined,
              selected: allowSelected,
              activeBg: scheme.primaryContainer,
              activeFg: scheme.onPrimaryContainer,
              onTap: enabled ? () => onChanged(true) : null,
            ),
          ],
        ),
      ),
    );
  }

  Widget _pill(
    BuildContext context, {
    required Key key,
    required String label,
    required IconData icon,
    required bool selected,
    required Color activeBg,
    required Color activeFg,
    required VoidCallback? onTap,
  }) {
    final scheme = Theme.of(context).colorScheme;
    final tt = Theme.of(context).textTheme;
    final fg = selected ? activeFg : scheme.onSurfaceVariant;
    return Material(
      color: Colors.transparent,
      child: InkWell(
        key: key,
        borderRadius: BorderRadius.circular(999),
        onTap: onTap,
        child: AnimatedContainer(
          duration: const Duration(milliseconds: 160),
          curve: Curves.easeOutCubic,
          padding: const EdgeInsets.symmetric(horizontal: 10, vertical: 4),
          decoration: BoxDecoration(
            color: selected ? activeBg : Colors.transparent,
            borderRadius: BorderRadius.circular(999),
          ),
          child: Row(
            mainAxisSize: MainAxisSize.min,
            children: [
              Icon(icon, size: 13, color: fg),
              const SizedBox(width: 5),
              Text(
                label,
                maxLines: 1,
                overflow: TextOverflow.ellipsis,
                style: tt.labelSmall?.copyWith(
                  color: fg,
                  fontWeight: selected ? FontWeight.w700 : FontWeight.w500,
                ),
              ),
            ],
          ),
        ),
      ),
    );
  }
}

class _TagModeSegmentedToggle extends StatelessWidget {
  const _TagModeSegmentedToggle({
    required this.muted,
    required this.favoritesLabel,
    required this.mutesLabel,
    required this.enabled,
    required this.onChanged,
  });

  final bool muted;
  final String favoritesLabel;
  final String mutesLabel;
  final bool enabled;
  final ValueChanged<bool> onChanged;

  @override
  Widget build(BuildContext context) {
    final scheme = Theme.of(context).colorScheme;
    return Container(
      height: 36,
      padding: const EdgeInsets.all(3),
      decoration: BoxDecoration(
        color: scheme.surfaceContainerHigh.withValues(alpha: 0.72),
        borderRadius: BorderRadius.circular(999),
        border: Border.all(
          color: scheme.outlineVariant.withValues(alpha: 0.38),
        ),
      ),
      child: Row(
        mainAxisSize: MainAxisSize.min,
        children: [
          _segment(
            context,
            label: favoritesLabel,
            icon: Icons.star_outline_rounded,
            activeIcon: Icons.star_rounded,
            selected: !muted,
            onTap: enabled ? () => onChanged(false) : null,
          ),
          const SizedBox(width: 2),
          _segment(
            context,
            label: mutesLabel,
            icon: Icons.block_rounded,
            activeIcon: Icons.block_rounded,
            selected: muted,
            onTap: enabled ? () => onChanged(true) : null,
          ),
        ],
      ),
    );
  }

  Widget _segment(
    BuildContext context, {
    required String label,
    required IconData icon,
    required IconData activeIcon,
    required bool selected,
    required VoidCallback? onTap,
  }) {
    final scheme = Theme.of(context).colorScheme;
    final tt = Theme.of(context).textTheme;
    final bg = selected ? scheme.secondaryContainer : Colors.transparent;
    final fg = selected ? scheme.onSecondaryContainer : scheme.onSurfaceVariant;
    return Material(
      color: Colors.transparent,
      child: InkWell(
        borderRadius: BorderRadius.circular(999),
        onTap: onTap,
        child: AnimatedContainer(
          duration: const Duration(milliseconds: 160),
          curve: Curves.easeOutCubic,
          padding: const EdgeInsets.symmetric(horizontal: 11, vertical: 5),
          decoration: BoxDecoration(
            color: bg,
            borderRadius: BorderRadius.circular(999),
            border: Border.all(
              color: selected
                  ? scheme.outlineVariant.withValues(alpha: 0.45)
                  : Colors.transparent,
            ),
          ),
          child: Row(
            mainAxisSize: MainAxisSize.min,
            mainAxisAlignment: MainAxisAlignment.center,
            children: [
              Icon(selected ? activeIcon : icon, size: 14, color: fg),
              const SizedBox(width: 5),
              Text(
                label,
                maxLines: 1,
                overflow: TextOverflow.ellipsis,
                style: tt.labelMedium?.copyWith(
                  color: fg,
                  fontWeight: selected ? FontWeight.w700 : FontWeight.w500,
                ),
              ),
            ],
          ),
        ),
      ),
    );
  }
}

Widget _siteMenu(
  BuildContext context,
  Map<String, String> sites,
  String current,
  ValueChanged<String>? onChange,
) {
  final scheme = Theme.of(context).colorScheme;
  final tt = Theme.of(context).textTheme;
  return Container(
    height: 36,
    padding: const EdgeInsets.only(left: 10, right: 8),
    decoration: BoxDecoration(
      color: scheme.surfaceContainerHigh.withValues(alpha: 0.72),
      borderRadius: BorderRadius.circular(12),
      border: Border.all(
        color: scheme.outlineVariant.withValues(alpha: 0.42),
      ),
    ),
    child: DropdownButtonHideUnderline(
      child: DropdownButton<String>(
        key: const ValueKey('tag_site_select'),
        isExpanded: true,
        isDense: true,
        borderRadius: BorderRadius.circular(14),
        dropdownColor: scheme.surfaceContainerHigh,
        icon: Icon(
          Icons.keyboard_arrow_down_rounded,
          size: 18,
          color: scheme.onSurfaceVariant,
        ),
        style: tt.labelLarge?.copyWith(
          color: scheme.onSurface,
          fontWeight: FontWeight.w600,
        ),
        value: current,
        selectedItemBuilder: (context) => [
          for (final e in sites.entries)
            Row(
              children: [
                Icon(
                  Icons.public_rounded,
                  size: 15,
                  color: scheme.onSurfaceVariant,
                ),
                const SizedBox(width: 7),
                Expanded(
                  child: Text(
                    e.value,
                    maxLines: 1,
                    overflow: TextOverflow.ellipsis,
                    style: tt.labelLarge?.copyWith(
                      color: scheme.onSurface,
                      fontWeight: FontWeight.w600,
                    ),
                  ),
                ),
              ],
            ),
        ],
        items: [
          for (final e in sites.entries)
            DropdownMenuItem(
              value: e.key,
              child: Text(e.value, maxLines: 1, overflow: TextOverflow.ellipsis),
            ),
        ],
        onChanged: onChange == null
            ? null
            : (value) {
                if (value != null) onChange(value);
              },
      ),
    ),
  );
}
