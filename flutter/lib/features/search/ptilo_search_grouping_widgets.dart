import 'package:flutter/material.dart';
import 'package:venire_design_system/venire_design_system.dart';

import 'package:ptilo_flutter/features/detail/ptilo_tag_category_badges.dart';
import 'package:ptilo_flutter/features/detail/translation/ptilo_detail_translation_scope.dart';
import 'package:ptilo_flutter/features/search/ptilo_search_translation_scope.dart';
import 'package:ptilo_flutter/i18n/strings.g.dart';

/// 搜索词条按词典分类归组的结果项（`token == null` 表示未分类）。
@immutable
final class PtiloSearchCategoryGroup<T> {
  const PtiloSearchCategoryGroup({required this.token, required this.items});

  final String? token;
  final List<T> items;
}

/// 搜索词条按时间线分桶的结果项。
@immutable
final class PtiloSearchTimelineBucket<T> {
  const PtiloSearchTimelineBucket({
    required this.key,
    required this.label,
    required this.items,
  });

  final String key;
  final String label;
  final List<T> items;
}

/// 按详情页同一套词典分类顺序（[ptiloTagCategoryDisplayOrder]）归组搜索条目。
List<PtiloSearchCategoryGroup<T>> ptiloGroupSearchItemsByCategory<T>(
  BuildContext context,
  List<T> items,
  String Function(T item) termOf,
) {
  final buckets = <String?, List<T>>{};
  for (final item in items) {
    final clean = ptiloSearchCleanTerm(termOf(item));
    final tokens = clean.isEmpty
        ? const <String>[]
        : PtiloDetailTranslationScope.categoryTokens(context, clean);
    final primary = tokens.isEmpty ? null : ptiloSortTagCategories(tokens).first;
    buckets.putIfAbsent(primary, () => <T>[]).add(item);
  }
  final orderedKeys = <String?>[
    for (final k in ptiloTagCategoryDisplayOrder)
      if (buckets.containsKey(k)) k,
    for (final k in buckets.keys)
      if (k != null && !ptiloTagCategoryDisplayOrder.contains(k)) k,
    if (buckets.containsKey(null)) null,
  ];
  return [
    for (final k in orderedKeys)
      PtiloSearchCategoryGroup<T>(
        token: k,
        items: List<T>.unmodifiable(buckets[k]!),
      ),
  ];
}

/// 判断分组结果中是否至少存在一个带词典分类的条目。
bool ptiloHasCategorizedSearchGroups<T>(
  List<PtiloSearchCategoryGroup<T>> groups,
) => groups.any((g) => g.token != null);

/// 按时间倒序将搜索历史或预设分桶：`今天` / `昨天` / `近 7 天` / `本月` / `更早` / `未记录时间`。
List<PtiloSearchTimelineBucket<T>> ptiloGroupSearchItemsByTimeline<T>(
  List<T> items,
  int Function(T item) timestampOf, {
  DateTime? now,
}) {
  if (items.isEmpty) return const [];
  final ref = (now ?? DateTime.now()).toLocal();
  final todayStart = DateTime(ref.year, ref.month, ref.day);
  final yesterdayStart = todayStart.subtract(const Duration(days: 1));
  final last7DaysStart = todayStart.subtract(const Duration(days: 6));
  final monthStart = DateTime(ref.year, ref.month, 1);

  final indexed = <({int index, int ts, T item})>[
    for (var i = 0; i < items.length; i++)
      (index: i, ts: timestampOf(items[i]), item: items[i]),
  ];

  // 有时间戳的按时间倒序，同时间戳或未记录时间的保持原顺序。
  indexed.sort((a, b) {
    if (a.ts <= 0 && b.ts <= 0) return a.index.compareTo(b.index);
    if (a.ts <= 0) return 1;
    if (b.ts <= 0) return -1;
    final cmp = b.ts.compareTo(a.ts);
    return cmp != 0 ? cmp : a.index.compareTo(b.index);
  });

  const bucketMeta = <(String, String)>[
    ('today', '今天'),
    ('yesterday', '昨天'),
    ('last_7_days', '近 7 天'),
    ('this_month', '本月'),
    ('earlier', '更早'),
    ('unknown', '未记录时间'),
  ];
  final map = <String, List<T>>{};

  for (final entry in indexed) {
    final String bucketKey;
    if (entry.ts <= 0) {
      bucketKey = 'unknown';
    } else {
      final dt = DateTime.fromMillisecondsSinceEpoch(entry.ts).toLocal();
      if (!dt.isBefore(todayStart)) {
        bucketKey = 'today';
      } else if (!dt.isBefore(yesterdayStart)) {
        bucketKey = 'yesterday';
      } else if (!dt.isBefore(last7DaysStart)) {
        bucketKey = 'last_7_days';
      } else if (!dt.isBefore(monthStart)) {
        bucketKey = 'this_month';
      } else {
        bucketKey = 'earlier';
      }
    }
    map.putIfAbsent(bucketKey, () => <T>[]).add(entry.item);
  }

  return [
    for (final (key, label) in bucketMeta)
      if (map.containsKey(key))
        PtiloSearchTimelineBucket<T>(
          key: key,
          label: label,
          items: List<T>.unmodifiable(map[key]!),
        ),
  ];
}

