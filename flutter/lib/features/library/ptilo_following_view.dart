import 'package:flutter/material.dart';

import 'package:ptilo_flutter/i18n/strings.g.dart';

import 'package:venire_design_system/venire_design_system.dart';

import 'package:ptilo_flutter/core/ptilo_async_image.dart';
import 'package:ptilo_flutter/core/ptilo_glyph_icons.dart';
import 'package:ptilo_flutter/features/discover/ptilo_feed_cards.dart';
import 'package:ptilo_flutter/features/library/ptilo_following_filter_sheet.dart';
import 'package:ptilo_flutter/features/library/ptilo_following_user_rail.dart';
import 'package:ptilo_flutter/features/library/ptilo_recommended_artists_widget.dart';
import 'package:ptilo_flutter/features/discover/ptilo_masonry_grid.dart';
import 'package:ptilo_flutter/features/reader/ptilo_resume_progress_banner.dart';
import 'package:ptilo_flutter/workspace/ptilo_workspace_controller.dart';

/// 1:1 复刻原版 `PtiloFollowingPage.kt`（严格对齐 `07_following.png` 横竖屏双基线）：
/// - 顶栏：四叶草异形点 + `关注动态` 标题 + Connected 媒体透镜组（全部/插画·漫画/小说）+ 快速回顾 `▶` + 刷新 `↻`；
///   窄屏（`< 600dp`）自动将媒体透镜组换至第二行全宽铺排；
/// - 筛选与布局切换栏：左侧合并筛选按钮（`PtiloFollowingFilterButton`，抽屉内含关注范围 / 按画师分组 / 可搜索画师列表），右侧一键切换 `信息流` / `瀑布流`；
/// - 按画师分组社交信息流（`PtiloGroupedArtistSocialCard`）；
/// - 双模式作品流（瀑布流 4 列/2 列 + 社交信息流双列/单列帖子卡）与底部居中 `加载更多插画` 胶囊按钮。
class PtiloFollowingView extends StatefulWidget {
  const PtiloFollowingView({
    super.key,
    required this.controller,
    required this.onOpenDetail,
    required this.onOpenArtist,
    this.onOpenQuickReview,
    this.onOpenRecommendedArtists,
  });

  final PtiloWorkspaceController controller;
  final ValueChanged<PtiloArtworkItem> onOpenDetail;
  final void Function(String artistId, String artistName) onOpenArtist;
  final VoidCallback? onOpenQuickReview;
  final VoidCallback? onOpenRecommendedArtists;

  @override
  State<PtiloFollowingView> createState() => _PtiloFollowingViewState();
}

class _PtiloFollowingViewState extends State<PtiloFollowingView> {
  String _restrict = 'all'; // all | public | private
  String? _selectedArtistId;
  bool _groupByArtist = false;
  bool _hideBookmarked = false;
  bool _hideAi = false;
  PtiloFollowingQuickBarMode _quickBarMode =
      PtiloFollowingQuickBarMode.groupAndArtists;

  @override
  void initState() {
    super.initState();
    loadFollowingQuickBarMode().then((saved) {
      if (mounted && saved != _quickBarMode) {
        setState(() => _quickBarMode = saved);
      }
    });
  }

  void _selectRestrict(String next) {
    if (_restrict == next) return;
    setState(() => _restrict = next);
    widget.controller.loadFollowingFeed(refresh: true, restrict: next);
  }

  void _selectQuickBarMode(PtiloFollowingQuickBarMode next) {
    if (_quickBarMode == next) return;
    setState(() => _quickBarMode = next);
    saveFollowingQuickBarMode(next);
  }

