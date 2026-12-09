import 'package:flutter/material.dart';
import 'package:ptilo_bridge/ptilo_bridge.dart';
import 'package:venire_design_system/venire_design_system.dart';
import 'package:venire_shell_ui/venire_shell_ui.dart';

import 'package:ptilo_flutter/i18n/strings.g.dart';

import 'package:ptilo_flutter/features/dialogs/ptilo_feed_density_popover.dart';
import 'package:ptilo_flutter/features/discover/ptilo_feed_cards.dart';
import 'package:ptilo_flutter/features/discover/ptilo_masonry_grid.dart';
import 'package:ptilo_flutter/features/discover/ptilo_recommendation_paging.dart';
import 'package:ptilo_flutter/features/discover/ptilo_recommendation_history_page.dart';
import 'package:ptilo_flutter/features/discover/ptilo_social_feed_layout.dart';
import 'package:ptilo_flutter/features/search/ptilo_collection_filter_bar.dart';
import 'package:ptilo_flutter/features/settings/ptilo_settings_l10n.dart';
import 'package:ptilo_flutter/features/settings/ptilo_settings_store.dart';
import 'package:ptilo_flutter/workspace/ptilo_card_settings_scope.dart';
import 'package:ptilo_flutter/workspace/ptilo_workspace_controller.dart';

export 'package:ptilo_flutter/features/discover/ptilo_recommendation_history_page.dart'
    show PtiloRecommendationHistoryView;
export 'package:ptilo_flutter/features/me/ptilo_me_control_widgets.dart' show PtiloMotionShowcaseView;
export 'package:ptilo_flutter/features/quick_review/ptilo_stack_review_playground_pane.dart'
    show PtiloStackReviewPlaygroundPane;

/// 1:1 对齐原版 `PtiloR18Page.kt`（`16_r18.png`）：
/// 顶部 `R-18 专区` + `18+` 胶囊 + 5 档 R-18 模式连通胶囊组 + 信息流切换 + 瀑布流与加载更多。
class PtiloR18View extends StatefulWidget {
  const PtiloR18View({
    super.key,
    required this.controller,
    required this.settingsStore,
    required this.onOpenDetail,
    required this.onOpenArtist,
    this.onBack,
    this.ignoreHiddenGate = false,
  });

  final PtiloWorkspaceController controller;
  final PtiloSettingsStore settingsStore;
  final ValueChanged<PtiloArtworkItem> onOpenDetail;
  final VoidCallback? onBack;
  final void Function(String artistId, String artistName) onOpenArtist;
  final bool ignoreHiddenGate;

  @override
  State<PtiloR18View> createState() => _PtiloR18ViewState();
}

class _PtiloR18ViewState extends State<PtiloR18View> {
  static const _r18Modes = [
    PtiloRankingDimension.dayR18,
    PtiloRankingDimension.weekR18,
    PtiloRankingDimension.dayMaleR18,
    PtiloRankingDimension.dayFemaleR18,
    PtiloRankingDimension.weekR18g,
  ];

  int _modeIndex = 0;
  int _request = 0;
  bool _wasEnabled = false;
  bool _loading = false;
  bool _failed = false;
  String? _nextCursor;
  List<PtiloArtworkItem> _items = const [];
  final _layoutBtnKey = GlobalKey();

  void _openDensityPopover() {
    final store =
        PtiloCardSettingsScope.storeOf(context) ?? widget.settingsStore;
    showPtiloFeedDensityPopover(
      context: context,
      anchorOf: () {
        final box = _layoutBtnKey.currentContext?.findRenderObject();
        if (box is! RenderBox || !box.hasSize) return null;
        return box.localToGlobal(Offset.zero) & box.size;
      },
      controller: widget.controller,
      store: store,
      destination: 'r18',
    );
  }

  bool get _enabled =>
      widget.ignoreHiddenGate ||
      widget.settingsStore.boolValue('browsing.showR18Tab', false);

