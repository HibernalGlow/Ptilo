import 'package:flutter/material.dart' hide WidgetSpan;
import 'package:ptilo_bridge/ptilo_bridge.dart';
import 'package:venire_design_system/venire_design_system.dart';
import 'package:venire_widget_board/venire_widget_board.dart';

import 'package:ptilo_flutter/i18n/strings.g.dart';

import 'package:ptilo_flutter/features/detail/ptilo_action_controls.dart';
import 'package:ptilo_flutter/core/ptilo_async_image.dart';
import 'package:ptilo_flutter/features/dialogs/ptilo_booru_and_filter_dialogs.dart';
import 'package:ptilo_flutter/features/discover/ptilo_local_ranking_board.dart';
import 'package:ptilo_flutter/features/search/ptilo_search_board_widgets.dart';
import 'package:ptilo_flutter/workspace/ptilo_workspace_controller.dart';

/// 5. 「热门标签趋势」小组件（4×2，PRIMARY，1:1 对齐 `TrendingTagsWidgetContent`）
class PtiloSearchTrendingTagsWidgetCard extends StatelessWidget {
  const PtiloSearchTrendingTagsWidgetCard({
    super.key,
    required this.controller,
    required this.isCompact,
    required this.onSearchTag,
    this.isEditing = false,
  });

  final PtiloWorkspaceController controller;
  final bool isCompact;
  final ValueChanged<String> onSearchTag;
  final bool isEditing;

  static const _fallbackTrending = [
    ('オリジナル', '原创', Color(0xFF47573D), Color(0xFF202A1B)),
    ('風景', '风景', Color(0xFF1E5E63), Color(0xFF0E2C2F)),
    ('アークナイツ', '明日方舟', Color(0xFF4F5D75), Color(0xFF212836)),
    ('厚塗り', '厚涂', Color(0xFF5A6B36), Color(0xFF232C18)),
    ('女の子', '少女', Color(0xFF3E631D), Color(0xFF1B2B0D)),
    ('サイバーパンク', '赛博雨夜', Color(0xFF2D6C70), Color(0xFF143235)),
  ];

  @override
  Widget build(BuildContext context) {
    final liveTags = controller.trendingTags;
    final total = liveTags.isNotEmpty
        ? liveTags.length
        : _fallbackTrending.length;

    return PtiloSearchWidgetCardShell(
      widgetId: 'search_trending_tags',
      icon: Icons.palette_rounded,
      title: '热门标签趋势',
      subtitle: isCompact ? null : '全站实时热门标签 · 点击快速检索',
      badgeText: '$total 个趋势',
      accentRole: WidgetAccentRole.primary,
      isEditing: isEditing,
      child: LayoutBuilder(
        builder: (context, constraints) {
          final minCell = isCompact ? 130.0 : 148.0;
          final crossCount = (constraints.maxWidth / minCell).floor().clamp(
            2,
            6,
          );
          final itemCount = liveTags.isNotEmpty
              ? liveTags.length.clamp(0, 12)
              : _fallbackTrending.length;

          return GridView.builder(
            shrinkWrap: true,
            physics: const NeverScrollableScrollPhysics(),
            gridDelegate: SliverGridDelegateWithFixedCrossAxisCount(
              crossAxisCount: crossCount,
              mainAxisSpacing: 8,
              crossAxisSpacing: 8,
              childAspectRatio: 1.15,
            ),
            itemCount: itemCount,
            itemBuilder: (context, idx) {
              if (liveTags.isNotEmpty) {
                final item = liveTags[idx];
                final colors =
                    _fallbackTrending[idx % _fallbackTrending.length];
                return _TrendingTagCoverTile(
                  tag: item.tag,
                  translatedName: item.translatedName,
                  previewUrl: item.previewUrl,
                  topColor: colors.$3,
                  bottomColor: colors.$4,
                  controller: controller,
                  onTap: () => onSearchTag(item.tag),
                );
              }
              final fb = _fallbackTrending[idx];
              return _TrendingTagCoverTile(
                tag: fb.$1,
                translatedName: fb.$2,
                previewUrl: '',
                topColor: fb.$3,
                bottomColor: fb.$4,
                controller: controller,
                onTap: () => onSearchTag(fb.$2),
              );
            },
          );
        },
      ),
    );
  }
}

