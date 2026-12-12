import 'package:flutter/material.dart';
import 'package:ptilo_flutter/i18n/strings.g.dart';
import 'package:venire_design_system/venire_design_system.dart';

import 'package:ptilo_flutter/features/dialogs/ptilo_expressive_datetime_range_dialog.dart';
import 'package:ptilo_flutter/features/dialogs/ptilo_multi_priority_sort_editor.dart';
import 'package:ptilo_flutter/features/settings/ptilo_settings_l10n.dart';
import 'package:ptilo_flutter/features/settings/ptilo_settings_sections.dart';
import 'package:ptilo_flutter/features/settings/ptilo_settings_store.dart';
import 'package:ptilo_flutter/workspace/ptilo_unified_filter.dart';

/// 统一筛选面板模式：
/// - [search]：搜索筛选模式（读写 `PtiloSettingsStore` 中的 `search.*` 键，页脚展示最终检索词）；
/// - [collection]：局部集合筛选模式（直接编辑 `PtiloUnifiedFilter`，支持集合内关键词/布尔表达式检索）。
enum PtiloUnifiedFilterMode { search, collection }

/// 从搜索设置的 `PtiloSettingsStore` 构造统一的 `PtiloUnifiedFilter` 快照。
PtiloUnifiedFilter ptiloUnifiedFilterFromSearchStore(PtiloSettingsStore store) {
  final aiRaw = store.stringValue('search.aiMode', 'ALL');
  final r18Raw = store.stringValue('search.r18Mode', 'ALL');
  final minBmRaw = store.stringValue('search.minBookmarks', 'none');
  final maxBmRaw = store.stringValue('search.maxBookmarks', 'none');
  final startDate = store.stringValue('search.startDate', '').trim();
  final endDate = store.stringValue('search.endDate', '').trim();
  return PtiloUnifiedFilter(
    sort: store.stringValue('search.sort', 'popular_desc'),
    usersThreshold: store.stringValue('search.usersThreshold', 'none'),
    minBookmarks: int.tryParse(minBmRaw),
    maxBookmarks: int.tryParse(maxBmRaw),
    timeRange: store.stringValue('search.timeRange', 'all'),
    startDate: startDate.isEmpty ? null : startDate,
    endDate: endDate.isEmpty ? null : endDate,
    ratioPattern: store.stringValue('search.aspect', 'all'),
    resolutionBucket: store.stringValue('search.resolution', 'all'),
    workType: store.stringValue('search.workType', 'illust_ugoira'),
    aiMode: switch (aiRaw) {
      'EXCLUDE_AI' => 'hide_ai',
      'ONLY_AI' => 'only_ai',
      _ => 'all',
    },
    r18Mode: switch (r18Raw) {
      'SAFE' => 'safe',
      'R18' => 'r18',
      _ => 'all',
    },
    hideBookmarked: store.boolValue('search.hideBookmarked', false),
    applyMutes: store.boolValue('search.applyMutes', true),
  );
}

/// 将 `PtiloUnifiedFilter` 写回搜索设置的 `PtiloSettingsStore`。
void syncUnifiedFilterToSearchStore(
  PtiloSettingsStore store,
  PtiloUnifiedFilter filter,
) {
  store.setValue('search.sort', filter.sort);
  store.setValue('search.usersThreshold', filter.usersThreshold);
  store.setValue(
    'search.minBookmarks',
    filter.minBookmarks == null ? 'none' : '${filter.minBookmarks}',
  );
  store.setValue(
    'search.maxBookmarks',
    filter.maxBookmarks == null ? 'none' : '${filter.maxBookmarks}',
  );
  store.setValue('search.timeRange', filter.timeRange);
  store.setValue('search.startDate', filter.startDate ?? '');
  store.setValue('search.endDate', filter.endDate ?? '');
  store.setValue('search.aspect', filter.ratioPattern);
  store.setValue('search.resolution', filter.resolutionBucket);
  store.setValue('search.workType', filter.workType);
  store.setValue(
    'search.aiMode',
    switch (filter.aiMode) {
      'hide_ai' || 'EXCLUDE_AI' => 'EXCLUDE_AI',
      'only_ai' || 'ONLY_AI' => 'ONLY_AI',
      _ => 'ALL',
    },
  );
  store.setValue(
    'search.r18Mode',
    switch (filter.r18Mode) {
      'safe' || 'SAFE' => 'SAFE',
      'r18' || 'R18' => 'R18',
      _ => 'ALL',
    },
  );
  store.setValue('search.hideBookmarked', filter.hideBookmarked);
  store.setValue('search.applyMutes', filter.applyMutes);
}

/// 统一搜索筛选弹窗：复用与局部集合筛选 100% 相同的核心面板组件。
Future<void> showPtiloUnifiedSearchFilterSheet(
  BuildContext context,
  PtiloSettingsStore store, {
  String query = 'オリジナル',
  VoidCallback? onApply,
}) {
  return _showUnifiedFilterModal(
    context,
    sheetKey: const ValueKey('ptilo_search_filter_sheet'),
    mode: PtiloUnifiedFilterMode.search,
    initialFilter: ptiloUnifiedFilterFromSearchStore(store),
    searchStore: store,
    searchQuery: query,
    onApply: (_) => onApply?.call(),
  );
}

