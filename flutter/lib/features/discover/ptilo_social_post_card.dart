import 'dart:async';
import 'dart:math' as math;

import 'package:flutter/material.dart';
import 'package:ptilo_flutter/features/detail/translation/ptilo_detail_translation_scope.dart';
import 'package:ptilo_bridge/ptilo_bridge.dart';
import 'package:venire_bento_detail/venire_bento_detail.dart';

import 'package:ptilo_flutter/core/ptilo_async_image.dart';
import 'package:ptilo_flutter/core/ptilo_workspace_models.dart';
import 'package:ptilo_flutter/features/detail/ptilo_artist_and_tag_badges.dart';
import 'package:ptilo_flutter/features/detail/ptilo_context_menu_and_ugoira.dart';
import 'package:ptilo_flutter/features/dialogs/ptilo_feed_density_popover.dart';
import 'package:ptilo_flutter/features/dialogs/ptilo_tag_action_menu.dart';
import 'package:ptilo_flutter/features/discover/ptilo_feed_card_adapter.dart';
import 'package:ptilo_flutter/features/discover/ptilo_masonry_grid.dart';
import 'package:ptilo_flutter/features/reader/ptilo_reader_handoff.dart';
import 'package:ptilo_flutter/workspace/ptilo_card_settings_scope.dart';

import 'package:venire_design_system/venire_design_system.dart';

part 'ptilo_social_post_media.dart';
part 'ptilo_social_post_flare.dart';
part 'ptilo_social_post_flare_actions.dart';

/// 对齐原版 CMP `PtiloAdaptiveSocialFeed.kt`：`SocialFeedMaxWidth = 960.dp`。
const double kPtiloSocialFeedMaxWidth = 960.0;

/// 对齐原版 CMP `PtiloSocialPostMedia.kt`：`INITIAL_SOCIAL_GRID_IMAGES = 4`。
const int kPtiloSocialInitialGridImages = 4;

const double _kCompactGroupPadding = 8.0;
const double _kCompactTilePadding = 7.0;
const double _kCompactGroupGutter = 4.0;

/// 1:1 对齐原版 CMP `formatCompactCount`（`PtiloSocialIllustPost.kt`）。
String formatPtiloCompactCount(int count) {
  if (count >= 10000) {
    return '${(count / 10000).toStringAsFixed(1)}w';
  }
  if (count >= 1000) {
    return '${(count / 1000).toStringAsFixed(1)}k';
  }
  return '$count';
}

/// 解析信息流卡片信息样式：原版 CMP `socialCardInformation` 默认 `BELOW`
///（独立于瀑布流默认的 `OVERLAY`，避免信息流退化为瀑布流遮罩卡）。
PtiloCardInfoStyle resolvePtiloSocialInfoStyle(
  BuildContext context, {
  PtiloCardInfoStyle? override,
}) {
  if (override != null) return override;
  final store = PtiloCardSettingsScope.storeOf(context);
  final raw = store?.stringValue('cards.socialCardInfoStyle', '') ?? '';
  return switch (raw.toUpperCase()) {
    'OVERLAY' => PtiloCardInfoStyle.overlay,
    'MINIMAL' => PtiloCardInfoStyle.minimal,
    _ => PtiloCardInfoStyle.below,
  };
}

double _resolveSocialDensityDp(BuildContext context) {
  final store = PtiloCardSettingsScope.storeOf(context);
  return (store?.intValue(
            'cards.socialFeedMinWidthDp',
            kSocialMinWidthDefault,
          ) ??
          kSocialMinWidthDefault)
      .clamp(kSocialMinWidthMin, kSocialMinWidthMax)
      .toDouble();
}

double _resolveCardCornerRadiusDp(BuildContext context) {
  final store = PtiloCardSettingsScope.storeOf(context);
  return (store?.intValue('cards.cardCornerRadiusDp', 20) ?? 20).toDouble();
}

String _resolveMultiImageLayoutMode(BuildContext context) {
  final store = PtiloCardSettingsScope.storeOf(context);
  return store?.stringValue('cards.multiImageLayoutMode', 'GRID') ?? 'GRID';
}