  @override
  void initState() {
    super.initState();
    if (!widget.ignoreHiddenGate) {
      widget.settingsStore.addListener(_onVisibilityChanged);
    }
    _onVisibilityChanged();
  }

  @override
  void dispose() {
    if (!widget.ignoreHiddenGate) {
      widget.settingsStore.removeListener(_onVisibilityChanged);
    }
    super.dispose();
  }

  void _onVisibilityChanged() {
    final enabled = _enabled;
    if (enabled == _wasEnabled) return;
    _wasEnabled = enabled;
    if (enabled) {
      _load(refresh: true);
    } else {
      _request++;
    }
  }

  Future<void> _load({required bool refresh}) async {
    if (!refresh && (_loading || _nextCursor == null)) return;
    final request = ++_request;
    final cursor = refresh ? null : _nextCursor;
    setState(() {
      _loading = true;
      _failed = false;
      if (refresh) {
        _items = const [];
        _nextCursor = null;
      }
    });
    try {
      final page = await widget.controller.client.getRankingFeed(
        mode: _r18Modes[_modeIndex].apiMode,
        cursor: cursor,
      );
      if (!mounted || request != _request) return;
      final controller = widget.controller;
      final items = [
        for (final dto in page.items)
          if (dto.isR18)
            PtiloArtworkItem.fromSummary(
              dto,
              followedArtistIds: controller.followedArtistIds,
              bookmarkedIds: controller.bookmarkedIds,
              mutedTags: controller.mutedTags.toSet(),
            ),
      ];
      setState(() {
        _items = [..._items, ...items];
        _nextCursor = page.nextCursor;
        _loading = false;
      });
    } catch (_) {
      if (!mounted || request != _request) return;
      setState(() {
        _failed = true;
        _loading = false;
      });
    }
  }