/// 统一集合筛选弹窗：与搜索筛选共用同一个核心面板与全部筛选维度
/// （关键词/表达式、排序、users入り、收藏门槛与自定义区间、投稿时间与自定义日期、
/// 画幅、清晰度、作品类别、AI/R-18、过滤已收藏、屏蔽规则）。
Future<void> showPtiloCollectionFilterSheet(
  BuildContext context, {
  required PtiloUnifiedFilter initialFilter,
  required ValueChanged<PtiloUnifiedFilter> onApply,
  String? title,
  String? subtitle,
  int? totalCount,
  List<({String name, String? translatedName, int count})> tagFacets = const [],
}) {
  return _showUnifiedFilterModal(
    context,
    sheetKey: const ValueKey('ptilo_collection_filter_sheet'),
    mode: PtiloUnifiedFilterMode.collection,
    initialFilter: initialFilter,
    title: title,
    subtitle: subtitle,
    totalCount: totalCount,
    tagFacets: tagFacets,
    onApply: onApply,
  );
}

Future<void> _showUnifiedFilterModal(
  BuildContext context, {
  required Key sheetKey,
  required PtiloUnifiedFilterMode mode,
  required PtiloUnifiedFilter initialFilter,
  required ValueChanged<PtiloUnifiedFilter> onApply,
  PtiloSettingsStore? searchStore,
  String searchQuery = '',
  String? title,
  String? subtitle,
  int? totalCount,
  List<({String name, String? translatedName, int count})> tagFacets = const [],
}) {
  final width = MediaQuery.sizeOf(context).width;
  if (width >= 640) {
    return showVenireOverlay<void>(
      context: context,
      builder: (ctx) => Dialog(
        key: sheetKey,
        backgroundColor: Theme.of(ctx).colorScheme.surfaceContainerLow,
        shape: RoundedRectangleBorder(borderRadius: BorderRadius.circular(28)),
        insetPadding: const EdgeInsets.symmetric(horizontal: 24, vertical: 24),
        child: ConstrainedBox(
          constraints: const BoxConstraints(maxWidth: 980, maxHeight: 780),
          child: _UnifiedFilterContent(
            mode: mode,
            initialFilter: initialFilter,
            isDesktopTwoCol: true,
            searchStore: searchStore,
            searchQuery: searchQuery,
            title: title,
            subtitle: subtitle,
            totalCount: totalCount,
            tagFacets: tagFacets,
            onApply: onApply,
          ),
        ),
      ),
    );
  }
  return VenireAdaptiveSheet.show<void>(
    context: context,
    sideSheetBreakpoint: 640,
    detents: const [0.82, 0.94],
    builder: (ctx, _) => ConstrainedBox(
      key: sheetKey,
      constraints: BoxConstraints(
        maxHeight: MediaQuery.sizeOf(ctx).height * 0.84,
      ),
      child: _UnifiedFilterContent(
        mode: mode,
        initialFilter: initialFilter,
        isDesktopTwoCol: false,
        searchStore: searchStore,
        searchQuery: searchQuery,
        title: title,
        subtitle: subtitle,
        totalCount: totalCount,
        tagFacets: tagFacets,
        onApply: onApply,
      ),
    ),
  );
}

class _UnifiedFilterContent extends StatefulWidget {
  const _UnifiedFilterContent({
    required this.mode,
    required this.initialFilter,
    required this.isDesktopTwoCol,
    required this.onApply,
    this.searchStore,
    this.searchQuery = '',
    this.title,
    this.subtitle,
    this.totalCount,
    this.tagFacets = const [],
  });

  final PtiloUnifiedFilterMode mode;
  final PtiloUnifiedFilter initialFilter;
  final bool isDesktopTwoCol;
  final ValueChanged<PtiloUnifiedFilter> onApply;
  final PtiloSettingsStore? searchStore;
  final String searchQuery;
  final String? title;
  final String? subtitle;
  final int? totalCount;
  final List<({String name, String? translatedName, int count})> tagFacets;

  @override
  State<_UnifiedFilterContent> createState() => _UnifiedFilterContentState();
}

class _UnifiedFilterContentState extends State<_UnifiedFilterContent> {
  static const _bookmarkPresets = {'50', '100', '300', '500', '1000'};

  late PtiloUnifiedFilter _filter = widget.initialFilter;
  late final TextEditingController _queryController = TextEditingController(
    text: widget.initialFilter.query,
  );
  late final TextEditingController _minBmController = TextEditingController(
    text: widget.initialFilter.minBookmarks?.toString() ?? '',
  );
  late final TextEditingController _maxBmController = TextEditingController(
    text: widget.initialFilter.maxBookmarks?.toString() ?? '',
  );
  late final TextEditingController _startDateController = TextEditingController(
    text: widget.initialFilter.startDate ?? '',
  );
  late final TextEditingController _endDateController = TextEditingController(
    text: widget.initialFilter.endDate ?? '',
  );

  bool _showCustomBookmarks = false;
  bool _showCustomDates = false;
  int _mobileTab = 0;

  bool get _isSearchMode => widget.mode == PtiloUnifiedFilterMode.search;

  @override
  void initState() {
    super.initState();
    _showCustomBookmarks =
        _filter.maxBookmarks != null ||
        (_filter.minBookmarks != null &&
            !_bookmarkPresets.contains('${_filter.minBookmarks}'));
    _showCustomDates =
        _filter.timeRange == 'custom' ||
        (_filter.startDate?.isNotEmpty ?? false) ||
        (_filter.endDate?.isNotEmpty ?? false);
  }

