import 'dart:io';
import 'dart:math' as math;
import 'dart:ui' as ui;

import 'package:ptilo_flutter/i18n/strings.g.dart';

import 'package:flutter/material.dart';
import 'package:flutter/services.dart';
import 'package:ptilo_bridge/ptilo_bridge.dart';
import 'package:venire_bento_detail/venire_bento_detail.dart';
import 'package:venire_design_system/venire_design_system.dart';
import 'package:venire_side_detail/venire_side_detail.dart';
import 'package:venire_shell_ui/venire_shell_ui.dart';
import 'package:venire_source_contracts/venire_source_contracts.dart'
    show MediaWork;
import 'package:venire_workspace_bubbles/venire_workspace_bubbles.dart';

import 'package:ptilo_flutter/features/detail/ptilo_ai_compare_viewer.dart';
import 'package:ptilo_flutter/features/reader/ptilo_reader_collection.dart';
import 'package:ptilo_flutter/features/detail/ptilo_artist_and_tag_badges.dart';
import 'package:ptilo_flutter/features/detail/ptilo_artist_related_sheet.dart';
import 'package:ptilo_flutter/features/detail/ptilo_artist_selection_bar.dart';
import 'package:ptilo_flutter/core/ptilo_async_image.dart';
import 'package:ptilo_flutter/core/ptilo_retained_surface.dart';
import 'package:ptilo_flutter/features/detail/ptilo_context_menu_and_ugoira.dart';
import 'package:ptilo_flutter/features/detail/ptilo_detail_comments_pane.dart';
import 'package:ptilo_flutter/features/detail/ptilo_detail_download_feedback.dart';
import 'package:ptilo_flutter/features/detail/ptilo_detail_live_host.dart';
import 'package:ptilo_flutter/features/detail/ptilo_detail_presentation.dart';
import 'package:ptilo_flutter/features/detail/ptilo_detail_toolbar_config.dart';
import 'package:ptilo_flutter/features/detail/ptilo_side_detail_settings.dart';
import 'package:ptilo_flutter/features/dialogs/ptilo_extra_dialogs.dart';
import 'package:ptilo_flutter/features/dialogs/ptilo_feature_dialogs.dart';
import 'package:ptilo_flutter/features/dialogs/ptilo_feed_density_popover.dart';
import 'package:ptilo_flutter/features/dialogs/ptilo_unified_collection_filter_sheet.dart';
import 'package:ptilo_flutter/features/discover/ptilo_feed_cards.dart';
import 'package:ptilo_flutter/features/discover/ptilo_masonry_grid.dart';
import 'package:ptilo_flutter/features/discover/ptilo_recommendation_paging.dart';
import 'package:ptilo_flutter/features/discover/ptilo_social_feed_layout.dart';
import 'package:ptilo_flutter/features/discover/ptilo_timeline_feed.dart';
import 'package:ptilo_flutter/features/search/ptilo_collection_filter_bar.dart';
import 'package:ptilo_flutter/shell/ptilo_navigation_shell.dart';
import 'package:ptilo_flutter/shell/ptilo_top_bar.dart';
import 'package:ptilo_flutter/shell/ptilo_top_bar_config.dart';
import 'package:ptilo_flutter/shell/ptilo_top_bar_host.dart';
import 'package:ptilo_flutter/features/detail/ptilo_artist_manga_series_section.dart';
import 'package:ptilo_flutter/features/detail/ptilo_artist_novel_series_section.dart';
import 'package:ptilo_flutter/features/reader/ptilo_novel_download_studio.dart';
import 'package:ptilo_flutter/features/reader/ptilo_novel_workspace_view.dart';
import 'package:ptilo_flutter/features/reader/ptilo_reader_handoff.dart';
import 'package:ptilo_flutter/features/quick_review/ptilo_quick_review_page.dart';
import 'package:ptilo_flutter/features/discover/ptilo_ranking_and_search_views.dart';
import 'package:ptilo_flutter/features/discover/ptilo_recommended_artists_store.dart';
import 'package:ptilo_flutter/features/search/ptilo_search_pawchive_catalog.dart';
import 'package:ptilo_flutter/features/settings/ptilo_settings_store.dart';
import 'package:ptilo_flutter/features/settings/ptilo_settings_view.dart';
import 'package:ptilo_flutter/workspace/ptilo_card_settings_scope.dart';
import 'package:ptilo_flutter/workspace/ptilo_workspace_controller.dart';

export 'package:ptilo_flutter/features/reader/ptilo_novel_workspace_view.dart' show PtiloNovelHandoffCallback;