double _socialAspect(PtiloArtworkItem art) => art.width > 0 && art.height > 0
    ? (art.width / art.height).clamp(0.58, 1.85)
    : 0.82;

String _socialSubtitleFor(PtiloArtworkItem art, String seriesTitle) {
  final parts = <String>[];
  if (art.seriesTitle != null && art.seriesTitle!.trim().isNotEmpty) {
    parts.add('系列 · $seriesTitle');
  } else if (art.seriesId != null) {
    parts.add('系列作品');
  }
  final date = art.createDate.trim();
  if (date.length >= 10) {
    parts.add(date.substring(0, 10));
  } else if (date.isNotEmpty) {
    parts.add(date);
  }
  if (parts.isNotEmpty) return parts.join(' · ');
  return switch (art.mediaType) {
    PtiloMediaLens.novel => '小说作品',
    PtiloMediaLens.manga => '漫画作品',
    PtiloMediaLens.ugoira => '动图作品',
    _ => '插画作品',
  };
}

/// 1:1 复刻原版 CMP `PtiloSocialIllustPost`（`PtiloSocialIllustPost.kt`）：
/// - 容器：`surfaceContainerLow` + `cardCornerRadiusDp.clamp(14, 28)` 圆角，内边距 `horizontal: 12, vertical: 8`；
/// - 顶部：`SocialPostAuthor`（44dp 头像 + 画师关系态身份行 + 系列/日期副标题，点击进入画师页）；
/// - 中部：`SocialPostMedia`（`BoxFit.contain` 完整无裁切展示；多图支持横向滚动条或 2 列可展开网格）；
/// - 底部（默认 `BELOW`）：`SocialPostCaptionBelow`（标题 + 可交互标签）+ `SocialPostFooter`（R-18/AI/动图徽标 + 收藏/浏览/页数统计 + 48dp 收藏/下载按钮）。
class PtiloSocialIllustPost extends StatelessWidget {
  const PtiloSocialIllustPost({
    super.key,
    required this.artwork,
    required this.sourcePrefix,
    required this.bookmarkCue,
    required this.bookmarked,
    required this.favoriteTags,
    required this.blockedTags,
    required this.onOpenDetail,
    required this.onToggleBookmark,
    required this.onOpenArtist,
    this.client,
    this.isKept = false,
    this.infoStyle,
    this.highlighted = false,
    this.rankBadge,
    this.metaBadge,
    this.statusBadge,
    this.headerWidget,
    this.adapter,
    this.onOpenPage,
    this.onToggleKeep,
    this.onQuickDownload,
    this.showQuickDownload = false,
    this.onToggleFavoriteTag,
    this.onToggleMuteTag,
    this.onSearchTagFromMenu,
    this.onOpenInBubble,
    this.onOpenInRossi,
    this.flareStyle = false,
    this.isFollowed = false,
    this.onToggleFollow,
    this.followEnabled = true,
    this.likeEnabled = true,
    this.followButtonKey,
    this.likeButtonKey,
    this.videoPlayKeyBuilder,
    this.mediaTileKeyBuilder,
    this.followLabel,
    this.unfollowLabel,
    this.likeLabel,
    this.unlikeLabel,
    this.replyLabel,
    this.repostLabel,
    this.expandTextLabel,
    this.collapseTextLabel,
    this.extraContent,
    this.retweeted = false,
    this.xBookmarked = false,
    this.actionsEnabled = true,
    this.onReply,
    this.onRetweet,
    this.onQuote,
    this.onToggleXBookmark,
    this.onOpenConversation,
    this.onOpenArticle,
  });