/// 格式化搜索时间线上的紧凑时间标签（如 `19:35`、`昨天 14:20`、`12/10`）。
String ptiloFormatSearchTimelineTime(int timestampMs, {DateTime? now}) {
  if (timestampMs <= 0) return '';
  final ref = (now ?? DateTime.now()).toLocal();
  final dt = DateTime.fromMillisecondsSinceEpoch(timestampMs).toLocal();
  final todayStart = DateTime(ref.year, ref.month, ref.day);
  final yesterdayStart = todayStart.subtract(const Duration(days: 1));
  final hh = dt.hour.toString().padLeft(2, '0');
  final mm = dt.minute.toString().padLeft(2, '0');
  if (!dt.isBefore(todayStart)) return '$hh:$mm';
  if (!dt.isBefore(yesterdayStart)) return '昨天 $hh:$mm';
  final mo = dt.month.toString().padLeft(2, '0');
  final dd = dt.day.toString().padLeft(2, '0');
  if (dt.year == ref.year) return '$mo/$dd $hh:$mm';
  return '${dt.year}/$mo/$dd';
}

/// 紧凑头部切换胶囊（用于分类 / 时间线 / 仅当前站开关，视觉与详情页分类按钮一致）。
class PtiloSearchHeaderTogglePill extends StatelessWidget {
  const PtiloSearchHeaderTogglePill({
    super.key,
    required this.icon,
    required this.label,
    required this.active,
    required this.onTap,
    this.tooltip,
  });

  final IconData icon;
  final String label;
  final bool active;
  final VoidCallback onTap;
  final String? tooltip;

  @override
  Widget build(BuildContext context) {
    final scheme = Theme.of(context).colorScheme;
    final bg = active ? scheme.secondaryContainer : scheme.surfaceContainerHigh;
    final fg = active ? scheme.onSecondaryContainer : scheme.onSurfaceVariant;
    final pill = Material(
      color: bg,
      shape: const StadiumBorder(),
      clipBehavior: Clip.antiAlias,
      child: InkWell(
        onTap: onTap,
        child: Padding(
          padding: const EdgeInsets.symmetric(horizontal: 9, vertical: 4),
          child: Row(
            mainAxisSize: MainAxisSize.min,
            children: [
              Icon(icon, size: 13, color: fg),
              const SizedBox(width: 4),
              Text(
                label,
                style: Theme.of(context).textTheme.labelSmall?.copyWith(
                  color: fg,
                  fontWeight: FontWeight.w600,
                ),
              ),
            ],
          ),
        ),
      ),
    );
    if (tooltip == null || tooltip!.isEmpty) return pill;
    return Tooltip(message: tooltip!, child: pill);
  }
}

/// 词典分类分组标题（1:1 对齐详情页 `_CategoryGroupHeader`）。
class PtiloSearchCategoryGroupHeader extends StatelessWidget {
  const PtiloSearchCategoryGroupHeader({
    super.key,
    required this.token,
    required this.count,
  });

  final String? token;
  final int count;

  @override
  Widget build(BuildContext context) {
    final scheme = Theme.of(context).colorScheme;
    final info = token == null ? null : ptiloTagCategoryInfo(context, token!);
    final color = info != null
        ? ptiloTagCategoryColor(scheme, info.tone)
        : scheme.onSurfaceVariant;
    final icon = info?.icon ?? Icons.label_outline_rounded;
    final label = info?.label ?? context.t.ptilo.tag_dict_group_uncategorized;
    return Row(
      mainAxisSize: MainAxisSize.min,
      children: [
        Icon(icon, size: 13, color: color),
        const SizedBox(width: 4),
        Text(
          label,
          style: Theme.of(context).textTheme.labelSmall?.copyWith(
            color: color,
            fontWeight: FontWeight.w700,
          ),
        ),
        const SizedBox(width: 4),
        Text(
          '$count',
          style: Theme.of(context).textTheme.labelSmall?.copyWith(
            color: scheme.onSurfaceVariant.withValues(alpha: 0.72),
          ),
        ),
      ],
    );
  }
}