  @override
  Widget build(BuildContext context) {
    final c = widget.controller;
    final scheme = Theme.of(context).colorScheme;
    final allItems = c.activeFollowingList;
    final illustItems = allItems
        .where((a) => a.mediaType != PtiloMediaLens.novel)
        .toList(growable: false);
    final novelItems = allItems
        .where((a) => a.mediaType == PtiloMediaLens.novel)
        .toList(growable: false);
    final lensItems = switch (c.mediaLens) {
      PtiloMediaLens.all => allItems,
      PtiloMediaLens.novel => novelItems,
      _ => illustItems,
    };
    final items = lensItems
        .where((a) {
          if (_selectedArtistId != null && a.artistId != _selectedArtistId) {
            return false;
          }
          if (_hideBookmarked && c.bookmarkedIds.contains(a.id)) return false;
          if (_hideAi && a.isAi) return false;
          return true;
        })
        .toList(growable: false);

    return LayoutBuilder(
      builder: (context, constraints) {
        final isCompact = constraints.maxWidth < 600;
        final hPad = isCompact ? 12.0 : 24.0;
        final spacing = isCompact ? 8.0 : 12.0;

        final contentWidth = constraints.maxWidth - hPad * 2;
        return CustomScrollView(
          key: const ValueKey('ptilo_following_page'),
          restorationId: 'following_scroll',
          slivers: [
            SliverPadding(
              padding: EdgeInsets.fromLTRB(
                hPad,
                isCompact ? 12 : 18,
                hPad,
                items.isEmpty && c.loadingFollowing ? 108 : spacing + 2,
              ),
              sliver: SliverToBoxAdapter(
                child: Column(
                  crossAxisAlignment: CrossAxisAlignment.stretch,
                  children: [
                    _PtiloFollowingHeader(
                      isCompact: isCompact,
                      mediaLens: c.mediaLens,
                      allCount: allItems.length,
                      illustCount: illustItems.length,
                      novelCount: novelItems.length,
                      isLoading: c.loadingFollowing,
                      onSelectLens: c.setMediaLens,
                      onOpenQuickReview: widget.onOpenQuickReview ?? () {},
                      onRefresh: () => c.loadFollowingFeed(refresh: true),
                    ),
                    const SizedBox(height: 10),
                    // 筛选与布局模式切换行：左侧合并筛选按钮 + 中间可自定义快捷条 + 右侧布局切换
                    Row(
                      children: [
                        ConstrainedBox(
                          constraints: BoxConstraints(
                            maxWidth: isCompact ? 136 : 220,
                          ),
                          child: PtiloFollowingFilterButton(
                            controller: c,
                            items: lensItems,
                            restrict: _restrict,
                            selectedArtistId: _selectedArtistId,
                            groupByArtist: _groupByArtist,
                            hideBookmarked: _hideBookmarked,
                            hideAi: _hideAi,
                            quickBarMode: _quickBarMode,
                            onSelectRestrict: _selectRestrict,
                            onSelectArtistFilter: (artistId) => setState(
                              () => _selectedArtistId = artistId,
                            ),
                            onToggleGroupByArtist: () => setState(
                              () => _groupByArtist = !_groupByArtist,
                            ),
                            onToggleHideBookmarked: () => setState(
                              () => _hideBookmarked = !_hideBookmarked,
                            ),
                            onToggleHideAi: () => setState(
                              () => _hideAi = !_hideAi,
                            ),
                            onSelectQuickBarMode: _selectQuickBarMode,
                            onOpenArtistBubble: widget.onOpenArtist,
                          ),
                        ),
                        const SizedBox(width: 8),
                        Expanded(
                          child: PtiloFollowingQuickFilterStrip(
                            controller: c,
                            items: lensItems,
                            mode: _quickBarMode,
                            restrict: _restrict,
                            selectedArtistId: _selectedArtistId,
                            groupByArtist: _groupByArtist,
                            hideBookmarked: _hideBookmarked,
                            hideAi: _hideAi,
                            onSelectRestrict: _selectRestrict,
                            onSelectArtistFilter: (artistId) => setState(
                              () => _selectedArtistId = artistId,
                            ),
                            onToggleGroupByArtist: () => setState(
                              () => _groupByArtist = !_groupByArtist,
                            ),
                            onToggleHideBookmarked: () => setState(
                              () => _hideBookmarked = !_hideBookmarked,
                            ),
                            onToggleHideAi: () => setState(
                              () => _hideAi = !_hideAi,
                            ),
                            onOpenArtistBubble: widget.onOpenArtist,
                            onSelectMode: _selectQuickBarMode,
                          ),
                        ),
                        const SizedBox(width: 8),
                        _LayoutModeSwitchButton(
                          layoutMode: c.layoutModeFor('following'),
                          compact: isCompact,
                          onToggle: () {
                            final current = c.layoutModeFor('following');
                            final next = current == PtiloFeedLayoutMode.masonry
                                ? PtiloFeedLayoutMode.stream
                                : PtiloFeedLayoutMode.masonry;
                            c.setLayoutModeFor('following', next);
                          },
                        ),
                      ],
                    ),
                    PtiloResumeProgressBanner(
                      controller: c,
                      streamKey: 'following:$_restrict',
                      onResumeWorkId: (wid) {
                        final found = items
                            .where((a) => a.id == wid)
                            .firstOrNull;
                        if (found != null) {
                          widget.onOpenDetail(found);
                        }
                      },
                    ),
                  ],
                ),
              ),
            ),
            if (widget.onOpenRecommendedArtists != null)
              SliverPadding(
                padding: EdgeInsets.fromLTRB(hPad, 0, hPad, spacing + 2),
                sliver: SliverToBoxAdapter(
                  child: PtiloRecommendedArtistsWidget(
                    controller: c,
                    onOpenDetail: widget.onOpenDetail,
                    onOpenArtist: widget.onOpenArtist,
                    onOpenFullView: widget.onOpenRecommendedArtists,
                  ),
                ),
              ),
            if (items.isEmpty && !c.loadingFollowing)
              SliverPadding(
                padding: EdgeInsets.fromLTRB(hPad, 0, hPad, 108),
                sliver: SliverToBoxAdapter(
                  child: M3ECard(
                    variant: M3ECardVariant.filled,
                    color: scheme.surfaceContainerHigh,
                    borderRadius: BorderRadius.circular(24),
                    elevation: 0,
                    padding: const EdgeInsets.all(28),
                    child: Column(
                      children: [
                        M3EShapeContainer(
                          kind: M3EShapeKind.clover4Leaf,
                          width: 48,
                          height: 48,
                          color: scheme.primaryContainer,
                          child: GlyphIcon(
                            AppGlyphs.account,
                            color: scheme.onPrimaryContainer,
                          ),
                        ),
                        const SizedBox(height: 12),
                        Text(
                          c.authStatus?.authenticated == false
                              ? t.ptilo.sign_in_to_view_the_following_feed
                              : t.ptilo.no_following_feed_yet,
                          style: Theme.of(context).textTheme.titleMedium
                              ?.copyWith(fontWeight: FontWeight.w800),
                        ),
                        const SizedBox(height: 4),
                        Text(
                          c.authStatus?.authenticated == false
                              ? t
                                    .ptilo
                                    .sign_in_to_pixiv_to_see_followed_artists_illustration_and_novel_updates_in_one_timeline
                              : t
                                    .ptilo
                                    .follow_more_creators_to_receive_their_latest_illustration_and_novel_updates_here,
                          textAlign: TextAlign.center,
                          style: Theme.of(context).textTheme.bodySmall
                              ?.copyWith(color: scheme.onSurfaceVariant),
                        ),
                      ],
                    ),
                  ),
                ),
              )
            else if (_groupByArtist)
              SliverPadding(
                padding: EdgeInsets.symmetric(horizontal: hPad),
                sliver: _buildGroupedArtistSliver(
                  context,
                  items: items,
                  spacing: spacing,
                ),
              )
            else if (c.layoutModeFor('following') == PtiloFeedLayoutMode.stream)
              SliverPadding(
                padding: EdgeInsets.symmetric(horizontal: hPad),
                sliver: _buildSocialSliverFeed(
                  context,
                  items: items,
                  width: contentWidth,
                  spacing: spacing,
                ),
              )
            else
              SliverPadding(
                padding: EdgeInsets.symmetric(horizontal: hPad),
                sliver: _buildMasonrySliver(
                  context,
                  items: items,
                  width: contentWidth,
                ),
              ),
            if (items.isNotEmpty)
              SliverPadding(
                padding: EdgeInsets.fromLTRB(hPad, 18, hPad, 108),
                sliver: SliverToBoxAdapter(
                  child: Center(
                    child: FilledButton.tonal(
                      key: const ValueKey('following_load_more_btn'),
                      style: FilledButton.styleFrom(
                        shape: const StadiumBorder(),
                        padding: const EdgeInsets.symmetric(
                          horizontal: 22,
                          vertical: 12,
                        ),
                      ),
                      onPressed: c.loadingFollowing
                          ? null
                          : () => c.loadFollowingFeed(refresh: false),
                      child: Text(
                        c.loadingFollowing
                            ? t.ptilo.loading
                            : t.ptilo.load_more_illustrations,
                        style: const TextStyle(fontWeight: FontWeight.w700),
                      ),
                    ),
                  ),
                ),
              ),
          ],
        );
      },
    );
  }