  final PtiloArtworkItem artwork;
  final String sourcePrefix;
  final BookmarkArtistCueStore bookmarkCue;
  final bool bookmarked;
  final Set<String> favoriteTags;
  final Set<String> blockedTags;
  final VoidCallback onOpenDetail;
  final VoidCallback onToggleBookmark;
  final VoidCallback onOpenArtist;
  final PtiloCoreClient? client;
  final bool isKept;
  final PtiloCardInfoStyle? infoStyle;
  final bool highlighted;
  final int? rankBadge;
  final String? metaBadge;
  final String? statusBadge;
  final Widget? headerWidget;
  final PtiloFeedCardAdapter? adapter;
  final ValueChanged<int>? onOpenPage;
  final VoidCallback? onToggleKeep;
  final VoidCallback? onQuickDownload;
  final bool showQuickDownload;
  final ValueChanged<String>? onToggleFavoriteTag;
  final ValueChanged<String>? onToggleMuteTag;
  final ValueChanged<String>? onSearchTagFromMenu;
  final VoidCallback? onOpenInBubble;
  final VoidCallback? onOpenInRossi;
  final bool flareStyle;
  final bool isFollowed;
  final VoidCallback? onToggleFollow;
  final bool followEnabled;
  final bool likeEnabled;
  final Key? followButtonKey;
  final Key? likeButtonKey;
  final Key? Function(int mediaIndex)? videoPlayKeyBuilder;
  final Key? Function(int mediaIndex)? mediaTileKeyBuilder;
  final String? followLabel;
  final String? unfollowLabel;
  final String? likeLabel;
  final String? unlikeLabel;
  final String? replyLabel;
  final String? repostLabel;
  final String? expandTextLabel;
  final String? collapseTextLabel;
  final Widget? extraContent;
  final bool retweeted;
  final bool xBookmarked;
  final bool actionsEnabled;
  final VoidCallback? onReply;
  final VoidCallback? onRetweet;
  final VoidCallback? onQuote;
  final VoidCallback? onToggleXBookmark;
  final VoidCallback? onOpenConversation;
  final VoidCallback? onOpenArticle;