  @override
  Widget build(BuildContext context) {
    return ListenableBuilder(
      listenable: Listenable.merge([widget.controller, widget.settingsStore]),
      builder: (context, _) {
        final c = widget.controller;
        final scheme = Theme.of(context).colorScheme;
        final textTheme = Theme.of(context).textTheme;
        final width = VenireViewportScope.widthOf(context);
        final isPhone = width < 600;
        final padH = isPhone ? 12.0 : 22.0;
        final filteredItems = c.filterCollectionWithUnified(
          scope: 'r18',
          scopeKey: 'r18',
          items: _items,
        );

        final strings = ptiloSettingTranslations(context).ptilo;
        if (!_enabled) {
          return Center(
            key: const ValueKey('ptilo_r18_hidden_gate'),
            child: Card(
              child: Padding(
                padding: const EdgeInsets.all(24),
                child: Column(
                  mainAxisSize: MainAxisSize.min,
                  children: [
                    const Icon(Icons.visibility_off_rounded, size: 36),
                    const SizedBox(height: 10),
                    Text(t.ptilo.the_r_18_channel_is_currently_hidden),
                    const SizedBox(height: 10),
                    FilledButton.tonal(
                      onPressed: () => widget.settingsStore.setValue(
                        'browsing.showR18Tab',
                        true,
                      ),
                      child: Text(
                        t.ptilo.show_the_r_18_channel_on_the_discover_page,
                      ),
                    ),
                  ],
                ),
              ),
            ),
          );
        }

        return CustomScrollView(
          key: const ValueKey('ptilo_r18_page'),
          restorationId: 'r18_scroll',
          slivers: [
            SliverPadding(
              padding: EdgeInsets.fromLTRB(padH, 16, padH, 12),
              sliver: SliverToBoxAdapter(
                child: Column(
                  crossAxisAlignment: CrossAxisAlignment.stretch,
                  children: [
                    Row(
                      children: [
                        if (widget.onBack != null) ...[
                          IconButton.filledTonal(
                            key: const ValueKey('ptilo_r18_back'),
                            icon: const Icon(Icons.arrow_back_rounded),
                            tooltip: strings.back,
                            onPressed: widget.onBack,
                          ),
                          const SizedBox(width: 8),
                        ],
                        M3EShapeContainer(
                          kind: M3EShapeKind.sunny,
                          width: 14,
                          height: 14,
                          color: scheme.primary,
                          child: const SizedBox.shrink(),
                        ),
                        const SizedBox(width: 8),
                        Text(
                          strings.r18_channel,
                          style: textTheme.headlineSmall?.copyWith(
                            fontWeight: FontWeight.w800,
                          ),
                        ),
                        const SizedBox(width: 8),
                        Container(
                          padding: const EdgeInsets.symmetric(
                            horizontal: 8,
                            vertical: 3,
                          ),
                          decoration: BoxDecoration(
                            color: scheme.errorContainer,
                            borderRadius: BorderRadius.circular(999),
                          ),
                          child: Text(
                            '18+',
                            style: textTheme.labelSmall?.copyWith(
                              color: scheme.onErrorContainer,
                              fontWeight: FontWeight.w800,
                            ),
                          ),
                        ),
                        const Spacer(),
                        if (!widget.ignoreHiddenGate)
                          TextButton(
                            onPressed: () => widget.settingsStore.setValue(
                              'browsing.showR18Tab',
                              false,
                            ),
                            child: Text(t.ptilo.hide_channel),
                          ),
                        IconButton.filledTonal(
                          onPressed: () => _load(refresh: true),
                          icon: const Icon(Icons.refresh_rounded, size: 18),
                          tooltip: t.ptilo.refresh,
                        ),
                      ],
                    ),
                    const SizedBox(height: 10),
                    Row(
                      children: [
                        Expanded(
                          child: SingleChildScrollView(
                            scrollDirection: Axis.horizontal,
                            child: ConnectedButtonGroup.singleSelect<int>(
                              size: ConnectedButtonSize.s,
                              selected: _modeIndex,
                              onChanged: (idx) {
                                if (idx != _modeIndex) {
                                  _modeIndex = idx;
                                  _load(refresh: true);
                                }
                              },
                              options: [
                                for (final (idx, label) in [
                                  strings.r18_today,
                                  strings.r18_week,
                                  strings.r18_male,
                                  strings.r18_female,
                                  'R-18G',
                                ].indexed)
                                  ConnectedButtonOption<int>(
                                    value: idx,
                                    label: Text(label),
                                  ),
                              ],
                            ),
                          ),
                        ),
                        const SizedBox(width: 8),
                        PtiloCollectionFilterButton(
                          controller: c,
                          scopeKey: 'r18',
                          title: strings.r18_channel,
                          subtitle: '共享搜索筛选全部能力，在 R-18 专区结果内即时过滤',
                          totalCount: _items.length,
                          compact: isPhone,
                        ),
                        const SizedBox(width: 6),
                        Builder(
                          builder: (context) {
                            final layout = c.layoutModeFor('r18');
                            final label = switch (layout) {
                              PtiloFeedLayoutMode.masonry => t.ptilo.waterfall,
                              PtiloFeedLayoutMode.grid => '网格',
                              PtiloFeedLayoutMode.stream => t.ptilo.feed,
                            };
                            final icon = switch (layout) {
                              PtiloFeedLayoutMode.masonry =>
                                Icons.dashboard_rounded,
                              PtiloFeedLayoutMode.grid =>
                                Icons.grid_view_rounded,
                              PtiloFeedLayoutMode.stream =>
                                Icons.view_agenda_rounded,
                            };
                            return Tooltip(
                              message: '切换布局（长按调列数）',
                              child: GestureDetector(
                                onLongPress: _openDensityPopover,
                                child: isPhone
                                    ? IconButton.filledTonal(
                                        key: _layoutBtnKey,
                                        onPressed: () {
                                          final values =
                                              PtiloFeedLayoutMode.values;
                                          final next =
                                              values[(values.indexOf(layout) +
                                                      1) %
                                                  values.length];
                                          c.setLayoutModeFor('r18', next);
                                        },
                                        icon: Icon(icon, size: 18),
                                      )
                                    : FilledButton.tonalIcon(
                                        key: _layoutBtnKey,
                                        onPressed: () {
                                          final values =
                                              PtiloFeedLayoutMode.values;
                                          final next =
                                              values[(values.indexOf(layout) +
                                                      1) %
                                                  values.length];
                                          c.setLayoutModeFor('r18', next);
                                        },
                                        style: FilledButton.styleFrom(
                                          visualDensity: VisualDensity.compact,
                                          shape: const StadiumBorder(),
                                        ),
                                        icon: Icon(icon, size: 16),
                                        label: Text(label),
                                      ),
                              ),
                            );
                          },
                        ),
                      ],
                    ),
                    if (c.collectionFilterFor('r18').isActive) ...[
                      const SizedBox(height: 8),
                      PtiloCollectionActiveFilterChips(
                        controller: c,
                        scopeKey: 'r18',
                        totalCount: _items.length,
                        filteredCount: filteredItems.length,
                      ),
                    ],
                  ],
                ),
              ),
            ),
            SliverPadding(
              padding: EdgeInsets.fromLTRB(padH, 0, padH, 16),
              sliver: SliverLayoutBuilder(
                builder: (context, constraints) {
                  final layout = c.layoutModeFor('r18');
                  final spacing = resolvePtiloGridSpacing(context);
                  if (layout == PtiloFeedLayoutMode.stream) {
                    return buildPtiloStandardSocialFeedSliver(
                      context,
                      items: filteredItems,
                      width: constraints.crossAxisExtent,
                      spacing: spacing,
                      client: c.client,
                      sourcePrefix: 'r18',
                      bookmarkCue: c.bookmarkCue,
                      isBookmarked: (art) => c.bookmarkedIds.contains(art.id),
                      isKept: (art) => c.keptIds.contains(art.numericId),
                      favoriteTags: c.favoriteTags,
                      blockedTags: c.mutedTags.toSet(),
                      onOpenDetail: widget.onOpenDetail,
                      onToggleBookmark: c.toggleBookmark,
                      onToggleKeep: c.toggleKeep,
                      onOpenArtist: widget.onOpenArtist,
                      onQuickDownload: c.enqueueDownload,
                      onToggleFavoriteTag: c.toggleFavoriteTag,
                      onToggleMuteTag: (tag) => c.mutedTags.contains(tag)
                          ? c.removeMuteTag(tag)
                          : c.addMuteTag(tag),
                      onOpenInBubble: c.pinArtworkToBubble,
                    );
                  }
                  final cols = resolvePtiloWaterfallColumns(
                    context,
                    width: constraints.crossAxisExtent,
                    layoutMode: layout,
                    densityOffset: c.densityOffset,
                  );
                  return PtiloSliverMasonryGrid<PtiloArtworkItem>(
                    items: filteredItems,
                    columnCount: cols,
                    mainAxisSpacing: spacing,
                    crossAxisSpacing: spacing,
                    itemBuilder: (context, art, _) => PtiloOverlayArtworkCard(
                      artwork: art,
                      onOpenInBubble: () => c.pinArtworkToBubble(art),
                      client: c.client,
                      sourcePrefix: 'r18',
                      bookmarkCue: c.bookmarkCue,
                      bookmarked: c.bookmarkedIds.contains(art.id),
                      isKept: c.keptIds.contains(art.numericId),
                      infoStyle: c.cardInfoStyle,
                      enableMultiCarousel: c.masonryMultiImageCarousel,
                      enableDragFollow: c.cardDragFollow,
                      aspectRatio: computePtiloAspectRatio(
                        width: art.width,
                        height: art.height,
                        mode: layout == PtiloFeedLayoutMode.grid
                            ? PtiloCardAspectMode.square
                            : c.cardAspectMode,
                      ),
                      favoriteTags: c.favoriteTags,
                      blockedTags: c.mutedTags.toSet(),
                      onOpenDetail: () => widget.onOpenDetail(art),
                      onToggleBookmark: () => c.toggleBookmark(art),
                      onOpenArtist: () =>
                          widget.onOpenArtist(art.artistId, art.artistName),
                      onQuickDownload: () => c.enqueueDownload(art),
                    ),
                  );
                },
              ),
            ),
            SliverToBoxAdapter(
              child: Padding(
                padding: EdgeInsets.fromLTRB(padH, 4, padH, isPhone ? 96 : 28),
                child: Center(
                  child: _loading
                      ? const SizedBox(
                          width: 28,
                          height: 28,
                          child: LoadingIndicatorM3E(),
                        )
                      : _failed
                      ? Column(
                          children: [
                            Text(strings.r18_load_failed),
                            TextButton(
                              onPressed: () => _load(refresh: _items.isEmpty),
                              child: Text(strings.retry),
                            ),
                          ],
                        )
                      : _nextCursor != null
                      ? FilledButton.tonal(
                          onPressed: () => _load(refresh: false),
                          child: Text(strings.load_more_illustrations),
                        )
                      : _items.isEmpty
                      ? Text(strings.r18_empty)
                      : null,
                ),
              ),
            ),
          ],
        );
      },
    );
  }
}