/// 搜索时间线视图：左侧竖轴与圆点标记时间桶，右侧渲染该时间段内的历史或预设条目。
class PtiloSearchTimelineView<T> extends StatelessWidget {
  const PtiloSearchTimelineView({
    super.key,
    required this.buckets,
    required this.timestampOf,
    required this.itemBuilder,
    this.now,
  });

  final List<PtiloSearchTimelineBucket<T>> buckets;
  final int Function(T item) timestampOf;
  final Widget Function(BuildContext context, T item, String timeLabel)
  itemBuilder;
  final DateTime? now;

  @override
  Widget build(BuildContext context) {
    final scheme = Theme.of(context).colorScheme;
    return Column(
      crossAxisAlignment: CrossAxisAlignment.stretch,
      children: [
        for (var i = 0; i < buckets.length; i++)
          _TimelineBucketSection<T>(
            bucket: buckets[i],
            isLast: i == buckets.length - 1,
            accentColor: i == 0 ? scheme.primary : scheme.tertiary,
            railColor: scheme.outlineVariant.withValues(alpha: 0.65),
            timestampOf: timestampOf,
            itemBuilder: itemBuilder,
            now: now,
          ),
      ],
    );
  }
}

class _TimelineBucketSection<T> extends StatelessWidget {
  const _TimelineBucketSection({
    required this.bucket,
    required this.isLast,
    required this.accentColor,
    required this.railColor,
    required this.timestampOf,
    required this.itemBuilder,
    this.now,
  });

  final PtiloSearchTimelineBucket<T> bucket;
  final bool isLast;
  final Color accentColor;
  final Color railColor;
  final int Function(T item) timestampOf;
  final Widget Function(BuildContext context, T item, String timeLabel)
  itemBuilder;
  final DateTime? now;

  @override
  Widget build(BuildContext context) {
    final scheme = Theme.of(context).colorScheme;
    return IntrinsicHeight(
      child: Row(
        crossAxisAlignment: CrossAxisAlignment.stretch,
        children: [
          SizedBox(
            width: 18,
            child: Column(
              children: [
                const SizedBox(height: 4),
                Container(
                  width: 9,
                  height: 9,
                  decoration: BoxDecoration(
                    color: accentColor,
                    shape: BoxShape.circle,
                    border: Border.all(
                      color: scheme.surface,
                      width: 1.5,
                    ),
                  ),
                ),
                if (!isLast)
                  Expanded(
                    child: Container(
                      width: 1.5,
                      margin: const EdgeInsets.symmetric(vertical: 3),
                      color: railColor,
                    ),
                  ),
              ],
            ),
          ),
          const SizedBox(width: 6),
          Expanded(
            child: Padding(
              padding: EdgeInsets.only(bottom: isLast ? 0 : 12),
              child: Column(
                crossAxisAlignment: CrossAxisAlignment.start,
                children: [
                  Row(
                    children: [
                      Text(
                        bucket.label,
                        style: Theme.of(context).textTheme.labelSmall?.copyWith(
                          color: accentColor,
                          fontWeight: FontWeight.w700,
                        ),
                      ),
                      const SizedBox(width: 5),
                      Text(
                        '${bucket.items.length}',
                        style: Theme.of(context).textTheme.labelSmall?.copyWith(
                          color: scheme.onSurfaceVariant.withValues(alpha: 0.72),
                        ),
                      ),
                    ],
                  ),
                  const SizedBox(height: 6),
                  Wrap(
                    spacing: 8,
                    runSpacing: 8,
                    children: [
                      for (final item in bucket.items)
                        itemBuilder(
                          context,
                          item,
                          ptiloFormatSearchTimelineTime(
                            timestampOf(item),
                            now: now,
                          ),
                        ),
                    ],
                  ),
                ],
              ),
            ),
          ),
        ],
      ),
    );
  }
}

/// 复用分类分组列表布局：按词典分类顺序逐段展示标题与 Wrap 胶囊流。
class PtiloSearchCategoryGroupedWrap<T> extends StatelessWidget {
  const PtiloSearchCategoryGroupedWrap({
    super.key,
    required this.groups,
    required this.itemBuilder,
  });

  final List<PtiloSearchCategoryGroup<T>> groups;
  final Widget Function(BuildContext context, T item) itemBuilder;

