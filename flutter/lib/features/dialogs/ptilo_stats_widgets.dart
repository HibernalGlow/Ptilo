import 'dart:math' as math;

import 'package:flutter/material.dart' hide WidgetSpan;
import 'package:venire_design_system/venire_design_system.dart';
import 'package:venire_widget_board/venire_widget_board.dart';
import 'package:venire_widget_grid/venire_widget_grid.dart';

import 'package:ptilo_flutter/core/ptilo_async_image.dart';
import 'package:ptilo_flutter/features/settings/ptilo_settings_store.dart';
import 'package:ptilo_flutter/workspace/ptilo_workspace_controller.dart';

/// 数据中心小组件人类可读名称解析（供 Layer 3 检查器与编辑条使用）。
String ptiloStatsWidgetTitle(String id) => switch (id) {
  PtiloStatsWidgetIds.views => '浏览作品',
  PtiloStatsWidgetIds.bookmarks => '收藏作品',
  PtiloStatsWidgetIds.authors => '浏览画师',
  PtiloStatsWidgetIds.downloads => '下载作品',
  PtiloStatsWidgetIds.trend => '活动趋势',
  PtiloStatsWidgetIds.heatmap => '活动日历',
  PtiloStatsWidgetIds.tags => '标签偏好',
  PtiloStatsWidgetIds.conversion => '来源转化与周月年对比',
  PtiloStatsWidgetIds.streak => '连续打卡 · 活跃火苗',
  PtiloStatsWidgetIds.persona => '二次元口味雷达',
  PtiloStatsWidgetIds.luckyPick => '手气不错 · 随机漫游',
  PtiloStatsWidgetIds.sourceMix => '图源构成',
  _ => id,
};

/// 5 个 CMP 数据中心子页（总览 / 浏览 / 兴趣 / 发现 / 图库）对应展示的小组件白名单。
Set<String>? ptiloStatsSubTabWidgetIds(int subTabIndex) => switch (subTabIndex) {
  1 => const {
    PtiloStatsWidgetIds.views,
    PtiloStatsWidgetIds.trend,
    PtiloStatsWidgetIds.heatmap,
    PtiloStatsWidgetIds.streak,
  },
  2 => const {
    PtiloStatsWidgetIds.bookmarks,
    PtiloStatsWidgetIds.authors,
    PtiloStatsWidgetIds.tags,
    PtiloStatsWidgetIds.persona,
  },
  3 => const {
    PtiloStatsWidgetIds.conversion,
    PtiloStatsWidgetIds.sourceMix,
    PtiloStatsWidgetIds.luckyPick,
    PtiloStatsWidgetIds.views,
  },
  4 => const {
    PtiloStatsWidgetIds.downloads,
    PtiloStatsWidgetIds.bookmarks,
    PtiloStatsWidgetIds.views,
    PtiloStatsWidgetIds.sourceMix,
  },
  _ => null,
};

/// 从 Rust `history.compute_stats` 结果与本地控制器整理出的统一只读快照。
final class PtiloStatsSnapshot {
  const PtiloStatsSnapshot({
    required this.totalViews,
    required this.uniqueWorks,
    required this.todayViews,
    required this.monthViews,
    required this.totalBookmarks,
    required this.conversionRate,
    required this.uniqueAuthors,
    required this.uniqueTags,
    required this.totalDownloads,
    required this.keptCount,
    required this.watchLaterCount,
    required this.activeStreakDays,
    required this.lastActiveDate,
    required this.trendSeries,
    required this.heatmapCells,
    required this.topTagsByViews,
    required this.topTagsByBookmarks,
    required this.sourceBreakdown,
    required this.periodComparison,
  });

  final int totalViews;
  final int uniqueWorks;
  final int todayViews;
  final int monthViews;
  final int totalBookmarks;
  final int conversionRate;
  final int uniqueAuthors;
  final int uniqueTags;
  final int totalDownloads;
  final int keptCount;
  final int watchLaterCount;
  final int activeStreakDays;
  final String lastActiveDate;
  final List<Map<String, Object?>> trendSeries;
  final List<Map<String, Object?>> heatmapCells;
  final List<Map<String, Object?>> topTagsByViews;
  final List<Map<String, Object?>> topTagsByBookmarks;
  final List<Map<String, Object?>> sourceBreakdown;
  final List<Map<String, Object?>> periodComparison;

  factory PtiloStatsSnapshot.from({
    required Map<String, Object?>? rustStats,
    required PtiloWorkspaceController controller,
  }) {
    final ov = (rustStats?['overview'] as Map<String, Object?>?) ?? const {};
    List<Map<String, Object?>> readList(String key) =>
        (rustStats?[key] as List<Object?>?)
            ?.whereType<Map<String, Object?>>()
            .toList(growable: false) ??
        const [];
    final totalViews =
        (ov['totalViews'] as num?)?.toInt() ?? controller.browseHistory.length;
    final totalBookmarks =
        (ov['totalBookmarks'] as num?)?.toInt() ??
        controller.activeBookmarkList.length;
    return PtiloStatsSnapshot(
      totalViews: totalViews,
      uniqueWorks:
          (ov['uniqueWorksViewed'] as num?)?.toInt() ??
          controller.browseHistory.length,
      todayViews: (ov['todayViews'] as num?)?.toInt() ?? 0,
      monthViews: (ov['monthViews'] as num?)?.toInt() ?? totalViews,
      totalBookmarks: totalBookmarks,
      conversionRate:
          (ov['conversionRatePercent'] as num?)?.toInt() ??
          (totalViews > 0 ? (totalBookmarks * 100 ~/ totalViews).clamp(0, 100) : 0),
      uniqueAuthors:
          (ov['uniqueAuthorsViewed'] as num?)?.toInt() ??
          controller.followedArtistIds.length,
      uniqueTags:
          (ov['uniqueTagsViewed'] as num?)?.toInt() ??
          controller.favoriteTags.length,
      totalDownloads:
          (ov['totalDownloads'] as num?)?.toInt() ??
          controller.downloadTasks.length,
      keptCount: (ov['keptCount'] as num?)?.toInt() ?? controller.keptIds.length,
      watchLaterCount:
          (ov['watchLaterCount'] as num?)?.toInt() ??
          controller.watchLaterItems.length,
      activeStreakDays:
          (ov['activeStreakDays'] as num?)?.toInt() ??
          (totalViews > 0 || totalBookmarks > 0 ? 1 : 0),
      lastActiveDate:
          (ov['lastActiveDateIso'] as String?) ??
          (totalViews > 0 ? '今天' : '暂无'),
      trendSeries: readList('trendSeries'),
      heatmapCells: readList('heatmapCells'),
      topTagsByViews: readList('topTagsByViews'),
      topTagsByBookmarks: readList('topTagsByBookmarks'),
      sourceBreakdown: readList('sourceBreakdown'),
      periodComparison: readList('periodComparison').isNotEmpty
          ? readList('periodComparison')
          : const [
              {'label': '最近 7 天', 'views': 0, 'bookmarks': 0, 'downloads': 0},
              {'label': '最近 30 天', 'views': 0, 'bookmarks': 0, 'downloads': 0},
              {'label': '最近 1 年', 'views': 0, 'bookmarks': 0, 'downloads': 0},
            ],
    );
  }
}