/// 1:1 对齐原版 `PtiloNovelRecommendationPage.kt`（`11_novel_recommendation.png`）：小说推荐流视图。
class PtiloNovelRecommendationView extends StatelessWidget {
  const PtiloNovelRecommendationView({
    super.key,
    required this.controller,
    required this.onOpenDetail,
    this.onBack,
    this.onOpenTagSearch,
    this.onOpenRanking,
  });

  final PtiloWorkspaceController controller;
  final ValueChanged<PtiloArtworkItem> onOpenDetail;
  final VoidCallback? onBack;
  final ValueChanged<String>? onOpenTagSearch;
  final VoidCallback? onOpenRanking;

  @override
  Widget build(BuildContext context) => PtiloRecommendationPaging(
    enabled: controller.autoLoadMoreRecommendations,
    onMore: () => controller.loadAuxiliaryRecommendations(
      PtiloRecommendationType.novel,
      more: true,
    ),
    child: SingleChildScrollView(
      key: const ValueKey('ptilo_novel_recommendation_page'),
      padding: const EdgeInsets.fromLTRB(20, 16, 20, 96),
      child: PtiloNovelRecommendationCardStream(
        controller: controller,
        onOpenDetail: onOpenDetail,
        onBack: onBack,
        onOpenTagSearch: onOpenTagSearch,
        onOpenRanking: onOpenRanking,
      ),
    ),
  );
}