  @override
  void dispose() {
    _queryController.dispose();
    _minBmController.dispose();
    _maxBmController.dispose();
    _startDateController.dispose();
    _endDateController.dispose();
    super.dispose();
  }

  void _update(PtiloUnifiedFilter next) {
    setState(() => _filter = next);
    if (_isSearchMode && widget.searchStore != null) {
      syncUnifiedFilterToSearchStore(widget.searchStore!, next);
    }
  }

  int _computeActiveCount() {
    if (!_isSearchMode) return _filter.activeCount;
    return [
      _filter.sort != 'popular_desc',
      _filter.usersThreshold != 'none',
      (_filter.minBookmarks ?? 0) > 0 || (_filter.maxBookmarks ?? 0) > 0,
      _filter.timeRange != 'all' ||
          (_filter.startDate?.isNotEmpty ?? false) ||
          (_filter.endDate?.isNotEmpty ?? false),
      _filter.ratioPattern != 'all',
      _filter.resolutionBucket != 'all',
      _filter.workType != 'illust_ugoira' && _filter.workType != 'all',
      _filter.aiMode != 'all',
      _filter.r18Mode != 'all',
      _filter.hideBookmarked,
    ].where((v) => v).length;
  }

  Future<void> _pickDate({required bool isStart}) async {
    final now = DateTime.now();
    final raw = isStart ? _filter.startDate : _filter.endDate;
    final parsed = raw != null ? DateTime.tryParse(raw) : null;
    final picked = await showDatePicker(
      context: context,
      initialDate: parsed ?? now,
      firstDate: DateTime(2007, 9, 10),
      lastDate: now.add(const Duration(days: 1)),
    );
    if (picked == null || !mounted) return;
    final formatted =
        '${picked.year.toString().padLeft(4, '0')}-${picked.month.toString().padLeft(2, '0')}-${picked.day.toString().padLeft(2, '0')}';
    if (isStart) {
      _startDateController.text = formatted;
      _update(_filter.copyWith(timeRange: 'custom', startDate: formatted));
    } else {
      _endDateController.text = formatted;
      _update(_filter.copyWith(timeRange: 'custom', endDate: formatted));
    }
  }

  Future<void> _openExpressiveDateRange() async {
    final result = await showPtiloExpressiveDateTimeRangeDialog(
      context,
      title: ptiloL10n(context, '选择投稿时间范围', 'Select Post Time Range'),
      subtitle: ptiloL10n(
        context,
        '支持快捷区间、日历点选与键盘直输',
        'Quick presets, visual calendar, or direct input',
      ),
      includeTime: false,
      allowUnrestricted: true,
      initialUnrestricted:
          _filter.timeRange == 'all' &&
          (_filter.startDate?.isEmpty ?? true) &&
          (_filter.endDate?.isEmpty ?? true),
      initialStart: _filter.startDate == null
          ? null
          : DateTime.tryParse(_filter.startDate!),
      initialEnd: _filter.endDate == null
          ? null
          : DateTime.tryParse(_filter.endDate!),
    );
    if (result == null || !mounted) return;
    if (result.unrestricted) {
      _showCustomDates = false;
      _startDateController.clear();
      _endDateController.clear();
      _update(
        _filter.copyWith(
          timeRange: 'all',
          clearStartDate: true,
          clearEndDate: true,
        ),
      );
      return;
    }
    final s = result.startIsoDate;
    final e = result.endIsoDate;
    _showCustomDates = true;
    _startDateController.text = s ?? '';
    _endDateController.text = e ?? '';
    _update(
      _filter.copyWith(
        timeRange: 'custom',
        startDate: s,
        clearStartDate: s == null,
        endDate: e,
        clearEndDate: e == null,
      ),
    );
  }

  void _resetAll() {
    _queryController.clear();
    _minBmController.clear();
    _maxBmController.clear();
    _startDateController.clear();
    _endDateController.clear();
    _showCustomBookmarks = false;
    _showCustomDates = false;
    if (_isSearchMode) {
      _update(
        const PtiloUnifiedFilter(
          sort: 'popular_desc',
          workType: 'illust_ugoira',
          applyMutes: true,
        ),
      );
    } else {
      _update(PtiloUnifiedFilter.empty);
    }
  }

