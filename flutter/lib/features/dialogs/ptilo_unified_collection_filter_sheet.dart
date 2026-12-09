import 'package:flutter/material.dart';
import 'package:ptilo_flutter/i18n/strings.g.dart';
import 'package:venire_design_system/venire_design_system.dart';

import 'package:ptilo_flutter/features/settings/ptilo_settings_l10n.dart';
import 'package:ptilo_flutter/features/settings/ptilo_settings_sections.dart';
import 'package:ptilo_flutter/workspace/ptilo_unified_filter.dart';

/// 统一集合筛选弹窗：与搜索筛选 (`showPtiloSearchFilterSheet`) 共享 100% 相同的布局与全部筛选维度
/// （关键词/表达式、排序、users入り、收藏门槛、投稿时间、画幅、清晰度、作品类别、AI/R-18、过滤已收藏、屏蔽规则）。
Future<void> showPtiloCollectionFilterSheet(
  BuildContext context, {
  required PtiloUnifiedFilter initialFilter,
  required ValueChanged<PtiloUnifiedFilter> onApply,
  String? title,
  String? subtitle,
  int? totalCount,
}) {
  final width = MediaQuery.sizeOf(context).width;
  if (width >= 640) {
    return showVenireOverlay<void>(
      context: context,
      builder: (ctx) => Dialog(
        key: const ValueKey('ptilo_collection_filter_sheet'),
        backgroundColor: Theme.of(ctx).colorScheme.surfaceContainerLow,
        shape: RoundedRectangleBorder(borderRadius: BorderRadius.circular(28)),
        insetPadding: const EdgeInsets.symmetric(horizontal: 24, vertical: 24),
        child: ConstrainedBox(
          constraints: const BoxConstraints(maxWidth: 980, maxHeight: 760),
          child: _UnifiedCollectionFilterContent(
            initialFilter: initialFilter,
            isDesktopTwoCol: true,
            title: title,
            subtitle: subtitle,
            totalCount: totalCount,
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
      key: const ValueKey('ptilo_collection_filter_sheet'),
      constraints: BoxConstraints(
        maxHeight: MediaQuery.sizeOf(ctx).height * 0.84,
      ),
      child: _UnifiedCollectionFilterContent(
        initialFilter: initialFilter,
        isDesktopTwoCol: false,
        title: title,
        subtitle: subtitle,
        totalCount: totalCount,
        onApply: onApply,
      ),
    ),
  );
}

class _UnifiedCollectionFilterContent extends StatefulWidget {
  const _UnifiedCollectionFilterContent({
    required this.initialFilter,
    required this.isDesktopTwoCol,
    required this.onApply,
    this.title,
    this.subtitle,
    this.totalCount,
  });

  final PtiloUnifiedFilter initialFilter;
  final bool isDesktopTwoCol;
  final ValueChanged<PtiloUnifiedFilter> onApply;
  final String? title;
  final String? subtitle;
  final int? totalCount;

  @override
  State<_UnifiedCollectionFilterContent> createState() =>
      _UnifiedCollectionFilterContentState();
}

class _UnifiedCollectionFilterContentState
    extends State<_UnifiedCollectionFilterContent> {
  late PtiloUnifiedFilter _filter = widget.initialFilter;
  late final TextEditingController _queryController = TextEditingController(
    text: widget.initialFilter.query,
  );
  int _mobileTab = 0;

  @override
  void dispose() {
    _queryController.dispose();
    super.dispose();
  }

  void _update(PtiloUnifiedFilter next) {
    setState(() => _filter = next);
  }

  @override
  Widget build(BuildContext context) {
    final scheme = Theme.of(context).colorScheme;
    final tt = Theme.of(context).textTheme;
    final activeCount = _filter.activeCount;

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
                        Icon(
                          items[i].$3,
                          size: 15,
                          color: current == items[i].$1
                              ? scheme.onPrimaryContainer
                              : scheme.onSurfaceVariant,
                        ),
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

    final minBmKey = _filter.minBookmarks == null
        ? 'none'
        : '${_filter.minBookmarks}';

    final leftCol = Column(
      crossAxisAlignment: CrossAxisAlignment.stretch,
      children: [
        bentoCard(
          Column(
            crossAxisAlignment: CrossAxisAlignment.start,
            children: [
              Text(
                ptiloL10n(context, '排序方式', 'Sort By'),
                style: tt.labelLarge?.copyWith(fontWeight: FontWeight.w800),
              ),
              const SizedBox(height: 8),
              tonalPillRow(
                [
                  ('default', ptiloL10n(context, '默认', 'Default'), null),
                  ('popular_desc', ptiloL10n(context, '按热度', 'Popular'), null),
                  ('date_desc', ptiloL10n(context, '最新', 'Newest'), null),
                  ('date_asc', ptiloL10n(context, '最早', 'Oldest'), null),
                  ('views_desc', ptiloL10n(context, '浏览', 'Views'), null),
                  ('bookmark_rate_desc', ptiloL10n(context, '收藏率', 'Rate'), null),
                ],
                _filter.sort,
                (v) => _update(_filter.copyWith(sort: v)),
              ),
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
                    ptiloL10n(context, '本地即时计算', 'Instant Local'),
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
                child: Divider(
                  height: 1,
                  color: scheme.outlineVariant.withValues(alpha: 0.4),
                ),
              ),
              Text(
                ptiloL10n(context, '收藏数门槛', 'Bookmark Tier'),
                style: tt.labelLarge?.copyWith(fontWeight: FontWeight.w800),
              ),
              const SizedBox(height: 8),
              tonalPillRow(
                [
                  ('none', ptiloL10n(context, '不限', 'Any'), null),
                  ('50', '50+', null),
                  ('100', '100+', null),
                  ('300', '300+', null),
                  ('500', '500+', null),
                  ('1000', '1000+', null),
                ],
                minBmKey,
                (v) => _update(
                  v == 'none'
                      ? _filter.copyWith(clearMinBookmarks: true)
                      : _filter.copyWith(minBookmarks: int.tryParse(v)),
                ),
              ),
            ],
          ),
        ),
        bentoCard(
          Column(
            crossAxisAlignment: CrossAxisAlignment.start,
            children: [
              Text(
                ptiloL10n(context, '投稿时间', 'Post Time'),
                style: tt.labelLarge?.copyWith(fontWeight: FontWeight.w800),
              ),
              const SizedBox(height: 8),
              tonalPillRow(
                [
                  ('all', ptiloL10n(context, '不限', 'Any'), null),
                  ('24h', '24h', null),
                  ('7d', ptiloL10n(context, '1周', '1W'), null),
                  ('1m', ptiloL10n(context, '1月', '1M'), null),
                  ('6m', ptiloL10n(context, '半年', '6M'), null),
                  ('1y', ptiloL10n(context, '1年', '1Y'), null),
                ],
                _filter.timeRange,
                (v) => _update(
                  _filter.copyWith(
                    timeRange: v,
                    clearStartDate: true,
                    clearEndDate: true,
                  ),
                ),
              ),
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
                  ('all', ptiloL10n(context, '全部', 'All'), null),
                  (
                    'illust_ugoira',
                    ptiloL10n(context, '插画+动图', 'Illust+Gif'),
                    null,
                  ),
                  ('illust', ptiloL10n(context, '插画', 'Illust'), null),
                  ('ugoira', ptiloL10n(context, '动图', 'Ugoira'), null),
                  ('manga', ptiloL10n(context, '漫画', 'Manga'), null),
                ],
                _filter.workType,
                (v) => _update(_filter.copyWith(workType: v)),
              ),
              Padding(
                padding: const EdgeInsets.symmetric(vertical: 10),
                child: Divider(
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
                child: Divider(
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
                          ptiloL10n(context, '应用屏蔽规则', 'Filter by Mute Rules'),
                          style: tt.titleSmall?.copyWith(
                            fontWeight: FontWeight.w700,
                          ),
                        ),
                        Text(
                          ptiloL10n(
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
                            ptiloL10n(context, '集合筛选', 'Collection Filters'),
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
                    icon: const Icon(Icons.close_rounded, size: 18),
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
                prefixIcon: const Icon(Icons.search_rounded, size: 18),
                suffixIcon: _queryController.text.isEmpty
                    ? null
                    : IconButton(
                        icon: const Icon(Icons.close_rounded, size: 16),
                        onPressed: () {
                          _queryController.clear();
                          _update(_filter.copyWith(query: ''));
                        },
                      ),
                border: OutlineInputBorder(
                  borderRadius: BorderRadius.circular(14),
                ),
              ),
            ),
            if (!widget.isDesktopTwoCol) ...[
              const SizedBox(height: 10),
              PtiloConnectedPillGroup<int>(
                keyPrefix: 'cf_mobile_tab',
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
                TextButton(
                  key: const ValueKey('ptilo_collection_filter_reset_btn'),
                  onPressed: activeCount == 0
                      ? null
                      : () {
                          _queryController.clear();
                          _update(PtiloUnifiedFilter.empty);
                        },
                  child: Text(t.ptilo.reset),
                ),
                const Spacer(),
                OutlinedButton(
                  onPressed: () => Navigator.of(context).pop(),
                  child: Text(t.ptilo.close),
                ),
                const SizedBox(width: 8),
                FilledButton(
                  key: const ValueKey('ptilo_collection_filter_apply_btn'),
                  onPressed: () {
                    Navigator.of(context).pop();
                    widget.onApply(_filter);
                  },
                  child: Text(ptiloL10n(context, '应用筛选', 'Apply Filters')),
                ),
              ],
            ),
          ],
        ),
      ),
    );
  }
}
