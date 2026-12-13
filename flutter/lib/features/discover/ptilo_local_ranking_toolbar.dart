import 'package:flutter/material.dart';
import 'package:ptilo_flutter/features/dialogs/ptilo_multi_priority_sort_editor.dart';
import 'package:ptilo_flutter/features/dialogs/ptilo_expressive_datetime_range_dialog.dart';
import 'package:ptilo_flutter/features/search/ptilo_collection_filter_bar.dart';
import 'package:ptilo_flutter/shell/ptilo_site_strings.dart';
import 'package:ptilo_flutter/workspace/ptilo_workspace_controller.dart';
import 'package:venire_design_system/venire_design_system.dart';

class PtiloLocalRankingToolbar extends StatefulWidget {
  const PtiloLocalRankingToolbar({
    super.key,
    required this.controller,
    required this.scopeKey,
    required this.totalCount,
    required this.primarySort,
  });

  final PtiloWorkspaceController controller;
  final String scopeKey;
  final int totalCount;
  final String primarySort;

  @override
  State<PtiloLocalRankingToolbar> createState() =>
      _PtiloLocalRankingToolbarState();
}

class _PtiloLocalRankingToolbarState extends State<PtiloLocalRankingToolbar> {
  static const _inline = {'query', 'sort', 'time'};
  PtiloUnifiedFilter get filter =>
      widget.controller.collectionFilterFor(widget.scopeKey);
  late final _keyword = TextEditingController(text: filter.query)
    ..addListener(_applyQuery);

  void _applyQuery() {
    if (filter.query != _keyword.text) {
      widget.controller.updateCollectionFilter(
        widget.scopeKey,
        (f) => f.copyWith(query: _keyword.text),
      );
    }
  }

  @override
  void didUpdateWidget(PtiloLocalRankingToolbar oldWidget) {
    super.didUpdateWidget(oldWidget);
    if (filter.query != _keyword.text) {
      _keyword.value = TextEditingValue(
        text: filter.query,
        selection: TextSelection.collapsed(offset: filter.query.length),
      );
    }
  }

  @override
  void dispose() {
    _keyword.dispose();
    super.dispose();
  }

  Future<void> _editRules() async {
    final scope = widget.scopeKey;
    final s = siteStrings(context);
    var rules = filter.effectiveSortRules;
    var weights = filter.formulaWeights;
    final applied = await showVenireDialog<bool>(
      context: context,
      title: s.rankRule,
      icon: Icons.sort_rounded,
      maxWidth: 520,
      builder: (_) => StatefulBuilder(
        builder: (_, update) => PtiloMultiPrioritySortEditor(
          rules: rules,
          formulaWeights: weights,
          onRulesChanged: (next) => update(() => rules = next),
          onFormulaWeightsChanged: (next) => update(() => weights = next),
        ),
      ),
      actionsBuilder: (ctx) => [
        TextButton(
          onPressed: () => Navigator.pop(ctx),
          child: Text(s.rankClose),
        ),
        FilledButton(
          key: const ValueKey('ptilo_local_ranking_apply_sort'),
          onPressed: () => Navigator.pop(ctx, true),
          child: Text(MaterialLocalizations.of(context).okButtonLabel),
        ),
      ],
    );
    if (!mounted || applied != true || scope != widget.scopeKey) return;
    widget.controller.updateCollectionFilter(
      scope,
      (f) => f.copyWith(
        sort: 'default',
        sortRules: rules,
        formulaWeights: weights,
      ),
    );
  }

  Future<void> _pickDates() async {
    final s = siteStrings(context);
    final scope = widget.scopeKey;
    final result = await showPtiloExpressiveDateTimeRangeDialog(
      context,
      title: s.rankDates,
      includeTime: false,
      allowUnrestricted: true,
      initialUnrestricted:
          filter.timeRange == 'all' &&
          (filter.startDate?.isEmpty ?? true) &&
          (filter.endDate?.isEmpty ?? true),
      initialStart: DateTime.tryParse(filter.startDate ?? ''),
      initialEnd: DateTime.tryParse(filter.endDate ?? ''),
      confirmLabel: s.rankDateApply,
    );
    if (!mounted || result == null || scope != widget.scopeKey) return;
    widget.controller.updateCollectionFilter(
      scope,
      (current) => result.unrestricted
          ? current.clearDimension('time')
          : current.copyWith(
              timeRange: 'custom',
              startDate: result.startIsoDate,
              clearStartDate: result.startIsoDate == null,
              endDate: result.endIsoDate,
              clearEndDate: result.endIsoDate == null,
            ),
    );
  }

