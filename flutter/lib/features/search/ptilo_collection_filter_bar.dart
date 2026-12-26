import 'package:flutter/material.dart';

import '../../shell/ptilo_site_strings.dart';

import 'package:ptilo_flutter/i18n/strings.g.dart';
import 'package:venire_design_system/venire_design_system.dart';

import 'package:ptilo_flutter/features/dialogs/ptilo_unified_collection_filter_sheet.dart';
import 'package:ptilo_flutter/workspace/ptilo_workspace_controller.dart';

/// 统一的集合筛选与排序触发条：
/// - 左侧筛选按钮唤出共享搜索筛选全部能力的 `showPtiloCollectionFilterSheet`；
/// - 右侧快捷排序菜单（[showQuickSort] 默认开启）支持一键切换常见排序并直通多条件优先级排序。
class PtiloCollectionFilterButton extends StatelessWidget {
  const PtiloCollectionFilterButton({
    super.key,
    required this.controller,
    required this.scopeKey,
    this.title,
    this.subtitle,
    this.totalCount,
    this.compact = false,
    this.showQuickSort = true,
    this.separateSort = false,
    this.inlineDimensions = const {},
    this.label = '筛选',
    this.onChanged,
  });

  final PtiloWorkspaceController controller;
  final String scopeKey;
  final String? title;
  final String? subtitle;
  final int? totalCount;
  final bool compact;
  final bool showQuickSort;

  /// The host supplies a combined site/collection menu.
  final bool separateSort;
  final Set<String> inlineDimensions;
  final String label;
  final VoidCallback? onChanged;

  static const _quickSortPresets =
      <(String id, String label, List<PtiloSortRule> rules)>[
        ('default', '默认顺序', []),
        (
          'bookmarks_desc',
          '收藏数（高→低）',
          [PtiloSortRule(field: 'bookmarks', descending: true)],
        ),
        (
          'bookmarks_asc',
          '收藏数（低→高）',
          [PtiloSortRule(field: 'bookmarks', descending: false)],
        ),
        (
          'published_desc',
          '最新发布',
          [PtiloSortRule(field: 'published', descending: true)],
        ),
        (
          'published_asc',
          '最早发布',
          [PtiloSortRule(field: 'published', descending: false)],
        ),
        (
          'views_desc',
          '浏览量（高→低）',
          [PtiloSortRule(field: 'views', descending: true)],
        ),
        (
          'rate_desc',
          '收藏率（高→低）',
          [PtiloSortRule(field: 'rate', descending: true)],
        ),
        (
          'pages_desc',
          '页数（多→少）',
          [PtiloSortRule(field: 'pages', descending: true)],
        ),
        (
          'title_asc',
          '标题（A→Z）',
          [PtiloSortRule(field: 'title', descending: false)],
        ),
      ];

  void openSheet(BuildContext context) {
    final current = controller.collectionFilterFor(scopeKey);
    showPtiloCollectionFilterSheet(
      context,
      initialFilter: current,
      inlineDimensions: inlineDimensions,
      title: title,
      subtitle: subtitle,
      totalCount: totalCount,
      onApply: (next) {
        controller.setCollectionFilter(scopeKey, next);
        onChanged?.call();
      },
    );
  }

  static bool _sameRules(List<PtiloSortRule> a, List<PtiloSortRule> b) {
    if (a.length != b.length) return false;
    for (var i = 0; i < a.length; i++) {
      if (a[i] != b[i]) return false;
    }
    return true;
  }

  void _applyQuickSort(List<PtiloSortRule> rules) {
    controller.updateCollectionFilter(
      scopeKey,
      (f) => f.copyWith(sort: 'default', sortRules: rules),
    );
    onChanged?.call();
  }

  static String ruleLabel(BuildContext context, PtiloSortRule rule) {
    final s = siteStrings(context);
    final label = switch (rule.field) {
      'bookmarks' => s.byBookmarks,
      'published' => s.byPublished,
      'views' => s.byViews,
      'rate' => s.byRate,
      'pages' => s.byPages,
      'title' => s.byTitle,
      'formula' => s.byFormula,
      _ => rule.field,
    };
    return "$label${rule.descending ? '↓' : '↑'}";
  }