  Widget _buildGroupedArtistSliver(
    BuildContext context, {
    required List<PtiloArtworkItem> items,
    required double spacing,
  }) {
    final grouped = <String, List<PtiloArtworkItem>>{};
    for (final art in items) {
      grouped.putIfAbsent(art.artistId, () => []).add(art);
    }
    final entries = grouped.entries.toList(growable: false);
    return SliverList.builder(
      itemCount: entries.length,
      itemBuilder: (context, idx) {
        final works = entries[idx].value;
        final first = works.first;
        return Padding(
          padding: EdgeInsets.only(
            bottom: idx < entries.length - 1 ? spacing : 0,
          ),
          child: PtiloGroupedArtistSocialCard(
            controller: widget.controller,
            artistId: first.artistId,
            artistName: first.artistName,
            artistAvatarUrl: resolveFollowingArtistAvatarUrl(
              widget.controller,
              first.artistId,
              fallback: first.authorAvatarUrl,
            ),
            works: works,
            onOpenDetail: widget.onOpenDetail,
            onOpenArtist: widget.onOpenArtist,
          ),
        );
      },
    );
  }

  Widget _buildMasonrySliver(
    BuildContext context, {
    required List<PtiloArtworkItem> items,
    required double width,
  }) {
    final c = widget.controller;
    final cols = computeAdaptiveColumnCount(
      viewportWidth: width,
      layoutMode: c.layoutModeFor('following'),
      densityOffset: c.densityOffset,
    );
    return PtiloSliverMasonryGrid<PtiloArtworkItem>(
      items: items,
      columnCount: cols,
      itemBuilder: (context, art, _) => PtiloOverlayArtworkCard(
        artwork: art,
        client: c.client,
        sourcePrefix: 'following',
        bookmarkCue: c.bookmarkCue,
        bookmarked: c.bookmarkedIds.contains(art.id),
        isKept: c.isArtworkKept(art),
        infoStyle: c.cardInfoStyle,
        enableMultiCarousel: c.masonryMultiImageCarousel,
        enableDragFollow: c.cardDragFollow,
        aspectRatio: computePtiloAspectRatio(
          width: art.width,
          height: art.height,
          mode: c.cardAspectMode,
        ),
        favoriteTags: c.favoriteTags,
        blockedTags: c.mutedTags.toSet(),
        onOpenDetail: () => widget.onOpenDetail(art),
        onToggleBookmark: () => c.toggleBookmark(art),
        onToggleKeep: () => c.toggleKeep(art),
        onOpenArtist: () => widget.onOpenArtist(art.artistId, art.artistName),
        onQuickDownload: () => c.enqueueDownload(art),
        onToggleFavoriteTag: c.toggleFavoriteTag,
        onToggleMuteTag: (tag) => c.mutedTags.contains(tag)
            ? c.removeMuteTag(tag)
            : c.addMuteTag(tag),
      ),
    );
  }