class _TrendingTagCoverTile extends StatelessWidget {
  const _TrendingTagCoverTile({
    required this.tag,
    required this.translatedName,
    required this.previewUrl,
    required this.topColor,
    required this.bottomColor,
    required this.controller,
    required this.onTap,
  });

  final String tag;
  final String? translatedName;
  final String previewUrl;
  final Color topColor;
  final Color bottomColor;
  final PtiloWorkspaceController controller;
  final VoidCallback onTap;

  @override
  Widget build(BuildContext context) {
    return Material(
      borderRadius: BorderRadius.circular(18),
      clipBehavior: Clip.antiAlias,
      child: InkWell(
        onTap: onTap,
        child: Stack(
          fit: StackFit.expand,
          children: [
            PtiloAsyncImage(
              url: previewUrl,
              client: controller.client,
              fit: BoxFit.cover,
              fallbackTopColor: topColor,
              fallbackBottomColor: bottomColor,
            ),
            Align(
              alignment: Alignment.bottomLeft,
              child: Container(
                width: double.infinity,
                color: Colors.black.withValues(alpha: 0.58),
                padding: const EdgeInsets.symmetric(horizontal: 8, vertical: 6),
                child: Column(
                  mainAxisSize: MainAxisSize.min,
                  crossAxisAlignment: CrossAxisAlignment.start,
                  children: [
                    Text(
                      '#$tag',
                      maxLines: 1,
                      overflow: TextOverflow.ellipsis,
                      style: Theme.of(context).textTheme.labelMedium?.copyWith(
                        color: Colors.white,
                        fontWeight: FontWeight.w700,
                      ),
                    ),
                    if (translatedName != null &&
                        translatedName!.isNotEmpty &&
                        translatedName != tag)
                      Text(
                        translatedName!,
                        maxLines: 1,
                        overflow: TextOverflow.ellipsis,
                        style: Theme.of(context).textTheme.labelSmall?.copyWith(
                          color: Colors.white.withValues(alpha: 0.82),
                        ),
                      ),
                  ],
                ),
              ),
            ),
          ],
        ),
      ),
    );
  }
}

/// Tab 2: 「本地」离线热度采集榜与按需标签池小库（对齐 CMP `PtiloLocalRankingContent` + `SharedLocalCollectionPoolDialog`）。
class PtiloSearchLocalTabContent extends StatelessWidget {
  const PtiloSearchLocalTabContent({
    super.key,
    required this.controller,
    required this.poolSeedController,
    required this.onGoToSearch,
    required this.onApplyPreset,
    this.onOpenDetail,
    this.onOpenArtist,
  });

  final PtiloWorkspaceController controller;
  final TextEditingController poolSeedController;
  final VoidCallback onGoToSearch;
  final ValueChanged<PtiloSearchPreset> onApplyPreset;
  final ValueChanged<PtiloArtworkItem>? onOpenDetail;
  final void Function(String artistId, String artistName)? onOpenArtist;