/// 渲染数据中心 12 枚统一空间小组件（原版 CMP 8 枚核心 + 4 枚 Rossi 风格趣味组件）。
Widget buildPtiloStatsBoardWidget({
  required BuildContext context,
  required VenireWidgetScope scope,
  required Widget editControls,
  required PtiloStatsSnapshot stats,
  required PtiloWorkspaceController controller,
  required int heatmapMetric,
  required ValueChanged<int> onHeatmapMetricChanged,
  required int tagMode,
  required ValueChanged<int> onTagModeChanged,
  required int luckySeed,
  required VoidCallback onRollLucky,
  required int personaQuipIndex,
  required VoidCallback onCyclePersonaQuip,
  ValueChanged<PtiloArtworkItem>? onOpenDetail,
  ValueChanged<String>? onOpenTagSearch,
}) {
  return switch (scope.id) {
    PtiloStatsWidgetIds.views => _StatsExpressiveMetricWidget(
      scope: scope,
      editControls: editControls,
      icon: Icons.view_day_rounded,
      title: '浏览作品',
      value: '${stats.totalViews}',
      caption: '独立 ${stats.uniqueWorks} 件',
      accentRole: WidgetAccentRole.primary,
      iconShape: M3EShapeKind.cookie7Sided,
    ),
    PtiloStatsWidgetIds.bookmarks => _StatsExpressiveMetricWidget(
      scope: scope,
      editControls: editControls,
      icon: Icons.favorite_rounded,
      title: '收藏作品',
      value: '${stats.totalBookmarks}',
      caption: '转化 ${stats.conversionRate}%',
      accentRole: WidgetAccentRole.secondary,
      iconShape: M3EShapeKind.cookie12Sided,
    ),
    PtiloStatsWidgetIds.authors => _StatsExpressiveMetricWidget(
      scope: scope,
      editControls: editControls,
      icon: Icons.person_rounded,
      title: '浏览画师',
      value: '${stats.uniqueAuthors}',
      caption: '标签 ${stats.uniqueTags} 个',
      accentRole: WidgetAccentRole.tertiary,
      iconShape: M3EShapeKind.clover8Leaf,
    ),
    PtiloStatsWidgetIds.downloads => _StatsExpressiveMetricWidget(
      scope: scope,
      editControls: editControls,
      icon: Icons.download_rounded,
      title: '下载作品',
      value: '${stats.totalDownloads}',
      caption: '${stats.keptCount} 留存 · ${stats.watchLaterCount} 稍后',
      accentRole: WidgetAccentRole.primary,
      iconShape: M3EShapeKind.verySunny,
    ),
    PtiloStatsWidgetIds.trend => _StatsTrendWidget(
      scope: scope,
      editControls: editControls,
      stats: stats,
    ),
    PtiloStatsWidgetIds.heatmap => _StatsHeatmapWidget(
      scope: scope,
      editControls: editControls,
      stats: stats,
      metric: heatmapMetric,
      onMetricChanged: onHeatmapMetricChanged,
    ),
    PtiloStatsWidgetIds.tags => _StatsTagPreferenceWidget(
      scope: scope,
      editControls: editControls,
      stats: stats,
      controller: controller,
      tagMode: tagMode,
      onTagModeChanged: onTagModeChanged,
      onOpenTagSearch: onOpenTagSearch,
    ),
    PtiloStatsWidgetIds.conversion => _StatsConversionWidget(
      scope: scope,
      editControls: editControls,
      stats: stats,
    ),
    PtiloStatsWidgetIds.streak => _StatsPlayfulStreakWidget(
      scope: scope,
      editControls: editControls,
      stats: stats,
    ),
    PtiloStatsWidgetIds.persona => _StatsPlayfulPersonaWidget(
      scope: scope,
      editControls: editControls,
      stats: stats,
      controller: controller,
      quipIndex: personaQuipIndex,
      onCycleQuip: onCyclePersonaQuip,
    ),
    PtiloStatsWidgetIds.luckyPick => _StatsPlayfulLuckyPickWidget(
      scope: scope,
      editControls: editControls,
      controller: controller,
      seed: luckySeed,
      onRoll: onRollLucky,
      onOpenDetail: onOpenDetail,
    ),
    PtiloStatsWidgetIds.sourceMix => _StatsSourceMixWidget(
      scope: scope,
      editControls: editControls,
      stats: stats,
      controller: controller,
    ),
    _ => const SizedBox.shrink(),
  };
}