  @override
  Widget build(BuildContext context) {
    return Column(
      crossAxisAlignment: CrossAxisAlignment.start,
      children: [
        for (var i = 0; i < groups.length; i++) ...[
          if (i > 0) const SizedBox(height: 8),
          PtiloSearchCategoryGroupHeader(
            token: groups[i].token,
            count: groups[i].items.length,
          ),
          const SizedBox(height: 6),
          Wrap(
            spacing: 8,
            runSpacing: 8,
            children: [
              for (final item in groups[i].items) itemBuilder(context, item),
            ],
          ),
        ],
      ],
    );
  }
}

/// 搜索卡片头部迷你操作胶囊。
class PtiloSearchMiniDockPill extends StatelessWidget {
  const PtiloSearchMiniDockPill({
    super.key,
    required this.label,
    required this.bg,
    required this.fg,
    required this.onTap,
  });

  final String label;
  final Color bg;
  final Color fg;
  final VoidCallback onTap;

  @override
  Widget build(BuildContext context) {
    return Material(
      color: bg,
      shape: const StadiumBorder(),
      clipBehavior: Clip.antiAlias,
      child: InkWell(
        onTap: onTap,
        child: Padding(
          padding: const EdgeInsets.symmetric(horizontal: 10, vertical: 4),
          child: Text(
            label,
            style: Theme.of(context).textTheme.labelSmall
                ?.copyWith(color: fg, fontWeight: FontWeight.w600),
          ),
        ),
      ),
    );
  }
}

/// 搜索历史/置顶词条胶囊（支持词典译名、分类/来源徽标、时间线时间标记与百科长按）。
class PtiloSearchHistoryPill extends StatelessWidget {
  const PtiloSearchHistoryPill({
    super.key,
    required this.term,
    required this.pinned,
    required this.matchesQuery,
    required this.onTap,
    required this.onTogglePin,
    required this.onRemove,
    this.showCategoryIcon = true,
    this.timeLabel,
  });

  final String term;
  final bool pinned;
  final bool matchesQuery;
  final VoidCallback onTap;
  final VoidCallback onTogglePin;
  final VoidCallback onRemove;
  final bool showCategoryIcon;
  final String? timeLabel;

  @override
  Widget build(BuildContext context) {
    final scheme = Theme.of(context).colorScheme;
    final bg = pinned && matchesQuery
        ? scheme.primary
        : pinned
        ? scheme.primaryContainer
        : matchesQuery
        ? scheme.tertiaryContainer
        : scheme.surfaceContainerHigh;
    final fg = pinned && matchesQuery
        ? scheme.onPrimary
        : pinned
        ? scheme.onPrimaryContainer
        : matchesQuery
        ? scheme.onTertiaryContainer
        : scheme.onSurface;
    final shape = pinned
        ? RoundedRectangleBorder(borderRadius: BorderRadius.circular(12))
        : const StadiumBorder();

    final displayLabel = ptiloSearchDisplayTerm(context, term);
    return GestureDetector(
      onSecondaryTap: () => ptiloSearchInspectTag(context, term),
      child: Material(
        color: bg,
        shape: shape,
        clipBehavior: Clip.antiAlias,
        child: InkWell(
          onTap: onTap,
          onLongPress: () => ptiloSearchInspectTag(context, term),
          child: Padding(
            padding: const EdgeInsets.fromLTRB(10, 6, 6, 6),
            child: Row(
              mainAxisSize: MainAxisSize.min,
              children: [
                if (pinned) ...[
                  GlyphIcon(AppGlyphs.bookmark, fill: 1.0, size: 13, color: fg),
                  const SizedBox(width: 5),
                ],
                Text(
                  displayLabel,
                  style: Theme.of(context).textTheme.labelMedium
                      ?.copyWith(color: fg, fontWeight: FontWeight.w500),
                ),
                PtiloSearchTagMetaIcons(
                  rawTerm: term,
                  color: fg,
                  showCategory: showCategoryIcon,
                ),
                if (timeLabel != null && timeLabel!.isNotEmpty) ...[
                  const SizedBox(width: 5),
                  Text(
                    timeLabel!,
                    style: Theme.of(context).textTheme.labelSmall
                        ?.copyWith(color: fg.withValues(alpha: 0.68)),
                  ),
                ],
                const SizedBox(width: 5),
                GestureDetector(
                  onTap: onTogglePin,
                  child: VenireAutoGlyphIcon.fromIconData(
                    pinned ? Icons.close_rounded : Icons.bookmark_border_rounded,
                    size: 14,
                    color: fg.withValues(alpha: 0.72),
                  ),
                ),
                if (!pinned) ...[
                  const SizedBox(width: 4),
                  GestureDetector(
                    onTap: onRemove,
                    child: GlyphIcon(
                      AppGlyphs.close,
                      size: 14,
                      color: fg.withValues(alpha: 0.72),
                    ),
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
