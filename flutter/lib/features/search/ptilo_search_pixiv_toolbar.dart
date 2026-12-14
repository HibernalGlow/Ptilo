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
    required this.onSavePreset,
    required this.onQuickReview,
    required this.onHandoff,
    this.onClearFilterDimension,
  });

  final PtiloWorkspaceController controller;
  final int searchMode;
  final int resultCount;
  final ValueChanged<int> onSelectMode;
  final VoidCallback onOpenFilter;
  final ValueChanged<String>? onClearFilterDimension;
  final VoidCallback onCycleLayout;
  final void Function(Rect? Function()) onOpenLayoutPopover;
  final VoidCallback? onSavePreset;
  final VoidCallback onQuickReview;
  final VoidCallback? onHandoff;

  static const _scope = 'search_refine';

  String _mediaLabel(PtiloMediaLens lens) => switch (lens) {
    PtiloMediaLens.all => t.ptilo.all,
    PtiloMediaLens.illust => t.ptilo.search_media_illust,
    PtiloMediaLens.manga => t.ptilo.manga,
    PtiloMediaLens.ugoira => t.ptilo.search_media_ugoira,
    PtiloMediaLens.novel => t.ptilo.novel,
  };

  Widget _filters(
    BuildContext context,
    PtiloCollectionFilterButton local,
    bool compact,
  ) {
    final c = controller;
    final s = siteStrings(context);
    final count =
        c.activeSearchFilterCount +
        (c.searchMediaType == PtiloMediaLens.all ? 0 : 1) +
        c.searchRefineFilter.summaryChips
            .where((item) => item.$1 != 'sort')
            .length;
    final label = count == 0 ? s.filter : '${s.filter} ($count)';
    List<VenireMoreMenuItem> items() => [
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
    ];
    const key = ValueKey('ptilo_pixiv_filters');
    if (compact) {
      return Badge(
        isLabelVisible: count > 0,
        label: Text('$count'),
        child: VenireMoreMenuButton(
          key: key,
          icon: Icons.tune_rounded,
          tooltip: label,
          size: 40,
          itemsBuilder: (_) => items(),
        ),
      );
    }
    return buildSearchMenu(
      context: context,
      key: key,
      tooltip: s.pixivFilter,
      label: label,
      icon: Icons.tune_rounded,
      compact: false,
      highlighted: count > 0,
      items: items,
    );
  }

  Widget _sort(
    BuildContext context,
    PtiloCollectionFilterButton local,
    bool compact,
  ) {
    final s = siteStrings(context);
    final rules = controller.searchRefineFilter.effectiveSortRules;
    final label = rules.isEmpty
        ? s.sort
        : rules
              .map(
                (rule) => PtiloCollectionFilterButton.ruleLabel(context, rule),
              )
              .join(' › ');
    const key = ValueKey('ptilo_pixiv_sort');
    if (compact) {
      return Badge(
        isLabelVisible: rules.isNotEmpty,
        child: VenireMoreMenuButton(
          key: key,
          icon: Icons.sort_rounded,
          tooltip: '${s.localOrder} · $label',
          size: 40,
          itemsBuilder: (_) => local.resultSortItems(context),
        ),
      );
    }
    return buildSearchMenu(
      context: context,
      key: key,
      tooltip: s.localOrder,
      label: label,
      icon: Icons.sort_rounded,
      compact: false,
      highlighted: rules.isNotEmpty,
      items: () => local.resultSortItems(context),
    );
  }

  @override
  Widget build(BuildContext context) {
    final c = controller;
    final s = siteStrings(context);
    final theme = Theme.of(context);
    final works = searchMode == 0;
    final canRead = works && resultCount > 0 && !c.loadingSearch;
    final local = PtiloCollectionFilterButton(
      controller: c,
      scopeKey: _scope,
      title: s.filterResults,
      subtitle: s.filterSubtitle,
      totalCount: resultCount,
      separateSort: true,
    );
    final actions = [
      if (onSavePreset != null)
        VenireActionIconButton(
          key: const ValueKey('ptilo_search_save_preset_chip'),
          tooltip: s.savePreset,
          icon: const Icon(Icons.bookmark_add_outlined),
          onPressed: onSavePreset,
        ),
      if (canRead)
        VenireActionIconButton(
          key: const ValueKey('ptilo_search_quick_review_btn'),
          tooltip: t.ptilo.quick_review,
          icon: const Icon(Icons.slideshow_rounded),
          onPressed: onQuickReview,
        ),
      if (canRead && onHandoff != null)
        VenireActionIconButton(
          key: const ValueKey('ptilo_search_handoff_rossi'),
          tooltip: t.ptilo.reader_handoff_search,
          icon: const Icon(Icons.menu_book_rounded),
          onPressed: onHandoff,
        ),
      if (works)
        PtiloSearchLayoutToggleButton(
          layoutMode: c.layoutModeFor('search'),
          onCycleLayout: onCycleLayout,
          onOpenLayoutPopover: onOpenLayoutPopover,
        ),
    ];
    return LayoutBuilder(
      builder: (context, constraints) {
        final width = constraints.maxWidth;
        final scaled = MediaQuery.textScalerOf(context).scale(14) > 18;
        final narrow = width < 510 || scaled;
        final compact = width < 600 || scaled;
        final filters = _filters(context, local, narrow);
        final sort = _sort(context, local, narrow);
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
                        maxWidth: compact ? 236 : 296,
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
                  constraints: BoxConstraints(maxWidth: compact ? 86 : 118),
                  child: buildSearchSourceMenu(
                    context,
                    controller: c,
                    compact: compact,
                  ),
                ),
                if (works && !narrow) ...[
                  ConstrainedBox(
                    constraints: const BoxConstraints(maxWidth: 116),
                    child: filters,
                  ),
                  ConstrainedBox(
                    constraints: BoxConstraints(
                      maxWidth: width < 700 ? 100 : 174,
                    ),
                    child: sort,
                  ),
                ],
              ],
            ),
            if (works && c.searchArtistFilters.isNotEmpty)
              PtiloSearchArtistScopeBar(controller: c),
            if (works &&
                (c.activeSearchFilterCount > 0 ||
                    c.searchMediaType != PtiloMediaLens.all ||
                    c.searchRefineFilter.summaryChips.any(
                      (item) => item.$1 != 'sort',
                    )))
              SingleChildScrollView(
                scrollDirection: Axis.horizontal,
                child: Row(
                  spacing: 6,
                  children: [
                    if (c.searchMediaType != PtiloMediaLens.all)
                      InputChip(
                        key: const ValueKey('ptilo_pixiv_active_media'),
                        label: Text(_mediaLabel(c.searchMediaType)),
                        onDeleted: () =>
                            c.setSearchMediaType(PtiloMediaLens.all),
                      ),
                    if (c.activeSearchFilterCount > 0)
                      PtiloActiveFilterChipsBar(
                        controller: c,
                        onOpenFilter: onOpenFilter,
                        onClearDimension: onClearFilterDimension,
                      ),
                    PtiloCollectionActiveFilterChips(
                      controller: c,
                      scopeKey: _scope,
                      separateSort: true,
                    ),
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
                    style: theme.textTheme.titleSmall?.copyWith(
                      color: theme.colorScheme.onSurfaceVariant,
                      fontWeight: FontWeight.w700,
                    ),
                  ),
                ),
                if (works && narrow) ...[filters, sort],
                if (actions.isNotEmpty)
                  VenireActionGroup(
                    fill: theme.colorScheme.surfaceContainerLow,
                    children: actions,
                  ),
              ],
            ),
          ],
        );
      },
    );
  }
}