class _StatsExpressiveMetricWidget extends StatelessWidget {
  const _StatsExpressiveMetricWidget({
    required this.scope,
    required this.editControls,
    required this.icon,
    required this.title,
    required this.value,
    required this.caption,
    required this.accentRole,
    required this.iconShape,
  });

  final VenireWidgetScope scope;
  final Widget editControls;
  final IconData icon;
  final String title;
  final String value;
  final String caption;
  final WidgetAccentRole accentRole;
  final M3EShapeKind iconShape;

  @override
  Widget build(BuildContext context) {
    final scheme = Theme.of(context).colorScheme;
    final (_, accentFg) = VenireWidgetCardShell.resolveAccentColors(
      scheme,
      accentRole,
    );
    final (badgeBg, badgeFg) = switch (accentRole) {
      WidgetAccentRole.primary => (scheme.primary, scheme.onPrimary),
      WidgetAccentRole.secondary => (scheme.secondary, scheme.onSecondary),
      WidgetAccentRole.tertiary => (scheme.tertiary, scheme.onTertiary),
      WidgetAccentRole.neutral => (
        scheme.onSurfaceVariant,
        scheme.surfaceContainerLowest,
      ),
    };

    return VenireWidgetCardShell(
      cardKey: ValueKey('stats_widget_${scope.id}'),
      icon: icon,
      title: title,
      accentRole: accentRole,
      iconShape: iconShape,
      surfaceStyle: scope.surfaceStyle,
      chromeMode: scope.chromeMode,
      shapeToken: scope.shapeToken,
      seedKey: scope.id,
      isEditing: scope.isEditing,
      useCardLayoutScope: true,
      editControls: editControls,
      child: scope.isAmbient
          ? Center(
              child: Column(
                mainAxisSize: MainAxisSize.min,
                children: [
                  Container(
                    width: 26,
                    height: 26,
                    decoration: BoxDecoration(
                      color: badgeBg,
                      shape: BoxShape.circle,
                    ),
                    alignment: Alignment.center,
                    child: VenireAutoGlyphIcon.fromIconData(icon, size: 14, color: badgeFg),
                  ),
                  const SizedBox(height: 5),
                  Text(
                    value,
                    style: Theme.of(context).textTheme.displaySmall?.copyWith(
                      fontSize: 34,
                      fontWeight: FontWeight.w900,
                      letterSpacing: -1.4,
                      color: accentFg,
                      height: 0.96,
                    ),
                  ),
                  const SizedBox(height: 3),
                  Text(
                    '$title · $caption',
                    maxLines: 1,
                    overflow: TextOverflow.ellipsis,
                    style: Theme.of(context).textTheme.labelSmall?.copyWith(
                      color: accentFg.withValues(alpha: 0.84),
                      fontWeight: FontWeight.w700,
                    ),
                  ),
                ],
              ),
            )
          : Column(
              crossAxisAlignment: CrossAxisAlignment.start,
              mainAxisAlignment: MainAxisAlignment.end,
              children: [
                Text(
                  value,
                  style: Theme.of(context).textTheme.headlineMedium?.copyWith(
                    fontWeight: FontWeight.w900,
                    letterSpacing: -1.0,
                    color: accentFg,
                  ),
                ),
                Text(
                  caption,
                  maxLines: 1,
                  overflow: TextOverflow.ellipsis,
                  style: Theme.of(context).textTheme.labelSmall?.copyWith(
                    color: scheme.onSurfaceVariant,
                    fontWeight: FontWeight.w600,
                  ),
                ),
              ],
            ),
    );
  }
}

class _StatsTrendWidget extends StatelessWidget {
  const _StatsTrendWidget({
    required this.scope,
    required this.editControls,
    required this.stats,
  });

  final VenireWidgetScope scope;
  final Widget editControls;
  final PtiloStatsSnapshot stats;

  @override
  Widget build(BuildContext context) {
    final scheme = Theme.of(context).colorScheme;
    final values = [
      for (final p in stats.trendSeries)
        ((p['views'] as num?)?.toDouble() ?? 0.0) +
            ((p['bookmarks'] as num?)?.toDouble() ?? 0.0),
    ];
    final labels = [
      for (final p in stats.trendSeries) '${p['label'] ?? ''}',
    ];

    return VenireWidgetCardShell(
      cardKey: ValueKey('stats_widget_${scope.id}'),
      icon: Icons.show_chart_rounded,
      title: '活动趋势',
      subtitle:
          '连续 ${stats.activeStreakDays} 天 · 今日 ${stats.todayViews} / 本月 ${stats.monthViews}',
      badgeText: '连续 ${stats.activeStreakDays} 天',
      accentRole: WidgetAccentRole.primary,
      iconShape: M3EShapeKind.burst,
      surfaceStyle: scope.surfaceStyle,
      chromeMode: scope.chromeMode,
      shapeToken: scope.shapeToken,
      seedKey: scope.id,
      isEditing: scope.isEditing,
      useCardLayoutScope: true,
      editControls: editControls,
      child: Column(
        crossAxisAlignment: CrossAxisAlignment.stretch,
        children: [
          Text(
            '今日 ${stats.todayViews} · 本月 ${stats.monthViews} · 收藏 ${stats.totalBookmarks}',
            maxLines: 1,
            overflow: TextOverflow.ellipsis,
            style: Theme.of(context).textTheme.labelSmall?.copyWith(
              color: scheme.onPrimaryContainer.withValues(alpha: 0.78),
              fontWeight: FontWeight.w600,
            ),
          ),
          const SizedBox(height: 10),
          Expanded(
            child: CustomPaint(
              painter: _PtiloRealTrendPainter(
                values: values,
                lineColor: scheme.primary,
                fillColor: scheme.primary.withValues(alpha: 0.18),
                gridColor: scheme.onPrimaryContainer.withValues(alpha: 0.14),
              ),
            ),
          ),
          if (labels.isNotEmpty) ...[
            const SizedBox(height: 6),
            Row(
              mainAxisAlignment: MainAxisAlignment.spaceBetween,
              children: [
                for (final lbl in [
                  labels.first,
                  if (labels.length > 2) labels[labels.length ~/ 2],
                  if (labels.length > 1) labels.last,
                ])
                  Text(
                    lbl,
                    style: Theme.of(context).textTheme.labelSmall?.copyWith(
                      fontSize: 10,
                      color: scheme.onPrimaryContainer.withValues(alpha: 0.7),
                    ),
                  ),
              ],
            ),
          ],
        ],
      ),
    );
  }
}