  @override
  Widget build(BuildContext context) {
    final scheme = Theme.of(context).colorScheme;
    final info = PtiloCardSettingsScope.of(context);
    if (flareStyle) {
      return _FlareSocialPostCard(
        artwork: artwork,
        client: client,
        bookmarked: bookmarked,
        highlighted: highlighted,
        info: info,
        onOpenDetail: onOpenDetail,
        onOpenPage: onOpenPage,
        onToggleBookmark: onToggleBookmark,
        onOpenArtist: onOpenArtist,
        isFollowed: isFollowed,
        onToggleFollow: onToggleFollow,
        followEnabled: followEnabled,
        likeEnabled: likeEnabled,
        followButtonKey: followButtonKey,
        likeButtonKey: likeButtonKey,
        videoPlayKeyBuilder: videoPlayKeyBuilder,
        mediaTileKeyBuilder: mediaTileKeyBuilder,
        followLabel: followLabel,
        unfollowLabel: unfollowLabel,
        likeLabel: likeLabel,
        unlikeLabel: unlikeLabel,
        replyLabel: replyLabel,
        repostLabel: repostLabel,
        expandTextLabel: expandTextLabel,
        collapseTextLabel: collapseTextLabel,
        headerWidget: headerWidget,
        extraContent: extraContent,
        retweeted: retweeted,
        xBookmarked: xBookmarked,
        actionsEnabled: actionsEnabled,
        onReply: onReply,
        onRetweet: onRetweet,
        onQuote: onQuote,
        onToggleXBookmark: onToggleXBookmark,
        onOpenConversation: onOpenConversation,
        onOpenArticle: onOpenArticle,
      );
    }
    final style = resolvePtiloSocialInfoStyle(context, override: infoStyle);
    final baseCorner = _resolveCardCornerRadiusDp(context).clamp(14.0, 28.0);
    final corner = baseCorner + (highlighted ? 6.0 : 0.0);
    final bgColor = highlighted
        ? Color.alphaBlend(
            scheme.primaryContainer.withValues(alpha: 0.32),
            scheme.surfaceContainerLow,
          )
        : scheme.surfaceContainerLow;
    final border = highlighted
        ? BorderSide(color: scheme.primary, width: 2.5)
        : (info.borderWidth > 0
              ? BorderSide(
                  color: scheme.outlineVariant,
                  width: info.borderWidth,
                )
              : BorderSide.none);
    final effectiveShowQuickDownload =
        (showQuickDownload || info.showQuickDownload) &&
        onQuickDownload != null;

    final card = Material(
      color: bgColor,
      shape: RoundedRectangleBorder(
        borderRadius: BorderRadius.circular(corner),
        side: border,
      ),
      clipBehavior: Clip.antiAlias,
      child: InkWell(
        onTap: onOpenDetail,
        child: Padding(
          padding: const EdgeInsets.symmetric(horizontal: 12, vertical: 8),
          child: Column(
            crossAxisAlignment: CrossAxisAlignment.stretch,
            mainAxisSize: MainAxisSize.min,
            children: [
              if (headerWidget != null) ...[
                headerWidget!,
                const SizedBox(height: 4),
              ],
              if (style != PtiloCardInfoStyle.minimal &&
                  (info.showAuthor || info.showAuthorAvatar)) ...[
                _SocialPostAuthor(
                  artwork: artwork,
                  client: client,
                  showAuthor: info.showAuthor,
                  showAvatar: info.showAuthorAvatar,
                  compact: false,
                  rankBadge: info.showBadges && info.showRankBadge
                      ? rankBadge
                      : null,
                  metaBadge: metaBadge,
                  statusBadge: statusBadge,
                  isKept: isKept,
                  onTap: onOpenArtist,
                ),
                const SizedBox(height: 6),
              ],
              _SocialPostMedia(
                adapter: adapter,
                artwork: artwork,
                client: client,
                sourcePrefix: sourcePrefix,
                bookmarkCue: bookmarkCue,
                bookmarked: bookmarked,
                style: style,
                info: info,
                favoriteTags: favoriteTags,
                blockedTags: blockedTags,
                showQuickDownload: effectiveShowQuickDownload,
                onOpenDetail: onOpenDetail,
                onOpenPage: onOpenPage,
                onToggleBookmark: onToggleBookmark,
                onOpenArtist: onOpenArtist,
                onQuickDownload: onQuickDownload,
              ),
              if (style == PtiloCardInfoStyle.below) ...[
                const SizedBox(height: 6),
                _SocialPostCaptionBelow(
                  artwork: artwork,
                  info: info,
                  favoriteTags: favoriteTags,
                  blockedTags: blockedTags,
                  compact: false,
                  onToggleFavoriteTag: onToggleFavoriteTag,
                  onToggleMuteTag: onToggleMuteTag,
                  onSearchTagFromMenu: onSearchTagFromMenu,
                ),
                const SizedBox(height: 6),
                _SocialPostFooter(
                  artwork: artwork,
                  sourcePrefix: sourcePrefix,
                  bookmarkCue: bookmarkCue,
                  bookmarked: bookmarked,
                  info: info,
                  compact: false,
                  showQuickDownload: effectiveShowQuickDownload,
                  onToggleBookmark: onToggleBookmark,
                  onOpenArtist: onOpenArtist,
                  onQuickDownload: onQuickDownload,
                ),
              ],
            ],
          ),
        ),
      ),
    );

    final rossiHandoff = PtiloRossiHandoffScope.maybeOf(context);
    final effectiveOpenInRossi =
        onOpenInRossi ??
        (artwork.mediaType != PtiloMediaLens.novel && rossiHandoff != null
            ? () => unawaited(rossiHandoff(artwork))
            : null);
    final post = PtiloSceneContextMenuRegion(
      onShowMenu: adapter?.showMenu,
      title: artwork.title,
      artworkId: artwork.id,
      bookmarked: bookmarked,
      isKept: isKept,
      onOpenDetail: onOpenDetail,
      onOpenInRossi: effectiveOpenInRossi,
      onToggleBookmark: onToggleBookmark,
      onToggleKeep: onToggleKeep,
      onOpenArtist: onOpenArtist,
      onQuickDownload: onQuickDownload,
      onOpenInBubble: onOpenInBubble,
      child: card,
    );
    return adapter?.wrapDrag(post) ?? post;
  }
}