  Widget _buildSocialSliverFeed(
    BuildContext context, {
    required List<PtiloArtworkItem> items,
    required double width,
    required double spacing,
  }) {
    final c = widget.controller;
    final scheme = Theme.of(context).colorScheme;
    final cols = width >= 720 ? 2 : 1;

    Widget buildPost(PtiloArtworkItem art) {
      final bookmarked = c.bookmarkedIds.contains(art.id);
      return M3ECard(
        key: ValueKey('following_social_post_${art.id}'),
        variant: M3ECardVariant.filled,
        color: scheme.surfaceContainerHigh,
        borderRadius: BorderRadius.circular(24),
        elevation: 0,
        padding: const EdgeInsets.all(14),
        semanticLabel: art.title,
        onPressed: () => widget.onOpenDetail(art),
        child: Column(
          crossAxisAlignment: CrossAxisAlignment.start,
          children: [
            M3EButton(
              style: M3EButtonStyle.text,
              shape: M3EButtonShape.square,
              onPressed: () => widget.onOpenArtist(art.artistId, art.artistName),
              semanticLabel: art.artistName,
              decoration: M3EButtonDecoration(
                backgroundColor: const WidgetStatePropertyAll(
                  Colors.transparent,
                ),
                foregroundColor: WidgetStatePropertyAll(scheme.onSurface),
                padding: EdgeInsets.zero,
                minimumSize: Size.zero,
                borderRadius: 14,
                tapTargetSize: venireCompactM3ETapTarget,
                alignment: Alignment.centerLeft,
              ),
              child: Row(
                children: [
                  M3EShapeContainer(
                    kind: M3EShapeKind.cookie7Sided,
                    width: 34,
                    height: 34,
                    color: scheme.primaryContainer,
                    child: Center(
                      child: Text(
                        art.artistName.isNotEmpty
                            ? art.artistName.substring(0, 1)
                            : t.ptilo.art,
                        style: TextStyle(
                          fontWeight: FontWeight.w800,
                          color: scheme.onPrimaryContainer,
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
                          art.artistName,
                          maxLines: 1,
                          overflow: TextOverflow.ellipsis,
                          style: Theme.of(context).textTheme.titleSmall
                              ?.copyWith(fontWeight: FontWeight.w800),
                        ),
                        Text(
                          art.mediaType == PtiloMediaLens.novel
                              ? t.ptilo.novels
                              : t.ptilo.illustrations,
                          style: Theme.of(context).textTheme.labelSmall
                              ?.copyWith(color: scheme.onSurfaceVariant),
                        ),
                      ],
                    ),
                  ),
                  if (art.pageCount > 1)
                    Container(
                      padding: const EdgeInsets.symmetric(
                        horizontal: 8,
                        vertical: 3,
                      ),
                      decoration: BoxDecoration(
                        color: scheme.surfaceContainerHighest,
                        borderRadius: BorderRadius.circular(999),
                      ),
                      child: Text(
                        '${art.pageCount}P',
                        style: Theme.of(context).textTheme.labelSmall?.copyWith(
                          fontWeight: FontWeight.w700,
                        ),
                      ),
                    ),
                ],
              ),
            ),
            const SizedBox(height: 10),
            ClipRRect(
              borderRadius: BorderRadius.circular(18),
              child: AspectRatio(
                aspectRatio: (art.width / art.height).clamp(1.15, 1.5),
                child: PtiloAsyncImage(
                  url: art.cardThumbnailUrl,
                  client: c.client,
                  fit: BoxFit.cover,
                  headers: art.mediaHeaders.isEmpty ? null : art.mediaHeaders,
                  fallbackTopColor: art.topColor,
                  fallbackBottomColor: art.bottomColor,
                ),
              ),
            ),
            const SizedBox(height: 10),
            Row(
              children: [
                Expanded(
                  child: Column(
                    crossAxisAlignment: CrossAxisAlignment.start,
                    children: [
                      Text(
                        art.title,
                        maxLines: 1,
                        overflow: TextOverflow.ellipsis,
                        style: Theme.of(context).textTheme.titleSmall?.copyWith(
                          fontWeight: FontWeight.w800,
                        ),
                      ),
                      const SizedBox(height: 2),
                      Text(
                        t.ptilo
                            .bookmarked_art_bookmarkcount_art_pagecount_images(
                              ph1: art.bookmarkCount,
                              ph2: art.pageCount,
                            ),
                        style: Theme.of(context).textTheme.labelSmall?.copyWith(
                          color: scheme.onSurfaceVariant,
                        ),
                      ),
                    ],
                  ),
                ),
                IconButton.filledTonal(
                  onPressed: () => c.toggleBookmark(art),
                  icon: AnimatedGlyphIcon(
                    AppGlyphs.heart,
                    filled: bookmarked,
                    size: 18,
                    color: bookmarked ? scheme.primary : null,
                  ),
                ),
              ],
            ),
          ],
        ),
      );
    }

    if (cols == 1) {
      return SliverList.builder(
        itemCount: items.length,
        itemBuilder: (context, index) => Padding(
          padding: EdgeInsets.only(bottom: index < items.length - 1 ? spacing : 0),
          child: buildPost(items[index]),
        ),
      );
    }

    final rowCount = (items.length + 1) ~/ 2;
    return SliverList.builder(
      itemCount: rowCount,
      itemBuilder: (context, rowIndex) {
        final left = items[rowIndex * 2];
        final rightIdx = rowIndex * 2 + 1;
        return Padding(
          padding: EdgeInsets.only(bottom: rowIndex < rowCount - 1 ? spacing : 0),
          child: Row(
            crossAxisAlignment: CrossAxisAlignment.start,
            children: [
              Expanded(child: buildPost(left)),
              SizedBox(width: spacing),
              Expanded(
                child: rightIdx < items.length
                    ? buildPost(items[rightIdx])
                    : const SizedBox.shrink(),
              ),
            ],
          ),
        );
      },
    );
  }
}