class _PtiloRealTrendPainter extends CustomPainter {
  const _PtiloRealTrendPainter({
    required this.values,
    required this.lineColor,
    required this.fillColor,
    required this.gridColor,
  });

  final List<double> values;
  final Color lineColor;
  final Color fillColor;
  final Color gridColor;

  @override
  void paint(Canvas canvas, Size size) {
    final gridPaint = Paint()
      ..color = gridColor
      ..strokeWidth = 1;
    for (var i = 1; i <= 3; i++) {
      final y = size.height * i / 4;
      canvas.drawLine(Offset(0, y), Offset(size.width, y), gridPaint);
    }

    final pts = values.isEmpty ? const [0.0, 0.0, 0.0, 0.0] : values;
    final maxV = pts.fold<double>(0.0, math.max);
    final count = pts.length;
    final path = Path();
    final area = Path();

    Offset pointAt(int i) {
      final x = count <= 1 ? size.width : size.width * i / (count - 1);
      final norm = maxV <= 0 ? 0.0 : (pts[i] / maxV).clamp(0.0, 1.0);
      final y = size.height * (0.86 - norm * 0.72);
      return Offset(x, y);
    }

    final first = pointAt(0);
    path.moveTo(first.dx, first.dy);
    area.moveTo(first.dx, size.height * 0.90);
    area.lineTo(first.dx, first.dy);
    for (var i = 1; i < count; i++) {
      final prev = pointAt(i - 1);
      final cur = pointAt(i);
      final cx = (prev.dx + cur.dx) / 2;
      path.cubicTo(cx, prev.dy, cx, cur.dy, cur.dx, cur.dy);
      area.cubicTo(cx, prev.dy, cx, cur.dy, cur.dx, cur.dy);
    }
    final last = pointAt(count - 1);
    area.lineTo(last.dx, size.height * 0.90);
    area.close();

    canvas.drawPath(area, Paint()..color = fillColor);
    canvas.drawPath(
      path,
      Paint()
        ..color = lineColor
        ..strokeWidth = 2.6
        ..strokeCap = StrokeCap.round
        ..style = PaintingStyle.stroke,
    );
    canvas.drawCircle(last, 4.0, Paint()..color = lineColor);
  }

  @override
  bool shouldRepaint(covariant _PtiloRealTrendPainter oldDelegate) =>
      oldDelegate.values != values || oldDelegate.lineColor != lineColor;
}

class _StatsHeatmapWidget extends StatelessWidget {
  const _StatsHeatmapWidget({
    required this.scope,
    required this.editControls,
    required this.stats,
    required this.metric,
    required this.onMetricChanged,
  });

  final VenireWidgetScope scope;
  final Widget editControls;
  final PtiloStatsSnapshot stats;
  final int metric;
  final ValueChanged<int> onMetricChanged;

  @override
  Widget build(BuildContext context) {
    final scheme = Theme.of(context).colorScheme;
    final textTheme = Theme.of(context).textTheme;
    const metrics = ['浏览', '收藏', '下载', '搜索'];
    const weekDays = ['一', '二', '三', '四', '五', '六', '日'];
    final cells = stats.heatmapCells;

    return VenireWidgetCardShell(
      cardKey: ValueKey('stats_widget_${scope.id}'),
      icon: Icons.calendar_month_rounded,
      title: '活动日历',
      badgeText: '最近活跃 · ${stats.lastActiveDate}',
      accentRole: WidgetAccentRole.tertiary,
      iconShape: M3EShapeKind.cookie6Sided,
      surfaceStyle: scope.surfaceStyle,
      chromeMode: scope.chromeMode,
      shapeToken: scope.shapeToken,
      seedKey: scope.id,
      isEditing: scope.isEditing,
      useCardLayoutScope: true,
      editControls: editControls,
      child: Column(
        crossAxisAlignment: CrossAxisAlignment.stretch,
        children: [
          ConnectedButtonGroup.singleSelect<int>(
            size: ConnectedButtonSize.xs,
            equalWidth: true,
            selected: metric,
            onChanged: onMetricChanged,
            options: [
              for (var i = 0; i < metrics.length; i++)
                ConnectedButtonOption<int>(value: i, label: Text(metrics[i])),
            ],
          ),
          const SizedBox(height: 10),
          Expanded(
            child: Column(
              mainAxisAlignment: MainAxisAlignment.spaceBetween,
              children: [
                for (var day = 0; day < 7; day++)
                  Expanded(
                    child: Padding(
                      padding: const EdgeInsets.only(bottom: 3),
                      child: Row(
                        children: [
                          SizedBox(
                            width: 16,
                            child: Text(
                              weekDays[day],
                              style: textTheme.labelSmall?.copyWith(
                                fontSize: 10,
                                color: scheme.onSurfaceVariant,
                              ),
                            ),
                          ),
                          const SizedBox(width: 6),
                          for (var week = 0; week < 12; week++)
                            Expanded(
                              child: Builder(
                                builder: (_) {
                                  final idx = week * 7 + day;
                                  final rawIntensity = idx < cells.length
                                      ? ((cells[idx]['intensity'] as num?)
                                                ?.toInt() ??
                                            0)
                                      : 0;
                                  final count = idx < cells.length
                                      ? ((cells[idx]['count'] as num?)
                                                ?.toInt() ??
                                            0)
                                      : 0;
                                  final baseColor = switch (metric) {
                                    1 => scheme.secondary,
                                    2 => scheme.tertiary,
                                    3 => scheme.primary,
                                    _ => scheme.primary,
                                  };
                                  final cellColor = rawIntensity == 0
                                      ? scheme.surfaceContainerHigh
                                      : baseColor.withValues(
                                          alpha: (0.28 + rawIntensity * 0.18)
                                              .clamp(0.25, 1.0),
                                        );
                                  return Tooltip(
                                    message: '${metrics[metric]} $count 次',
                                    child: Container(
                                      margin: const EdgeInsets.only(right: 3),
                                      decoration: BoxDecoration(
                                        color: cellColor,
                                        borderRadius: BorderRadius.circular(5),
                                      ),
                                    ),
                                  );
                                },
                              ),
                            ),
                        ],
                      ),
                    ),
                  ),
              ],
            ),
          ),
        ],
      ),
    );
  }
}