/// 1:1 复刻原版 CMP `CompactSocialPostGroup`（`PtiloAdaptiveSocialFeed.kt`）：
/// 将相邻两张单图插画帖合入同一个圆角容器，按画幅比例分配左右宽度（`0.38..0.62`）
/// 并统一两张图的 `mediaHeight`，保证左右卡片视觉基线齐平。
class PtiloCompactSocialPostGroup extends StatelessWidget {
  const PtiloCompactSocialPostGroup({
    super.key,
    required this.first,
    required this.second,
    required this.tileBuilder,
  });

  final PtiloArtworkItem first;
  final PtiloArtworkItem second;
  final Widget Function(PtiloArtworkItem art, double mediaHeight) tileBuilder;

  @override
  Widget build(BuildContext context) {
    final scheme = Theme.of(context).colorScheme;
    final corner = _resolveCardCornerRadiusDp(context).clamp(16.0, 30.0);
    final socialDensityDp = _resolveSocialDensityDp(context);
    final firstRatio = _socialAspect(first);
    final secondRatio = _socialAspect(second);

    return Material(
      key: ValueKey('social_compact_group_${first.id}_${second.id}'),
      color: scheme.surfaceContainerLow,
      shape: RoundedRectangleBorder(
        borderRadius: BorderRadius.circular(corner),
      ),
      clipBehavior: Clip.antiAlias,
      child: Padding(
        padding: const EdgeInsets.all(_kCompactGroupPadding),
        child: LayoutBuilder(
          builder: (context, constraints) {
            final available = (constraints.maxWidth - _kCompactGroupGutter)
                .clamp(1.0, double.infinity);
            final share = available >= 380
                ? (firstRatio / (firstRatio + secondRatio)).clamp(0.38, 0.62)
                : 0.5;
            final maxMediaHeight = socialDensityDp * 0.72;
            final firstTileMediaWidth =
                (available * share - _kCompactTilePadding * 2).clamp(
                  1.0,
                  double.infinity,
                );
            final secondTileMediaWidth =
                (available * (1 - share) - _kCompactTilePadding * 2).clamp(
                  1.0,
                  double.infinity,
                );
            final mediaHeight = math
                .min(
                  math.min(
                    firstTileMediaWidth / firstRatio,
                    secondTileMediaWidth / secondRatio,
                  ),
                  maxMediaHeight,
                )
                .clamp(64.0, double.infinity);

            final leftFlex = (share * 1000).round();
            return Row(
              crossAxisAlignment: CrossAxisAlignment.start,
              children: [
                Expanded(
                  flex: leftFlex,
                  child: tileBuilder(first, mediaHeight),
                ),
                const SizedBox(width: _kCompactGroupGutter),
                Expanded(
                  flex: 1000 - leftFlex,
                  child: tileBuilder(second, mediaHeight),
                ),
              ],
            );
          },
        ),
      ),
    );
  }
}

/// 1:1 复刻原版 CMP `CompactSocialPostTile`（`PtiloAdaptiveSocialFeed.kt`）。
class PtiloCompactSocialPostTile extends StatelessWidget {
  const PtiloCompactSocialPostTile({
    super.key,
    required this.artwork,
    required this.mediaHeight,
    required this.sourcePrefix,
    required this.bookmarkCue,
    required this.bookmarked,
    required this.favoriteTags,
    required this.blockedTags,
    required this.onOpenDetail,
    required this.onToggleBookmark,
    required this.onOpenArtist,
    this.client,
    this.isKept = false,
    this.infoStyle,
    this.rankBadge,
    this.metaBadge,
    this.statusBadge,
    this.headerWidget,
    this.adapter,
    this.onToggleKeep,
    this.onQuickDownload,
    this.showQuickDownload = false,
    this.onToggleFavoriteTag,
    this.onToggleMuteTag,
    this.onSearchTagFromMenu,
    this.onOpenInBubble,
    this.onOpenInRossi,
  });