  @override
  Widget build(BuildContext context) {
    final scheme = Theme.of(context).colorScheme;
    final presets = controller.searchPresets;

    final heroPreset = presets.isEmpty
        ? null
        : presets.firstWhere(
            (p) => p.id == controller.activeSearchPresetId,
            orElse: () => presets.first,
          );

    return Column(
      crossAxisAlignment: CrossAxisAlignment.stretch,
      children: [
        PtiloSearchWidgetCardShell(
          widgetId: 'local_ranking_strip',
          icon: Icons.leaderboard_rounded,
          title: '选择本地热度预设',
          subtitle: '先选定预设再加载榜单与恢复阅读进度',
          badgeText: presets.isNotEmpty ? '${presets.length} 个' : null,
          accentRole: WidgetAccentRole.secondary,
          child: presets.isEmpty
              ? Row(
                  children: [
                    Expanded(
                      child: Text(
                        '暂无搜索预设。请先在「搜索」中保存预设，即可在此切换并生成本地热度榜。',
                        style: Theme.of(context).textTheme.bodySmall?.copyWith(
                          color: scheme.onSurfaceVariant,
                        ),
                      ),
                    ),
                    FilledButton.tonal(
                      onPressed: onGoToSearch,
                      child: const Text('去搜索'),
                    ),
                  ],
                )
              : Column(
                  crossAxisAlignment: CrossAxisAlignment.stretch,
                  children: [
                    if (heroPreset != null)
                      Material(
                        color: scheme.primaryContainer,
                        borderRadius: BorderRadius.circular(18),
                        clipBehavior: Clip.antiAlias,
                        child: InkWell(
                          onTap: () => controller.loadLocalRankingForPreset(
                            heroPreset.id,
                          ),
                          child: Padding(
                            padding: const EdgeInsets.symmetric(
                              horizontal: 14,
                              vertical: 12,
                            ),
                            child: Row(
                              children: [
                                Container(
                                  width: 36,
                                  height: 36,
                                  decoration: BoxDecoration(
                                    color: scheme.primary.withValues(
                                      alpha: 0.16,
                                    ),
                                    borderRadius: BorderRadius.circular(12),
                                  ),
                                  alignment: Alignment.center,
                                  child: Icon(
                                    Icons.auto_awesome_rounded,
                                    size: 18,
                                    color: scheme.onPrimaryContainer,
                                  ),
                                ),
                                const SizedBox(width: 12),
                                Expanded(
                                  child: Column(
                                    crossAxisAlignment:
                                        CrossAxisAlignment.start,
                                    children: [
                                      Row(
                                        children: [
                                          Text(
                                            '上次浏览',
                                            style: Theme.of(context)
                                                .textTheme
                                                .labelSmall
                                                ?.copyWith(
                                                  color:
                                                      scheme.onPrimaryContainer,
                                                  fontWeight: FontWeight.w600,
                                                ),
                                          ),
                                          if (heroPreset.unreadNewCount > 0) ...[
                                            const SizedBox(width: 6),
                                            Container(
                                              padding:
                                                  const EdgeInsets.symmetric(
                                                    horizontal: 6,
                                                    vertical: 1,
                                                  ),
                                              decoration: BoxDecoration(
                                                color: scheme.primary,
                                                borderRadius:
                                                    BorderRadius.circular(999),
                                              ),
                                              child: Text(
                                                '+${heroPreset.unreadNewCount}',
                                                style: Theme.of(context)
                                                    .textTheme
                                                    .labelSmall
                                                    ?.copyWith(
                                                      color: scheme.onPrimary,
                                                      fontWeight:
                                                          FontWeight.w700,
                                                    ),
                                              ),
                                            ),
                                          ],
                                        ],
                                      ),
                                      const SizedBox(height: 2),
                                      Text(
                                        heroPreset.name,
                                        maxLines: 1,
                                        overflow: TextOverflow.ellipsis,
                                        style: Theme.of(context)
                                            .textTheme
                                            .titleSmall
                                            ?.copyWith(
                                              color: scheme.onPrimaryContainer,
                                              fontWeight: FontWeight.w800,
                                            ),
                                      ),
                                      Text(
                                        '上次 ${heroPreset.collectedCount ?? 0} 项 · ${heroPreset.autoCheckEnabled ? '自动监测' : '已暂停'}',
                                        style: Theme.of(context)
                                            .textTheme
                                            .labelSmall
                                            ?.copyWith(
                                              color: scheme.onPrimaryContainer
                                                  .withValues(alpha: 0.78),
                                            ),
                                      ),
                                    ],
                                  ),
                                ),
                                const SizedBox(width: 10),
                                FilledButton(
                                  key: const ValueKey(
                                    'ptilo_local_ranking_hero_collect_btn',
                                  ),
                                  onPressed: controller.collectingLocalRanking
                                      ? null
                                      : () => controller
                                            .collectLocalRankingForPreset(
                                              heroPreset.id,
                                            ),
                                  style: FilledButton.styleFrom(
                                    shape: const StadiumBorder(),
                                    visualDensity: VisualDensity.compact,
                                  ),
                                  child: Text(
                                    controller.collectingLocalRanking
                                        ? '采集中...'
                                        : '采集更新',
                                  ),
                                ),
                              ],
                            ),
                          ),
                        ),
                      ),
                    const SizedBox(height: 12),
                    Text(
                      '全部预设',
                      style: Theme.of(context).textTheme.labelMedium?.copyWith(
                        color: scheme.onSurfaceVariant,
                        fontWeight: FontWeight.w700,
                      ),
                    ),
                    const SizedBox(height: 6),
                    for (final preset in presets)
                      Padding(
                        padding: const EdgeInsets.only(bottom: 6),
                        child: Material(
                          color: controller.activeSearchPresetId == preset.id
                              ? scheme.secondaryContainer.withValues(
                                  alpha: 0.55,
                                )
                              : scheme.surfaceContainerHigh.withValues(
                                  alpha: 0.6,
                                ),
                          borderRadius: BorderRadius.circular(14),
                          clipBehavior: Clip.antiAlias,
                          child: InkWell(
                            onTap: () => controller.loadLocalRankingForPreset(
                              preset.id,
                            ),
                            child: Padding(
                              padding: const EdgeInsets.symmetric(
                                horizontal: 12,
                                vertical: 10,
                              ),
                              child: Row(
                                children: [
                                  Icon(
                                    Icons.bookmark_rounded,
                                    size: 16,
                                    color: scheme.primary,
                                  ),
                                  const SizedBox(width: 10),
                                  Expanded(
                                    child: Column(
                                      crossAxisAlignment:
                                          CrossAxisAlignment.start,
                                      children: [
                                        Row(
                                          children: [
                                            Flexible(
                                              child: Text(
                                                preset.name,
                                                maxLines: 1,
                                                overflow: TextOverflow.ellipsis,
                                                style: Theme.of(context)
                                                    .textTheme
                                                    .labelLarge
                                                    ?.copyWith(
                                                      fontWeight:
                                                          FontWeight.w700,
                                                    ),
                                              ),
                                            ),
                                            if (preset.id ==
                                                heroPreset?.id) ...[
                                              const SizedBox(width: 6),
                                              Container(
                                                padding:
                                                    const EdgeInsets.symmetric(
                                                      horizontal: 6,
                                                      vertical: 1,
                                                    ),
                                                decoration: BoxDecoration(
                                                  color:
                                                      scheme.secondaryContainer,
                                                  borderRadius:
                                                      BorderRadius.circular(
                                                        999,
                                                      ),
                                                ),
                                                child: Text(
                                                  '上次',
                                                  style: Theme.of(context)
                                                      .textTheme
                                                      .labelSmall
                                                      ?.copyWith(
                                                        color: scheme
                                                            .onSecondaryContainer,
                                                        fontWeight:
                                                            FontWeight.w700,
                                                      ),
                                                ),
                                              ),
                                            ],
                                            if (preset.unreadNewCount > 0) ...[
                                              const SizedBox(width: 5),
                                              Container(
                                                padding:
                                                    const EdgeInsets.symmetric(
                                                      horizontal: 6,
                                                      vertical: 1,
                                                    ),
                                                decoration: BoxDecoration(
                                                  color: scheme.primary,
                                                  borderRadius:
                                                      BorderRadius.circular(
                                                        999,
                                                      ),
                                                ),
                                                child: Text(
                                                  '+${preset.unreadNewCount}',
                                                  style: Theme.of(context)
                                                      .textTheme
                                                      .labelSmall
                                                      ?.copyWith(
                                                        color: scheme.onPrimary,
                                                        fontWeight:
                                                            FontWeight.w700,
                                                      ),
                                                ),
                                              ),
                                            ],
                                          ],
                                        ),
                                        Text(
                                          '上次 ${preset.collectedCount ?? 0} 项 · ${preset.autoCheckEnabled ? '自动监测' : '已暂停'}',
                                          style: Theme.of(context)
                                              .textTheme
                                              .labelSmall
                                              ?.copyWith(
                                                color: scheme.onSurfaceVariant,
                                              ),
                                        ),
                                      ],
                                    ),
                                  ),
                                  TextButton(
                                    onPressed: () => onApplyPreset(preset),
                                    style: TextButton.styleFrom(
                                      visualDensity: VisualDensity.compact,
                                      padding: const EdgeInsets.symmetric(
                                        horizontal: 8,
                                      ),
                                    ),
                                    child: const Text('在线搜'),
                                  ),
                                  IconButton(
                                    tooltip: '采集本地榜',
                                    visualDensity: VisualDensity.compact,
                                    onPressed: controller.collectingLocalRanking
                                        ? null
                                        : () => controller
                                              .collectLocalRankingForPreset(
                                                preset.id,
                                              ),
                                    icon: const Icon(
                                      Icons.sync_rounded,
                                      size: 16,
                                    ),
                                  ),
                                ],
                              ),
                            ),
                          ),
                        ),
                      ),
                  ],
                ),
        ),
        if (heroPreset != null) ...[
          const SizedBox(height: 12),
          PtiloLocalRankingCollectedBoard(
            controller: controller,
            preset: heroPreset,
            onOpenDetail: onOpenDetail,
            onOpenArtist: onOpenArtist,
          ),
        ],
        const SizedBox(height: 12),
        PtiloSearchWidgetCardShell(
          widgetId: 'local_tag_pools',
          icon: Icons.storage_rounded,
          title: '按需标签池小库',
          subtitle: '纯血 Kotlin 5 表倒排索引 · 绕开 Danbooru/Moebooru 标签上限',
          badgeText: '${controller.localPools.length} 个池',
          accentRole: WidgetAccentRole.primary,
          child: Column(
            crossAxisAlignment: CrossAxisAlignment.stretch,
            children: [
              Row(
                children: [
                  Expanded(
                    child: TextField(
                      key: const ValueKey('ptilo_pool_seed_input'),
                      controller: poolSeedController,
                      decoration: InputDecoration(
                        isDense: true,
                        hintText:
                            t.ptilo.enter_a_seed_tag_e_g_ptilopsis_arknights,
                        border: OutlineInputBorder(
                          borderRadius: BorderRadius.circular(14),
                        ),
                      ),
                    ),
                  ),
                  const SizedBox(width: 8),
                  FilledButton(
                    key: const ValueKey('ptilo_pool_create_btn'),
                    onPressed: () async {
                      final seed = poolSeedController.text.trim();
                      if (seed.isEmpty) return;
                      await controller.createLocalPool(
                        sourceId: 'danbooru',
                        seedQuery: seed,
                        name: t.ptilo.tag_pool_seed(ph1: seed),
                      );
                      poolSeedController.clear();
                    },
                    child: Text(t.ptilo.create_tag_pool),
                  ),
                  const SizedBox(width: 6),
                  TextButton.icon(
                    onPressed: () =>
                        showSharedLocalCollectionPoolSheet(context, controller),
                    icon: const Icon(Icons.layers_rounded, size: 16),
                    label: const Text('管理全部'),
                  ),
                ],
              ),
              const SizedBox(height: 8),
              for (final pool in controller.localPools)
                ListTile(
                  dense: true,
                  contentPadding: EdgeInsets.zero,
                  leading: const Icon(Icons.storage_rounded),
                  title: Text('${pool.name} (${pool.sourceId})'),
                  subtitle: Text(
                    t.ptilo
                        .seed_pool_seedquery_status_pool_status_collected_pool_artworkcount(
                          ph1: pool.seedQuery,
                          ph2: pool.status,
                          ph3: pool.artworkCount,
                        ),
                  ),
                  trailing: IconButton(
                    icon: const Icon(Icons.delete_outline_rounded),
                    onPressed: () => controller.deleteLocalPool(pool.poolId),
                  ),
                ),
            ],
          ),
        ),
      ],
    );
  }
}