part 'ptilo_bubble_workspace_host.dart';
part 'ptilo_artist_hero_banner.dart';
part 'ptilo_artist_workspace.dart';
part 'ptilo_artist_workspace_header.dart';
part 'ptilo_artist_creator_host.dart';
part 'ptilo_artist_workspace_grid.dart';
part 'ptilo_artist_workspace_profile.dart';
part 'ptilo_artist_mix_source_bar.dart';
part 'ptilo_artist_mix_controls.dart';



/// 1:1 复刻原版 Ptilo `PtiloIllustInspectorPane`（便当详情页）：
/// - 真实多图居中轮播 + `InteractiveViewer` 无极缩放 + 多图底部缩略图条 + Rossi 阅读器无损移交；
/// - 实时加载 `illustration.detail`（简介/原图列表）、`illustration.comments`（评论+弹幕+发评）、
///   `illustration.related`（相关作品横向书架）；
/// - 零外滚自适应 Bento 翼板信息卡、滞回弹性借宽与底栏返回评论子视图。
class PtiloBentoDetailView extends StatefulWidget {
  const PtiloBentoDetailView({
    super.key,
    required this.artwork,
    required this.controller,
    required this.initialPage,
    required this.onClose,
    required this.onOpenArtwork,
    required this.onOpenTagSearch,
    required this.onHandoffToRossi,
    this.settingsStore,
  });

  final PtiloArtworkItem artwork;
  final PtiloWorkspaceController controller;
  final int initialPage;
  final VoidCallback onClose;
  final void Function(PtiloArtworkItem art, {int page}) onOpenArtwork;
  final ValueChanged<String> onOpenTagSearch;
  final void Function(PtiloArtworkItem art, {int page}) onHandoffToRossi;
  final PtiloSettingsStore? settingsStore;

  @override
  State<PtiloBentoDetailView> createState() => _PtiloBentoDetailViewState();
}

class _PtiloBentoDetailViewState extends State<PtiloBentoDetailView> {
  static const double _kBorrowEnterScrollPx = 180.0;
  static const double _kBorrowExitScrollPx = 72.0;

  final TextEditingController _commentController = TextEditingController();
  final ScrollController _sideScrollController = ScrollController();
  late int _currentPage;
  bool _showDanmaku = true;
  bool _showFullComments = false;
  bool _relatedFocusBoosted = false;
  String? _ugoiraGifPath;
  bool _ugoiraLoading = false;
  bool _ugoiraPlaying = true;

  @override
  void initState() {
    super.initState();
    _currentPage = widget.initialPage;
    _sideScrollController.addListener(_onSideScroll);
    widget.controller.loadArtworkDetailExtras(widget.artwork);
    _resolveUgoiraIfNeeded();
  }

  @override
  void didUpdateWidget(covariant PtiloBentoDetailView oldWidget) {
    super.didUpdateWidget(oldWidget);
    if (oldWidget.artwork.id != widget.artwork.id) {
      _currentPage = widget.initialPage;
      _showFullComments = false;
      _relatedFocusBoosted = false;
      _ugoiraGifPath = null;
      _ugoiraLoading = false;
      _ugoiraPlaying = true;
      widget.controller.loadArtworkDetailExtras(widget.artwork);
      _resolveUgoiraIfNeeded();
    }
  }

  void _resolveUgoiraIfNeeded() {
    final art = widget.artwork;
    final detail = widget.controller.detailCache[art.id];
    final isUgoira =
        art.mediaType == PtiloMediaLens.ugoira ||
        (detail?.summary.isUgoira ?? false);
    if (!isUgoira ||
        !widget.controller.sourceCapabilities.isPixivBacked(art.sourceId) ||
        art.numericId <= 0 ||
        !widget.controller.client.isLiveKotlinDaemon) {
      return;
    }
    final cached = PtiloUgoiraGifCoordinator.instance.peekCachedGifPath(
      art.numericId,
    );
    if (cached != null) {
      _ugoiraGifPath = cached;
      return;
    }
    _ugoiraLoading = true;
    final targetId = art.numericId;
    PtiloUgoiraGifCoordinator.instance
        .resolveToLocalGifPath(widget.controller.client, targetId)
        .then((path) {
          if (!mounted || widget.artwork.numericId != targetId) return;
          setState(() {
            _ugoiraGifPath = path;
            _ugoiraLoading = false;
          });
        });
  }