class _PtiloFollowingHeader extends StatelessWidget {
  const _PtiloFollowingHeader({
    required this.isCompact,
    required this.mediaLens,
    required this.allCount,
    required this.illustCount,
    required this.novelCount,
    required this.isLoading,
    required this.onSelectLens,
    required this.onOpenQuickReview,
    required this.onRefresh,
  });

  final bool isCompact;
  final PtiloMediaLens mediaLens;
  final int allCount;
  final int illustCount;
  final int novelCount;
  final bool isLoading;
  final ValueChanged<PtiloMediaLens> onSelectLens;
  final VoidCallback onOpenQuickReview;
  final VoidCallback onRefresh;

  @override
  Widget build(BuildContext context) {
    final scheme = Theme.of(context).colorScheme;
    final titleRow = Row(
      mainAxisSize: MainAxisSize.min,
      children: [
        M3EShapeContainer(
          kind: M3EShapeKind.clover4Leaf,
          width: 14,
          height: 14,
          color: scheme.primary,
        ),
        const SizedBox(width: 8),
        Text(
          t.ptilo.following_feed,
          style: Theme.of(context).textTheme.headlineSmall
              ?.copyWith(fontWeight: FontWeight.w800),
        ),
      ],
    );

    final lensGroup = _PtiloConnectedTabGroup<PtiloMediaLens>(
      items: const [
        PtiloMediaLens.all,
        PtiloMediaLens.illust,
        PtiloMediaLens.novel,
      ],
      selected: mediaLens == PtiloMediaLens.manga
          ? PtiloMediaLens.illust
          : mediaLens,
      keyPrefix: 'following_lens_',
      iconOf: (l) => switch (l) {
        PtiloMediaLens.all => Icons.grid_view_rounded,
        PtiloMediaLens.novel => Icons.menu_book_rounded,
        _ => Icons.palette_rounded,
      },
      labelOf: (l) => switch (l) {
        PtiloMediaLens.all =>
          allCount > 0 ? t.ptilo.all_allcount(ph1: allCount) : t.ptilo.all,
        PtiloMediaLens.novel =>
          novelCount > 0
              ? t.ptilo.novels_novelcount(ph1: novelCount)
              : t.ptilo.novel,
        _ =>
          illustCount > 0
              ? t.ptilo.illustrations_manga_illustcount(ph1: illustCount)
              : t.ptilo.illustrations_manga,
      },
      onSelect: onSelectLens,
    );

    final actions = Row(
      mainAxisSize: MainAxisSize.min,
      children: [
        _SquircleActionButton(
          key: const ValueKey('following_open_recall_btn'),
          icon: Icons.play_arrow_rounded,
          tooltip: t.ptilo.review_the_current_following_feed,
          size: 40,
          onPressed: onOpenQuickReview,
        ),
        const SizedBox(width: 6),
        _SquircleActionButton(
          key: const ValueKey('following_refresh_btn'),
          icon: Icons.refresh_rounded,
          tooltip: t.ptilo.refresh_following_feed,
          size: 44,
          loading: isLoading,
          onPressed: isLoading ? null : onRefresh,
        ),
      ],
    );

    if (isCompact) {
      return Column(
        crossAxisAlignment: CrossAxisAlignment.start,
        children: [
          Row(
            children: [
              Expanded(child: titleRow),
              actions,
            ],
          ),
          const SizedBox(height: 10),
          SingleChildScrollView(
            scrollDirection: Axis.horizontal,
            child: lensGroup,
          ),
        ],
      );
    }

    return Row(
      children: [
        titleRow,
        const Spacer(),
        lensGroup,
        const SizedBox(width: 8),
        actions,
      ],
    );
  }
}

