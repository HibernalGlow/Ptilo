part of 'ptilo_search_bar_and_controls.dart';

/// 1:1 对齐 `PtiloSearchTypeSwitcher`：搜索条最左侧 6 模式胶囊下拉菜单。
class PtiloSearchTypeSwitcher extends StatelessWidget {
  const PtiloSearchTypeSwitcher({
    super.key,
    required this.selectedType,
    required this.onSelectType,
    this.iconOnlyWhenDefault = false,
    this.compact = false,
  });

  final PtiloSearchType selectedType;
  final ValueChanged<PtiloSearchType> onSelectType;
  final bool iconOnlyWhenDefault;
  final bool compact;

  @override
  Widget build(BuildContext context) {
    final scheme = Theme.of(context).colorScheme;
    final textTheme = Theme.of(context).textTheme;
    final hideLabel =
        iconOnlyWhenDefault &&
        (selectedType == PtiloSearchType.smart ||
            selectedType == PtiloSearchType.keyword);

    return VenireMoreMenuButton(
      key: const ValueKey('ptilo_search_type_switcher'),
      tooltip: '当前搜索模式: ${selectedType.title}，点击切换模式',
      placement: PopupPlacement.overAnchorStart,
      itemsBuilder: (context) => [
        for (final type in PtiloSearchType.values)
          VenireMoreMenuItem(
            icon: type.icon,
            label: type.title,
            subtitle: type.description,
            checked: type == selectedType,
            onPressed: () => onSelectType(type),
          ),
      ],
      child: Material(
        color: scheme.surfaceBright,
        shape: const StadiumBorder(),
        clipBehavior: Clip.antiAlias,
        child: SizedBox(
          height: compact ? 28 : 32,
          child: Padding(
            padding: EdgeInsets.only(
              left: hideLabel ? 7 : 8,
              right: hideLabel ? 5 : 6,
            ),
            child: Row(
              mainAxisSize: MainAxisSize.min,
              children: [
                VenireAutoGlyphIcon.fromIconData(
                  selectedType.icon,
                  size: compact ? 14 : 16,
                  color: scheme.primary,
                ),
                if (!hideLabel) ...[
                  const SizedBox(width: 4),
                  Text(
                    selectedType.shortLabel,
                    style: textTheme.labelMedium?.copyWith(
                      fontWeight: FontWeight.w600,
                      color: scheme.onSurface,
                    ),
                  ),
                  const SizedBox(width: 2),
                ] else
                  const SizedBox(width: 1),
                GlyphIcon(
                  AppGlyphs.chevronDown,
                  size: hideLabel ? 13 : 14,
                  color: scheme.onSurfaceVariant,
                ),
              ],
            ),
          ),
        ),
      ),
    );
  }
}

class _SmartSuggestionCapsule extends StatelessWidget {
  const _SmartSuggestionCapsule({
    required this.suggestion,
    required this.onTap,
  });

  final PtiloSearchSmartSuggestion suggestion;
  final VoidCallback onTap;

  @override
  Widget build(BuildContext context) {
    final scheme = Theme.of(context).colorScheme;
    return Material(
      color: scheme.secondaryContainer,
      shape: const StadiumBorder(),
      clipBehavior: Clip.antiAlias,
      child: InkWell(
        onTap: onTap,
        child: SizedBox(
          height: 32,
          child: Padding(
            padding: const EdgeInsets.only(left: 10, right: 12),
            child: Row(
              mainAxisSize: MainAxisSize.min,
              children: [
                VenireAutoGlyphIcon.fromIconData(
                  suggestion.icon,
                  size: 15,
                  color: scheme.onSecondaryContainer,
                ),
                const SizedBox(width: 6),
                Text(
                  suggestion.label,
                  style: Theme.of(context).textTheme.labelMedium?.copyWith(
                    color: scheme.onSecondaryContainer,
                    fontWeight: FontWeight.w500,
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

/// 1:1 对齐原版 `PtiloAdaptiveSegmentedTabs`（插画 / 画师 / 小说 连接式胶囊组）。
class PtiloSearchModeTabs extends StatelessWidget {
  const PtiloSearchModeTabs({
    super.key,
    required this.selectedMode,
    required this.onSelectMode,
    this.compact = false,
  });

  final int selectedMode;
  final ValueChanged<int> onSelectMode;
  final bool compact;

  @override
  Widget build(BuildContext context) {
    final s = siteStrings(context);
    final options = [
      (s.worksMode, Icons.palette_rounded),
      (s.artist, Icons.person_rounded),
      (t.ptilo.novel, Icons.menu_book_rounded),
    ];
    if (compact || context.isVenireEnergyTheme) {
      return LayoutBuilder(
        builder: (context, constraints) => VenireSegmentedTabs<int>(
          compact: compact,
          expand: constraints.hasBoundedWidth,
          selected: selectedMode,
          onSelected: onSelectMode,
          items: [
            for (final (index, option) in options.indexed)
              VenireSegmentItem(
                value: index,
                label: option.$1,
                icon: compact ? null : option.$2,
              ),
          ],
        ),
      );
    }
    return SingleChildScrollView(
      scrollDirection: Axis.horizontal,
      child: ConnectedButtonGroup.singleSelect<int>(
        size: ConnectedButtonSize.xs,
        height: kPtiloConnectedTabHeight,
        selected: selectedMode,
        options: [
          for (final (index, option) in options.indexed)
            ConnectedButtonOption<int>(
              value: index,
              icon: VenireAutoGlyphIcon.fromIconData(option.$2, size: 16),
              label: Text(option.$1),
            ),
        ],
        onChanged: onSelectMode,
      ),
    );
  }
}