/// 1:1 对齐 `08_search_results.png` 底部匹配画师横向胶囊条（`<- ->` 箭头 + 画师头像胶囊）。
class PtiloSearchMatchedArtistsStrip extends StatefulWidget {
  const PtiloSearchMatchedArtistsStrip({
    super.key,
    required this.artworks,
    required this.onOpenArtist,
  });

  final List<PtiloArtworkItem> artworks;
  final void Function(String artistId, String artistName) onOpenArtist;

  @override
  State<PtiloSearchMatchedArtistsStrip> createState() =>
      _PtiloSearchMatchedArtistsStripState();
}

class _PtiloSearchMatchedArtistsStripState
    extends State<PtiloSearchMatchedArtistsStrip> {
  final ScrollController _scrollController = ScrollController();

  @override
  void dispose() {
    _scrollController.dispose();
    super.dispose();
  }

  void _stepScroll(double delta) {
    if (!_scrollController.hasClients) return;
    final next = (_scrollController.offset + delta).clamp(
      0.0,
      _scrollController.position.maxScrollExtent,
    );
    _scrollController.animateTo(
      next,
      duration: VenireMotion.defaultEffects,
      curve: VenireMotion.standardSpatialCurve,
    );
  }

  @override
  Widget build(BuildContext context) {
    final scheme = Theme.of(context).colorScheme;
    final seen = <String>{};
    final artists = <(String, String)>[];
    for (final art in widget.artworks) {
      if (seen.add(art.artistId)) {
        artists.add((art.artistId, art.artistName));
      }
    }
    if (artists.isEmpty) return const SizedBox.shrink();

    return Row(
      children: [
        Expanded(
          child: SizedBox(
            height: 54,
            child: ListView.separated(
              controller: _scrollController,
              scrollDirection: Axis.horizontal,
              itemCount: artists.length,
              separatorBuilder: (_, _) => const SizedBox(width: 8),
              itemBuilder: (context, idx) {
                final (artistId, artistName) = artists[idx];
                final initial = artistName.trim().isEmpty
                    ? '?'
                    : artistName.trim().substring(0, 1);
                return Material(
                  color: scheme.surfaceContainerLow,
                  borderRadius: BorderRadius.circular(18),
                  clipBehavior: Clip.antiAlias,
                  child: InkWell(
                    onTap: () => widget.onOpenArtist(artistId, artistName),
                    child: Padding(
                      padding: const EdgeInsets.symmetric(
                        horizontal: 12,
                        vertical: 8,
                      ),
                      child: Row(
                        mainAxisSize: MainAxisSize.min,
                        children: [
                          M3EShapeContainer(
                            kind: M3EShapeKind.cookie7Sided,
                            width: 30,
                            height: 30,
                            color: scheme.primaryContainer,
                            child: Center(
                              child: Text(
                                initial,
                                style: Theme.of(context).textTheme.labelMedium
                                    ?.copyWith(
                                      color: scheme.onPrimaryContainer,
                                      fontWeight: FontWeight.w800,
                                    ),
                              ),
                            ),
                          ),
                          const SizedBox(width: 10),
                          Column(
                            crossAxisAlignment: CrossAxisAlignment.start,
                            mainAxisAlignment: MainAxisAlignment.center,
                            children: [
                              Text(
                                artistName,
                                maxLines: 1,
                                overflow: TextOverflow.ellipsis,
                                style: Theme.of(context).textTheme.labelMedium
                                    ?.copyWith(fontWeight: FontWeight.w700),
                              ),
                              Text(
                                '画师主页 · 作品集',
                                style: Theme.of(context).textTheme.labelSmall
                                    ?.copyWith(
                                      color: scheme.onSurfaceVariant,
                                      fontSize: 10.5,
                                    ),
                              ),
                            ],
                          ),
                        ],
                      ),
                    ),
                  ),
                );
              },
            ),
          ),
        ),
        const SizedBox(width: 8),
        IconButton.filledTonal(
          visualDensity: VisualDensity.compact,
          onPressed: () => _stepScroll(-220),
          icon: const Icon(Icons.arrow_back_rounded, size: 16),
        ),
        const SizedBox(width: 4),
        IconButton.filledTonal(
          visualDensity: VisualDensity.compact,
          onPressed: () => _stepScroll(220),
          icon: const Icon(Icons.arrow_forward_rounded, size: 16),
        ),
      ],
    );
  }
}

