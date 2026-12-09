import 'package:flutter/material.dart' hide WidgetSpan;
import 'package:venire_design_system/venire_design_system.dart';

import 'package:ptilo_flutter/features/dialogs/ptilo_expressive_datetime_range_dialog.dart';
import 'package:ptilo_flutter/features/dialogs/ptilo_unified_collection_filter_sheet.dart';
import 'package:ptilo_flutter/features/discover/ptilo_feed_cards.dart';
import 'package:ptilo_flutter/features/discover/ptilo_local_ranking_run_controls.dart';
import 'package:ptilo_flutter/features/discover/ptilo_masonry_grid.dart';
import 'package:ptilo_flutter/features/discover/ptilo_social_feed_layout.dart';
import 'package:ptilo_flutter/features/search/ptilo_collection_filter_bar.dart';
import 'package:ptilo_flutter/workspace/ptilo_workspace_controller.dart';

/// 本地热度榜已采集作品看板（1:1 复刻并优化 CMP `PresetRankingContent`）：
/// - 顶部：Expressive 摘要卡片 + 直接可视化采集控制条 (`PtiloLocalRankingRunControls`)
/// - 排序与统一筛选行：快捷主排序胶囊 + 多条件优先级排序链按钮 + 榜内关键词检索 + 统一全部筛选按钮
/// - 时间轴轨道：CMP 风格里程碑轨道 (`全部 — 24h — 1周 — 1月 — 半年 — 1年`) + Expressive 时间范围弹窗入口
/// - 作品卡片：高对比度 Top-3 排名角标 (`PresetRankBadgeOverlay`)，点击查看单作品热度指标快照
/// - 全部排序、时间轴、关键词与维度筛选均统一复用 `PtiloUnifiedFilter` + Rust `collection.filter`
class PtiloLocalRankingCollectedBoard extends StatefulWidget {
  const PtiloLocalRankingCollectedBoard({
    super.key,
    required this.controller,
    required this.preset,
    this.onOpenDetail,
    this.onOpenArtist,
  });

  final PtiloWorkspaceController controller;
  final PtiloSearchPreset preset;
  final ValueChanged<PtiloArtworkItem>? onOpenDetail;
  final void Function(String artistId, String artistName)? onOpenArtist;

  @override
  State<PtiloLocalRankingCollectedBoard> createState() =>
      _PtiloLocalRankingCollectedBoardState();
}

