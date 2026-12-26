part of 'ptilo_search_view.dart';

class _PixivResultToolbar extends StatelessWidget {
  const _PixivResultToolbar({
    required this.controller,
    required this.searchMode,
    required this.resultCount,
    required this.onSelectMode,
    required this.onOpenFilter,
    required this.onCycleLayout,
    required this.onOpenLayoutPopover,
    this.onClearFilterDimension,
    this.moreMenu,
    this.showTranslateToggle = true,
  });

  final PtiloWorkspaceController controller;
  final int searchMode;
  final int resultCount;
  final ValueChanged<int> onSelectMode;
  final VoidCallback onOpenFilter;
  final ValueChanged<String>? onClearFilterDimension;
  final VoidCallback onCycleLayout;
  final void Function(Rect? Function()) onOpenLayoutPopover;
  final Widget? moreMenu;
  final bool showTranslateToggle;

  static const _scope = 'search_refine';

  String _mediaLabel(PtiloMediaLens lens) => switch (lens) {
    PtiloMediaLens.all => t.ptilo.all,
    PtiloMediaLens.illust => t.ptilo.search_media_illust,
    PtiloMediaLens.manga => t.ptilo.manga,
    PtiloMediaLens.ugoira => t.ptilo.search_media_ugoira,
    PtiloMediaLens.novel => t.ptilo.novel,
  };

  Widget _ribbonPill({
    required BuildContext context,
    required Key key,
    required String tooltip,
    required IconData icon,
    required String label,
    required bool highlighted,
    required Color activeBg,
    required Color activeFg,
    required List<VenireMoreMenuItem> Function() items,
    bool showChevron = false,
  }) {
    final scheme = Theme.of(context).colorScheme;
    final bg = highlighted ? activeBg : scheme.surfaceContainerHigh;
    final fg = highlighted ? activeFg : scheme.onSurfaceVariant;
    return VenireMoreMenuButton(
      key: key,
      tooltip: tooltip,
      placement: PopupPlacement.overAnchorStart,
      itemsBuilder: (_) => items(),
      child: DecoratedBox(
        decoration: ShapeDecoration(
          color: bg,
          shape: RoundedSuperellipseBorder(
            borderRadius: BorderRadius.circular(VenireShapes.full),
          ),
        ),
        child: SizedBox(
          height: 32,
          child: Padding(
            padding: const EdgeInsets.symmetric(horizontal: 11),
            child: Row(
              mainAxisSize: MainAxisSize.min,
              children: [
                Icon(icon, size: 15, color: fg),
                const SizedBox(width: 5),
                Text(
                  label,
                  maxLines: 1,
                  overflow: TextOverflow.ellipsis,
                  style: Theme.of(context).textTheme.labelMedium?.copyWith(
                    color: fg,
                    fontWeight: highlighted ? FontWeight.w700 : FontWeight.w600,
                  ),
                ),
                if (showChevron) ...[
                  const SizedBox(width: 2),
                  Icon(Icons.expand_more_rounded, size: 15, color: fg),
                ],
              ],
            ),
          ),
        ),
      ),
    );
  }

  Widget _filters(
    BuildContext context,
    PtiloCollectionFilterButton local,
  ) {
    final c = controller;
    final s = siteStrings(context);
    final scheme = Theme.of(context).colorScheme;
    final count =
        c.activeSearchFilterCount +
        (c.searchMediaType == PtiloMediaLens.all ? 0 : 1) +
        c.searchRefineFilter.summaryChips
            .where((item) => item.$1 != 'sort')
            .length;
    final label = count == 0 ? s.filter : '${s.filter} · $count';
    return _ribbonPill(
      context: context,
      key: const ValueKey('ptilo_pixiv_filters'),
      tooltip: s.pixivFilter,
      icon: Icons.tune_rounded,
      label: label,
      highlighted: count > 0,
      activeBg: scheme.primaryContainer,
      activeFg: scheme.onPrimaryContainer,
      items: () => [
        VenireMoreMenuItem(
          key: const ValueKey('ptilo_search_filter_sheet_btn'),
          label: s.pixivFilter,
          subtitle: s.pixivFilterHint,
          icon: Icons.travel_explore_rounded,
          onPressed: onOpenFilter,
        ),
        VenireMoreMenuItem(
          key: const ValueKey('ptilo_collection_filter_btn_search_refine'),
          label: s.filterResults,
          subtitle: s.filterSubtitle,
          icon: Icons.filter_alt_outlined,
          onPressed: () => local.openSheet(context),
        ),
        for (final lens in PtiloMediaLens.values.where(
          (e) => e != PtiloMediaLens.novel,
        ))
          VenireMoreMenuItem(
            key: ValueKey('ptilo_search_media_${lens.apiValue}'),
            sectionTitle: lens == PtiloMediaLens.all ? s.media : null,
            dividerBefore: lens == PtiloMediaLens.all,
            checked: c.searchMediaType == lens,
            label: _mediaLabel(lens),
            onPressed: () {
              if (c.searchMediaType != lens) c.setSearchMediaType(lens);
            },
          ),
      ],
    );
  }