/// 可嵌入推荐页或独立页的小说推荐卡流组件（1:1 复刻 `11_novel_recommendation.png`）。
class PtiloNovelRecommendationCardStream extends StatefulWidget {
  const PtiloNovelRecommendationCardStream({
    super.key,
    required this.controller,
    required this.onOpenDetail,
    this.onBack,
    this.onOpenTagSearch,
    this.onOpenRanking,
  });

  final PtiloWorkspaceController controller;
  final ValueChanged<PtiloArtworkItem> onOpenDetail;
  final VoidCallback? onBack;
  final ValueChanged<String>? onOpenTagSearch;
  final VoidCallback? onOpenRanking;

  @override
  State<PtiloNovelRecommendationCardStream> createState() =>
      _PtiloNovelRecommendationCardStreamState();
}

class _PtiloNovelRecommendationCardStreamState
    extends State<PtiloNovelRecommendationCardStream> {
  bool _showTags = false;
  int? _account;

  @override
  void initState() {
    super.initState();
    widget.controller.addListener(_restore);
    WidgetsBinding.instance.addPostFrameCallback((_) {
      if (mounted) _restore();
    });
  }

  void _restore() {
    final c = widget.controller;
    final account = c.recommendHistory.accountId;
    if (_account != account) {
      _account = account;
      if (account != 0)
        c.loadAuxiliaryRecommendations(PtiloRecommendationType.novel);
    }
  }

  @override
  void dispose() {
    widget.controller.removeListener(_restore);
    super.dispose();
  }

  @override
  Widget build(BuildContext context) {
    final c = widget.controller;
    final scheme = Theme.of(context).colorScheme;
    final textTheme = Theme.of(context).textTheme;
    final novels = c.routesRecommendationHistory
        ? c.recommendedNovels
        : c.knownArtworksPool
              .where((a) => a.mediaType == PtiloMediaLens.novel)
              .toList(growable: false);
    final feed = c.recommendHistory.feed(PtiloRecommendationType.novel);

    return PtiloRecommendationPaging(
      enabled: c.autoLoadMoreRecommendations && !_showTags,
      onMore: () {
        if (feed.nextOffset != null)
          c.loadAuxiliaryRecommendations(
            PtiloRecommendationType.novel,
            more: true,
          );
      },
      child: Column(
        crossAxisAlignment: CrossAxisAlignment.stretch,
        children: [
          if (widget.onBack != null)
            Align(
              alignment: Alignment.centerLeft,
              child: TextButton(
                onPressed: widget.onBack,
                child: const Text('返回发现'),
              ),
            ),
          Row(
            children: [
              ConnectedButtonGroup.singleSelect<bool>(
                key: const ValueKey('ptilo_novel_recommend_tabs'),
                size: ConnectedButtonSize.s,
                selected: _showTags,
                onChanged: (showTags) => setState(() => _showTags = showTags),
                options: [
                  ConnectedButtonOption<bool>(
                    value: false,
                    icon: const Icon(Icons.menu_book_rounded),
                    label: Text(t.ptilo.recommend_novels),
                  ),
                  ConnectedButtonOption<bool>(
                    value: true,
                    icon: const Icon(Icons.label_outline_rounded),
                    label: Text(t.ptilo.hot_tags),
                  ),
                ],
              ),
              const Spacer(),
              IconButton(
                tooltip: t.ptilo.recommend_history,
                icon: const Icon(Icons.history),
                onPressed: () => openPtiloRecommendationHistory(
                  context,
                  c,
                  widget.onOpenDetail,
                  filter: 1,
                ),
              ),
              IconButton(
                tooltip: t.ptilo.refresh,
                icon: const Icon(Icons.refresh),
                onPressed: () => c.loadAuxiliaryRecommendations(
                  PtiloRecommendationType.novel,
                  refresh: true,
                ),
              ),
            ],
          ),
          const SizedBox(height: 14),
          if (_showTags)
            Wrap(
              spacing: 8,
              runSpacing: 8,
              children: [
                for (final tag
                    in (c.trendingTags.isNotEmpty
                        ? c.trendingTags.map((e) => e.tag)
                        : const ['日常', '白面鸮', '百合', '校园', '奇幻', '短篇']))
                  ActionChip(
                    avatar: const Icon(Icons.tag_rounded, size: 15),
                    label: Text('#$tag'),
                    shape: const StadiumBorder(),
                    onPressed: widget.onOpenTagSearch == null
                        ? null
                        : () => widget.onOpenTagSearch!(tag),
                  ),
              ],
            )
          else if (novels.isEmpty)
            Center(
              child: Padding(
                padding: const EdgeInsets.symmetric(vertical: 64),
                child: ConstrainedBox(
                  constraints: const BoxConstraints(maxWidth: 320),
                  child: Material(
                    color: scheme.surfaceContainerLow,
                    borderRadius: BorderRadius.circular(24),
                    child: Padding(
                      padding: const EdgeInsets.symmetric(
                        horizontal: 24,
                        vertical: 28,
                      ),
                      child: Column(
                        mainAxisSize: MainAxisSize.min,
                        children: [
                          M3EShapeContainer(
                            kind: M3EShapeKind.clover4Leaf,
                            width: 44,
                            height: 44,
                            color: scheme.secondaryContainer,
                            child: Icon(
                              Icons.refresh_rounded,
                              size: 20,
                              color: scheme.onSecondaryContainer,
                            ),
                          ),
                          const SizedBox(height: 14),
                          Text(
                            '暂无小说',
                            style: textTheme.titleMedium?.copyWith(
                              fontWeight: FontWeight.w800,
                            ),
                          ),
                          const SizedBox(height: 6),
                          Text(
                            '这里还没有可显示的小说，可以刷新或切换内容来源。',
                            textAlign: TextAlign.center,
                            style: textTheme.bodySmall?.copyWith(
                              color: scheme.onSurfaceVariant,
                            ),
                          ),
                          const SizedBox(height: 14),
                          FilledButton(
                            onPressed: () => c.loadAuxiliaryRecommendations(
                              PtiloRecommendationType.novel,
                              refresh: true,
                            ),
                            child: const Text('刷新'),
                          ),
                        ],
                      ),
                    ),
                  ),
                ),
              ),
            )
          else
            Column(
              crossAxisAlignment: CrossAxisAlignment.stretch,
              children: [
                if (widget.onOpenRanking != null)
                  Align(
                    alignment: Alignment.centerRight,
                    child: TextButton.icon(
                      onPressed: widget.onOpenRanking,
                      icon: const Icon(Icons.leaderboard_rounded, size: 16),
                      label: const Text('小说排行榜 >'),
                    ),
                  ),
                for (final item in novels)
                  Padding(
                    padding: const EdgeInsets.only(bottom: 10),
                    child: M3ECard(
                      variant: M3ECardVariant.filled,
                      borderRadius: BorderRadius.circular(20),
                      elevation: 0,
                      color: scheme.surfaceContainerLow,
                      onPressed: () => widget.onOpenDetail(item),
                      child: Padding(
                        padding: const EdgeInsets.all(14),
                        child: Column(
                          crossAxisAlignment: CrossAxisAlignment.start,
                          children: [
                            Row(
                              children: [
                                Container(
                                  padding: const EdgeInsets.symmetric(
                                    horizontal: 8,
                                    vertical: 3,
                                  ),
                                  decoration: BoxDecoration(
                                    color: scheme.tertiaryContainer,
                                    borderRadius: BorderRadius.circular(999),
                                  ),
                                  child: Text(
                                    '小说',
                                    style: textTheme.labelSmall?.copyWith(
                                      color: scheme.onTertiaryContainer,
                                      fontWeight: FontWeight.w700,
                                    ),
                                  ),
                                ),
                                const SizedBox(width: 8),
                                Expanded(
                                  child: Text(
                                    item.title,
                                    maxLines: 1,
                                    overflow: TextOverflow.ellipsis,
                                    style: textTheme.titleSmall?.copyWith(
                                      fontWeight: FontWeight.w800,
                                    ),
                                  ),
                                ),
                                IconButton(
                                  visualDensity: VisualDensity.compact,
                                  onPressed: () => c.toggleBookmark(item),
                                  icon: Icon(
                                    c.bookmarkedIds.contains(item.id)
                                        ? Icons.favorite_rounded
                                        : Icons.favorite_border_rounded,
                                    size: 18,
                                    color: c.bookmarkedIds.contains(item.id)
                                        ? scheme.primary
                                        : scheme.onSurfaceVariant,
                                  ),
                                ),
                              ],
                            ),
                            const SizedBox(height: 4),
                            Text(
                              '${item.artistName} · 收藏 ${item.bookmarkCount}',
                              style: textTheme.labelSmall?.copyWith(
                                color: scheme.onSurfaceVariant,
                              ),
                            ),
                            if (item.tags.isNotEmpty) ...[
                              const SizedBox(height: 8),
                              Wrap(
                                spacing: 6,
                                runSpacing: 6,
                                children: [
                                  for (final tag in item.tags.take(4))
                                    Container(
                                      padding: const EdgeInsets.symmetric(
                                        horizontal: 8,
                                        vertical: 3,
                                      ),
                                      decoration: BoxDecoration(
                                        color: scheme.surfaceContainerHigh,
                                        borderRadius: BorderRadius.circular(
                                          999,
                                        ),
                                      ),
                                      child: Text(
                                        '#$tag',
                                        style: textTheme.labelSmall,
                                      ),
                                    ),
                                ],
                              ),
                            ],
                          ],
                        ),
                      ),
                    ),
                  ),
              ],
            ),
          if (feed.loading) const LinearProgressIndicator(),
          if (!_showTags && feed.nextOffset != null)
            Center(
              child: FilledButton.tonal(
                onPressed: feed.loading
                    ? null
                    : () => c.loadAuxiliaryRecommendations(
                        PtiloRecommendationType.novel,
                        more: true,
                      ),
                child: Text(t.ptilo.load_more_recommended_artworks),
              ),
            ),
        ],
      ),
    );
  }
}