class _PtiloLocalRankingCollectedBoardState
    extends State<PtiloLocalRankingCollectedBoard> {
  static const _quickSorts = <(String, String)>[
    ('bookmarks', '收藏数'),
    ('views', '浏览量'),
    ('rate', '收藏率'),
    ('published', '最新'),
    ('formula', '综合公式'),
  ];

  static const _timelineMilestones = <(String, String)>[
    ('all', '全部'),
    ('24h', '24h'),
    ('7d', '1周'),
    ('1m', '1月'),
    ('6m', '半年'),
    ('1y', '1年'),
  ];

  late final TextEditingController _keywordController = TextEditingController();
  String _lastScopeKey = '';

  PtiloWorkspaceController get controller => widget.controller;
  PtiloSearchPreset get preset => widget.preset;
  String get _scopeKey => 'local_ranking:${preset.id}';

  @override
  void dispose() {
    _keywordController.dispose();
    super.dispose();
  }

  void _syncKeywordController(PtiloUnifiedFilter filter) {
    if (_lastScopeKey != _scopeKey) {
      _lastScopeKey = _scopeKey;
      _keywordController.text = filter.query;
    } else if (filter.query.isEmpty && _keywordController.text.isNotEmpty) {
      _keywordController.clear();
    }
  }

  String _activePrimarySortField(PtiloUnifiedFilter filter) {
    final rules = filter.effectiveSortRules;
    if (rules.isNotEmpty) return rules.first.field;
    return switch (controller.localRankingSort) {
      'views' => 'views',
      'rate' => 'rate',
      'published' => 'published',
      'formula' => 'formula',
      _ => 'bookmarks',
    };
  }

  void _selectQuickSort(PtiloUnifiedFilter current, String field) {
    final existing = current.effectiveSortRules;
    final nextRules = existing.length > 1
        ? [
            PtiloSortRule(field: field, descending: true),
            ...existing.where((r) => r.field != field),
          ]
        : [PtiloSortRule(field: field, descending: true)];
    controller.setCollectionFilter(
      _scopeKey,
      current.copyWith(sortRules: nextRules, sort: 'default'),
    );
  }

  Future<void> _openFilterSheet(
    BuildContext context,
    PtiloUnifiedFilter current,
    int rawCount,
  ) {
    return showPtiloCollectionFilterSheet(
      context,
      initialFilter: current,
      title: '本地热度榜筛选与多维排序 · ${preset.name}',
      subtitle: '支持多条件优先级排序、综合公式权重与全部统一集合筛选维度',
      totalCount: rawCount,
      onApply: (next) => controller.setCollectionFilter(_scopeKey, next),
    );
  }

  Future<void> _openTimelineRangeDialog(
    BuildContext context,
    PtiloUnifiedFilter current,
  ) async {
    final result = await showPtiloExpressiveDateTimeRangeDialog(
      context,
      title: '榜单时间范围',
      subtitle: '仅筛选当前已采集的「${preset.name}」本地榜单作品',
      includeTime: false,
      allowUnrestricted: true,
      initialUnrestricted:
          current.timeRange == 'all' &&
          (current.startDate?.isEmpty ?? true) &&
          (current.endDate?.isEmpty ?? true),
      initialStart: current.startDate == null
          ? null
          : DateTime.tryParse(current.startDate!),
      initialEnd: current.endDate == null
          ? null
          : DateTime.tryParse(current.endDate!),
      confirmLabel: '应用范围',
    );
    if (result == null || !mounted) return;
    if (result.unrestricted) {
      controller.setCollectionFilter(
        _scopeKey,
        current.copyWith(
          timeRange: 'all',
          clearStartDate: true,
          clearEndDate: true,
        ),
      );
      return;
    }
    controller.setCollectionFilter(
      _scopeKey,
      current.copyWith(
        timeRange: 'custom',
        startDate: result.startIsoDate,
        clearStartDate: result.startIsoDate == null,
        endDate: result.endIsoDate,
        clearEndDate: result.endIsoDate == null,
      ),
    );
  }

  static String _fmtCompact(int value) {
    if (value >= 1000000) return '${(value / 1000000).toStringAsFixed(1)}M';
    if (value >= 10000) return '${(value / 10000).toStringAsFixed(1)}w';
    if (value >= 1000) return '${(value / 1000).toStringAsFixed(1)}k';
    return '$value';
  }

  String _metricBadgeText(PtiloArtworkItem art, String primaryField) {
    return switch (primaryField) {
      'views' => '${_fmtCompact(art.totalViews)} 览',
      'rate' =>
        art.totalViews > 0
            ? '${((art.bookmarkCount / art.totalViews) * 100).toStringAsFixed(1)}%'
            : '0%',
      'pages' => '${art.pageCount}P',
      _ => _fmtCompact(art.bookmarkCount),
    };
  }

  Future<void> _showWorkMetricsDialog(
    BuildContext context,
    PtiloArtworkItem art,
    int rank,
  ) {
    final scheme = Theme.of(context).colorScheme;
    final tt = Theme.of(context).textTheme;
    final ratePct = art.totalViews > 0
        ? ((art.bookmarkCount / art.totalViews) * 100).toStringAsFixed(2)
        : '0.00';
    return showVenireOverlay<void>(
      context: context,
      builder: (ctx) => Dialog(
        backgroundColor: scheme.surfaceContainerLow,
        shape: RoundedRectangleBorder(borderRadius: BorderRadius.circular(24)),
        child: ConstrainedBox(
          constraints: const BoxConstraints(maxWidth: 400),
          child: Padding(
            padding: const EdgeInsets.fromLTRB(20, 18, 20, 16),
            child: Column(
              mainAxisSize: MainAxisSize.min,
              crossAxisAlignment: CrossAxisAlignment.stretch,
              children: [
                Row(
                  children: [
                    Container(
                      padding: const EdgeInsets.symmetric(
                        horizontal: 10,
                        vertical: 4,
                      ),
                      decoration: BoxDecoration(
                        color: rank <= 3
                            ? scheme.primary
                            : scheme.secondaryContainer,
                        borderRadius: BorderRadius.circular(999),
                      ),
                      child: Text(
                        '#$rank',
                        style: tt.labelMedium?.copyWith(
                          color: rank <= 3
                              ? scheme.onPrimary
                              : scheme.onSecondaryContainer,
                          fontWeight: FontWeight.w800,
                        ),
                      ),
                    ),
                    const SizedBox(width: 10),
                    Expanded(
                      child: Column(
                        crossAxisAlignment: CrossAxisAlignment.start,
                        children: [
                          Text(
                            art.title,
                            maxLines: 1,
                            overflow: TextOverflow.ellipsis,
                            style: tt.titleMedium?.copyWith(
                              fontWeight: FontWeight.w800,
                            ),
                          ),
                          Text(
                            art.artistName,
                            maxLines: 1,
                            overflow: TextOverflow.ellipsis,
                            style: tt.bodySmall?.copyWith(
                              color: scheme.onSurfaceVariant,
                            ),
                          ),
                        ],
                      ),
                    ),
                  ],
                ),
                const SizedBox(height: 14),
                Container(
                  padding: const EdgeInsets.all(12),
                  decoration: BoxDecoration(
                    color: scheme.surfaceContainer,
                    borderRadius: BorderRadius.circular(18),
                  ),
                  child: Column(
                    children: [
                      _MetricStatRow(
                        label: '收藏数',
                        value: '${art.bookmarkCount}',
                      ),
                      _MetricStatRow(
                        label: '浏览量',
                        value: '${art.totalViews}',
                      ),
                      _MetricStatRow(label: '收藏率', value: '$ratePct%'),
                      _MetricStatRow(label: '页数', value: '${art.pageCount}P'),
                      if (art.createDate.isNotEmpty)
                        _MetricStatRow(
                          label: '投稿时间',
                          value: art.createDate.length >= 10
                              ? art.createDate.substring(0, 10)
                              : art.createDate,
                        ),
                    ],
                  ),
                ),
                const SizedBox(height: 14),
                Row(
                  mainAxisAlignment: MainAxisAlignment.end,
                  children: [
                    TextButton(
                      onPressed: () => Navigator.of(ctx).pop(),
                      child: const Text('关闭'),
                    ),
                    if (widget.onOpenDetail != null) ...[
                      const SizedBox(width: 8),
                      FilledButton(
                        onPressed: () {
                          Navigator.of(ctx).pop();
                          widget.onOpenDetail?.call(art);
                        },
                        child: const Text('查看作品'),
                      ),
                    ],
                  ],
                ),
              ],
            ),
          ),
        ),
      ),
    );
  }

  @override
  Widget build(BuildContext context) {
    final scheme = Theme.of(context).colorScheme;
    final tt = Theme.of(context).textTheme;
    final filter = controller.collectionFilterFor(_scopeKey);
    _syncKeywordController(filter);

    final rawItems = controller.localRankingItems;
    final items = controller.filterCollectionWithUnified(
      scope: 'local_ranking',
      scopeKey: _scopeKey,
      items: rawItems,
    );
    final total = controller.localRankingTotalCount > 0
        ? controller.localRankingTotalCount
        : (preset.collectedCount ?? rawItems.length);
    final primarySort = _activePrimarySortField(filter);
    final activeRules = filter.effectiveSortRules;
    final hasMultiSort = activeRules.length > 1;
    final sortChainLabel = hasMultiSort
        ? activeRules.map((r) => r.shortLabel).join(' › ')
        : '多条件排序';

    return Column(
      crossAxisAlignment: CrossAxisAlignment.stretch,
      children: [
        // 1. Expressive 摘要与可视化采集控制区
        PtiloLocalRankingRunControls(
          controller: controller,
          preset: preset,
          total: total,
          rawCount: rawItems.length,
          filteredCount: items.length,
        ),
        const SizedBox(height: 10),
        // 2. 排序、多条件优先级链、榜内检索与统一全部筛选
        Container(
          padding: const EdgeInsets.fromLTRB(12, 10, 12, 10),
          decoration: BoxDecoration(
            color: scheme.surfaceContainerLow,
            borderRadius: BorderRadius.circular(20),
            border: Border.all(
              color: scheme.outlineVariant.withValues(alpha: 0.3),
            ),
          ),
          child: Column(
            crossAxisAlignment: CrossAxisAlignment.stretch,
            children: [
              Wrap(
                spacing: 8,
                runSpacing: 8,
                crossAxisAlignment: WrapCrossAlignment.center,
                children: [
                  ConnectedButtonGroup.singleSelect<String>(
                    size: ConnectedButtonSize.xs,
                    selected: primarySort,
                    onChanged: (key) => _selectQuickSort(filter, key),
                    options: [
                      for (final (key, label) in _quickSorts)
                        ConnectedButtonOption<String>(
                          value: key,
                          label: Text(label),
                        ),
                    ],
                  ),
                  FilledButton.tonalIcon(
                    key: const ValueKey('ptilo_local_ranking_multi_sort_btn'),
                    style: FilledButton.styleFrom(
                      visualDensity: VisualDensity.compact,
                      backgroundColor: hasMultiSort
                          ? scheme.primaryContainer
                          : scheme.surfaceContainerHigh,
                      foregroundColor: hasMultiSort
                          ? scheme.onPrimaryContainer
                          : scheme.onSurface,
                    ),
                    onPressed: () =>
                        _openFilterSheet(context, filter, rawItems.length),
                    icon: const Icon(Icons.sort_rounded, size: 16),
                    label: Text(sortChainLabel),
                  ),
                  SizedBox(
                    width: 190,
                    child: TextField(
                      key: const ValueKey('ptilo_local_ranking_keyword_input'),
                      controller: _keywordController,
                      decoration: InputDecoration(
                        isDense: true,
                        hintText: '榜内关键词 / -排除',
                        prefixIcon: const Icon(Icons.search_rounded, size: 16),
                        suffixIcon: _keywordController.text.isEmpty
                            ? null
                            : IconButton(
                                icon: const Icon(Icons.close_rounded, size: 14),
                                onPressed: () {
                                  _keywordController.clear();
                                  controller.setCollectionFilter(
                                    _scopeKey,
                                    filter.copyWith(query: ''),
                                  );
                                },
                              ),
                        contentPadding: const EdgeInsets.symmetric(
                          horizontal: 10,
                          vertical: 8,
                        ),
                        border: OutlineInputBorder(
                          borderRadius: BorderRadius.circular(999),
                        ),
                      ),
                      onChanged: (kw) => controller.setCollectionFilter(
                        _scopeKey,
                        filter.copyWith(query: kw),
                      ),
                      onSubmitted: (kw) => controller.setCollectionFilter(
                        _scopeKey,
                        filter.copyWith(query: kw),
                      ),
                    ),
                  ),
                  PtiloCollectionFilterButton(
                    controller: controller,
                    scopeKey: _scopeKey,
                    title: '本地热度榜筛选与多维排序 · ${preset.name}',
                    subtitle: '支持多条件优先级排序、综合公式权重与全部统一集合筛选维度',
                    totalCount: rawItems.length,
                    label: '全部筛选',
                  ),
                ],
              ),
              const SizedBox(height: 10),
              // 3. CMP `PresetRankingTimelineTrack` 可视化时间轴里程碑轨道
              _PresetRankingTimelineTrack(
                selectedTimeRange: filter.timeRange,
                startDate: filter.startDate,
                endDate: filter.endDate,
                milestones: _timelineMilestones,
                onSelectMilestone: (rangeKey) => controller.setCollectionFilter(
                  _scopeKey,
                  filter.copyWith(
                    timeRange: rangeKey,
                    clearStartDate: true,
                    clearEndDate: true,
                  ),
                ),
                onOpenCustomRange: () =>
                    _openTimelineRangeDialog(context, filter),
              ),
              if (filter.isActive) ...[
                const SizedBox(height: 8),
                PtiloCollectionActiveFilterChips(
                  controller: controller,
                  scopeKey: _scopeKey,
                  totalCount: rawItems.length,
                  filteredCount: items.length,
                ),
              ],
            ],
          ),
        ),
        const SizedBox(height: 12),
        // 4. 榜单作品流 / 瀑布流
        if (controller.loadingLocalRanking)
          const Padding(
            padding: EdgeInsets.symmetric(vertical: 28),
            child: Center(child: M3EProgressIndicator.circular()),
          )
        else if (items.isEmpty)
          Container(
            padding: const EdgeInsets.symmetric(horizontal: 20, vertical: 28),
            decoration: BoxDecoration(
              color: scheme.surfaceContainerLow,
              borderRadius: BorderRadius.circular(22),
            ),
            child: Column(
              children: [
                Icon(
                  rawItems.isEmpty
                      ? Icons.local_fire_department_outlined
                      : Icons.filter_alt_off_rounded,
                  size: 32,
                  color: scheme.onSurfaceVariant,
                ),
                const SizedBox(height: 8),
                Text(
                  rawItems.isEmpty
                      ? '当前预设还没有本地采集作品。点击上方「首次补采」或「自定义补采」即可从 Pixiv 抓取并纳入云同步。'
                      : '当前筛选条件下没有匹配作品，可点击上方胶囊清除部分条件。',
                  textAlign: TextAlign.center,
                  style: tt.bodySmall?.copyWith(color: scheme.onSurfaceVariant),
                ),
              ],
            ),
          )
        else
          LayoutBuilder(
            builder: (context, constraints) {
              final layout = controller.layoutModeFor('ranking');
              final spacing = resolvePtiloGridSpacing(context);
              void handleOpenArtist(String artistId, String artistName) {
                if (widget.onOpenArtist != null) {
                  widget.onOpenArtist!(artistId, artistName);
                } else {
                  controller.openArtistBubble(artistId, artistName);
                }
              }

              if (layout == PtiloFeedLayoutMode.stream) {
                return ListView.separated(
                  shrinkWrap: true,
                  physics: const NeverScrollableScrollPhysics(),
                  itemCount: items.length,
                  separatorBuilder: (_, _) => SizedBox(height: spacing + 2),
                  itemBuilder: (context, idx) {
                    final art = items[idx];
                    return Center(
                      child: ConstrainedBox(
                        constraints: const BoxConstraints(
                          maxWidth: kPtiloSocialFeedMaxWidth,
                        ),
                        child: PtiloSocialIllustPost(
                          key: ValueKey('local_ranking_stream_${art.id}'),
                          artwork: art,
                          client: controller.client,
                          sourcePrefix: 'local_ranking',
                          bookmarkCue: controller.bookmarkCue,
                          bookmarked: controller.bookmarkedIds.contains(art.id),
                          isKept: controller.keptIds.contains(art.numericId),
                          favoriteTags: controller.favoriteTags,
                          blockedTags: controller.mutedTags.toSet(),
                          onOpenDetail: () => widget.onOpenDetail?.call(art),
                          onToggleBookmark: () =>
                              controller.toggleBookmark(art),
                          onToggleKeep: () => controller.toggleKeep(art),
                          onOpenArtist: () =>
                              handleOpenArtist(art.artistId, art.artistName),
                          onQuickDownload: () =>
                              controller.enqueueDownload(art),
                          onToggleFavoriteTag: controller.toggleFavoriteTag,
                          onToggleMuteTag: (tag) =>
                              controller.mutedTags.contains(tag)
                              ? controller.removeMuteTag(tag)
                              : controller.addMuteTag(tag),
                          onOpenInBubble: () =>
                              controller.pinArtworkToBubble(art),
                        ),
                      ),
                    );
                  },
                );
              }

              final cols = resolvePtiloWaterfallColumns(
                context,
                width: constraints.maxWidth,
                layoutMode: layout,
                densityOffset: controller.densityOffset,
              );
              return GridView.builder(
                shrinkWrap: true,
                physics: const NeverScrollableScrollPhysics(),
                gridDelegate: SliverGridDelegateWithFixedCrossAxisCount(
                  crossAxisCount: cols,
                  mainAxisSpacing: spacing,
                  crossAxisSpacing: spacing,
                  childAspectRatio: 0.78,
                ),
                itemCount: items.length,
                itemBuilder: (context, idx) {
                  final art = items[idx];
                  final rank = idx + 1;
                  return Stack(
                    fit: StackFit.expand,
                    children: [
                      PtiloOverlayArtworkCard(
                        artwork: art,
                        onOpenInBubble: () =>
                            controller.pinArtworkToBubble(art),
                        client: controller.client,
                        sourcePrefix: 'local_ranking',
                        bookmarkCue: controller.bookmarkCue,
                        bookmarked: controller.bookmarkedIds.contains(art.id),
                        isKept: controller.keptIds.contains(art.numericId),
                        infoStyle: controller.cardInfoStyle,
                        enableMultiCarousel:
                            controller.masonryMultiImageCarousel,
                        enableDragFollow: controller.cardDragFollow,
                        aspectRatio: computePtiloAspectRatio(
                          width: art.width,
                          height: art.height,
                          mode: layout == PtiloFeedLayoutMode.grid
                              ? PtiloCardAspectMode.square
                              : controller.cardAspectMode,
                        ),
                        favoriteTags: controller.favoriteTags,
                        blockedTags: controller.mutedTags.toSet(),
                        onOpenDetail: () => widget.onOpenDetail?.call(art),
                        onToggleBookmark: () => controller.toggleBookmark(art),
                        onOpenArtist: () =>
                            handleOpenArtist(art.artistId, art.artistName),
                        onQuickDownload: () => controller.enqueueDownload(art),
                      ),
                      // CMP `PresetRankBadgeOverlay`：右上角高对比排名 + 指标角标（点击查看快照）
                      Positioned(
                        top: 8,
                        right: 8,
                        child: _PresetRankBadgeOverlay(
                          rank: rank,
                          metricText: _metricBadgeText(art, primarySort),
                          onTap: () =>
                              _showWorkMetricsDialog(context, art, rank),
                        ),
                      ),
                    ],
                  );
                },
              );
            },
          ),
      ],
    );
  }
}