/// 搜索「画师」模式卡片网格（从匹配作品按画师聚合）。
class PtiloSearchArtistResultsSliver extends StatelessWidget {
  const PtiloSearchArtistResultsSliver({
    super.key,
    required this.artworks,
    required this.client,
    required this.onOpenArtist,
  });

  final List<PtiloArtworkItem> artworks;
  final PtiloCoreClient client;
  final void Function(String artistId, String artistName) onOpenArtist;

  @override
  Widget build(BuildContext context) {
    final scheme = Theme.of(context).colorScheme;
    final grouped = <String, List<PtiloArtworkItem>>{};
    for (final art in artworks) {
      grouped.putIfAbsent(art.artistId, () => []).add(art);
    }
    final entries = grouped.entries.toList(growable: false);
    if (entries.isEmpty) {
      return const SliverToBoxAdapter(
        child: Padding(
          padding: EdgeInsets.all(24),
          child: Center(child: Text('暂无匹配的画师结果')),
        ),
      );
    }

    return SliverGrid(
      gridDelegate: const SliverGridDelegateWithMaxCrossAxisExtent(
        maxCrossAxisExtent: 340,
        mainAxisSpacing: 12,
        crossAxisSpacing: 12,
        mainAxisExtent: 148,
      ),
      delegate: SliverChildBuilderDelegate((context, idx) {
        final items = entries[idx].value;
        final lead = items.first;
        final initial = lead.artistName.trim().isEmpty
            ? '?'
            : lead.artistName.trim().substring(0, 1);
        return M3ECard(
          variant: M3ECardVariant.filled,
          borderRadius: BorderRadius.circular(20),
          elevation: 0,
          color: scheme.surfaceContainerLow,
          onPressed: () => onOpenArtist(lead.artistId, lead.artistName),
          child: Padding(
            padding: const EdgeInsets.all(12),
            child: Column(
              crossAxisAlignment: CrossAxisAlignment.start,
              children: [
                Row(
                  children: [
                    M3EShapeContainer(
                      kind: M3EShapeKind.flower,
                      width: 34,
                      height: 34,
                      color: scheme.primaryContainer,
                      child: Center(
                        child: Text(
                          initial,
                          style: TextStyle(
                            color: scheme.onPrimaryContainer,
                            fontWeight: FontWeight.w800,
                          ),
                        ),
                      ),
                    ),
                    const SizedBox(width: 10),
                    Expanded(
                      child: Column(
                        crossAxisAlignment: CrossAxisAlignment.start,
                        children: [
                          Text(
                            lead.artistName,
                            maxLines: 1,
                            overflow: TextOverflow.ellipsis,
                            style: Theme.of(context).textTheme.titleSmall
                                ?.copyWith(fontWeight: FontWeight.w700),
                          ),
                          Text(
                            '${items.length} 份相关作品',
                            style: Theme.of(context).textTheme.labelSmall
                                ?.copyWith(color: scheme.onSurfaceVariant),
                          ),
                        ],
                      ),
                    ),
                    const Icon(Icons.chevron_right_rounded, size: 18),
                  ],
                ),
                const SizedBox(height: 10),
                Expanded(
                  child: Row(
                    children: [
                      for (var i = 0; i < 3; i++) ...[
                        if (i > 0) const SizedBox(width: 6),
                        Expanded(
                          child: ClipRRect(
                            borderRadius: BorderRadius.circular(10),
                            child: i < items.length
                                ? PtiloAsyncImage(
                                    url: items[i].cardThumbnailUrl,
                                    client: client,
                                    fit: BoxFit.cover,
                                    fallbackTopColor: items[i].topColor,
                                    fallbackBottomColor: items[i].bottomColor,
                                  )
                                : Container(
                                    color: scheme.surfaceContainerHigh,
                                  ),
                          ),
                        ),
                      ],
                    ],
                  ),
                ),
              ],
            ),
          ),
        );
      }, childCount: entries.length),
    );
  }
}