  @override
  Widget build(BuildContext context) {
    final scheme = Theme.of(context).colorScheme;
    final tt = Theme.of(context).textTheme;
    final activeCount = _computeActiveCount();

    Widget bentoCard(Widget content) => Container(
      margin: const EdgeInsets.only(bottom: 10),
      padding: const EdgeInsets.all(14),
      decoration: BoxDecoration(
        color: scheme.surfaceContainer,
        borderRadius: BorderRadius.circular(18),
      ),
      child: content,
    );

    Widget tonalPillRow(
      List<(String, String, IconData?)> items,
      String current,
      ValueChanged<String> onSelect, {
      String? toggleOffValue,
    }) {
      return Row(
        children: [
          for (var i = 0; i < items.length; i++) ...[
            if (i > 0) const SizedBox(width: 6),
            Expanded(
              child: InkWell(
                borderRadius: BorderRadius.circular(12),
                onTap: () {
                  final next =
                      toggleOffValue != null && current == items[i].$1
                          ? toggleOffValue
                          : items[i].$1;
                  onSelect(next);
                },
                child: Container(
                  height: 36,
                  padding: const EdgeInsets.symmetric(horizontal: 6),
                  decoration: BoxDecoration(
                    color: current == items[i].$1
                        ? scheme.primaryContainer
                        : scheme.surfaceContainerHigh,
                    borderRadius: BorderRadius.circular(12),
                  ),
                  alignment: Alignment.center,
                  child: Row(
                    mainAxisSize: MainAxisSize.min,
                    mainAxisAlignment: MainAxisAlignment.center,
                    children: [
                      if (items[i].$3 != null) ...[
                        VenireAutoGlyphIcon.fromIconData(items[i].$3, size: 15, color: current == items[i].$1
                              ? scheme.onPrimaryContainer
                              : scheme.onSurfaceVariant),
                        const SizedBox(width: 4),
                      ],
                      Flexible(
                        child: Text(
                          items[i].$2,
                          maxLines: 1,
                          overflow: TextOverflow.ellipsis,
                          style: tt.labelMedium?.copyWith(
                            fontWeight: current == items[i].$1
                                ? FontWeight.w800
                                : FontWeight.w600,
                            color: current == items[i].$1
                                ? scheme.onPrimaryContainer
                                : scheme.onSurface,
                          ),
                        ),
                      ),
                    ],
                  ),
                ),
              ),
            ),
          ],
        ],
      );
    }

    final minBmKey = _showCustomBookmarks
        ? 'custom'
        : (_filter.minBookmarks == null ? 'none' : '${_filter.minBookmarks}');
    final timeKey = _showCustomDates ? 'custom' : _filter.timeRange;

    final sortOptions = [
      ('popular_desc', ptiloL10n(context, '按热度', 'Popular'), null),
      ('date_desc', ptiloL10n(context, '最新', 'Newest'), null),
      ('date_asc', ptiloL10n(context, '最早', 'Oldest'), null),
      ('popular_male', ptiloL10n(context, '男性向', 'Male'), null),
      ('popular_female', ptiloL10n(context, '女性向', 'Female'), null),
      ('preview', ptiloL10n(context, '预览', 'Preview'), null),
    ];

    final activeTagLower = _filter.tag?.trim().toLowerCase();
    final leftCol = Column(
      crossAxisAlignment: CrossAxisAlignment.stretch,
      children: [
        if (!_isSearchMode && widget.tagFacets.isNotEmpty)
          bentoCard(
            Column(
              crossAxisAlignment: CrossAxisAlignment.start,
              children: [
                Row(
                  children: [
                    Expanded(
                      child: Text(
                        ptiloL10n(context, '标签筛选', 'Tags'),
                        style: tt.labelLarge?.copyWith(
                          fontWeight: FontWeight.w800,
                        ),
                      ),
                    ),
                    if (activeTagLower != null && activeTagLower.isNotEmpty)
                      TextButton(
                        style: TextButton.styleFrom(
                          visualDensity: VisualDensity.compact,
                          padding: const EdgeInsets.symmetric(horizontal: 8),
                        ),
                        onPressed: () =>
                            _update(_filter.copyWith(clearTag: true)),
                        child: Text(t.ptilo.artist_filter_all),
                      ),
                  ],
                ),
                const SizedBox(height: 8),
                Wrap(
                  spacing: 6,
                  runSpacing: 6,
                  children: [
                    VenireAnimatedPill(
                      key: const ValueKey('ptilo_collection_tag_filter_all'),
                      label: t.ptilo.artist_filter_all,
                      selected:
                          activeTagLower == null || activeTagLower.isEmpty,
                      onTap: () => _update(_filter.copyWith(clearTag: true)),
                    ),
                    for (final facet in widget.tagFacets.take(24))
                      VenireAnimatedPill(
                        key: ValueKey(
                          'ptilo_collection_tag_filter_${facet.name}',
                        ),
                        label:
                            facet.translatedName != null &&
                                facet.translatedName!.isNotEmpty
                            ? '#${facet.translatedName} (${facet.count})'
                            : '#${facet.name} (${facet.count})',
                        selected: activeTagLower == facet.name.toLowerCase(),
                        onTap: () {
                          final isSelected =
                              activeTagLower == facet.name.toLowerCase();
                          _update(
                            isSelected
                                ? _filter.copyWith(clearTag: true)
                                : _filter.copyWith(tag: facet.name),
                          );
                        },
                      ),
                  ],
                ),
              ],
            ),
          ),
        bentoCard(
          _isSearchMode
              ? Column(
                  crossAxisAlignment: CrossAxisAlignment.start,
                  children: [
                    Text(
                      ptiloL10n(context, '排序方式', 'Sort By'),
                      style: tt.labelLarge?.copyWith(
                        fontWeight: FontWeight.w800,
                      ),
                    ),
                    const SizedBox(height: 8),
                    tonalPillRow(
                      sortOptions,
                      _filter.sort,
                      (v) => _update(_filter.copyWith(sort: v)),
                    ),
                  ],
                )
              : PtiloMultiPrioritySortEditor(
                  rules: _filter.effectiveSortRules,
                  formulaWeights: _filter.formulaWeights,
                  onRulesChanged: (next) => _update(
                    _filter.copyWith(sortRules: next, sort: 'default'),
                  ),
                  onFormulaWeightsChanged: (w) =>
                      _update(_filter.copyWith(formulaWeights: w)),
                ),
        ),
        bentoCard(
          Column(
            crossAxisAlignment: CrossAxisAlignment.start,
            children: [
              Row(
                children: [
                  Expanded(
                    child: Text(
                      ptiloL10n(
                        context,
                        'users入り 热度门槛',
                        'users入り Threshold',
                      ),
                      style: tt.labelLarge?.copyWith(
                        fontWeight: FontWeight.w800,
                      ),
                    ),
                  ),
                  Text(
                    _isSearchMode
                        ? ptiloL10n(context, '非会员可用', 'Free Users OK')
                        : ptiloL10n(context, '本地即时计算', 'Instant Local'),
                    style: tt.labelSmall?.copyWith(
                      color: scheme.onSurfaceVariant,
                    ),
                  ),
                ],
              ),
              const SizedBox(height: 8),
              tonalPillRow(
                [
                  ('none', ptiloL10n(context, '不限', 'Any'), null),
                  ('1000', '1k', null),
                  ('5000', '5k', null),
                  ('10000', '10k', null),
                  ('50000', '50k', null),
                  ('100000', '100k', null),
                ],
                _filter.usersThreshold,
                (v) => _update(_filter.copyWith(usersThreshold: v)),
              ),
              Padding(
                padding: const EdgeInsets.symmetric(vertical: 10),
                child: VenireDivider(
                  height: 1,
                  color: scheme.outlineVariant.withValues(alpha: 0.4),
                ),
              ),
              Text(
                ptiloL10n(context, '收藏数区间', 'Bookmark Tier'),
                style: tt.labelLarge?.copyWith(fontWeight: FontWeight.w800),
              ),
              const SizedBox(height: 8),
              tonalPillRow(
                [
                  ('none', ptiloL10n(context, '不限', 'Any'), null),
                  ('50', '50+', null),
                  ('100', '100+', null),
                  ('300', '300+', null),
                  ('1000', '1000+', null),
                  ('custom', ptiloL10n(context, '自定义', 'Custom'), null),
                ],
                minBmKey,
                (v) {
                  if (v == 'custom') {
                    setState(() => _showCustomBookmarks = true);
                    return;
                  }
                  _showCustomBookmarks = false;
                  _maxBmController.clear();
                  if (v == 'none') {
                    _minBmController.clear();
                    _update(
                      _filter.copyWith(
                        clearMinBookmarks: true,
                        clearMaxBookmarks: true,
                      ),
                    );
                  } else {
                    _minBmController.text = v;
                    _update(
                      _filter.copyWith(
                        minBookmarks: int.tryParse(v),
                        clearMaxBookmarks: true,
                      ),
                    );
                  }
                },
              ),
              if (_showCustomBookmarks) ...[
                const SizedBox(height: 8),
                Row(
                  children: [
                    Expanded(
                      child: TextField(
                        key: const ValueKey('ptilo_filter_min_bookmarks_input'),
                        controller: _minBmController,
                        keyboardType: TextInputType.number,
                        onChanged: (raw) {
                          final v = int.tryParse(raw.trim());
                          _update(
                            v == null || v <= 0
                                ? _filter.copyWith(clearMinBookmarks: true)
                                : _filter.copyWith(minBookmarks: v),
                          );
                        },
                        decoration: InputDecoration(
                          isDense: true,
                          labelText: ptiloL10n(context, '最低收藏', 'Min'),
                        ),
                      ),
                    ),
                    const Padding(
                      padding: EdgeInsets.symmetric(horizontal: 8),
                      child: Text('~'),
                    ),
                    Expanded(
                      child: TextField(
                        key: const ValueKey('ptilo_filter_max_bookmarks_input'),
                        controller: _maxBmController,
                        keyboardType: TextInputType.number,
                        onChanged: (raw) {
                          final v = int.tryParse(raw.trim());
                          _update(
                            v == null || v <= 0
                                ? _filter.copyWith(clearMaxBookmarks: true)
                                : _filter.copyWith(maxBookmarks: v),
                          );
                        },
                        decoration: InputDecoration(
                          isDense: true,
                          labelText: ptiloL10n(context, '最高收藏', 'Max'),
                        ),
                      ),
                    ),
                  ],
                ),
              ],
            ],
          ),
        ),
        bentoCard(
          Column(
            crossAxisAlignment: CrossAxisAlignment.start,
            children: [
              Row(
                children: [
                  Expanded(
                    child: Text(
                      ptiloL10n(context, '投稿时间', 'Post Time'),
                      style: tt.labelLarge?.copyWith(
                        fontWeight: FontWeight.w800,
                      ),
                    ),
                  ),
                  TextButton.icon(
                    key: const ValueKey('ptilo_filter_visual_range_btn'),
                    style: TextButton.styleFrom(
                      visualDensity: VisualDensity.compact,
                      padding: const EdgeInsets.symmetric(horizontal: 8),
                    ),
                    onPressed: _openExpressiveDateRange,
                    icon: const GlyphIcon(AppGlyphs.calendar, size: 15),
                    label: Text(ptiloL10n(context, '可视化选择', 'Visual Picker')),
                  ),
                ],
              ),
              const SizedBox(height: 6),
              tonalPillRow(
                [
                  ('all', ptiloL10n(context, '不限', 'Any'), null),
                  ('24h', '24h', null),
                  ('7d', ptiloL10n(context, '1周', '1W'), null),
                  ('1m', ptiloL10n(context, '1月', '1M'), null),
                  ('1y', ptiloL10n(context, '1年', '1Y'), null),
                  ('custom', ptiloL10n(context, '指定', 'Range'), null),
                ],
                timeKey,
                (v) {
                  if (v == 'custom') {
                    setState(() => _showCustomDates = true);
                    _update(_filter.copyWith(timeRange: 'custom'));
                    return;
                  }
                  _showCustomDates = false;
                  _startDateController.clear();
                  _endDateController.clear();
                  _update(
                    _filter.copyWith(
                      timeRange: v,
                      clearStartDate: true,
                      clearEndDate: true,
                    ),
                  );
                },
              ),
              if (_showCustomDates) ...[
                const SizedBox(height: 8),
                Row(
                  children: [
                    Expanded(
                      child: TextField(
                        key: const ValueKey('ptilo_filter_start_date_input'),
                        controller: _startDateController,
                        onChanged: (raw) {
                          final trimmed = raw.trim();
                          _update(
                            trimmed.isEmpty
                                ? _filter.copyWith(clearStartDate: true)
                                : _filter.copyWith(
                                    timeRange: 'custom',
                                    startDate: trimmed,
                                  ),
                          );
                        },
                        decoration: InputDecoration(
                          isDense: true,
                          labelText: ptiloL10n(context, '开始日期', 'Start'),
                          hintText: 'YYYY-MM-DD',
                          suffixIcon: IconButton(
                            icon: const GlyphIcon(AppGlyphs.calendar, size: 16),
                            onPressed: () => _pickDate(isStart: true),
                          ),
                        ),
                      ),
                    ),
                    const Padding(
                      padding: EdgeInsets.symmetric(horizontal: 6),
                      child: Text('~'),
                    ),
                    Expanded(
                      child: TextField(
                        key: const ValueKey('ptilo_filter_end_date_input'),
                        controller: _endDateController,
                        onChanged: (raw) {
                          final trimmed = raw.trim();
                          _update(
                            trimmed.isEmpty
                                ? _filter.copyWith(clearEndDate: true)
                                : _filter.copyWith(
                                    timeRange: 'custom',
                                    endDate: trimmed,
                                  ),
                          );
                        },
                        decoration: InputDecoration(
                          isDense: true,
                          labelText: ptiloL10n(context, '结束日期', 'End'),
                          hintText: 'YYYY-MM-DD',
                          suffixIcon: IconButton(
                            icon: const GlyphIcon(AppGlyphs.calendar, size: 16),
                            onPressed: () => _pickDate(isStart: false),
                          ),
                        ),
                      ),
                    ),
                  ],
                ),
              ],
            ],
          ),
        ),
      ],
    );

    final rightCol = Column(
      crossAxisAlignment: CrossAxisAlignment.stretch,
      children: [
        bentoCard(
          Column(
            crossAxisAlignment: CrossAxisAlignment.start,
            children: [
              Text(
                ptiloL10n(context, '画幅与清晰度', 'Ratio & Resolution'),
                style: tt.labelLarge?.copyWith(fontWeight: FontWeight.w800),
              ),
              const SizedBox(height: 8),
              tonalPillRow(
                [
                  (
                    'landscape',
                    ptiloL10n(context, '横图', 'Wide'),
                    Icons.crop_landscape_rounded,
                  ),
                  (
                    'portrait',
                    ptiloL10n(context, '竖图', 'Tall'),
                    Icons.crop_portrait_rounded,
                  ),
                  (
                    'square',
                    ptiloL10n(context, '方形', 'Square'),
                    Icons.crop_square_rounded,
                  ),
                ],
                _filter.ratioPattern,
                (v) => _update(_filter.copyWith(ratioPattern: v)),
                toggleOffValue: 'all',
              ),
              const SizedBox(height: 8),
              tonalPillRow(
                const [
                  ('gt3000', '≥ 3000px', null),
                  ('1k_3k', '1k~3k', null),
                  ('le999', '≤ 999px', null),
                ],
                _filter.resolutionBucket,
                (v) => _update(_filter.copyWith(resolutionBucket: v)),
                toggleOffValue: 'all',
              ),
            ],
          ),
        ),
        bentoCard(
          Column(
            crossAxisAlignment: CrossAxisAlignment.start,
            children: [
              Text(
                ptiloL10n(context, '作品类别', 'Artwork Type'),
                style: tt.labelLarge?.copyWith(fontWeight: FontWeight.w800),
              ),
              const SizedBox(height: 8),
              tonalPillRow(
                [
                  if (!_isSearchMode)
                    ('all', ptiloL10n(context, '全部', 'All'), null),
                  (
                    'illust_ugoira',
                    ptiloL10n(context, '插画+动图', 'Illust+Gif'),
                    null,
                  ),
                  ('illust', ptiloL10n(context, '插画', 'Illust'), null),
                  ('ugoira', ptiloL10n(context, '动图', 'Ugoira'), null),
                  ('manga', ptiloL10n(context, '漫画', 'Manga'), null),
                  if (!_isSearchMode)
                    ('novel', ptiloL10n(context, '小说', 'Novel'), null),
                ],
                _filter.workType,
                (v) => _update(_filter.copyWith(workType: v)),
              ),
              Padding(
                padding: const EdgeInsets.symmetric(vertical: 10),
                child: VenireDivider(
                  height: 1,
                  color: scheme.outlineVariant.withValues(alpha: 0.4),
                ),
              ),
              Text(
                ptiloL10n(context, '内容分级与 AI', 'Rating & AI'),
                style: tt.labelLarge?.copyWith(fontWeight: FontWeight.w800),
              ),
              const SizedBox(height: 8),
              Row(
                children: [
                  for (final entry in [
                    (
                      'hide_ai',
                      ptiloL10n(context, '屏蔽 AI', 'Hide AI'),
                      true,
                      _filter.aiMode == 'hide_ai',
                    ),
                    (
                      'only_ai',
                      ptiloL10n(context, '仅看 AI', 'AI Only'),
                      true,
                      _filter.aiMode == 'only_ai',
                    ),
                    (
                      'safe',
                      ptiloL10n(context, '全年龄', 'Safe'),
                      false,
                      _filter.r18Mode == 'safe',
                    ),
                    (
                      'r18',
                      ptiloL10n(context, '仅 R-18', 'R-18'),
                      false,
                      _filter.r18Mode == 'r18',
                    ),
                  ]) ...[
                    if (entry.$1 != 'hide_ai') const SizedBox(width: 6),
                    Expanded(
                      child: InkWell(
                        borderRadius: BorderRadius.circular(12),
                        onTap: () {
                          if (entry.$3) {
                            _update(
                              _filter.copyWith(
                                aiMode: entry.$4 ? 'all' : entry.$1,
                              ),
                            );
                          } else {
                            _update(
                              _filter.copyWith(
                                r18Mode: entry.$4 ? 'all' : entry.$1,
                              ),
                            );
                          }
                        },
                        child: Container(
                          height: 36,
                          decoration: BoxDecoration(
                            color: entry.$4
                                ? scheme.primaryContainer
                                : scheme.surfaceContainerHigh,
                            borderRadius: BorderRadius.circular(12),
                          ),
                          alignment: Alignment.center,
                          child: Text(
                            entry.$2,
                            maxLines: 1,
                            overflow: TextOverflow.ellipsis,
                            style: tt.labelMedium?.copyWith(
                              fontWeight: entry.$4
                                  ? FontWeight.w800
                                  : FontWeight.w600,
                              color: entry.$4
                                  ? scheme.onPrimaryContainer
                                  : scheme.onSurface,
                            ),
                          ),
                        ),
                      ),
                    ),
                  ],
                ],
              ),
            ],
          ),
        ),
        bentoCard(
          Column(
            children: [
              Row(
                children: [
                  Expanded(
                    child: Column(
                      crossAxisAlignment: CrossAxisAlignment.start,
                      children: [
                        Text(
                          ptiloL10n(context, '过滤已收藏作品', 'Hide Bookmarked'),
                          style: tt.titleSmall?.copyWith(
                            fontWeight: FontWeight.w700,
                          ),
                        ),
                        Text(
                          ptiloL10n(
                            context,
                            '隐藏已加入收藏夹的作品',
                            'Hide works already in bookmarks',
                          ),
                          style: tt.bodySmall?.copyWith(
                            color: scheme.onSurfaceVariant,
                          ),
                        ),
                      ],
                    ),
                  ),
                  VenireSwitch(
                    value: _filter.hideBookmarked,
                    onChanged: (v) =>
                        _update(_filter.copyWith(hideBookmarked: v)),
                  ),
                ],
              ),
              Padding(
                padding: const EdgeInsets.symmetric(vertical: 8),
                child: VenireDivider(
                  height: 1,
                  color: scheme.outlineVariant.withValues(alpha: 0.4),
                ),
              ),
              Row(
                children: [
                  Expanded(
                    child: Column(
                      crossAxisAlignment: CrossAxisAlignment.start,
                      children: [
                        Text(
                          _isSearchMode
                              ? ptiloL10n(
                                  context,
                                  '屏蔽疑似违规作品',
                                  'Filter by Mute Rules',
                                )
                              : ptiloL10n(
                                  context,
                                  '应用屏蔽规则',
                                  'Filter by Mute Rules',
                                ),
                          style: tt.titleSmall?.copyWith(
                            fontWeight: FontWeight.w700,
                          ),
                        ),
                        Text(
                          _isSearchMode
                              ? ptiloL10n(
                                  context,
                                  '由服务端剔除可能妨碍搜索的作品',
                                  'Exclude works matching mute rules',
                                )
                              : ptiloL10n(
                                  context,
                                  '按已屏蔽标签、画师与作品过滤当前集合',
                                  'Exclude muted tags, artists & works',
                                ),
                          style: tt.bodySmall?.copyWith(
                            color: scheme.onSurfaceVariant,
                          ),
                        ),
                      ],
                    ),
                  ),
                  VenireSwitch(
                    value: _filter.applyMutes,
                    onChanged: (v) => _update(_filter.copyWith(applyMutes: v)),
                  ),
                ],
              ),
            ],
          ),
        ),
      ],
    );

    final querySuffix = _filter.usersThreshold == 'none'
        ? ''
        : ' ${_filter.usersThreshold}users入り';

    return VenireExpressiveThemeBridge(
      child: Padding(
        padding: const EdgeInsets.fromLTRB(20, 16, 20, 16),
        child: Column(
          mainAxisSize: MainAxisSize.min,
          crossAxisAlignment: CrossAxisAlignment.start,
          children: [
            Row(
              children: [
                Expanded(
                  child: Wrap(
                    spacing: 8,
                    crossAxisAlignment: WrapCrossAlignment.center,
                    children: [
                      Text(
                        widget.title ??
                            (_isSearchMode
                                ? ptiloL10n(context, '搜索筛选', 'Search Filters')
                                : ptiloL10n(
                                    context,
                                    '集合筛选',
                                    'Collection Filters',
                                  )),
                        style: tt.titleLarge?.copyWith(
                          fontWeight: FontWeight.w800,
                        ),
                      ),
                      Container(
                        padding: const EdgeInsets.symmetric(
                          horizontal: 10,
                          vertical: 3,
                        ),
                        decoration: BoxDecoration(
                          color: activeCount > 0
                              ? scheme.primaryContainer
                              : scheme.surfaceContainerHigh,
                          borderRadius: BorderRadius.circular(999),
                        ),
                        child: Text(
                          activeCount > 0
                              ? t.ptilo.activefiltercount_filters_on(
                                  ph1: activeCount,
                                )
                              : ptiloL10n(context, '未启用筛选', 'No Filters'),
                          style: tt.labelSmall?.copyWith(
                            fontWeight: FontWeight.w700,
                          ),
                        ),
                      ),
                      if (widget.totalCount != null)
                        Text(
                          '共 ${widget.totalCount} 项',
                          style: tt.labelSmall?.copyWith(
                            color: scheme.onSurfaceVariant,
                          ),
                        ),
                    ],
                  ),
                ),
                if (widget.isDesktopTwoCol)
                  IconButton.filledTonal(
                    onPressed: () => Navigator.of(context).pop(),
                    icon: const GlyphIcon(AppGlyphs.close, size: 18),
                  ),
              ],
            ),
            if (widget.subtitle != null && widget.subtitle!.isNotEmpty) ...[
              const SizedBox(height: 2),
              Text(
                widget.subtitle!,
                style: tt.bodySmall?.copyWith(color: scheme.onSurfaceVariant),
              ),
            ],
            if (!_isSearchMode) ...[
              const SizedBox(height: 10),
              TextField(
                key: const ValueKey('ptilo_collection_filter_query_input'),
                controller: _queryController,
                onChanged: (v) => _update(_filter.copyWith(query: v)),
                decoration: InputDecoration(
                  isDense: true,
                  hintText: ptiloL10n(
                    context,
                    '集合内检索（支持标签、标题、排除 -tag、OR 组合）',
                    'Filter in collection (tag, title, -exclude, OR)',
                  ),
                  prefixIcon: const GlyphIcon(AppGlyphs.search, size: 18),
                  suffixIcon: _queryController.text.isEmpty
                      ? null
                      : IconButton(
                          icon: const GlyphIcon(AppGlyphs.close, size: 16),
                          onPressed: () {
                            _queryController.clear();
                            _update(_filter.copyWith(query: ''));
                          },
                        ),
                ),
              ),
            ],
            if (!widget.isDesktopTwoCol) ...[
              const SizedBox(height: 10),
              PtiloConnectedPillGroup<int>(
                keyPrefix: _isSearchMode ? 'sf_mobile_tab' : 'cf_mobile_tab',
                selectedValue: _mobileTab,
                onSelected: (v) => setState(() => _mobileTab = v),
                options: [
                  (
                    value: 0,
                    label: ptiloL10n(context, '热度与时间', 'Popularity & Time'),
                    icon: null,
                  ),
                  (
                    value: 1,
                    label: ptiloL10n(context, '画质与净化', 'Quality & Filter'),
                    icon: null,
                  ),
                ],
              ),
            ],
            const SizedBox(height: 12),
            Flexible(
              child: SingleChildScrollView(
                child: widget.isDesktopTwoCol
                    ? Row(
                        crossAxisAlignment: CrossAxisAlignment.start,
                        children: [
                          Expanded(child: leftCol),
                          const SizedBox(width: 14),
                          Expanded(child: rightCol),
                        ],
                      )
                    : (_mobileTab == 0 ? leftCol : rightCol),
              ),
            ),
            const SizedBox(height: 10),
            Row(
              children: [
                if (_isSearchMode)
                  Expanded(
                    child: Container(
                      padding: const EdgeInsets.symmetric(
                        horizontal: 14,
                        vertical: 10,
                      ),
                      decoration: BoxDecoration(
                        color: scheme.surfaceContainerHigh,
                        borderRadius: BorderRadius.circular(999),
                      ),
                      child: Text(
                        '${ptiloL10n(context, '最终检索词', 'Final Query')} · ${widget.searchQuery}$querySuffix',
                        maxLines: 1,
                        overflow: TextOverflow.ellipsis,
                        style: tt.labelMedium?.copyWith(
                          color: scheme.onSurface,
                          fontWeight: FontWeight.w600,
                        ),
                      ),
                    ),
                  )
                else ...[
                  TextButton(
                    key: const ValueKey('ptilo_collection_filter_reset_btn'),
                    onPressed: activeCount == 0 ? null : _resetAll,
                    child: Text(t.ptilo.reset),
                  ),
                  const Spacer(),
                ],
                if (_isSearchMode) const SizedBox(width: 10),
                OutlinedButton(
                  onPressed: () => Navigator.of(context).pop(),
                  child: Text(t.ptilo.close),
                ),
                const SizedBox(width: 8),
                FilledButton(
                  key: _isSearchMode
                      ? const ValueKey('ptilo_search_filter_apply_btn')
                      : const ValueKey('ptilo_collection_filter_apply_btn'),
                  onPressed: () {
                    Navigator.of(context).pop();
                    widget.onApply(_filter);
                  },
                  child: Text(
                    _isSearchMode
                        ? ptiloL10n(context, '应用并搜索', 'Apply & Search')
                        : ptiloL10n(context, '应用筛选', 'Apply Filters'),
                  ),
                ),
              ],
            ),
          ],
        ),
      ),
    );
  }
}