/// CMP `PresetRankingTimelineTrack` 复刻与优化：
/// 可视化时间里程碑轨道（`全部 — 24h — 1周 — 1月 — 半年 — 1年`）+ 自定义时间范围弹窗胶囊。
class _PresetRankingTimelineTrack extends StatelessWidget {
  const _PresetRankingTimelineTrack({
    required this.selectedTimeRange,
    required this.startDate,
    required this.endDate,
    required this.milestones,
    required this.onSelectMilestone,
    required this.onOpenCustomRange,
  });

  final String selectedTimeRange;
  final String? startDate;
  final String? endDate;
  final List<(String, String)> milestones;
  final ValueChanged<String> onSelectMilestone;
  final VoidCallback onOpenCustomRange;

  @override
  Widget build(BuildContext context) {
    final scheme = Theme.of(context).colorScheme;
    final tt = Theme.of(context).textTheme;
    final isCustom =
        selectedTimeRange == 'custom' ||
        (startDate?.isNotEmpty ?? false) ||
        (endDate?.isNotEmpty ?? false);
    final selectedIdx = isCustom
        ? -1
        : milestones.indexWhere((m) => m.$1 == selectedTimeRange);

    String customLabel() {
      if (!isCustom) return '时间范围';
      final s = (startDate?.isNotEmpty ?? false) ? startDate! : '不限';
      final e = (endDate?.isNotEmpty ?? false) ? endDate! : '至今';
      final shortS = s.length == 10 ? s.substring(5) : s;
      final shortE = e.length == 10 ? e.substring(5) : e;
      return '$shortS ~ $shortE';
    }

    return Row(
      key: const ValueKey('ptilo_local_ranking_timeline_track'),
      children: [
        Expanded(
          child: SingleChildScrollView(
            scrollDirection: Axis.horizontal,
            child: Row(
              children: [
                for (var i = 0; i < milestones.length; i++) ...[
                  if (i > 0)
                    Container(
                      width: 14,
                      height: 2.5,
                      decoration: BoxDecoration(
                        color: selectedIdx >= i
                            ? scheme.primary.withValues(alpha: 0.7)
                            : scheme.outlineVariant.withValues(alpha: 0.55),
                        borderRadius: BorderRadius.circular(999),
                      ),
                    ),
                  Material(
                    color: selectedIdx == i
                        ? scheme.primaryContainer
                        : scheme.surfaceContainerHigh,
                    borderRadius: BorderRadius.circular(999),
                    clipBehavior: Clip.antiAlias,
                    child: InkWell(
                      key: ValueKey(
                        'ptilo_timeline_milestone_${milestones[i].$1}',
                      ),
                      onTap: () => onSelectMilestone(milestones[i].$1),
                      child: Padding(
                        padding: const EdgeInsets.symmetric(
                          horizontal: 10,
                          vertical: 5,
                        ),
                        child: Row(
                          mainAxisSize: MainAxisSize.min,
                          children: [
                            Container(
                              width: 6,
                              height: 6,
                              decoration: BoxDecoration(
                                shape: BoxShape.circle,
                                color: selectedIdx == i
                                    ? scheme.primary
                                    : scheme.outline.withValues(alpha: 0.6),
                              ),
                            ),
                            const SizedBox(width: 5),
                            Text(
                              milestones[i].$2,
                              style: tt.labelSmall?.copyWith(
                                fontWeight: selectedIdx == i
                                    ? FontWeight.w800
                                    : FontWeight.w600,
                                color: selectedIdx == i
                                    ? scheme.onPrimaryContainer
                                    : scheme.onSurfaceVariant,
                              ),
                            ),
                          ],
                        ),
                      ),
                    ),
                  ),
                ],
              ],
            ),
          ),
        ),
        const SizedBox(width: 8),
        Material(
          color: isCustom
              ? scheme.tertiaryContainer
              : scheme.surfaceContainerHigh,
          borderRadius: BorderRadius.circular(999),
          clipBehavior: Clip.antiAlias,
          child: InkWell(
            key: const ValueKey('ptilo_local_ranking_time_range_btn'),
            onTap: onOpenCustomRange,
            child: Padding(
              padding: const EdgeInsets.symmetric(horizontal: 10, vertical: 6),
              child: Row(
                mainAxisSize: MainAxisSize.min,
                children: [
                  Icon(
                    Icons.date_range_rounded,
                    size: 14,
                    color: isCustom
                        ? scheme.onTertiaryContainer
                        : scheme.onSurfaceVariant,
                  ),
                  const SizedBox(width: 4),
                  Text(
                    customLabel(),
                    style: tt.labelSmall?.copyWith(
                      fontWeight: isCustom ? FontWeight.w800 : FontWeight.w600,
                      color: isCustom
                          ? scheme.onTertiaryContainer
                          : scheme.onSurface,
                    ),
                  ),
                ],
              ),
            ),
          ),
        ),
      ],
    );
  }
}