class PtiloOfficialFavoritesPane extends StatelessWidget {
  const PtiloOfficialFavoritesPane({
    super.key,
    required this.controller,
    required this.onOpenArtist,
  });

  final PtiloWorkspaceController controller;
  final void Function(String artistId, String artistName) onOpenArtist;

  @override
  Widget build(BuildContext context) {
    final artists = <String, String>{
      for (final a in controller.activeFollowingList) a.artistId: a.artistName,
    };
    return ListView(
      key: const ValueKey('ptilo_official_favorites_pane'),
      padding: const EdgeInsets.fromLTRB(20, 20, 20, 96),
      children: [
        Text(
          t.ptilo.official_favorite_tags_followed_artists,
          style: Theme.of(context).textTheme.headlineSmall
              ?.copyWith(fontWeight: FontWeight.w700),
        ),
        const SizedBox(height: 12),
        Wrap(
          spacing: 8,
          runSpacing: 8,
          children: [
            for (final tag in controller.favoriteTags)
              Chip(label: Text('#$tag')),
          ],
        ),
        const SizedBox(height: 14),
        for (final e in artists.entries)
          Card(
            margin: const EdgeInsets.only(bottom: 8),
            child: ListTile(
              title: Text(e.value),
              subtitle: Text('UID ${e.key}'),
              trailing: FilledButton.tonal(
                onPressed: () => onOpenArtist(e.key, e.value),
                child: Text(t.ptilo.artist_homepage),
              ),
            ),
          ),
      ],
    );
  }
}