  void _onSideScroll() {
    if (!_sideScrollController.hasClients) return;
    // 滞回判定弹性借宽：借宽后右侧列表换行减少会缩短总高度，必须用独立进出阈值避免临界抖动。
    final next = resolveScrollBorrowTarget(
      scrollPx: _sideScrollController.offset,
      currentlyBoosted: _relatedFocusBoosted,
      enterThresholdPx: _kBorrowEnterScrollPx,
      exitThresholdPx: _kBorrowExitScrollPx,
    );
    if (next != _relatedFocusBoosted && mounted) {
      setState(() => _relatedFocusBoosted = next);
    }
  }

  @override
  void dispose() {
    _sideScrollController
      ..removeListener(_onSideScroll)
      ..dispose();
    _commentController.dispose();
    super.dispose();
  }

  @override
  Widget build(BuildContext context) {
    final c = widget.controller;
    final art = widget.artwork;
    final scheme = Theme.of(context).colorScheme;
    final detail = c.detailCache[art.id];
    final pageUrls = (detail != null && detail.pageUrls.isNotEmpty)
        ? detail.pageUrls
        : art.resolvedMediaUrls;
    final totalPages = pageUrls.isNotEmpty ? pageUrls.length : art.pageCount;
    final comments = c.commentsCache[art.id] ?? const <PtiloIllustComment>[];
    final localComments = c.customCommentsByWorkId[art.id] ?? const <String>[];
    final related = c.relatedCache[art.id] ?? const <PtiloArtworkItem>[];

    final isBookmarked = c.bookmarkedIds.contains(art.id);
    final isKept = c.keptIds.contains(art.numericId);
    final isWatchLater = c.watchLaterItems.any(
      (e) => e.workId == art.numericId,
    );
    final caption = (detail?.caption ?? art.caption).replaceAll(
      RegExp(r'<[^>]+>'),
      '',
    );

    final danmakuEntries = <DanmakuEntry>[
      for (final text in localComments)
        if (text.trim().isNotEmpty)
          DanmakuEntry(
            text: text,
            source: DanmakuSource.comments,
            isSpam: isDanmakuSpamText(text),
          ),
      for (final cm in comments.take(6))
        if (cm.comment.trim().isNotEmpty)
          DanmakuEntry(
            text: cm.comment,
            source: DanmakuSource.comments,
            isSpam: isDanmakuSpamText(cm.comment),
          ),
      for (final tag in art.tags.take(3))
        if (tag.trim().isNotEmpty)
          DanmakuEntry(text: '#$tag', source: DanmakuSource.tags),
      if (art.artistName.trim().isNotEmpty &&
          (comments.isNotEmpty || localComments.isNotEmpty || art.tags.isNotEmpty))
        DanmakuEntry(
          text: t.ptilo.art_artistname_artworks(ph1: art.artistName),
          source: DanmakuSource.artistWorks,
        ),
    ];

    return LayoutBuilder(
      builder: (context, constraints) {
        final plan = computeDetailResponsivePlan(
          availableWidthDp: constraints.maxWidth,
          availableHeightDp: constraints.maxHeight,
          imageAspectRatio: art.aspectRatio,
          isPhone: constraints.maxWidth < 640,
          isMultiPage: totalPages > 1,
        );

        final mediaStore = widget.settingsStore;
        final mediaStage = ClipRRect(
          borderRadius: BorderRadius.circular(22),
          child: Stack(
            fit: StackFit.expand,
            children: [
              VenireDetailMediaView(
                key: const ValueKey('ptilo_bento_detail_media_pager'),
                mediaKey: '${art.sourceId}:${art.id}',
                config: loadPtiloSideDetailConfig(
                  mediaStore,
                  tabsMinWidth: 640,
                ),
                thumbnailSettings: loadPtiloThumbnailBarSettings(mediaStore),
                pageCount: totalPages.clamp(1, 200),
                initialPage: _currentPage,
                pageLabel: (i) => context.t.ptilo.detail_page_n(n: i + 1),
                indicatorSemanticsLabel: (active, total) => '$active/$total',
                customizeTooltip: '定制多图缩略图底栏',
                onOpenCustomization: mediaStore == null
                    ? null
                    : () => showPtiloThumbnailBarCustomizeDialog(
                        context,
                        mediaStore,
                      ),
                onPageChanged: (idx) {
                  if (idx != _currentPage && mounted) {
                    setState(() => _currentPage = idx);
                  }
                },
                onOpenPage: (idx) => widget.onHandoffToRossi(art, page: idx),
                thumbnailBuilder: (context, idx) {
                  final url = idx < pageUrls.length
                      ? pageUrls[idx]
                      : art.previewUrl;
                  return PtiloAsyncImage(
                    url: url,
                    client: c.client,
                    fit: BoxFit.cover,
                    isThumbnail: true,
                    decodeLogicalWidth: 96,
                    headers: art.mediaHeaders.isEmpty ? null : art.mediaHeaders,
                    fallbackTopColor: art.topColor,
                    fallbackBottomColor: art.bottomColor,
                  );
                },
                pageBuilder: (context, index, active) {
                  final url = index < pageUrls.length
                      ? pageUrls[index]
                      : art.previewUrl;
                  return InteractiveViewer(
                    minScale: 1.0,
                    maxScale: 4.0,
                    child: Container(
                      color: Colors.black.withValues(alpha: 0.28),
                      child: Stack(
                        fit: StackFit.expand,
                        children: [
                          if (_ugoiraGifPath != null &&
                              _ugoiraPlaying &&
                              index == 0)
                            Image.file(
                              File(_ugoiraGifPath!),
                              key: const ValueKey('ptilo_detail_ugoira_gif'),
                              fit: BoxFit.contain,
                              gaplessPlayback: true,
                            )
                          else
                            PtiloAsyncImage(
                              url: url,
                              thumbnailUrl: index == 0
                                  ? art.cardThumbnailUrl
                                  : null,
                              priority: active
                                  ? PtiloImageLoadPriority.focused
                                  : PtiloImageLoadPriority.high,
                              client: c.client,
                              fit: BoxFit.contain,
                              headers: art.mediaHeaders.isEmpty
                                  ? null
                                  : art.mediaHeaders,
                              fallbackTopColor: art.topColor.withValues(
                                alpha: active ? 0.85 : 0.45,
                              ),
                              fallbackBottomColor: art.bottomColor.withValues(
                                alpha: active ? 0.92 : 0.55,
                              ),
                              allowRetry: true,
                            ),
                          if (url.isEmpty && active)
                            Center(
                              child: Padding(
                                padding: const EdgeInsets.symmetric(
                                  horizontal: 20,
                                ),
                                child: Column(
                                  mainAxisSize: MainAxisSize.min,
                                  children: [
                                    const GlyphIcon(
                                      AppGlyphs.photos,
                                      size: 46,
                                      color: Colors.white70,
                                    ),
                                    const SizedBox(height: 8),
                                    Text(
                                      '${art.displayTitle(c.translationStyle, c.translationEnabled)} (${index + 1}/$totalPages)',
                                      maxLines: 2,
                                      overflow: TextOverflow.ellipsis,
                                      textAlign: TextAlign.center,
                                      style: Theme.of(context)
                                          .textTheme
                                          .titleMedium
                                          ?.copyWith(color: Colors.white),
                                    ),
                                    const SizedBox(height: 4),
                                    Text(
                                      '${art.artistName} · ${totalPages}P',
                                      maxLines: 1,
                                      overflow: TextOverflow.ellipsis,
                                      style: Theme.of(context)
                                          .textTheme
                                          .labelMedium
                                          ?.copyWith(color: Colors.white70),
                                    ),
                                  ],
                                ),
                              ),
                            ),
                        ],
                      ),
                    ),
                  );
                },
              ),
              if (_showDanmaku)
                IgnorePointer(
                  child: DanmakuOverlay(
                    enabledSources: c.danmakuSources,
                    entries: danmakuEntries,
                    filterSpam: c.danmakuSpamFilterEnabled,
                  ),
                ),
              if (art.mediaType == PtiloMediaLens.ugoira ||
                  (detail?.summary.isUgoira ?? false))
                Positioned(
                  left: 12,
                  right: 12,
                  bottom: 12,
                  child: Center(
                    child: _ugoiraLoading
                        ? Container(
                            padding: const EdgeInsets.symmetric(
                              horizontal: 14,
                              vertical: 8,
                            ),
                            decoration: BoxDecoration(
                              color: Colors.black.withValues(alpha: 0.65),
                              borderRadius: BorderRadius.circular(999),
                            ),
                            child: const Row(
                              mainAxisSize: MainAxisSize.min,
                              children: [
                                SizedBox(
                                  width: 16,
                                  height: 16,
                                  child: LoadingIndicatorM3E(
                                    color: Colors.white,
                                  ),
                                ),
                                SizedBox(width: 8),
                                Text(
                                  '正在合成动图...',
                                  style: TextStyle(
                                    color: Colors.white,
                                    fontSize: 12,
                                  ),
                                ),
                              ],
                            ),
                          )
                        : PtiloUgoiraControlsOverlay(
                            frameCount: totalPages.clamp(2, 120),
                            playing: _ugoiraPlaying,
                            onPlayingChanged: (playing) =>
                                setState(() => _ugoiraPlaying = playing),
                            onFrameChanged: (idx) => setState(
                              () =>
                                  _currentPage = idx.clamp(0, totalPages - 1),
                            ),
                          ),
                  ),
                ),
            ],
          ),
        );

        final bentoInfo = Column(
          crossAxisAlignment: CrossAxisAlignment.stretch,
          children: [
            // 1. 作品标题与基础统计卡片
            VenireSurfaceCard(
              padding: EdgeInsets.zero,
              child: Padding(
                padding: const EdgeInsets.all(14),
                child: Column(
                  crossAxisAlignment: CrossAxisAlignment.start,
                  children: [
                    Text(
                      art.displayTitle(
                        c.translationStyle,
                        c.translationEnabled,
                      ),
                      style: Theme.of(context).textTheme.titleMedium
                          ?.copyWith(fontWeight: FontWeight.w800),
                    ),
                    const SizedBox(height: 6),
                    Text(
                      "ID ${art.id} · ${art.width}×${art.height} · ${totalPages}P · bookmarked ${art.bookmarkCount}${art.totalViews > 0 ? ' · views ${art.totalViews}' : ''}",
                      style: Theme.of(context).textTheme.labelSmall
                          ?.copyWith(color: scheme.onSurfaceVariant),
                    ),
                    if (caption.trim().isNotEmpty) ...[
                      const SizedBox(height: 8),
                      Text(
                        caption.trim(),
                        maxLines: 5,
                        overflow: TextOverflow.ellipsis,
                        style: Theme.of(context).textTheme.bodySmall,
                      ),
                    ],
                  ],
                ),
              ),
            ),
            const SizedBox(height: 6),
            // 2. 画师卡片
            VenireSurfaceCard(
              padding: EdgeInsets.zero,
              child: ListTile(
                onTap: () => c.openArtistBubble(art.artistId, art.artistName),
                leading: PtiloAvatarImage(
                  url: art.authorAvatarUrl,
                  name: art.artistName,
                  client: c.client,
                  size: 36,
                ),
                title: PtiloArtistIdentityRow(
                  authorName: art.displayArtist(
                    c.translationStyle,
                    c.translationEnabled,
                  ),
                  status: art.artistStatus,
                  onTap: () => c.openArtistBubble(art.artistId, art.artistName),
                ),
                subtitle: Text(
                  t.ptilo.artist_homepage_portfolio,
                  maxLines: 1,
                  overflow: TextOverflow.ellipsis,
                ),
                trailing: FilledButton.tonal(
                  onPressed: () => c.toggleFollowArtist(art.artistId),
                  child: Text(
                    c.followedArtistIds.contains(art.artistId)
                        ? t.ptilo.following
                        : t.ptilo.followed_artists,
                  ),
                ),
              ),
            ),
            const SizedBox(height: 6),
            // 3. 快捷操作胶囊组
            VenireSurfaceCard(
              padding: EdgeInsets.zero,
              child: Padding(
                padding: const EdgeInsets.all(10),
                child: Wrap(
                  spacing: 6,
                  runSpacing: 6,
                  children: [
                    FilledButton.icon(
                      onPressed: () => c.toggleBookmark(art),
                      icon: VenireAutoGlyphIcon.fromIconData(isBookmarked
                            ? Icons.favorite_rounded
                            : Icons.favorite_border_rounded, size: 16),
                      label: Text(
                        isBookmarked ? t.ptilo.bookmarked : t.ptilo.bookmark,
                      ),
                    ),
                    FilledButton.tonalIcon(
                      onPressed: () => c.toggleKeep(art),
                      icon: VenireAutoGlyphIcon.fromIconData(isKept
                            ? Icons.bookmark_added_rounded
                            : Icons.bookmark_add_outlined, size: 16),
                      label: Text(isKept ? t.ptilo.kept : t.ptilo.keep),
                    ),
                    OutlinedButton.icon(
                      onPressed: () => c.toggleWatchLater(art),
                      icon: VenireAutoGlyphIcon.fromIconData(isWatchLater
                            ? Icons.watch_later_rounded
                            : Icons.watch_later_outlined, size: 16),
                      label: Text(
                        isWatchLater
                            ? t.ptilo.added_to_watch_later
                            : t.ptilo.watch_later,
                      ),
                    ),
                    ListenableBuilder(
                      listenable: c,
                      builder: (context, _) {
                        final dlTask = findPtiloArtworkDownloadTask(c, art);
                        final active = isPtiloDownloadTaskActive(dlTask);
                        final done = dlTask?.status == 'completed';
                        final failed =
                            dlTask?.status == 'failed' ||
                            dlTask?.status == 'cancelled';
                        final label = active
                            ? '下载中…'
                            : done
                            ? '已下载'
                            : failed
                            ? '重试下载'
                            : t.ptilo.download_original;
                        return OutlinedButton.icon(
                          onPressed: () => triggerPtiloDetailDownload(
                            context,
                            c,
                            art,
                          ),
                          icon: PtiloDetailDownloadButtonIcon(
                            task: dlTask,
                            size: 16,
                          ),
                          label: Text(label),
                        );
                      },
                    ),
                  ],
                ),
              ),
            ),
            PtiloDetailDownloadProgressBanner(
              controller: c,
              artwork: art,
            ),
            const SizedBox(height: 6),
            // 4. 三态高亮标签（点击直达搜索）
            VenireSurfaceCard(
              padding: EdgeInsets.zero,
              child: Padding(
                padding: const EdgeInsets.all(12),
                child: Wrap(
                  spacing: 6,
                  runSpacing: 6,
                  children: [
                    for (final tag in classifyAndSortCardTags(
                      tags: art.tags,
                      favoriteTags: c.favoriteTags,
                      blockedTags: c.mutedTags.toSet(),
                    ))
                      GestureDetector(
                        onTap: () => widget.onOpenTagSearch(tag.name),
                        child: PtiloTagPill(tag: tag),
                      ),
                  ],
                ),
              ),
            ),
            const SizedBox(height: 6),
            // 6. 评论区（实时读取 + 发表评论 + 展开全部评论子视图）
            VenireSurfaceCard(
              padding: EdgeInsets.zero,
              child: Padding(
                padding: const EdgeInsets.all(12),
                child: Column(
                  crossAxisAlignment: CrossAxisAlignment.start,
                  children: [
                    Row(
                      children: [
                        Expanded(
                          child: Text(
                            t.ptilo
                                .comments_comments_length_localcomments_length(
                                  ph1: comments.length + localComments.length,
                                ),
                            style: Theme.of(context).textTheme.titleSmall
                                ?.copyWith(fontWeight: FontWeight.w700),
                          ),
                        ),
                        TextButton(
                          key: const ValueKey('ptilo_open_full_comments'),
                          onPressed: () =>
                              setState(() => _showFullComments = true),
                          child: Text(t.ptilo.all_comments),
                        ),
                      ],
                    ),
                    const SizedBox(height: 8),
                    Row(
                      children: [
                        Expanded(
                          child: TextField(
                            controller: _commentController,
                            decoration: InputDecoration(
                              isDense: true,
                              filled: true,
                              fillColor: Theme.of(context)
                                  .colorScheme
                                  .surfaceContainerHighest
                                  .withValues(alpha: 0.6),
                              contentPadding: const EdgeInsets.symmetric(
                                horizontal: 14,
                                vertical: 10,
                              ),
                              hintText: t.ptilo.post_a_comment_and_sync_danmaku,
                            ),
                          ),
                        ),
                        const SizedBox(width: 8),
                        FilledButton.tonal(
                          onPressed: () {
                            final text = _commentController.text.trim();
                            if (text.isEmpty) return;
                            c.addComment(art.id, text);
                            _commentController.clear();
                          },
                          child: Text(t.ptilo.send),
                        ),
                      ],
                    ),
                    const SizedBox(height: 8),
                    for (final txt in localComments)
                      ListTile(
                        dense: true,
                        contentPadding: EdgeInsets.zero,
                        title: Text(txt),
                        subtitle: Text(t.ptilo.just_now),
                      ),
                    for (final cm in comments.take(6))
                      ListTile(
                        dense: true,
                        contentPadding: EdgeInsets.zero,
                        onTap: art.sourceId == 'pixiv' && cm.userId > 0
                            ? () => c.openArtistBubble(
                                'artist:${cm.userId}',
                                cm.userName.trim().isEmpty
                                    ? '用户 #${cm.userId}'
                                    : cm.userName.trim(),
                              )
                            : null,
                        leading: PtiloAvatarImage(
                          url: cm.userAvatarUrl,
                          name: cm.userName,
                          client: c.client,
                          size: 26,
                        ),
                        title: Text(cm.userName),
                        subtitle: Text(cm.comment),
                      ),
                  ],
                ),
              ),
            ),
            // 7. 相关作品微型瀑布流 + 分页加载（对齐原版 `aec0be7bc`）
            if (related.isNotEmpty) ...[
              const SizedBox(height: 8),
              VenireSurfaceCard(
                padding: EdgeInsets.zero,
                key: const ValueKey('ptilo_detail_related_micro_masonry'),
                child: Padding(
                  padding: const EdgeInsets.all(12),
                  child: Column(
                    crossAxisAlignment: CrossAxisAlignment.start,
                    children: [
                      Row(
                        children: [
                          Expanded(
                            child: Text(
                              t.ptilo.related_related_length(
                                ph1: related.length,
                              ),
                              style: Theme.of(context).textTheme.titleSmall
                                  ?.copyWith(fontWeight: FontWeight.w700),
                            ),
                          ),
                          if (c.loadingMoreRelated)
                            const SizedBox(
                              width: 16,
                              height: 16,
                              child: LoadingIndicatorM3E(),
                            ),
                        ],
                      ),
                      const SizedBox(height: 8),
                      PtiloMasonryGrid<PtiloArtworkItem>(
                        items: related,
                        columnCount: 2,
                        mainAxisSpacing: 8,
                        crossAxisSpacing: 8,
                        itemBuilder: (context, item, _) =>
                            PtiloOverlayArtworkCard(
                              artwork: item,
                              onOpenInBubble: () => c.pinArtworkToBubble(item),
                              client: c.client,
                              sourcePrefix: 'related',
                              bookmarkCue: c.bookmarkCue,
                              bookmarked: c.bookmarkedIds.contains(item.id),
                              isKept: c.keptIds.contains(item.numericId),
                              infoStyle: PtiloCardInfoStyle.minimal,
                              enableDragFollow: c.cardDragFollow,
                              aspectRatio: computePtiloAspectRatio(
                                width: item.width,
                                height: item.height,
                                mode: PtiloCardAspectMode.masonry,
                              ),
                              favoriteTags: c.favoriteTags,
                              blockedTags: c.mutedTags.toSet(),
                              onOpenDetail: () => widget.onOpenArtwork(item),
                              onToggleBookmark: () => c.toggleBookmark(item),
                              onOpenArtist: () => c.openArtistBubble(
                                item.artistId,
                                item.artistName,
                              ),
                            ),
                      ),
                      if ((c.relatedNextCursorCache[art.id] ?? '')
                          .isNotEmpty) ...[
                        const SizedBox(height: 10),
                        Center(
                          child: FilledButton.tonal(
                            key: const ValueKey(
                              'ptilo_detail_related_load_more',
                            ),
                            onPressed: c.loadingMoreRelated
                                ? null
                                : () => c.loadMoreRelatedArtworks(art),
                            child: const Text('加载更多相关作品'),
                          ),
                        ),
                      ],
                    ],
                  ),
                ),
              ),
            ],
          ],
        );

        final fullCommentsPane = PtiloDetailFullCommentsPane(
          comments: comments,
          localComments: localComments,
          commentController: _commentController,
          client: c.client,
          onOpenUser: art.sourceId == 'pixiv'
              ? (userId, userName) =>
                    c.openArtistBubble('artist:$userId', userName)
              : null,
          onBack: () => setState(() => _showFullComments = false),
          onSendComment: () {
            final text = _commentController.text.trim();
            if (text.isEmpty) return;
            c.addComment(art.id, text);
            _commentController.clear();
          },
        );

        // 宽屏滚动聚焦相关作品时触发滞回弹性借宽（对齐 Ptilo `364b74f8c`），
        // 上限约束在 min(540, maxWidth * 0.48) 以保护左侧画布最小可视面积。
        final boostedSideW = math.min(
          plan.sideMetaWidthDp * 1.24,
          math.min(540.0, constraints.maxWidth * 0.48),
        );
        final effectiveSideW = _relatedFocusBoosted
            ? math.max(plan.sideMetaWidthDp, boostedSideW)
            : plan.sideMetaWidthDp;

        return Padding(
          padding: const EdgeInsets.all(16),
          child: Column(
            children: [
              Row(
                children: [
                  if (_showFullComments ||
                      !(widget.settingsStore?.boolValue(
                            'cards.detailHideTopCloseButton',
                            widget.settingsStore?.boolValue(
                                  'appearance.detailHideTopCloseButton',
                                  false,
                                ) ??
                                false,
                          ) ??
                          false)) ...[
                    IconButton.filledTonal(
                      key: const ValueKey('ptilo_detail_top_close_btn'),
                      onPressed: _showFullComments
                          ? () => setState(() => _showFullComments = false)
                          : widget.onClose,
                      icon: const GlyphIcon(AppGlyphs.arrowBack),
                    ),
                    const SizedBox(width: 12),
                  ],
                  Expanded(
                    child: Text(
                      art.displayTitle(
                        c.translationStyle,
                        c.translationEnabled,
                      ),
                      maxLines: 1,
                      overflow: TextOverflow.ellipsis,
                      style: Theme.of(context).textTheme.titleMedium
                          ?.copyWith(fontWeight: FontWeight.w700),
                    ),
                  ),
                  const SizedBox(width: 8),
                  IconButton.filledTonal(
                    key: const ValueKey('ptilo_detail_danmaku_btn'),
                    tooltip: '弹幕控制',
                    onPressed: () => showPtiloDanmakuControlSheet(context, c),
                    icon: VenireAutoGlyphIcon.fromIconData(_showDanmaku
                          ? Icons.subtitles_rounded
                          : Icons.subtitles_off_rounded, size: 18),
                  ),
                  const SizedBox(width: 4),
                  VenireMoreMenuButton(
                    key: const ValueKey('ptilo_detail_more_menu'),
                    tooltip: '更多',
                    icon: Icons.more_vert_rounded,
                    itemsBuilder: (context) => [
                      VenireMoreMenuItem(
                        icon: Icons.menu_book_rounded,
                        label: t
                            .ptilo
                            .hand_off_to_the_rossi_reader_for_lossless_full_screen_viewing,
                        onPressed: () =>
                            widget.onHandoffToRossi(art, page: _currentPage),
                      ),
                      VenireMoreMenuItem(
                        icon: Icons.visibility_rounded,
                        label: '显示 / 隐藏画布弹幕',
                        checked: _showDanmaku,
                        onPressed: () =>
                            setState(() => _showDanmaku = !_showDanmaku),
                      ),
                      VenireMoreMenuItem(
                        icon: Icons.subtitles_rounded,
                        label: '弹幕数据源与过滤抽屉',
                        onPressed: () =>
                            showPtiloDanmakuControlSheet(context, c),
                      ),
                      VenireMoreMenuItem(
                        icon: Icons.view_carousel_rounded,
                        label: '定制多图缩略图底栏',
                        onPressed: () {
                          final store =
                              widget.settingsStore ??
                              PtiloSettingsStore(client: c.client);
                          showPtiloThumbnailBarCustomizeDialog(context, store);
                        },
                      ),
                      VenireMoreMenuItem(
                        icon: Icons.compare_rounded,
                        label: 'AI 增强分屏对比',
                        onPressed: () {
                          final currentUrl = _currentPage < pageUrls.length
                              ? pageUrls[_currentPage]
                              : art.previewUrl;
                          showPtiloAiCompareDialog(
                            context,
                            title: art.displayTitle(
                              c.translationStyle,
                              c.translationEnabled,
                            ),
                            originalUrl: currentUrl,
                            enhancedUrl: currentUrl,
                            client: c.client,
                            fallbackTopColor: art.topColor,
                            fallbackBottomColor: art.bottomColor,
                          );
                        },
                      ),
                      VenireMoreMenuItem(
                        icon: Icons.image_search_rounded,
                        label: '以图搜图 (SauceNAO / IQDB)',
                        onPressed: () => showPtiloReverseSearchDialog(
                          context,
                          artworkTitle: art.title,
                          imageUrl: art.previewUrl,
                        ),
                      ),
                      VenireMoreMenuItem(
                        dividerBefore: true,
                        icon: Icons.close_rounded,
                        label: '关闭作品详情',
                        onPressed: widget.onClose,
                      ),
                    ],
                  ),
                ],
              ),
              const SizedBox(height: 12),
              Expanded(
                child: plan.mode == DetailResponsiveMode.splitHorizontal
                    ? Row(
                        children: [
                          Expanded(child: mediaStage),
                          const SizedBox(width: 14),
                          AnimatedContainer(
                            duration: VenireMotion.sidebarTransition,
                            curve: VenireMotion.standardSpatialCurve,
                            width: effectiveSideW,
                            child: _showFullComments
                                ? fullCommentsPane
                                : SingleChildScrollView(
                                    controller: _sideScrollController,
                                    padding: const EdgeInsets.only(bottom: 24),
                                    child: bentoInfo,
                                  ),
                          ),
                        ],
                      )
                    : _showFullComments
                    ? fullCommentsPane
                    : SingleChildScrollView(
                        child: Column(
                          children: [
                            SizedBox(height: 360, child: mediaStage),
                            const SizedBox(height: 12),
                            bentoInfo,
                          ],
                        ),
                      ),
              ),
            ],
          ),
        );
      },
    );
  }
}