  final PtiloArtworkItem artwork;
  final double mediaHeight;
  final String sourcePrefix;
  final BookmarkArtistCueStore bookmarkCue;
  final bool bookmarked;
  final Set<String> favoriteTags;
  final Set<String> blockedTags;
  final VoidCallback onOpenDetail;
  final VoidCallback onToggleBookmark;
  final VoidCallback onOpenArtist;
  final PtiloCoreClient? client;
  final bool isKept;
  final PtiloCardInfoStyle? infoStyle;
  final int? rankBadge;
  final String? metaBadge;
  final String? statusBadge;
  final Widget? headerWidget;
  final PtiloFeedCardAdapter? adapter;
  final VoidCallback? onToggleKeep;
  final VoidCallback? onQuickDownload;
  final bool showQuickDownload;
  final ValueChanged<String>? onToggleFavoriteTag;
  final ValueChanged<String>? onToggleMuteTag;
  final ValueChanged<String>? onSearchTagFromMenu;
  final VoidCallback? onOpenInBubble;
  final VoidCallback? onOpenInRossi;

  @override
  Widget build(BuildContext context) {
    final scheme = Theme.of(context).colorScheme;
    final info = PtiloCardSettingsScope.of(context);
    final style = resolvePtiloSocialInfoStyle(context, override: infoStyle);
    final mediaRadius = _resolveCardCornerRadiusDp(context).clamp(8.0, 18.0);
    final effectiveShowQuickDownload =
        (showQuickDownload || info.showQuickDownload) &&
        onQuickDownload != null;
    final url = artwork.cardThumbnailUrlFor(
      preferSample: info.preferSampleThumbnail,
    );

    final tile = Material(
      color: Colors.transparent,
      borderRadius: BorderRadius.circular(14),
      clipBehavior: Clip.antiAlias,
      child: InkWell(
        onTap: onOpenDetail,
        child: Padding(
          padding: const EdgeInsets.all(_kCompactTilePadding),
          child: Column(
            crossAxisAlignment: CrossAxisAlignment.stretch,
            mainAxisSize: MainAxisSize.min,
            children: [
              if (headerWidget != null) ...[
                headerWidget!,
                const SizedBox(height: 4),
              ],
              if (style != PtiloCardInfoStyle.minimal &&
                  (info.showAuthor || info.showAuthorAvatar)) ...[
                _SocialPostAuthor(
                  artwork: artwork,
                  client: client,
                  showAuthor: info.showAuthor,
                  showAvatar: info.showAuthorAvatar,
                  compact: true,
                  rankBadge: info.showBadges && info.showRankBadge
                      ? rankBadge
                      : null,
                  metaBadge: metaBadge,
                  statusBadge: statusBadge,
                  isKept: isKept,
                  onTap: onOpenArtist,
                ),
                const SizedBox(height: 6),
              ],
              ClipRRect(
                borderRadius: BorderRadius.circular(mediaRadius),
                child: SizedBox(
                  height: mediaHeight,
                  width: double.infinity,
                  child: Stack(
                    fit: StackFit.expand,
                    children: [
                      if (adapter case final local?)
                        local.preview(BoxFit.contain, null)
                      else if (url.isEmpty)
                        ColoredBox(
                          color: scheme.surfaceContainer,
                          child: Center(
                            child: Text(
                              '暂无预览',
                              style: Theme.of(context).textTheme.bodySmall
                                  ?.copyWith(color: scheme.onSurfaceVariant),
                            ),
                          ),
                        )
                      else
                        ColoredBox(
                          color: scheme.surfaceContainer,
                          child: PtiloAsyncImage(
                            isThumbnail: true,
                            url: url,
                            client: client,
                            fit: BoxFit.contain,
                            headers: artwork.mediaHeaders.isEmpty
                                ? null
                                : artwork.mediaHeaders,
                            fallbackTopColor: artwork.topColor,
                            fallbackBottomColor: artwork.bottomColor,
                          ),
                        ),
                      if (info.showBadges && artwork.isAnimatedGif)
                        Positioned(
                          top: 8,
                          left: 8,
                          child: IgnorePointer(
                            child: _SocialMiniBadge(
                              key: ValueKey(
                                'ptilo_social_compact_gif_badge_${artwork.id}',
                              ),
                              icon: const GlyphIcon(
                                AppGlyphs.play,
                                size: 11,
                                color: Colors.white,
                              ),
                              label: 'GIF',
                              background: Colors.black.withValues(alpha: 0.72),
                              foreground: Colors.white,
                            ),
                          ),
                        ),
                    ],
                  ),
                ),
              ),
              if (style == PtiloCardInfoStyle.below) ...[
                const SizedBox(height: 6),
                _SocialPostCaptionBelow(
                  artwork: artwork,
                  info: info,
                  favoriteTags: favoriteTags,
                  blockedTags: blockedTags,
                  compact: true,
                  onToggleFavoriteTag: onToggleFavoriteTag,
                  onToggleMuteTag: onToggleMuteTag,
                  onSearchTagFromMenu: onSearchTagFromMenu,
                ),
                const SizedBox(height: 6),
                _SocialPostFooter(
                  artwork: artwork,
                  sourcePrefix: sourcePrefix,
                  bookmarkCue: bookmarkCue,
                  bookmarked: bookmarked,
                  info: info,
                  compact: true,
                  showQuickDownload: effectiveShowQuickDownload,
                  onToggleBookmark: onToggleBookmark,
                  onOpenArtist: onOpenArtist,
                  onQuickDownload: onQuickDownload,
                ),
              ],
            ],
          ),
        ),
      ),
    );

    final rossiHandoff = PtiloRossiHandoffScope.maybeOf(context);
    final effectiveOpenInRossi =
        onOpenInRossi ??
        (artwork.mediaType != PtiloMediaLens.novel && rossiHandoff != null
            ? () => unawaited(rossiHandoff(artwork))
            : null);
    final post = PtiloSceneContextMenuRegion(
      onShowMenu: adapter?.showMenu,
      title: artwork.title,
      artworkId: artwork.id,
      bookmarked: bookmarked,
      isKept: isKept,
      onOpenDetail: onOpenDetail,
      onOpenInRossi: effectiveOpenInRossi,
      onToggleBookmark: onToggleBookmark,
      onToggleKeep: onToggleKeep,
      onOpenArtist: onOpenArtist,
      onQuickDownload: onQuickDownload,
      onOpenInBubble: onOpenInBubble,
      child: tile,
    );
    return adapter?.wrapDrag(post) ?? post;
  }
}