  @override
  Widget build(BuildContext context) {
    final s = siteStrings(context);
    final scheme = Theme.of(context).colorScheme;
    final current = filter;
    final rules = current.effectiveSortRules;
    final primary =
        rules.firstOrNull ??
        PtiloSortRule(field: widget.primarySort, descending: true);
    final order = PtiloCollectionFilterButton.ruleLabel(context, primary);
    final times = {
      'all': s.rankAnytime,
      '24h': '24h',
      '7d': s.rankWeek,
      '1m': s.rankMonth,
      '6m': s.rankHalfYear,
      '1y': s.rankYear,
    };
    final custom =
        current.timeRange == 'custom' ||
        (current.startDate?.isNotEmpty ?? false) ||
        (current.endDate?.isNotEmpty ?? false);
    final period = custom
        ? "${current.startDate ?? '…'} – ${current.endDate ?? '…'}"
        : times[current.timeRange] ?? s.rankAnytime;
    final search = VenireSearchField(
      key: const ValueKey('ptilo_local_ranking_keyword_input'),
      controller: _keyword,
      hintText: s.rankKeyword,
      showSubmitButton: false,
      onSubmit: _applyQuery,
    );
    final filters = PtiloCollectionFilterButton(
      controller: widget.controller,
      scopeKey: widget.scopeKey,
      title: s.filterResults,
      label: s.filter,
      totalCount: widget.totalCount,
      showQuickSort: false,
      compact: true,
      inlineDimensions: _inline,
    );

    Widget menuLabel(IconData icon, String text, bool selected) {
      final color = selected ? scheme.primary : scheme.onSurfaceVariant;
      return SizedBox(
        height: 44,
        child: Row(
          mainAxisAlignment: MainAxisAlignment.center,
          spacing: 4,
          children: [
            VenireAutoGlyphIcon.fromIconData(icon, size: 17, color: color),
            Flexible(
              child: Text(
                text,
                style: Theme.of(context).textTheme.labelLarge
                    ?.copyWith(color: color),
                maxLines: 1,
                overflow: TextOverflow.ellipsis,
              ),
            ),
            VenireAutoGlyphIcon.fromIconData(
              Icons.arrow_drop_down_rounded,
              size: 16,
              color: color,
            ),
          ],
        ),
      );
    }

    final options = Row(
      spacing: 4,
      children: [
        Expanded(
          child: VenireMoreMenuButton(
            key: const ValueKey('ptilo_local_ranking_sort'),
            tooltip: [
              s.orderBy,
              if (rules.isEmpty) order,
              for (final rule in rules)
                PtiloCollectionFilterButton.ruleLabel(context, rule),
            ].join(' · '),
            itemsBuilder: (_) => filters.resultSortItems(
              context,
              ranking: true,
              onAdvancedSort: _editRules,
            ),
            child: menuLabel(
              Icons.sort_rounded,
              rules.length > 1 ? '$order +${rules.length - 1}' : order,
              rules.isNotEmpty,
            ),
          ),
        ),
        Expanded(
          child: VenireMoreMenuButton(
            key: const ValueKey('ptilo_local_ranking_period'),
            tooltip: '${s.rankDates} · $period',
            itemsBuilder: (_) => [
              for (final entry in times.entries)
                VenireMoreMenuItem(
                  key: ValueKey('ptilo_timeline_milestone_${entry.key}'),
                  label: entry.value,
                  checked: !custom && current.timeRange == entry.key,
                  onPressed: () => widget.controller.updateCollectionFilter(
                    widget.scopeKey,
                    (f) => f.copyWith(
                      timeRange: entry.key,
                      clearStartDate: true,
                      clearEndDate: true,
                    ),
                  ),
                ),
              VenireMoreMenuItem(
                key: const ValueKey('ptilo_local_ranking_time_range_btn'),
                icon: Icons.date_range_rounded,
                label: s.rankCustom,
                subtitle: custom ? period : null,
                checked: custom,
                onPressed: _pickDates,
              ),
            ],
            child: menuLabel(
              Icons.date_range_rounded,
              custom ? s.rankCustom : period,
              custom || current.timeRange != 'all',
            ),
          ),
        ),
        filters,
        if (current.isActive)
          IconButton(
            key: ValueKey('ptilo_collection_reset_${widget.scopeKey}'),
            tooltip: s.rankReset,
            icon: const GlyphIcon(AppGlyphs.refresh, size: 18),
            onPressed: () =>
                widget.controller.clearCollectionFilter(widget.scopeKey),
          ),
      ],
    );

    return Column(
      crossAxisAlignment: CrossAxisAlignment.stretch,
      children: [
        LayoutBuilder(
          builder: (context, constraints) {
            final wide =
                constraints.maxWidth >=
                530 * MediaQuery.textScalerOf(context).scale(1);
            if (!wide) return Column(children: [search, options]);
            return Row(
              spacing: 8,
              children: [
                Expanded(child: search),
                SizedBox(
                  width: (constraints.maxWidth * .58).clamp(340.0, 450.0),
                  child: options,
                ),
              ],
            );
          },
        ),
        if (current.summaryChips.any((chip) => !_inline.contains(chip.$1)))
          PtiloCollectionActiveFilterChips(
            controller: widget.controller,
            scopeKey: widget.scopeKey,
            inlineDimensions: _inline,
            showReset: false,
          ),
      ],
    );
  }
}