class _StatsTagPreferenceWidget extends StatelessWidget {
  const _StatsTagPreferenceWidget({
    required this.scope,
    required this.editControls,
    required this.stats,
    required this.controller,
    required this.tagMode,
    required this.onTagModeChanged,
    this.onOpenTagSearch,
  });

  final VenireWidgetScope scope;
  final Widget editControls;
  final PtiloStatsSnapshot stats;
  final PtiloWorkspaceController controller;
  final int tagMode;
  final ValueChanged<int> onTagModeChanged;
  final ValueChanged<String>? onOpenTagSearch;

  @override
  Widget build(BuildContext context) {
    final scheme = Theme.of(context).colorScheme;
    String stripHash(String raw) => raw.replaceFirst(RegExp(r'^#+'), '');
    final rawTags = switch (tagMode) {
      1 => stats.topTagsByBookmarks,
      2 => [
        ...stats.topTagsByViews,
      ]..sort(
        (a, b) => ((b['ratePercent'] as num?)?.toInt() ?? 0).compareTo(
          (a['ratePercent'] as num?)?.toInt() ?? 0,
        ),
      ),
      _ => stats.topTagsByViews,
    };

    final entries = rawTags.isNotEmpty
        ? [
            for (final t in rawTags.take(8))
              (
                tag: stripHash('${t['name'] ?? ''}'),
                badge: switch (tagMode) {
                  1 => '${t['bookmarks'] ?? 0}',
                  2 => '${t['ratePercent'] ?? 0}%',
                  _ => '${t['views'] ?? 0}',
                },
              ),
          ]
        : [
            for (final t in controller.favoriteTags.take(8))
              (tag: stripHash(t), badge: ''),
          ];

    return VenireWidgetCardShell(
      cardKey: ValueKey('stats_widget_${scope.id}'),
      icon: Icons.local_offer_rounded,
      title: '标签偏好',
      accentRole: WidgetAccentRole.secondary,
      iconShape: M3EShapeKind.puffyDiamond,
      surfaceStyle: scope.surfaceStyle,
      chromeMode: scope.chromeMode,
      shapeToken: scope.shapeToken,
      seedKey: scope.id,
      isEditing: scope.isEditing,
      useCardLayoutScope: true,
      editControls: editControls,
      child: Column(
        crossAxisAlignment: CrossAxisAlignment.stretch,
        children: [
          ConnectedButtonGroup.singleSelect<int>(
            size: ConnectedButtonSize.xs,
            equalWidth: true,
            selected: tagMode,
            onChanged: onTagModeChanged,
            options: const [
              ConnectedButtonOption<int>(value: 0, label: Text('浏览 Top')),
              ConnectedButtonOption<int>(value: 1, label: Text('收藏 Top')),
              ConnectedButtonOption<int>(value: 2, label: Text('收藏率')),
            ],
          ),
          const SizedBox(height: 10),
          Expanded(
            child: entries.isEmpty
                ? Center(
                    child: Text(
                      '暂无标签偏好数据，多逛逛发现页吧',
                      style: Theme.of(context).textTheme.bodySmall?.copyWith(
                        color: scheme.onSurfaceVariant,
                      ),
                    ),
                  )
                : SingleChildScrollView(
                    child: Wrap(
                      spacing: 6,
                      runSpacing: 6,
                      children: [
                        for (final e in entries)
                          ActionChip(
                            visualDensity: VisualDensity.compact,
                            backgroundColor: scheme.secondaryContainer
                                .withValues(alpha: 0.7),
                            side: BorderSide.none,
                            label: Text(
                              e.badge.isEmpty
                                  ? '#${e.tag}'
                                  : '#${e.tag} · ${e.badge}',
                              style: Theme.of(context).textTheme.labelSmall
                                  ?.copyWith(
                                    color: scheme.onSecondaryContainer,
                                    fontWeight: FontWeight.w700,
                                  ),
                            ),
                            onPressed: onOpenTagSearch == null
                                ? null
                                : () => onOpenTagSearch!(e.tag),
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

class _StatsConversionWidget extends StatelessWidget {
  const _StatsConversionWidget({
    required this.scope,
    required this.editControls,
    required this.stats,
  });

  final VenireWidgetScope scope;
  final Widget editControls;
  final PtiloStatsSnapshot stats;

  @override
  Widget build(BuildContext context) {
    final scheme = Theme.of(context).colorScheme;
    final textTheme = Theme.of(context).textTheme;
    return VenireWidgetCardShell(
      cardKey: ValueKey('stats_widget_${scope.id}'),
      icon: Icons.timeline_rounded,
      title: '来源转化与周月年对比',
      badgeText: '转化 ${stats.conversionRate}%',
      accentRole: WidgetAccentRole.primary,
      iconShape: M3EShapeKind.oval,
      surfaceStyle: scope.surfaceStyle,
      chromeMode: scope.chromeMode,
      shapeToken: scope.shapeToken,
      seedKey: scope.id,
      isEditing: scope.isEditing,
      useCardLayoutScope: true,
      editControls: editControls,
      child: Column(
        crossAxisAlignment: CrossAxisAlignment.stretch,
        mainAxisAlignment: MainAxisAlignment.spaceEvenly,
        children: [
          for (final p in stats.periodComparison)
            Container(
              padding: const EdgeInsets.symmetric(horizontal: 12, vertical: 10),
              decoration: BoxDecoration(
                color: scheme.surface.withValues(alpha: 0.72),
                borderRadius: BorderRadius.circular(14),
              ),
              child: Row(
                children: [
                  Expanded(
                    child: Text(
                      '${p['label'] ?? ''}',
                      style: textTheme.labelMedium?.copyWith(
                        fontWeight: FontWeight.w800,
                        color: scheme.onSurface,
                      ),
                    ),
                  ),
                  Text(
                    '浏览 ${p['views'] ?? 0} · 收藏 ${p['bookmarks'] ?? 0} · 下载 ${p['downloads'] ?? 0}',
                    style: textTheme.labelSmall?.copyWith(
                      color: scheme.onSurfaceVariant,
                      fontWeight: FontWeight.w600,
                    ),
                  ),
                ],
              ),
            ),
        ],
      ),
    );
  }
}

/// Rossi 风格趣味小组件 1：连续打卡 · 活跃火苗（对标 Rossi `ReadingStreakView`）。
class _StatsPlayfulStreakWidget extends StatelessWidget {
  const _StatsPlayfulStreakWidget({
    required this.scope,
    required this.editControls,
    required this.stats,
  });

  final VenireWidgetScope scope;
  final Widget editControls;
  final PtiloStatsSnapshot stats;

  @override
  Widget build(BuildContext context) {
    final scheme = Theme.of(context).colorScheme;
    final values = [
      for (final p in stats.trendSeries)
        ((p['views'] as num?)?.toInt() ?? 0) +
            ((p['bookmarks'] as num?)?.toInt() ?? 0),
    ];
    final maxV = values.fold<int>(1, math.max);

    return VenireWidgetCardShell(
      cardKey: ValueKey('stats_widget_${scope.id}'),
      icon: Icons.local_fire_department_rounded,
      title: '连续打卡',
      badgeText: '最近 · ${stats.lastActiveDate}',
      accentRole: WidgetAccentRole.tertiary,
      iconShape: M3EShapeKind.boom,
      surfaceStyle: scope.surfaceStyle,
      chromeMode: scope.chromeMode,
      shapeToken: scope.shapeToken,
      seedKey: scope.id,
      isEditing: scope.isEditing,
      useCardLayoutScope: true,
      editControls: editControls,
      child: Row(
        crossAxisAlignment: CrossAxisAlignment.end,
        children: [
          Column(
            crossAxisAlignment: CrossAxisAlignment.start,
            mainAxisAlignment: MainAxisAlignment.end,
            children: [
              Row(
                crossAxisAlignment: CrossAxisAlignment.baseline,
                textBaseline: TextBaseline.alphabetic,
                children: [
                  Text(
                    '${stats.activeStreakDays}',
                    style: Theme.of(context).textTheme.displaySmall?.copyWith(
                      fontSize: 34,
                      fontWeight: FontWeight.w900,
                      letterSpacing: -1.4,
                      height: 0.95,
                      color: scheme.onTertiaryContainer,
                    ),
                  ),
                  const SizedBox(width: 4),
                  Text(
                    '天连击',
                    style: Theme.of(context).textTheme.labelMedium?.copyWith(
                      fontWeight: FontWeight.w800,
                      color: scheme.onTertiaryContainer,
                    ),
                  ),
                ],
              ),
              Text(
                stats.activeStreakDays >= 7
                    ? '火力全开，图库常青'
                    : (stats.activeStreakDays > 0
                          ? '保持手感，继续探索'
                          : '今天还没逛图，来刷一张'),
                style: Theme.of(context).textTheme.labelSmall?.copyWith(
                  color: scheme.onTertiaryContainer.withValues(alpha: 0.78),
                ),
              ),
            ],
          ),
          const SizedBox(width: 14),
          Expanded(
            child: SizedBox(
              height: 54,
              child: Row(
                crossAxisAlignment: CrossAxisAlignment.end,
                children: [
                  for (var i = 0; i < (values.isEmpty ? 7 : values.length); i++)
                    Expanded(
                      child: Padding(
                        padding: const EdgeInsets.symmetric(horizontal: 2),
                        child: FractionallySizedBox(
                          heightFactor: values.isEmpty
                              ? 0.22
                              : (values[i] / maxV).clamp(0.18, 1.0),
                          alignment: Alignment.bottomCenter,
                          child: Container(
                            decoration: BoxDecoration(
                              color: i == (values.length - 1)
                                  ? scheme.tertiary
                                  : scheme.onTertiaryContainer.withValues(
                                      alpha: 0.28,
                                    ),
                              borderRadius: BorderRadius.circular(999),
                            ),
                          ),
                        ),
                      ),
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

/// Rossi 风格趣味小组件 2：二次元口味雷达 · 趣味称号（根据真实行为动态生成评语，点击可切换）。
class _StatsPlayfulPersonaWidget extends StatelessWidget {
  const _StatsPlayfulPersonaWidget({
    required this.scope,
    required this.editControls,
    required this.stats,
    required this.controller,
    required this.quipIndex,
    required this.onCycleQuip,
  });

  final VenireWidgetScope scope;
  final Widget editControls;
  final PtiloStatsSnapshot stats;
  final PtiloWorkspaceController controller;
  final int quipIndex;
  final VoidCallback onCycleQuip;

  (String title, String emoji, List<String> quips) _resolvePersona() {
    if (stats.totalDownloads >= 10) {
      return (
        '本地囤图收藏家',
        '📦',
        ['硬盘空间永远差最后 100G', '好图先下为敬，断网也能优雅赏画', '原图党最后的防线就是你'],
      );
    }
    if (stats.conversionRate >= 35 && stats.totalBookmarks >= 3) {
      return (
        '精准狙击鉴赏家',
        '🎯',
        ['出手即收藏，眼光毒辣', '每一颗爱心都给得毫不手软', '你的收藏夹就是高质量精选榜'],
      );
    }
    if (stats.uniqueAuthors >= 5) {
      return (
        '宝藏画师发掘机',
        '🧭',
        ['总能在冷门角落挖出神仙太太', '关注列表是你的私人美术馆', '画风雷达常年满格运转'],
      );
    }
    return (
      '深夜灵感巡航员',
      '✨',
      ['随缘漫游，下一张也许就是本命', '点击「摇一摇」试试今天的手气', '轻装上阵，慢慢攒出专属口味图谱'],
    );
  }

  @override
  Widget build(BuildContext context) {
    final scheme = Theme.of(context).colorScheme;
    final (personaTitle, emoji, quips) = _resolvePersona();
    final quip = quips[quipIndex % quips.length];
    final topTag = stats.topTagsByViews.isNotEmpty
        ? '#${'${stats.topTagsByViews.first['name'] ?? ''}'.replaceFirst(RegExp(r'^#+'), '')}'
        : (controller.favoriteTags.isNotEmpty
              ? '#${controller.favoriteTags.first.replaceFirst(RegExp(r'^#+'), '')}'
              : '自由探索');

    return VenireWidgetCardShell(
      cardKey: ValueKey('stats_widget_${scope.id}'),
      icon: Icons.auto_awesome_rounded,
      title: '二次元口味雷达',
      badgeText: topTag,
      accentRole: WidgetAccentRole.secondary,
      iconShape: M3EShapeKind.softBoom,
      surfaceStyle: scope.surfaceStyle,
      chromeMode: scope.chromeMode,
      shapeToken: scope.shapeToken,
      seedKey: scope.id,
      isEditing: scope.isEditing,
      useCardLayoutScope: true,
      onCardTap: onCycleQuip,
      editControls: editControls,
      child: Row(
        children: [
          M3EShapeContainer(
            kind:
                VenireExpressiveShapes.resolve(
                  scope.shapeToken,
                  seedKey: scope.id,
                  shuffleSeed: VenireWidgetShapeSeedScope.of(context),
                ) ??
                M3EShapeKind.softBoom,
            width: 46,
            height: 46,
            color: scheme.surface.withValues(alpha: 0.8),
            child: Text(emoji, style: const TextStyle(fontSize: 22)),
          ),
          const SizedBox(width: 12),
          Expanded(
            child: Column(
              crossAxisAlignment: CrossAxisAlignment.start,
              mainAxisAlignment: MainAxisAlignment.center,
              children: [
                Text(
                  personaTitle,
                  maxLines: 1,
                  overflow: TextOverflow.ellipsis,
                  style: Theme.of(context).textTheme.titleMedium?.copyWith(
                    fontWeight: FontWeight.w900,
                    color: scheme.onSecondaryContainer,
                  ),
                ),
                const SizedBox(height: 2),
                Text(
                  quip,
                  maxLines: 1,
                  overflow: TextOverflow.ellipsis,
                  style: Theme.of(context).textTheme.labelSmall?.copyWith(
                    color: scheme.onSecondaryContainer.withValues(alpha: 0.8),
                  ),
                ),
              ],
            ),
          ),
        ],
      ),
    );
  }
}

/// Rossi 风格趣味小组件 3：手气不错 · 随机漫游（点击摇一摇抽一张库内作品直达详情）。
class _StatsPlayfulLuckyPickWidget extends StatelessWidget {
  const _StatsPlayfulLuckyPickWidget({
    required this.scope,
    required this.editControls,
    required this.controller,
    required this.seed,
    required this.onRoll,
    this.onOpenDetail,
  });

  final VenireWidgetScope scope;
  final Widget editControls;
  final PtiloWorkspaceController controller;
  final int seed;
  final VoidCallback onRoll;
  final ValueChanged<PtiloArtworkItem>? onOpenDetail;

  @override
  Widget build(BuildContext context) {
    final scheme = Theme.of(context).colorScheme;
    final pool = controller.activeBookmarkList.isNotEmpty
        ? controller.activeBookmarkList
        : controller.knownArtworksPool;
    final picked = pool.isEmpty ? null : pool[seed % pool.length];

    return VenireWidgetCardShell(
      cardKey: ValueKey('stats_widget_${scope.id}'),
      icon: Icons.casino_rounded,
      title: '手气不错',
      accentRole: WidgetAccentRole.primary,
      iconShape: M3EShapeKind.bun,
      surfaceStyle: scope.surfaceStyle,
      chromeMode: scope.chromeMode,
      shapeToken: scope.shapeToken,
      seedKey: scope.id,
      isEditing: scope.isEditing,
      useCardLayoutScope: true,
      onCardTap: picked != null && onOpenDetail != null
          ? () => onOpenDetail!(picked)
          : onRoll,
      extraTrailing: FilledButton.tonalIcon(
        onPressed: onRoll,
        style: FilledButton.styleFrom(
          visualDensity: VisualDensity.compact,
          padding: const EdgeInsets.symmetric(horizontal: 10),
          minimumSize: const Size(0, 28),
          shape: const StadiumBorder(),
        ),
        icon: const GlyphIcon(AppGlyphs.shuffle, size: 14),
        label: const Text('摇一摇', style: TextStyle(fontSize: 11)),
      ),
      editControls: editControls,
      child: picked == null
          ? Center(
              child: Text(
                '先收藏或浏览几张作品，就能开启随机漫游',
                style: Theme.of(context).textTheme.bodySmall?.copyWith(
                  color: scheme.onPrimaryContainer.withValues(alpha: 0.78),
                ),
              ),
            )
          : Row(
              children: [
                ClipRRect(
                  borderRadius: BorderRadius.circular(18),
                  child: AspectRatio(
                    aspectRatio: 1,
                    child: PtiloAsyncImage(
                      url: picked.cardThumbnailUrl,
                      client: controller.client,
                      fit: BoxFit.cover,
                      isThumbnail: true,
                      decodeLogicalWidth: 140,
                      headers: picked.mediaHeaders.isEmpty
                          ? null
                          : picked.mediaHeaders,
                      fallbackTopColor: picked.topColor,
                      fallbackBottomColor: picked.bottomColor,
                    ),
                  ),
                ),
                const SizedBox(width: 12),
                Expanded(
                  child: Column(
                    crossAxisAlignment: CrossAxisAlignment.start,
                    mainAxisAlignment: MainAxisAlignment.center,
                    children: [
                      Container(
                        padding: const EdgeInsets.symmetric(
                          horizontal: 7,
                          vertical: 2,
                        ),
                        decoration: ShapeDecoration(
                          color: scheme.surface.withValues(alpha: 0.72),
                          shape: VenireShapes.pillShape,
                        ),
                        child: Text(
                          '手气不错',
                          style: Theme.of(context).textTheme.labelSmall
                              ?.copyWith(
                                fontSize: 10,
                                fontWeight: FontWeight.w800,
                                color: scheme.onPrimaryContainer,
                              ),
                        ),
                      ),
                      const SizedBox(height: 4),
                      Text(
                        picked.title,
                        maxLines: 1,
                        overflow: TextOverflow.ellipsis,
                        style: Theme.of(context).textTheme.titleSmall?.copyWith(
                          fontWeight: FontWeight.w900,
                          color: scheme.onPrimaryContainer,
                        ),
                      ),
                      Text(
                        picked.artistName,
                        maxLines: 1,
                        overflow: TextOverflow.ellipsis,
                        style: Theme.of(context).textTheme.labelSmall?.copyWith(
                          color: scheme.onPrimaryContainer.withValues(
                            alpha: 0.78,
                          ),
                        ),
                      ),
                    ],
                  ),
                ),
                const SizedBox(width: 8),
                FilledButton(
                  onPressed: onRoll,
                  style: FilledButton.styleFrom(
                    visualDensity: VisualDensity.compact,
                    padding: const EdgeInsets.symmetric(
                      horizontal: 12,
                      vertical: 10,
                    ),
                    shape: const StadiumBorder(),
                  ),
                  child: const Row(
                    mainAxisSize: MainAxisSize.min,
                    children: [
                      GlyphIcon(AppGlyphs.shuffle, size: 15),
                      SizedBox(width: 4),
                      Text('摇一摇', style: TextStyle(fontSize: 11)),
                    ],
                  ),
                ),
              ],
            ),
    );
  }
}

/// Rossi 风格趣味小组件 4：图源构成（对标 Rossi `SourceMixView` 多段胶囊占比条）。
class _StatsSourceMixWidget extends StatelessWidget {
  const _StatsSourceMixWidget({
    required this.scope,
    required this.editControls,
    required this.stats,
    required this.controller,
  });

  final VenireWidgetScope scope;
  final Widget editControls;
  final PtiloWorkspaceController controller;
  final PtiloStatsSnapshot stats;

  @override
  Widget build(BuildContext context) {
    final scheme = Theme.of(context).colorScheme;
    final entries = stats.sourceBreakdown.isNotEmpty
        ? stats.sourceBreakdown
        : [
            {
              'sourceId':
                  controller.sourceCapabilities.all.firstOrNull?.sourceId ??
                  'pixiv',
              'count': 1,
              'sharePercent': 100,
            },
          ];
    final palette = [
      scheme.primary,
      scheme.secondary,
      scheme.tertiary,
      scheme.primaryContainer,
    ];

    return VenireWidgetCardShell(
      cardKey: ValueKey('stats_widget_${scope.id}'),
      icon: Icons.pie_chart_rounded,
      title: '图源构成',
      badgeText: '${entries.length} 来源',
      accentRole: WidgetAccentRole.tertiary,
      iconShape: M3EShapeKind.cookie4Sided,
      surfaceStyle: scope.surfaceStyle,
      chromeMode: scope.chromeMode,
      shapeToken: scope.shapeToken,
      seedKey: scope.id,
      isEditing: scope.isEditing,
      useCardLayoutScope: true,
      editControls: editControls,
      child: Column(
        crossAxisAlignment: CrossAxisAlignment.stretch,
        mainAxisAlignment: MainAxisAlignment.center,
        children: [
          ClipRRect(
            borderRadius: BorderRadius.circular(999),
            child: SizedBox(
              height: 12,
              child: Row(
                children: [
                  for (var i = 0; i < entries.length; i++)
                    Expanded(
                      flex: ((entries[i]['sharePercent'] as num?)?.toInt() ?? 1)
                          .clamp(1, 100),
                      child: Container(
                        margin: EdgeInsets.only(
                          right: i < entries.length - 1 ? 2 : 0,
                        ),
                        color: palette[i % palette.length],
                      ),
                    ),
                ],
              ),
            ),
          ),
          const SizedBox(height: 10),
          Wrap(
            spacing: 8,
            runSpacing: 4,
            children: [
              for (var i = 0; i < entries.length.clamp(0, 4); i++)
                Row(
                  mainAxisSize: MainAxisSize.min,
                  children: [
                    Container(
                      width: 8,
                      height: 8,
                      decoration: BoxDecoration(
                        color: palette[i % palette.length],
                        shape: BoxShape.circle,
                      ),
                    ),
                    const SizedBox(width: 4),
                    Text(
                      '${controller.sourceCapabilities.displayNameOf("${entries[i]['sourceId'] ?? ''}")} ${entries[i]['sharePercent'] ?? 0}%',
                      style: Theme.of(context).textTheme.labelSmall?.copyWith(
                        fontWeight: FontWeight.w700,
                      ),
                    ),
                  ],
                ),
            ],
          ),
        ],
      ),
    );
  }
}