/// 复用 Venire 统一 [ConnectedButtonGroup] 形状布局系统（支持稳定子项 `ValueKey` 与连续圆角形变）。
class _PtiloConnectedTabGroup<T> extends StatelessWidget {
  const _PtiloConnectedTabGroup({
    required this.items,
    required this.selected,
    required this.labelOf,
    required this.onSelect,
    required this.keyPrefix,
    this.iconOf,
  });

  final List<T> items;
  final T selected;
  final String Function(T) labelOf;
  final IconData Function(T)? iconOf;
  final ValueChanged<T> onSelect;
  final String keyPrefix;

  @override
  Widget build(BuildContext context) {
    return ConnectedButtonGroup.singleSelect<T>(
      size: ConnectedButtonSize.s,
      height: kPtiloConnectedTabHeight,
      spacing: 3,
      selected: selected,
      options: [
        for (var i = 0; i < items.length; i++)
          ConnectedButtonOption<T>(
            key: ValueKey('$keyPrefix$i'),
            value: items[i],
            icon: iconOf == null
                ? null
                : PtiloGlyphIcon.fromIconData(
                    iconOf!(items[i]),
                    filled: items[i] == selected,
                    animated: true,
                    size: 16,
                  ),
            label: Text(labelOf(items[i]), maxLines: 1),
          ),
      ],
      onChanged: onSelect,
    );
  }
}