/// 1:1 对齐原版 `PtiloStatsWidgets.kt`：统计趋势条形摘要卡片。
class PtiloStatsSummaryWidgets extends StatelessWidget {
  const PtiloStatsSummaryWidgets({super.key, required this.controller});

  final PtiloWorkspaceController controller;

  @override
  Widget build(BuildContext context) {
    final scheme = Theme.of(context).colorScheme;
    final rows = [
      (
        t.ptilo.recommendation_pool,
        controller.recommendItems.length,
        scheme.primary,
      ),
      (
        t.ptilo.cloud_bookmark,
        controller.activeBookmarkList.length,
        scheme.secondary,
      ),
      (t.ptilo.local_keep, controller.keptIds.length, scheme.tertiary),
      (
        t.ptilo.browse_history,
        controller.browseHistory.length,
        scheme.primaryContainer,
      ),
    ];
    final maxVal = rows.fold<int>(1, (a, b) => a > b.$2 ? a : b.$2);

    return Card(
      key: const ValueKey('ptilo_stats_widgets'),
      child: Padding(
        padding: const EdgeInsets.all(16),
        child: Column(
          crossAxisAlignment: CrossAxisAlignment.start,
          children: [
            Text(
              t.ptilo.assets_behavior_distribution,
              style: Theme.of(context).textTheme.titleSmall
                  ?.copyWith(fontWeight: FontWeight.w700),
            ),
            const SizedBox(height: 10),
            for (final r in rows) ...[
              Row(
                children: [
                  SizedBox(width: 68, child: Text(r.$1)),
                  Expanded(
                    child: M3EProgressIndicator.linear(
                      value: (r.$2 / maxVal).clamp(0.0, 1.0),
                    ),
                  ),
                  const SizedBox(width: 8),
                  Text('${r.$2}'),
                ],
              ),
              const SizedBox(height: 8),
            ],
          ],
        ),
      ),
    );
  }
}