  List<VenireMoreMenuItem> resultSortItems(
    BuildContext context, {
    bool ranking = false,
    VoidCallback? onAdvancedSort,
  }) {
    final s = siteStrings(context);
    final rules = controller.collectionFilterFor(scopeKey).effectiveSortRules;
    void apply(List<PtiloSortRule> preset) {
      if (ranking && preset.isNotEmpty && rules.length > 1) {
        _applyQuickSort([
          preset.single,
          ...rules.where((rule) => rule.field != preset.single.field),
        ]);
      } else {
        _applyQuickSort(preset);
      }
    }

    return [
      for (final (id, _, preset) in [
        ..._quickSortPresets,
        if (ranking)
          (
            'formula_desc',
            s.byFormula,
            const [PtiloSortRule(field: 'formula', descending: true)],
          ),
      ])
        VenireMoreMenuItem(
          key: ValueKey('ptilo_collection_sort_${scopeKey}_$id'),
          sectionTitle: !ranking && preset.isEmpty ? s.localOrder : null,
          dividerBefore: !ranking && preset.isEmpty,
          label: preset.isEmpty
              ? (ranking ? s.rankDefault : s.restoreOrder)
              : ruleLabel(context, preset.single),
          checked: ranking
              ? (preset.isEmpty
                    ? rules.isEmpty
                    : rules.firstOrNull == preset.single)
              : (preset.isEmpty ? null : _sameRules(rules, preset)),
          onPressed: () => apply(preset),
        ),
      VenireMoreMenuItem(
        key: ValueKey('ptilo_collection_sort_advanced_$scopeKey'),
        icon: Icons.tune_rounded,
        label: ranking ? s.rankRule : s.advancedOrder,
        checked: ranking
            ? null
            : rules.length > 1 || rules.any((rule) => rule.field == 'formula'),
        onPressed: onAdvancedSort ?? () => openSheet(context),
      ),
    ];
  }

  Widget _buildQuickSortButton(
    BuildContext context,
    PtiloUnifiedFilter filter,
  ) {
    final scheme = Theme.of(context).colorScheme;
    final activeRules = filter.effectiveSortRules;
    final hasSort = activeRules.isNotEmpty;
    final sortLabel = hasSort
        ? activeRules.map((r) => r.shortLabel).join('›')
        : '排序';

    return VenireMoreMenuButton(
      key: ValueKey('ptilo_collection_sort_btn_$scopeKey'),
      tooltip: hasSort ? '排序：$sortLabel' : '排序方式',
      itemsBuilder: (ctx) => [
        for (final preset in _quickSortPresets)
          VenireMoreMenuItem(
            key: ValueKey('ptilo_collection_sort_${scopeKey}_${preset.$1}'),
            label: preset.$2,
            checked: _sameRules(activeRules, preset.$3),
            onPressed: () => _applyQuickSort(preset.$3),
          ),
        VenireMoreMenuItem(
          key: ValueKey('ptilo_collection_sort_advanced_$scopeKey'),
          icon: Icons.tune_rounded,
          label: '多条件优先级排序…',
          onPressed: () => openSheet(context),
        ),
      ],
      child: compact
          ? Container(
              height: 40,
              padding: const EdgeInsets.symmetric(horizontal: 10),
              decoration: BoxDecoration(
                color: hasSort
                    ? scheme.secondaryContainer
                    : scheme.surfaceContainerHigh,
                borderRadius: BorderRadius.circular(999),
              ),
              child: Row(
                mainAxisSize: MainAxisSize.min,
                children: [
                  Icon(
                    Icons.sort_rounded,
                    size: 17,
                    color: hasSort
                        ? scheme.onSecondaryContainer
                        : scheme.onSurfaceVariant,
                  ),
                  if (hasSort) ...[
                    const SizedBox(width: 4),
                    Text(
                      sortLabel,
                      style: Theme.of(context).textTheme.labelSmall?.copyWith(
                        color: scheme.onSecondaryContainer,
                        fontWeight: FontWeight.w700,
                      ),
                    ),
                  ],
                ],
              ),
            )
          : Container(
              height: 36,
              padding: const EdgeInsets.symmetric(horizontal: 12),
              decoration: BoxDecoration(
                color: hasSort
                    ? scheme.secondaryContainer
                    : scheme.surfaceContainerHigh,
                borderRadius: BorderRadius.circular(999),
                border: Border.all(
                  color: hasSort
                      ? scheme.secondary.withValues(alpha: 0.35)
                      : scheme.outlineVariant.withValues(alpha: 0.45),
                ),
              ),
              child: Row(
                mainAxisSize: MainAxisSize.min,
                children: [
                  Icon(
                    Icons.sort_rounded,
                    size: 16,
                    color: hasSort
                        ? scheme.onSecondaryContainer
                        : scheme.onSurfaceVariant,
                  ),
                  const SizedBox(width: 6),
                  Text(
                    sortLabel,
                    style: Theme.of(context).textTheme.labelMedium?.copyWith(
                      color: hasSort
                          ? scheme.onSecondaryContainer
                          : scheme.onSurface,
                      fontWeight: hasSort ? FontWeight.w700 : FontWeight.w600,
                    ),
                  ),
                  const SizedBox(width: 2),
                  Icon(
                    Icons.arrow_drop_down_rounded,
                    size: 18,
                    color: hasSort
                        ? scheme.onSecondaryContainer
                        : scheme.onSurfaceVariant,
                  ),
                ],
              ),
            ),
    );
  }

