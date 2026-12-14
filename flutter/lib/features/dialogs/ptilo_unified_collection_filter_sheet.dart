import 'package:flutter/material.dart';
import 'package:ptilo_flutter/i18n/strings.g.dart';
import 'package:ptilo_flutter/shell/ptilo_site_strings.dart';
import 'package:venire_design_system/venire_design_system.dart';

import 'package:ptilo_flutter/features/dialogs/ptilo_expressive_datetime_range_dialog.dart';
import 'package:ptilo_flutter/features/dialogs/ptilo_multi_priority_sort_editor.dart';
import 'package:ptilo_flutter/features/search/ptilo_search_filter_policy.dart';
import 'package:ptilo_flutter/features/settings/ptilo_settings_l10n.dart';
import 'package:ptilo_flutter/features/settings/ptilo_settings_sections.dart';
import 'package:ptilo_flutter/features/reactions/ptilo_reaction_filter_section.dart';
import 'package:ptilo_flutter/features/settings/ptilo_settings_store.dart';
import 'package:ptilo_flutter/workspace/ptilo_unified_filter.dart';

part 'ptilo_unified_collection_filter_content.dart';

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
    sort: normalizeSearchFilterUiSort(
      store.stringValue('search.sort', 'popular_desc'),
    ),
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
  store.setValue('search.aiMode', switch (filter.aiMode) {
    'hide_ai' || 'EXCLUDE_AI' => 'EXCLUDE_AI',
    'only_ai' || 'ONLY_AI' => 'ONLY_AI',
    _ => 'ALL',
  });
  store.setValue('search.r18Mode', switch (filter.r18Mode) {
    'safe' || 'SAFE' => 'SAFE',
    'r18' || 'R18' => 'R18',
    _ => 'ALL',
  });
  store.setValue('search.hideBookmarked', filter.hideBookmarked);
  store.setValue('search.applyMutes', filter.applyMutes);
}

/// 统一搜索筛选弹窗：复用与局部集合筛选 100% 相同的核心面板组件。
Future<void> showPtiloUnifiedSearchFilterSheet(
  BuildContext context,
  PtiloSettingsStore store, {
  String query = 'オリジナル',
  bool isPremium = false,
  ValueChanged<String?>? onAutoSwitchNotice,
  VoidCallback? onApply,
}) {
  return _showUnifiedFilterModal(
    context,
    sheetKey: const ValueKey('ptilo_search_filter_sheet'),
    mode: PtiloUnifiedFilterMode.search,
    initialFilter: ptiloUnifiedFilterFromSearchStore(store),
    searchStore: store,
    searchQuery: query,
    isPremium: isPremium,
    onAutoSwitchNotice: onAutoSwitchNotice,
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
  Set<String> inlineDimensions = const {},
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
    inlineDimensions: inlineDimensions,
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
  bool isPremium = false,
  ValueChanged<String?>? onAutoSwitchNotice,
  String? title,
  String? subtitle,
  int? totalCount,
  Set<String> inlineDimensions = const {},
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
          child: LayoutBuilder(
            builder: (_, constraints) => _UnifiedFilterContent(
              mode: mode,
              initialFilter: initialFilter,
              isDesktopTwoCol: constraints.maxWidth >= 600,
              searchStore: searchStore,
              searchQuery: searchQuery,
              isPremium: isPremium,
              onAutoSwitchNotice: onAutoSwitchNotice,
              title: title,
              subtitle: subtitle,
              totalCount: totalCount,
              inlineDimensions: inlineDimensions,
              tagFacets: tagFacets,
              onApply: onApply,
            ),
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
        isPremium: isPremium,
        onAutoSwitchNotice: onAutoSwitchNotice,
        title: title,
        subtitle: subtitle,
        totalCount: totalCount,
        inlineDimensions: inlineDimensions,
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
    this.isPremium = false,
    this.onAutoSwitchNotice,
    this.title,
    this.subtitle,
    this.totalCount,
    this.inlineDimensions = const {},
    this.tagFacets = const [],
  });

  final PtiloUnifiedFilterMode mode;
  final PtiloUnifiedFilter initialFilter;
  final bool isDesktopTwoCol;
  final ValueChanged<PtiloUnifiedFilter> onApply;
  final PtiloSettingsStore? searchStore;
  final String searchQuery;
  final bool isPremium;
  final ValueChanged<String?>? onAutoSwitchNotice;
  final String? title;
  final String? subtitle;
  final int? totalCount;
  final Set<String> inlineDimensions;
  final List<({String name, String? translatedName, int count})> tagFacets;

  @override
  State<_UnifiedFilterContent> createState() => _UnifiedFilterContentState();
}