class _SocialPostAuthor extends StatelessWidget {
  const _SocialPostAuthor({
    required this.artwork,
    required this.client,
    required this.showAuthor,
    required this.showAvatar,
    required this.compact,
    required this.onTap,
    this.rankBadge,
    this.metaBadge,
    this.statusBadge,
    this.isKept = false,
  });

  final PtiloArtworkItem artwork;
  final PtiloCoreClient? client;
  final bool showAuthor;
  final bool showAvatar;
  final bool compact;
  final VoidCallback onTap;
  final int? rankBadge;
  final String? metaBadge;
  final String? statusBadge;
  final bool isKept;

  @override
  Widget build(BuildContext context) {
    final theme = Theme.of(context);
    final scheme = theme.colorScheme;
    final avatarSize = compact ? 36.0 : 44.0;
    Widget subtitle(int lines) => PtiloTranslatedText(
      artwork.seriesTitle?.trim() ?? '',
      kind: PtiloTranslationContext.title,
      siteId: artwork.sourceId,
      separator: ' / ',
      builder: (series) => Text(
        _socialSubtitleFor(artwork, series),
        maxLines: lines,
        overflow: TextOverflow.ellipsis,
        style: theme.textTheme.bodySmall?.copyWith(
          color: scheme.onSurfaceVariant,
        ),
      ),
    );

    Widget buildTrailingPills() {
      final pills = <Widget>[
        if (rankBadge != null)
          _SocialMiniBadge(
            label: '#$rankBadge',
            background: scheme.primary,
            foreground: scheme.onPrimary,
          ),
        if (statusBadge != null && statusBadge!.isNotEmpty)
          _SocialMiniBadge(
            label: statusBadge!,
            background: scheme.secondaryContainer,
            foreground: scheme.onSecondaryContainer,
          ),
        if (metaBadge != null && metaBadge!.isNotEmpty)
          _SocialMiniBadge(
            label: metaBadge!,
            background: scheme.surfaceContainerHighest,
            foreground: scheme.onSurfaceVariant,
          ),
        if (isKept)
          Container(
            padding: const EdgeInsets.symmetric(horizontal: 6, vertical: 3),
            decoration: BoxDecoration(
              color: scheme.secondaryContainer,
              borderRadius: BorderRadius.circular(999),
            ),
            child: GlyphIcon(
              AppGlyphs.box,
              size: 13,
              color: scheme.onSecondaryContainer,
            ),
          ),
      ];
      if (pills.isEmpty) return const SizedBox.shrink();
      return Wrap(spacing: 4, runSpacing: 4, children: pills);
    }

    final info = PtiloCardSettingsScope.of(context);
    final status = PtiloFeedArtistScope.statusOf(context, artwork);
    final image = PtiloAvatarImage(
      url: artwork.authorAvatarUrl,
      name: artwork.artistName,
      client: client,
      size: avatarSize,
    );

    final avatar =
        !showAuthor && status.state == ArtistRelationshipState.followed
        ? PtiloFollowDecoration(
            avatar: true,
            check: info.followCheck,
            tint: info.followTint,
            child: image,
          )
        : image;
    if (compact) {
      return Material(
        color: Colors.transparent,
        borderRadius: BorderRadius.circular(12),
        clipBehavior: Clip.antiAlias,
        child: InkWell(
          onTap: onTap,
          child: ConstrainedBox(
            constraints: const BoxConstraints(minHeight: 48),
            child: Column(
              crossAxisAlignment: CrossAxisAlignment.start,
              mainAxisSize: MainAxisSize.min,
              children: [
                ConstrainedBox(
                  constraints: const BoxConstraints(minHeight: 36),
                  child: Row(
                    children: [
                      if (showAvatar) ...[avatar, const SizedBox(width: 8)],
                      if (showAuthor)
                        Expanded(
                          child: Align(
                            alignment: Alignment.centerLeft,
                            child: PtiloArtistIdentityRow(
                              authorName: artwork.artistName,
                              status: status,
                              translateName: true,
                              authorSiteId: artwork.sourceId,
                              translatedAuthor: artwork.translatedArtistName,
                              followCheck: info.followCheck,
                              followTint: info.followTint,
                              showAvatar: false,
                              showName: true,
                              compact: true,
                            ),
                          ),
                        ),
                      buildTrailingPills(),
                    ],
                  ),
                ),
                const SizedBox(height: 2),
                subtitle(2),
              ],
            ),
          ),
        ),
      );
    }

    return Material(
      color: Colors.transparent,
      borderRadius: BorderRadius.circular(12),
      clipBehavior: Clip.antiAlias,
      child: InkWell(
        onTap: onTap,
        child: ConstrainedBox(
          constraints: const BoxConstraints(minHeight: 48),
          child: Row(
            crossAxisAlignment: CrossAxisAlignment.center,
            children: [
              if (showAvatar) ...[avatar, const SizedBox(width: 10)],
              Expanded(
                child: Column(
                  crossAxisAlignment: CrossAxisAlignment.start,
                  mainAxisSize: MainAxisSize.min,
                  children: [
                    if (showAuthor)
                      PtiloArtistIdentityRow(
                        authorName: artwork.artistName,
                        status: status,
                        translateName: true,
                        authorSiteId: artwork.sourceId,
                        translatedAuthor: artwork.translatedArtistName,
                        followCheck: info.followCheck,
                        followTint: info.followTint,
                        showAvatar: false,
                        showName: true,
                        compact: false,
                      ),
                    const SizedBox(height: 1),
                    subtitle(1),
                  ],
                ),
              ),
              const SizedBox(width: 6),
              buildTrailingPills(),
            ],
          ),
        ),
      ),
    );
  }
}