class _LayoutModeSwitchButton extends StatelessWidget {
  const _LayoutModeSwitchButton({
    required this.layoutMode,
    required this.compact,
    required this.onToggle,
  });

  final PtiloFeedLayoutMode layoutMode;
  final bool compact;
  final VoidCallback onToggle;

  @override
  Widget build(BuildContext context) {
    final scheme = Theme.of(context).colorScheme;
    final isMasonry = layoutMode == PtiloFeedLayoutMode.masonry;
    final icon = isMasonry
        ? Icons.view_agenda_rounded
        : Icons.dashboard_rounded;
    final label = isMasonry ? t.ptilo.feed : t.ptilo.waterfall;
    final hint = t.ptilo.switch_to_label(ph1: label);

    return M3EButton.tonal(
      key: const ValueKey('following_layout_mode_toggle'),
      shape: M3EButtonShape.square,
      size: compact
          ? M3EButtonSize.sm.copyWith(
              height: kPtiloActionButtonSize,
              width: kPtiloActionButtonSize,
              hPadding: 0,
            )
          : M3EButtonSize.sm.copyWith(
              height: kPtiloActionButtonSize,
              hPadding: 14,
              iconGap: 6,
            ),
      tooltip: hint,
      semanticLabel: hint,
      onPressed: onToggle,
      decoration: M3EButtonDecoration(
        backgroundColor: WidgetStatePropertyAll(
          scheme.secondaryContainer.withValues(alpha: 0.72),
        ),
        foregroundColor: WidgetStatePropertyAll(scheme.onSecondaryContainer),
        textStyle: Theme.of(
          context,
        ).textTheme.labelLarge?.copyWith(fontWeight: FontWeight.w700),
        padding: compact
            ? EdgeInsets.zero
            : const EdgeInsets.symmetric(horizontal: 14),
        minimumSize: compact
            ? const Size.square(kPtiloActionButtonSize)
            : const Size(0, kPtiloActionButtonSize),
        fixedSize: compact ? const Size.square(kPtiloActionButtonSize) : null,
        borderRadius: 13,
        tapTargetSize: venireCompactM3ETapTarget,
      ),
      icon: compact ? null : PtiloGlyphIcon.fromIconData(icon, size: 18),
      label: compact ? null : Text(label, maxLines: 1),
      child: compact
          ? PtiloGlyphIcon.fromIconData(icon, size: kPtiloActionIconSize)
          : null,
    );
  }
}

class _SquircleActionButton extends StatelessWidget {
  const _SquircleActionButton({
    super.key,
    required this.icon,
    required this.tooltip,
    required this.size,
    required this.onPressed,
    this.loading = false,
  });

  final IconData icon;
  final String tooltip;
  final double size;
  final VoidCallback? onPressed;
  final bool loading;

  @override
  Widget build(BuildContext context) {
    final scheme = Theme.of(context).colorScheme;
    return M3EButton.tonal(
      shape: M3EButtonShape.square,
      size: M3EButtonSize.sm.copyWith(height: size, width: size, hPadding: 0),
      onPressed: onPressed,
      tooltip: tooltip,
      semanticLabel: tooltip,
      decoration: M3EButtonDecoration(
        backgroundColor: WidgetStatePropertyAll(scheme.surfaceContainerHigh),
        foregroundColor: WidgetStatePropertyAll(scheme.onSurfaceVariant),
        padding: EdgeInsets.zero,
        minimumSize: Size.square(size),
        borderRadius: 14,
        tapTargetSize: venireCompactM3ETapTarget,
      ),
      child: loading
          ? const SizedBox(
              width: 16,
              height: 16,
              child: FittedBox(child: M3EProgressIndicator.circular()),
            )
          : PtiloGlyphIcon.fromIconData(icon, size: 20),
    );
  }
}