abstract class _UnifiedFilterState extends State<_UnifiedFilterContent> {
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
  String? _autoSwitchNoticeCode;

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
    if (_isSearchMode) {
      final sanitized = sanitizeSearchFilterForDateConflict(
        _filter,
        isPremium: widget.isPremium,
      );
      if (sanitized.noticeCode != null || sanitized.filter != _filter) {
        _filter = sanitized.filter;
        _autoSwitchNoticeCode = sanitized.noticeCode;
        if (widget.searchStore != null) {
          WidgetsBinding.instance.addPostFrameCallback((_) {
            if (!mounted) return;
            syncUnifiedFilterToSearchStore(widget.searchStore!, _filter);
          });
        }
      }
    }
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
    var resolved = next;
    var nextNotice = _autoSwitchNoticeCode;
    if (_isSearchMode) {
      final hasDate = hasActiveSearchDateFilter(
        timeRange: next.timeRange,
        startDate: next.startDate,
        endDate: next.endDate,
      );
      final sanitized = sanitizeSearchFilterForDateConflict(
        next,
        isPremium: widget.isPremium,
      );
      resolved = sanitized.filter;
      if (!hasDate) {
        nextNotice = null;
      } else if (sanitized.noticeCode != null) {
        nextNotice = sanitized.noticeCode;
      } else if (resolved.sort != 'date_desc') {
        nextNotice = null;
      }
    }
    setState(() {
      _filter = resolved;
      _autoSwitchNoticeCode = nextNotice;
    });
    if (_isSearchMode && widget.searchStore != null) {
      syncUnifiedFilterToSearchStore(widget.searchStore!, resolved);
    }
  }

  int _computeActiveCount() {
    if (!_isSearchMode) {
      return _filter.summaryChips
          .where((chip) => !widget.inlineDimensions.contains(chip.$1))
          .length;
    }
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
    _autoSwitchNoticeCode = null;
    if (_isSearchMode) {
      _update(
        const PtiloUnifiedFilter(
          sort: 'popular_desc',
          workType: 'illust_ugoira',
          applyMutes: true,
        ),
      );
    } else {
      var next = _filter;
      for (final (dimension, _) in _filter.summaryChips) {
        if (!widget.inlineDimensions.contains(dimension)) {
          next = next.clearDimension(dimension);
        }
      }
      _update(
        widget.inlineDimensions.isEmpty ? PtiloUnifiedFilter.empty : next,
      );
    }
  }
}

class _UnifiedFilterPillRow extends StatelessWidget {
  const _UnifiedFilterPillRow({
    required this.items,
    required this.current,
    required this.onSelect,
    this.toggleOffValue,
    this.disabledValues = const <String>{},
    this.onDisabledTap,
    this.keyPrefix,
  });

  final List<(String, String, IconData?)> items;
  final String current;
  final ValueChanged<String> onSelect;
  final String? toggleOffValue;
  final Set<String> disabledValues;
  final ValueChanged<String>? onDisabledTap;
  final String? keyPrefix;

  @override
  Widget build(BuildContext context) {
    final scheme = Theme.of(context).colorScheme;
    final tt = Theme.of(context).textTheme;
    return Row(
      children: [
        for (var i = 0; i < items.length; i++) ...[
          if (i > 0) const SizedBox(width: 6),
          Expanded(
            child: Builder(
              builder: (context) {
                final itemValue = items[i].$1;
                final isDisabled = disabledValues.contains(itemValue);
                final isSelected = !isDisabled && current == itemValue;
                final bgColor = isSelected
                    ? scheme.primaryContainer
                    : (isDisabled
                          ? scheme.surfaceContainerHigh.withValues(alpha: 0.45)
                          : scheme.surfaceContainerHigh);
                final fgColor = isDisabled
                    ? scheme.onSurfaceVariant.withValues(alpha: 0.42)
                    : (isSelected
                          ? scheme.onPrimaryContainer
                          : scheme.onSurface);
                final iconColor = isDisabled
                    ? scheme.onSurfaceVariant.withValues(alpha: 0.42)
                    : (isSelected
                          ? scheme.onPrimaryContainer
                          : scheme.onSurfaceVariant);
                return Semantics(
                  enabled: !isDisabled,
                  button: true,
                  selected: isSelected,
                  child: InkWell(
                    key: keyPrefix == null
                        ? null
                        : ValueKey('${keyPrefix}_$itemValue'),
                    borderRadius: BorderRadius.circular(12),
                    onTap: isDisabled
                        ? (onDisabledTap == null
                              ? null
                              : () => onDisabledTap!(itemValue))
                        : () {
                            final next =
                                toggleOffValue != null && current == itemValue
                                ? toggleOffValue!
                                : itemValue;
                            onSelect(next);
                          },
                    child: Container(
                      height: 36,
                      padding: const EdgeInsets.symmetric(horizontal: 6),
                      decoration: BoxDecoration(
                        color: bgColor,
                        borderRadius: BorderRadius.circular(12),
                        border: isDisabled
                            ? Border.all(
                                color: scheme.outlineVariant.withValues(
                                  alpha: 0.35,
                                ),
                              )
                            : null,
                      ),
                      alignment: Alignment.center,
                      child: Row(
                        mainAxisSize: MainAxisSize.min,
                        mainAxisAlignment: MainAxisAlignment.center,
                        children: [
                          if (items[i].$3 != null) ...[
                            VenireAutoGlyphIcon.fromIconData(
                              items[i].$3,
                              size: 15,
                              color: iconColor,
                            ),
                            const SizedBox(width: 4),
                          ],
                          Flexible(
                            child: Text(
                              items[i].$2,
                              maxLines: 1,
                              overflow: TextOverflow.ellipsis,
                              style: tt.labelMedium?.copyWith(
                                fontWeight: isSelected
                                    ? FontWeight.w800
                                    : FontWeight.w600,
                                color: fgColor,
                              ),
                            ),
                          ),
                        ],
                      ),
                    ),
                  ),
                );
              },
            ),
          ),
        ],
      ],
    );
  }
}