  Widget _sort(
    BuildContext context,
    PtiloCollectionFilterButton local,
  ) {
    final s = siteStrings(context);
    final scheme = Theme.of(context).colorScheme;
    final rules = controller.searchRefineFilter.effectiveSortRules;
    final label = rules.isEmpty
        ? s.sort
        : rules
              .map(
                (rule) => PtiloCollectionFilterButton.ruleLabel(context, rule),
              )
              .join(' › ');
    return _ribbonPill(
      context: context,
      key: const ValueKey('ptilo_pixiv_sort'),
      tooltip: '${s.localOrder} · $label',
      icon: Icons.sort_rounded,
      label: label,
      highlighted: rules.isNotEmpty,
      activeBg: scheme.secondaryContainer,
      activeFg: scheme.onSecondaryContainer,
      showChevron: true,
      items: () => local.resultSortItems(context),
    );
  }

  @override
  Widget build(BuildContext context) {
    final c = controller;
    final s = siteStrings(context);
    final theme = Theme.of(context);
    final scheme = theme.colorScheme;
    final works = searchMode == 0;
    final local = PtiloCollectionFilterButton(
      controller: c,
      scopeKey: _scope,
      title: s.filterResults,
      subtitle: s.filterSubtitle,
      totalCount: resultCount,
      separateSort: true,
    );
    return LayoutBuilder(
      builder: (context, constraints) {
        final width = constraints.maxWidth;
        final scaled = MediaQuery.textScalerOf(context).scale(14) > 18;
        final compact = width < 600 || scaled;
        final hasActiveFilterChips =
            works &&
            (c.activeSearchFilterCount > 0 ||
                c.searchMediaType != PtiloMediaLens.all ||
                c.searchRefineFilter.summaryChips.any(
                  (item) => item.$1 != 'sort',
                ));
        return Column(
          key: const ValueKey('ptilo_search_compact_context_strip'),
          crossAxisAlignment: CrossAxisAlignment.stretch,
          spacing: 6,
          children: [
            Row(
              spacing: 8,
              children: [
                Expanded(
                  child: Align(
                    alignment: AlignmentDirectional.centerStart,
                    child: ConstrainedBox(
                      constraints: BoxConstraints(
                        maxWidth: compact ? 244 : 296,
                      ),
                      child: PtiloSearchModeTabs(
                        selectedMode: searchMode,
                        onSelectMode: onSelectMode,
                        compact: compact,
                      ),
                    ),
                  ),
                ),
                ConstrainedBox(
                  constraints: BoxConstraints(maxWidth: compact ? 92 : 124),
                  child: buildSearchSourceMenu(
                    context,
                    controller: c,
                    compact: compact,
                  ),
                ),
              ],
            ),
            if (works && c.searchArtistFilters.isNotEmpty)
              PtiloSearchArtistScopeBar(controller: c),
            if (works)
              SingleChildScrollView(
                scrollDirection: Axis.horizontal,
                child: Row(
                  spacing: 6,
                  children: [
                    _filters(context, local),
                    _sort(context, local),
                    if (hasActiveFilterChips) ...[
                      if (c.searchMediaType != PtiloMediaLens.all)
                        VenireSelectablePill(
                          key: const ValueKey('ptilo_pixiv_active_media'),
                          selected: true,
                          label: _mediaLabel(c.searchMediaType),
                          minHeight: 32,
                          selectedColor: scheme.tertiaryContainer,
                          selectedForegroundColor: scheme.onTertiaryContainer,
                          trailing: GlyphIcon(
                            AppGlyphs.close,
                            size: 14,
                            color: scheme.onTertiaryContainer,
                          ),
                          onTap: () =>
                              c.setSearchMediaType(PtiloMediaLens.all),
                        ),
                      if (c.activeSearchFilterCount > 0)
                        PtiloActiveFilterChipsBar(
                          controller: c,
                          onOpenFilter: onOpenFilter,
                          onClearDimension: onClearFilterDimension,
                          inlineRow: true,
                        ),
                      PtiloCollectionActiveFilterChips(
                        controller: c,
                        scopeKey: _scope,
                        separateSort: true,
                        inlineRow: true,
                      ),
                    ],
                  ],
                ),
              ),
            Row(
              spacing: 4,
              children: [
                Expanded(
                  child: Text(
                    s.results(count: resultCount),
                    key: const ValueKey('ptilo_search_results_title'),
                    maxLines: 1,
                    overflow: TextOverflow.ellipsis,
                    style: theme.textTheme.labelMedium?.copyWith(
                      color: scheme.onSurfaceVariant,
                      fontWeight: FontWeight.w600,
                    ),
                  ),
                ),
                if (showTranslateToggle)
                  const PtiloDetailTranslateAction(compactIconOnly: true),
                if (works)
                  PtiloSearchLayoutToggleButton(
                    compact: true,
                    layoutMode: c.layoutModeFor('search'),
                    onCycleLayout: onCycleLayout,
                    onOpenLayoutPopover: onOpenLayoutPopover,
                  ),
                ?moreMenu,
              ],
            ),
          ],
        );
      },
    );
  }
}
