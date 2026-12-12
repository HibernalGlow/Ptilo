import 'package:flutter/material.dart' hide WidgetSpan;
import 'package:ptilo_bridge/ptilo_bridge.dart';
import 'package:venire_design_system/venire_design_system.dart';
import 'package:venire_widget_board/venire_widget_board.dart';

import 'package:ptilo_flutter/i18n/strings.g.dart';

import 'package:ptilo_flutter/features/detail/ptilo_action_controls.dart';
import 'package:ptilo_flutter/core/ptilo_async_image.dart';
import 'package:ptilo_flutter/features/dialogs/ptilo_booru_and_filter_dialogs.dart';
import 'package:ptilo_flutter/features/discover/ptilo_local_ranking_board.dart';
import 'package:ptilo_flutter/features/search/ptilo_local_ranking_preset_selector.dart';
import 'package:ptilo_flutter/features/search/ptilo_local_ranking_preset_strip.dart';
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
          final w = constraints.maxWidth;
          final crossCount = w < 360
              ? 2
              : w < 540
              ? 3
              : w < 760
              ? 4
              : w < 980
              ? 5
              : 6;
          final itemCount = liveTags.isNotEmpty
              ? liveTags.length.clamp(0, 12)
              : _fallbackTrending.length;

          return GridView.builder(
            shrinkWrap: true,
            physics: const NeverScrollableScrollPhysics(),
            gridDelegate: SliverGridDelegateWithFixedCrossAxisCount(
              crossAxisCount: crossCount,
              mainAxisSpacing: 10,
              crossAxisSpacing: 10,
              childAspectRatio: isCompact ? 1.2 : 1.28,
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
      shape: RoundedRectangleBorder(
        borderRadius: BorderRadius.circular(18),
        side: BorderSide(color: Colors.white.withValues(alpha: 0.10)),
      ),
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
              isThumbnail: true,
              decodeLogicalWidth: 200,
              fallbackTopColor: topColor,
              fallbackBottomColor: bottomColor,
            ),
            DecoratedBox(
              decoration: BoxDecoration(
                gradient: LinearGradient(
                  begin: Alignment.topCenter,
                  end: Alignment.bottomCenter,
                  stops: const [0.32, 0.68, 1.0],
                  colors: [
                    Colors.transparent,
                    Colors.black.withValues(alpha: 0.24),
                    Colors.black.withValues(alpha: 0.78),
                  ],
                ),
              ),
            ),
            Align(
              alignment: Alignment.bottomLeft,
              child: Padding(
                padding: const EdgeInsets.fromLTRB(10, 8, 10, 8),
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
                          color: Colors.white.withValues(alpha: 0.85),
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
class PtiloSearchLocalTabContent extends StatefulWidget {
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
  State<PtiloSearchLocalTabContent> createState() =>
      _PtiloSearchLocalTabContentState();
}

class _PtiloSearchLocalTabContentState
    extends State<PtiloSearchLocalTabContent> {
  /// 对齐 CMP `selectedRankingPreset`：null 时整页显示预设选择器，选中后切到榜单。
  bool _entered = false;

  PtiloWorkspaceController get controller => widget.controller;

  @override
  Widget build(BuildContext context) {
    final scheme = Theme.of(context).colorScheme;
    final presets = controller.searchPresets;
    final poolSeedController = widget.poolSeedController;
    final onGoToSearch = widget.onGoToSearch;

    final heroPreset = presets.isEmpty
        ? null
        : presets.firstWhere(
            (p) => p.id == controller.activeSearchPresetId,
            orElse: () => presets.first,
          );

    return Column(
      crossAxisAlignment: CrossAxisAlignment.stretch,
      children: [
        // 「按需标签池小库」置顶并紧凑化（移除已废弃的 Kotlin 倒排索引文案）
        Container(
          key: const ValueKey('local_tag_pools_card'),
          padding: const EdgeInsets.fromLTRB(14, 12, 14, 12),
          decoration: BoxDecoration(
            color: scheme.surfaceContainerLow,
            borderRadius: BorderRadius.circular(22),
            border: Border.all(
              color: scheme.outlineVariant.withValues(alpha: 0.35),
            ),
          ),
          child: Column(
            crossAxisAlignment: CrossAxisAlignment.stretch,
            children: [
              Row(
                children: [
                  Container(
                    width: 30,
                    height: 30,
                    decoration: BoxDecoration(
                      color: scheme.primaryContainer,
                      borderRadius: BorderRadius.circular(11),
                    ),
                    alignment: Alignment.center,
                    child: GlyphIcon(
                      AppGlyphs.storage,
                      size: 16,
                      color: scheme.onPrimaryContainer,
                    ),
                  ),
                  const SizedBox(width: 10),
                  Expanded(
                    child: Column(
                      crossAxisAlignment: CrossAxisAlignment.start,
                      children: [
                        Row(
                          children: [
                            Text(
                              '按需标签池小库',
                              style: Theme.of(context).textTheme.titleSmall
                                  ?.copyWith(fontWeight: FontWeight.w800),
                            ),
                            const SizedBox(width: 8),
                            Container(
                              padding: const EdgeInsets.symmetric(
                                horizontal: 8,
                                vertical: 2,
                              ),
                              decoration: BoxDecoration(
                                color: scheme.surfaceContainerHigh,
                                borderRadius: BorderRadius.circular(999),
                              ),
                              child: Text(
                                '${controller.localPools.length} 个池',
                                style: Theme.of(context).textTheme.labelSmall
                                    ?.copyWith(fontWeight: FontWeight.w700),
                              ),
                            ),
                          ],
                        ),
                        Text(
                          '本地倒排索引 · 绕开 Danbooru/Moebooru 标签上限',
                          style: Theme.of(context).textTheme.labelSmall
                              ?.copyWith(color: scheme.onSurfaceVariant),
                        ),
                      ],
                    ),
                  ),
                  TextButton.icon(
                    onPressed: () =>
                        showSharedLocalCollectionPoolSheet(context, controller),
                    icon: const GlyphIcon(
                      AppGlyphs.layers,
                      fill: 1.0,
                      size: 15,
                    ),
                    label: const Text('管理全部'),
                  ),
                ],
              ),
              const SizedBox(height: 10),
              Row(
                children: [
                  Expanded(
                    child: TextField(
                      key: const ValueKey('ptilo_pool_seed_input'),
                      controller: poolSeedController,
                      decoration: InputDecoration(
                        isDense: true,
                        contentPadding: const EdgeInsets.symmetric(
                          horizontal: 14,
                          vertical: 10,
                        ),
                        hintText:
                            t.ptilo.enter_a_seed_tag_e_g_ptilopsis_arknights,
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
                ],
              ),
              if (controller.localPools.isNotEmpty) ...[
                const SizedBox(height: 8),
                Wrap(
                  spacing: 6,
                  runSpacing: 6,
                  children: [
                    for (final pool in controller.localPools)
                      InputChip(
                        avatar: const GlyphIcon(AppGlyphs.storage, size: 15),
                        label: Text(
                          '${pool.name} (${pool.sourceId}) · ${pool.artworkCount}篇',
                          style: Theme.of(context).textTheme.labelSmall,
                        ),
                        tooltip: t.ptilo
                            .seed_pool_seedquery_status_pool_status_collected_pool_artworkcount(
                              ph1: pool.seedQuery,
                              ph2: pool.status,
                              ph3: pool.artworkCount,
                            ),
                        onDeleted: () =>
                            controller.deleteLocalPool(pool.poolId),
                      ),
                  ],
                ),
              ],
            ],
          ),
        ),
        const SizedBox(height: 12),
        if (heroPreset != null && _entered) ...[
          PtiloLocalRankingPresetStrip(
            controller: controller,
            selected: heroPreset,
            onBackToList: () => setState(() => _entered = false),
          ),
          const SizedBox(height: 10),
          PtiloLocalRankingCollectedBoard(
            controller: controller,
            preset: heroPreset,
            onOpenDetail: widget.onOpenDetail,
            onOpenArtist: widget.onOpenArtist,
          ),
        ] else
          PtiloSearchWidgetCardShell(
            widgetId: 'local_ranking_strip',
            icon: Icons.leaderboard_rounded,
            title: '选择本地热度预设',
            subtitle: '先选定预设再加载榜单与恢复阅读进度',
            badgeText: presets.isNotEmpty ? '${presets.length} 个' : null,
            accentRole: WidgetAccentRole.secondary,
            child: presets.isEmpty
                ? VenireAdaptiveActionBanner(
                    breakpoint: 420,
                    backgroundColor: Colors.transparent,
                    padding: EdgeInsets.zero,
                    message: '暂无搜索预设。请先在「搜索」中保存预设，即可在此切换并生成本地热度榜。',
                    messageStyle: Theme.of(context).textTheme.bodySmall
                        ?.copyWith(color: scheme.onSurfaceVariant),
                    actions: [
                      FilledButton.tonal(
                        onPressed: onGoToSearch,
                        child: const Text('去搜索'),
                      ),
                    ],
                  )
                : PtiloLocalRankingPresetSelector(
                    controller: controller,
                    heroPreset: heroPreset!,
                    onSelected: (_) => setState(() => _entered = true),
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
                    : artistName.trim().characters.first;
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
          icon: const GlyphIcon(AppGlyphs.arrowBack, size: 16),
        ),
        const SizedBox(width: 4),
        IconButton.filledTonal(
          visualDensity: VisualDensity.compact,
          onPressed: () => _stepScroll(220),
          icon: const GlyphIcon(AppGlyphs.arrowForward, size: 16),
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
            : lead.artistName.trim().characters.first;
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
                    const GlyphIcon(AppGlyphs.chevronForward, size: 18),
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
                                    isThumbnail: true,
                                    decodeLogicalWidth: 140,
                                    fallbackTopColor: items[i].topColor,
                                    fallbackBottomColor: items[i].bottomColor,
                                  )
                                : Container(color: scheme.surfaceContainerHigh),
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
    this.onOpenLayoutPopover,
    this.availableModes = const [0, 1, 2, 3],
  });

  final List<int> availableModes;
  final int selectedMode; // 0: 最新, 1: 今日热门, 2: 本周热门, 3: 本月热门
  final ValueChanged<int> onSelectMode;
  final VoidCallback onCycleLayout;
  final VoidCallback onRefresh;
  final void Function(Rect? Function() anchorOf)? onOpenLayoutPopover;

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
                for (final idx in availableModes)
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
        Builder(
          builder: (btnCtx) => GestureDetector(
            onLongPress: onOpenLayoutPopover == null
                ? null
                : () => onOpenLayoutPopover!(() {
                    final box = btnCtx.findRenderObject() as RenderBox?;
                    if (box == null || !box.hasSize) return null;
                    return box.localToGlobal(Offset.zero) & box.size;
                  }),
            child: IconButton.filledTonal(
              visualDensity: VisualDensity.compact,
              tooltip: '切换布局（长按调列数）',
              onPressed: onCycleLayout,
              icon: const GlyphIcon(AppGlyphs.layoutList, fill: 1.0, size: 18),
            ),
          ),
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