class _PresetRankBadgeOverlay extends StatelessWidget {
  const _PresetRankBadgeOverlay({
    required this.rank,
    required this.metricText,
    required this.onTap,
  });

  final int rank;
  final String metricText;
  final VoidCallback onTap;

  @override
  Widget build(BuildContext context) {
    final scheme = Theme.of(context).colorScheme;
    final tt = Theme.of(context).textTheme;
    final isTop3 = rank <= 3;
    final bg = switch (rank) {
      1 => scheme.primary,
      2 => scheme.secondary,
      3 => scheme.tertiary,
      _ => Colors.black.withValues(alpha: 0.62),
    };
    final fg = switch (rank) {
      1 => scheme.onPrimary,
      2 => scheme.onSecondary,
      3 => scheme.onTertiary,
      _ => Colors.white,
    };

    return Material(
      color: bg,
      borderRadius: BorderRadius.circular(999),
      elevation: isTop3 ? 2 : 0,
      clipBehavior: Clip.antiAlias,
      child: InkWell(
        onTap: onTap,
        child: Padding(
          padding: EdgeInsets.symmetric(
            horizontal: isTop3 ? 9 : 7,
            vertical: isTop3 ? 4 : 3,
          ),
          child: Text(
            isTop3 ? '#$rank · $metricText' : '#$rank',
            style: tt.labelSmall?.copyWith(
              color: fg,
              fontWeight: FontWeight.w800,
              fontSize: isTop3 ? 11 : 10.5,
            ),
          ),
        ),
      ),
    );
  }
}

class _MetricStatRow extends StatelessWidget {
  const _MetricStatRow({required this.label, required this.value});

  final String label;
  final String value;

  @override
  Widget build(BuildContext context) {
    final scheme = Theme.of(context).colorScheme;
    final tt = Theme.of(context).textTheme;
    return Padding(
      padding: const EdgeInsets.symmetric(vertical: 4),
      child: Row(
        children: [
          Text(
            label,
            style: tt.bodySmall?.copyWith(color: scheme.onSurfaceVariant),
          ),
          const Spacer(),
          Text(
            value,
            style: tt.labelLarge?.copyWith(fontWeight: FontWeight.w700),
          ),
        ],
      ),
    );
  }
}