/// 1:1 对齐 `73_booru_discover.png`：Booru 图源顶部分类胶囊条（最新 / 今日热门 / 本周热门 / 本月热门 + 布局/刷新）。
class PtiloBooruFeedModeStrip extends StatelessWidget {
  const PtiloBooruFeedModeStrip({
    super.key,
    required this.selectedMode,
    required this.onSelectMode,
    required this.onCycleLayout,
    required this.onRefresh,
  });

  final int selectedMode; // 0: 最新, 1: 今日热门, 2: 本周热门, 3: 本月热门
  final ValueChanged<int> onSelectMode;
  final VoidCallback onCycleLayout;
  final VoidCallback onRefresh;

  @override
  Widget build(BuildContext context) {
    final scheme = Theme.of(context).colorScheme;
    const labels = ['最新', '今日热门', '本周热门', '本月热门'];
    return Row(
      children: [
        Expanded(
          child: SingleChildScrollView(
            scrollDirection: Axis.horizontal,
            child: ConnectedButtonGroup.singleSelect<int>(
              key: const ValueKey('ptilo_booru_feed_modes'),
              size: ConnectedButtonSize.s,
              height: kPtiloConnectedTabHeight,
              selected: selectedMode,
              options: [
                for (var idx = 0; idx < labels.length; idx++)
                  ConnectedButtonOption<int>(
                    value: idx,
                    label: Text(labels[idx]),
                  ),
              ],
              onChanged: onSelectMode,
            ),
          ),
        ),
        const SizedBox(width: 8),
        IconButton.filledTonal(
          visualDensity: VisualDensity.compact,
          onPressed: onCycleLayout,
          icon: const Icon(Icons.view_stream_rounded, size: 18),
        ),
        const SizedBox(width: 4),
        FilledButton.tonal(
          onPressed: onRefresh,
          style: FilledButton.styleFrom(
            backgroundColor: scheme.surfaceContainerHigh,
            visualDensity: VisualDensity.compact,
          ),
          child: const Text('刷新'),
        ),
      ],
    );
  }
}