  @override
  Widget build(BuildContext context) {
    final scheme = Theme.of(context).colorScheme;
    final filter = controller.collectionFilterFor(scopeKey);
    final activeCount = filter.summaryChips
        .where(
          (chip) =>
              !inlineDimensions.contains(chip.$1) &&
              (!separateSort || chip.$1 != 'sort'),
        )
        .length;
    final active = activeCount > 0;
    final text = active ? '$label ($activeCount)' : label;

    final Widget filterTrigger = compact
        ? Tooltip(
            message: text,
            child: Badge(
              isLabelVisible: active,
              label: Text('$activeCount'),
              child: IconButton.filledTonal(
                key: ValueKey('ptilo_collection_filter_btn_$scopeKey'),
                style: active
                    ? IconButton.styleFrom(
                        backgroundColor: scheme.primaryContainer,
                        foregroundColor: scheme.onPrimaryContainer,
                      )
                    : null,
                onPressed: () => openSheet(context),
                icon: const GlyphIcon(AppGlyphs.sliders, size: 18),
              ),
            ),
          )
        : VenireSelectablePill(
            key: ValueKey('ptilo_collection_filter_btn_$scopeKey'),
            selected: active,
            icon: Icons.tune_rounded,
            label: text,
            selectedColor: scheme.primaryContainer,
            selectedForegroundColor: scheme.onPrimaryContainer,
            onTap: () => openSheet(context),
          );

    if (!showQuickSort) return filterTrigger;
    return Row(
      mainAxisSize: MainAxisSize.min,
      children: [
        filterTrigger,
        const SizedBox(width: 6),
        _buildQuickSortButton(context, filter),
      ],
    );
  }
}

/// 展示指定局部集合当前激活的全部筛选维度胶囊，支持单项点叉清除与一键重置。
class PtiloCollectionActiveFilterChips extends StatelessWidget {
  const PtiloCollectionActiveFilterChips({
    super.key,
    required this.controller,
    required this.scopeKey,
    this.title,
    this.totalCount,
    this.filteredCount,
    this.separateSort = false,
    this.inlineDimensions = const {},
    this.showReset = true,
    this.inlineRow = false,
    this.onChanged,
  });

  final PtiloWorkspaceController controller;
  final String scopeKey;
  final String? title;
  final int? totalCount;
  final int? filteredCount;
  final bool separateSort;
  final Set<String> inlineDimensions;
  final bool showReset;
  final bool inlineRow;
  final VoidCallback? onChanged;

  @override
  Widget build(BuildContext context) {
    final filter = controller.collectionFilterFor(scopeKey);
    final chips = filter.summaryChips
        .where(
          (chip) =>
              !inlineDimensions.contains(chip.$1) &&
              (!separateSort || chip.$1 != 'sort'),
        )
        .toList();
    if (chips.isEmpty) return const SizedBox.shrink();
    final scheme = Theme.of(context).colorScheme;

    final children = [
      if (filteredCount != null && totalCount != null)
        Container(
          padding: const EdgeInsets.symmetric(horizontal: 8, vertical: 3),
          decoration: BoxDecoration(
            color: scheme.secondaryContainer,
            borderRadius: BorderRadius.circular(999),
          ),
          child: Text(
            '$filteredCount / $totalCount',
            style: Theme.of(context).textTheme.labelSmall?.copyWith(
              color: scheme.onSecondaryContainer,
              fontWeight: FontWeight.w700,
            ),
          ),
        ),
      for (final (dimKey, label) in chips)
        VenireSelectablePill(
          key: ValueKey('ptilo_collection_chip_${scopeKey}_$dimKey'),
          selected: true,
          label: label,
          minHeight: inlineRow ? 32 : null,
          selectedColor: scheme.primaryContainer,
          selectedForegroundColor: scheme.onPrimaryContainer,
          trailing: GlyphIcon(
            AppGlyphs.close,
            size: 14,
            color: scheme.onPrimaryContainer,
          ),
          onTap: () {
            controller.updateCollectionFilter(
              scopeKey,
              (f) => f.clearDimension(dimKey),
            );
            onChanged?.call();
          },
        ),
      if (showReset)
        VenireSelectablePill(
          key: ValueKey('ptilo_collection_reset_$scopeKey'),
          selected: false,
          icon: Icons.restart_alt_rounded,
          label: t.ptilo.reset,
          minHeight: inlineRow ? 32 : null,
          onTap: () {
            if (separateSort) {
              controller.setCollectionFilter(
                scopeKey,
                PtiloUnifiedFilter(
                  sort: filter.sort,
                  sortRules: filter.sortRules,
                  formulaWeights: filter.formulaWeights,
                ),
              );
            } else {
              controller.clearCollectionFilter(scopeKey);
            }
            onChanged?.call();
          },
        ),
    ];

    if (inlineRow) {
      return Row(
        mainAxisSize: MainAxisSize.min,
        spacing: 6,
        children: children,
      );
    }
    return Wrap(
      spacing: 6,
      runSpacing: 6,
      crossAxisAlignment: WrapCrossAlignment.center,
      children: children,
    );
  }
}
