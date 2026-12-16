import 'dart:async';
import 'dart:math' as math;

import 'package:flutter/material.dart';
import 'package:ptilo_bridge/ptilo_bridge.dart';
import 'package:venire_bento_detail/venire_bento_detail.dart';

import 'package:ptilo_flutter/core/ptilo_async_image.dart';
import 'package:ptilo_flutter/core/ptilo_workspace_models.dart';
import 'package:ptilo_flutter/features/detail/ptilo_artist_and_tag_badges.dart';
import 'package:ptilo_flutter/features/detail/ptilo_context_menu_and_ugoira.dart';
import 'package:ptilo_flutter/features/dialogs/ptilo_feed_density_popover.dart';
import 'package:ptilo_flutter/features/dialogs/ptilo_tag_action_menu.dart';
import 'package:ptilo_flutter/features/discover/ptilo_masonry_grid.dart';
import 'package:ptilo_flutter/features/reader/ptilo_reader_handoff.dart';
import 'package:ptilo_flutter/workspace/ptilo_card_settings_scope.dart';

import 'package:venire_design_system/venire_design_system.dart';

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

String _socialSubtitleFor(PtiloArtworkItem art) {
  final parts = <String>[];
  if (art.seriesTitle != null && art.seriesTitle!.trim().isNotEmpty) {
    parts.add('系列 · ${art.seriesTitle!.trim()}');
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
              ? BorderSide(color: scheme.outlineVariant, width: info.borderWidth)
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
    return PtiloSceneContextMenuRegion(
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
            final available =
                (constraints.maxWidth - _kCompactGroupGutter).clamp(
                  1.0,
                  double.infinity,
                );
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
    final url = artwork.cardThumbnailUrl;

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
                      url.isEmpty
                          ? ColoredBox(
                              color: scheme.surfaceContainer,
                              child: Center(
                                child: Text(
                                  '暂无预览',
                                  style: Theme.of(context).textTheme.bodySmall
                                      ?.copyWith(color: scheme.onSurfaceVariant),
                                ),
                              ),
                            )
                          : ColoredBox(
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
    return PtiloSceneContextMenuRegion(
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
    final subtitle = _socialSubtitleFor(artwork);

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
            child: GlyphIcon(AppGlyphs.box, size: 13, color: scheme.onSecondaryContainer),
          ),
      ];
      if (pills.isEmpty) return const SizedBox.shrink();
      return Wrap(spacing: 4, runSpacing: 4, children: pills);
    }

    final avatar = PtiloAvatarImage(
      url: artwork.authorAvatarUrl,
      name: artwork.artistName,
      client: client,
      size: avatarSize,
    );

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
                              status: artwork.artistStatus,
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
                Text(
                  subtitle,
                  maxLines: 2,
                  overflow: TextOverflow.ellipsis,
                  style: theme.textTheme.bodySmall?.copyWith(
                    color: scheme.onSurfaceVariant,
                  ),
                ),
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
                        status: artwork.artistStatus,
                        showAvatar: false,
                        showName: true,
                        compact: false,
                      ),
                    const SizedBox(height: 1),
                    Text(
                      subtitle,
                      maxLines: 1,
                      overflow: TextOverflow.ellipsis,
                      style: theme.textTheme.bodySmall?.copyWith(
                        color: scheme.onSurfaceVariant,
                      ),
                    ),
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

class _SocialPostMedia extends StatefulWidget {
  const _SocialPostMedia({
    required this.artwork,
    required this.client,
    required this.sourcePrefix,
    required this.bookmarkCue,
    required this.bookmarked,
    required this.style,
    required this.info,
    required this.favoriteTags,
    required this.blockedTags,
    required this.showQuickDownload,
    required this.onOpenDetail,
    required this.onToggleBookmark,
    required this.onOpenArtist,
    this.onOpenPage,
    this.onQuickDownload,
  });

  final PtiloArtworkItem artwork;
  final PtiloCoreClient? client;
  final String sourcePrefix;
  final BookmarkArtistCueStore bookmarkCue;
  final bool bookmarked;
  final PtiloCardInfoStyle style;
  final PtiloCardInformation info;
  final Set<String> favoriteTags;
  final Set<String> blockedTags;
  final bool showQuickDownload;
  final VoidCallback onOpenDetail;
  final ValueChanged<int>? onOpenPage;
  final VoidCallback onToggleBookmark;
  final VoidCallback onOpenArtist;
  final VoidCallback? onQuickDownload;

  @override
  State<_SocialPostMedia> createState() => _SocialPostMediaState();
}

class _SocialPostMediaState extends State<_SocialPostMedia> {
  bool _expanded = false;

  @override
  void didUpdateWidget(covariant _SocialPostMedia oldWidget) {
    super.didUpdateWidget(oldWidget);
    if (oldWidget.artwork.id != widget.artwork.id && _expanded) {
      _expanded = false;
    }
  }

  void _openIndex(int index) {
    if (widget.onOpenPage != null) {
      widget.onOpenPage!(index);
    } else {
      widget.onOpenDetail();
    }
  }

  @override
  Widget build(BuildContext context) {
    final scheme = Theme.of(context).colorScheme;
    final art = widget.artwork;
    final urls = art.cardCarouselUrls;
    final mediaRadius = _resolveCardCornerRadiusDp(context).clamp(8.0, 18.0);
    final socialDensityDp = _resolveSocialDensityDp(context);
    final singleImageMaxHeight = socialDensityDp * 0.92;
    final tiledImageHeight = (socialDensityDp * 0.42).clamp(136.0, 280.0);
    final ratio = _socialAspect(art);
    final multiMode = _resolveMultiImageLayoutMode(context).toUpperCase();

    Widget buildImageTile(String url, {required int index}) => Material(
      color: scheme.surfaceContainer,
      borderRadius: BorderRadius.circular(mediaRadius),
      clipBehavior: Clip.antiAlias,
      child: InkWell(
        onTap: () => _openIndex(index),
        child: PtiloAsyncImage(
          isThumbnail: true,
          url: url,
          client: widget.client,
          fit: BoxFit.contain,
          headers: art.mediaHeaders.isEmpty ? null : art.mediaHeaders,
          fallbackTopColor: art.topColor,
          fallbackBottomColor: art.bottomColor,
        ),
      ),
    );

    Widget mediaBody;
    if (urls.isEmpty) {
      mediaBody = Container(
        height: 96,
        decoration: BoxDecoration(
          color: scheme.surfaceContainer,
          borderRadius: BorderRadius.circular(mediaRadius),
        ),
        alignment: Alignment.center,
        child: Text(
          '暂无预览',
          style: Theme.of(
            context,
          ).textTheme.bodySmall?.copyWith(color: scheme.onSurfaceVariant),
        ),
      );
    } else if (urls.length == 1) {
      mediaBody = LayoutBuilder(
        builder: (context, constraints) {
          final maxWidth = constraints.maxWidth.isFinite
              ? constraints.maxWidth
              : kPtiloSocialFeedMaxWidth;
          final imageWidth = math.min(maxWidth, singleImageMaxHeight * ratio);
          return Center(
            child: SizedBox(
              width: imageWidth,
              child: AspectRatio(
                aspectRatio: ratio,
                child: buildImageTile(urls.first, index: 0),
              ),
            ),
          );
        },
      );
    } else if (multiMode == 'GRID') {
      final hasMore = urls.length > kPtiloSocialInitialGridImages;
      final visibleCount = _expanded
          ? urls.length
          : math.min(urls.length, kPtiloSocialInitialGridImages);
      final gridRatio = ratio.clamp(0.75, 1.55);
      final rows = <Widget>[];
      for (var i = 0; i < visibleCount; i += 2) {
        if (i > 0) rows.add(const SizedBox(height: 4));
        rows.add(
          Row(
            children: [
              Expanded(
                child: AspectRatio(
                  aspectRatio: gridRatio,
                  child: buildImageTile(urls[i], index: i),
                ),
              ),
              const SizedBox(width: 4),
              Expanded(
                child: i + 1 < visibleCount
                    ? AspectRatio(
                        aspectRatio: gridRatio,
                        child: buildImageTile(urls[i + 1], index: i + 1),
                      )
                    : const SizedBox.shrink(),
              ),
            ],
          ),
        );
      }
      mediaBody = Column(
        crossAxisAlignment: CrossAxisAlignment.stretch,
        mainAxisSize: MainAxisSize.min,
        children: [
          ...rows,
          if (hasMore) ...[
            const SizedBox(height: 8),
            Center(
              child: FilledButton.tonal(
                key: ValueKey('social_grid_expand_${art.id}'),
                style: FilledButton.styleFrom(
                  minimumSize: const Size(0, 48),
                  shape: const StadiumBorder(),
                ),
                onPressed: () => setState(() => _expanded = !_expanded),
                child: Text(
                  _expanded
                      ? '收起图片'
                      : '展开其余 ${urls.length - kPtiloSocialInitialGridImages} 张',
                ),
              ),
            ),
          ],
        ],
      );
    } else {
      final tileWidth = (tiledImageHeight * ratio).clamp(112.0, 320.0);
      mediaBody = SizedBox(
        height: tiledImageHeight,
        child: ListView.separated(
          scrollDirection: Axis.horizontal,
          padding: const EdgeInsets.symmetric(horizontal: 2),
          itemCount: urls.length,
          separatorBuilder: (_, _) => const SizedBox(width: 6),
          itemBuilder: (context, index) => SizedBox(
            width: tileWidth,
            height: tiledImageHeight,
            child: buildImageTile(urls[index], index: index),
          ),
        ),
      );
    }

    if (widget.style == PtiloCardInfoStyle.below) {
      if (widget.info.showBadges && art.isAnimatedGif) {
        return Stack(
          children: [
            mediaBody,
            Positioned(
              top: 8,
              left: 8,
              child: IgnorePointer(
                child: _SocialMiniBadge(
                  key: ValueKey('ptilo_social_media_gif_badge_${art.id}'),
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
        );
      }
      return mediaBody;
    }

    // OVERLAY / MINIMAL 样式下在图片上方叠加简洁徽标与底部操作
    return Stack(
      children: [
        mediaBody,
        if (widget.info.showBadges)
          Positioned(
            top: 8,
            left: 8,
            child: IgnorePointer(
              child: _SocialPostBadges(artwork: art, info: widget.info),
            ),
          ),
        if (widget.style == PtiloCardInfoStyle.overlay)
          Positioned(
            left: 0,
            right: 0,
            bottom: 0,
            child: Container(
              padding: const EdgeInsets.fromLTRB(10, 20, 10, 8),
              decoration: BoxDecoration(
                borderRadius: BorderRadius.vertical(
                  bottom: Radius.circular(mediaRadius),
                ),
                gradient: const LinearGradient(
                  begin: Alignment.topCenter,
                  end: Alignment.bottomCenter,
                  colors: [Colors.transparent, Color(0xCC0A0D09)],
                ),
              ),
              child: Row(
                crossAxisAlignment: CrossAxisAlignment.end,
                children: [
                  Expanded(
                    child: Builder(
                      builder: (context) {
                        final overlayTags = widget.info.showTags
                            ? classifyAndSortCardTags(
                                tags: art.tags,
                                favoriteTags: widget.favoriteTags,
                                blockedTags: widget.blockedTags,
                                favoritesOnly:
                                    widget.info.showFavoriteTagsOnly,
                              )
                            : const <ClassifiedCardTag>[];
                        return Column(
                          crossAxisAlignment: CrossAxisAlignment.start,
                          mainAxisSize: MainAxisSize.min,
                          children: [
                            if (widget.info.showTitle)
                              Text(
                                art.title,
                                maxLines: 2,
                                overflow: TextOverflow.ellipsis,
                                style: const TextStyle(
                                  color: Colors.white,
                                  fontWeight: FontWeight.w700,
                                  fontSize: 13,
                                ),
                              ),
                            if (overlayTags.isNotEmpty) ...[
                              const SizedBox(height: 4),
                              Wrap(
                                spacing: 4,
                                runSpacing: 3,
                                children: [
                                  for (final tag in overlayTags.take(
                                    widget.info.maxVisibleTags,
                                  ))
                                    Container(
                                      padding: const EdgeInsets.symmetric(
                                        horizontal: 5,
                                        vertical: 1.5,
                                      ),
                                      decoration: BoxDecoration(
                                        color:
                                            tag.kind ==
                                                TagHighlightKind.favorite
                                            ? scheme.primaryContainer
                                                  .withValues(alpha: 0.85)
                                            : tag.kind ==
                                                  TagHighlightKind.blocked
                                            ? scheme.errorContainer.withValues(
                                                alpha: 0.85,
                                              )
                                            : Colors.black.withValues(
                                                alpha: 0.45,
                                              ),
                                        borderRadius: BorderRadius.circular(5),
                                      ),
                                      child: Text(
                                        '#${tag.name}',
                                        style: TextStyle(
                                          color:
                                              tag.kind ==
                                                  TagHighlightKind.favorite
                                              ? scheme.onPrimaryContainer
                                              : tag.kind ==
                                                    TagHighlightKind.blocked
                                              ? scheme.onErrorContainer
                                              : Colors.white70,
                                          fontSize: 9.5,
                                          fontWeight:
                                              tag.kind ==
                                                  TagHighlightKind.normal
                                              ? FontWeight.w500
                                              : FontWeight.w700,
                                        ),
                                      ),
                                    ),
                                ],
                              ),
                            ],
                            const SizedBox(height: 2),
                            Text(
                              '收藏 ${formatPtiloCompactCount(art.bookmarkCount)} · ${art.pageCount} 张',
                              style: const TextStyle(
                                color: Colors.white70,
                                fontSize: 11,
                              ),
                            ),
                          ],
                        );
                      },
                    ),
                  ),
                  BookmarkArtistAnchor(
                    store: widget.bookmarkCue,
                    sourceKey: '${widget.sourcePrefix}:${art.id}',
                    workId: art.id,
                    artistName: art.artistName,
                    bookmarked: widget.bookmarked,
                    onToggleBookmark: widget.onToggleBookmark,
                    onOpenArtist: widget.onOpenArtist,
                    compact: true,
                  ),
                ],
              ),
            ),
          )
        else
          Positioned(
            right: 8,
            bottom: 8,
            child: Row(
              mainAxisSize: MainAxisSize.min,
              children: [
                if (widget.showQuickDownload && widget.onQuickDownload != null)
                  Padding(
                    padding: const EdgeInsets.only(right: 6),
                    child: IconButton(
                      style: IconButton.styleFrom(
                        backgroundColor: Colors.black.withValues(alpha: 0.56),
                        foregroundColor: Colors.white,
                        fixedSize: const Size.square(30),
                        padding: EdgeInsets.zero,
                      ),
                      onPressed: widget.onQuickDownload,
                      icon: const GlyphIcon(AppGlyphs.download, size: 16),
                    ),
                  ),
                BookmarkArtistAnchor(
                  store: widget.bookmarkCue,
                  sourceKey: '${widget.sourcePrefix}:${art.id}',
                  workId: art.id,
                  artistName: art.artistName,
                  bookmarked: widget.bookmarked,
                  onToggleBookmark: widget.onToggleBookmark,
                  onOpenArtist: widget.onOpenArtist,
                  compact: true,
                ),
              ],
            ),
          ),
      ],
    );
  }
}

class _SocialPostCaptionBelow extends StatelessWidget {
  const _SocialPostCaptionBelow({
    required this.artwork,
    required this.info,
    required this.favoriteTags,
    required this.blockedTags,
    required this.compact,
    this.onToggleFavoriteTag,
    this.onToggleMuteTag,
    this.onSearchTagFromMenu,
  });

  final PtiloArtworkItem artwork;
  final PtiloCardInformation info;
  final Set<String> favoriteTags;
  final Set<String> blockedTags;
  final bool compact;
  final ValueChanged<String>? onToggleFavoriteTag;
  final ValueChanged<String>? onToggleMuteTag;
  final ValueChanged<String>? onSearchTagFromMenu;

  @override
  Widget build(BuildContext context) {
    final theme = Theme.of(context);
    final classifiedTags = info.showTags
        ? classifyAndSortCardTags(
            tags: artwork.tags,
            favoriteTags: favoriteTags,
            blockedTags: blockedTags,
            favoritesOnly: info.showFavoriteTagsOnly,
          )
        : const <ClassifiedCardTag>[];

    return Column(
      crossAxisAlignment: CrossAxisAlignment.start,
      mainAxisSize: MainAxisSize.min,
      children: [
        if (info.showTitle)
          Text(
            artwork.title,
            maxLines: compact ? 2 : 3,
            overflow: TextOverflow.ellipsis,
            style:
                (compact
                        ? theme.textTheme.titleSmall
                        : theme.textTheme.titleMedium)
                    ?.copyWith(fontWeight: FontWeight.w700),
          ),
        if (classifiedTags.isNotEmpty) ...[
          if (info.showTitle) const SizedBox(height: 6),
          Wrap(
            spacing: 4,
            runSpacing: 4,
            children: [
              for (final tag in classifiedTags.take(
                compact ? math.min(info.maxVisibleTags, 4) : info.maxVisibleTags,
              ))
                PtiloTagMenuRegion(
                  tag: tag.name,
                  isFavorite: tag.kind == TagHighlightKind.favorite,
                  isMuted: tag.kind == TagHighlightKind.blocked,
                  openMenuOnTap: true,
                  onToggleFavorite: onToggleFavoriteTag == null
                      ? null
                      : () => onToggleFavoriteTag!(tag.name),
                  onToggleMute: onToggleMuteTag == null
                      ? null
                      : () => onToggleMuteTag!(tag.name),
                  onSearchTagFromMenu: onSearchTagFromMenu,
                  child: PtiloTagPill(tag: tag),
                ),
            ],
          ),
        ],
      ],
    );
  }
}

class _SocialPostFooter extends StatelessWidget {
  const _SocialPostFooter({
    required this.artwork,
    required this.sourcePrefix,
    required this.bookmarkCue,
    required this.bookmarked,
    required this.info,
    required this.compact,
    required this.showQuickDownload,
    required this.onToggleBookmark,
    required this.onOpenArtist,
    this.onQuickDownload,
  });

  final PtiloArtworkItem artwork;
  final String sourcePrefix;
  final BookmarkArtistCueStore bookmarkCue;
  final bool bookmarked;
  final PtiloCardInformation info;
  final bool compact;
  final bool showQuickDownload;
  final VoidCallback onToggleBookmark;
  final VoidCallback onOpenArtist;
  final VoidCallback? onQuickDownload;

  @override
  Widget build(BuildContext context) {
    final theme = Theme.of(context);
    final scheme = theme.colorScheme;
    final statsParts = <String>[
      if (info.showBookmarks)
        '收藏 ${formatPtiloCompactCount(artwork.bookmarkCount)}',
      if (!compact && artwork.totalViews > 0)
        '浏览 ${formatPtiloCompactCount(artwork.totalViews)}',
      if (info.showPageBadge)
        '${math.max(artwork.pageCount, artwork.resolvedMediaUrls.length)} 张',
    ];

    final metadata = Column(
      crossAxisAlignment: CrossAxisAlignment.start,
      mainAxisSize: MainAxisSize.min,
      children: [
        if (info.showBadges) _SocialPostBadges(artwork: artwork, info: info),
        if (statsParts.isNotEmpty)
          Text(
            statsParts.join(' · '),
            maxLines: compact ? 2 : 1,
            overflow: TextOverflow.ellipsis,
            style: theme.textTheme.bodySmall?.copyWith(
              color: scheme.onSurfaceVariant,
            ),
          ),
      ],
    );

    final actions = Row(
      mainAxisSize: MainAxisSize.min,
      children: [
        if (showQuickDownload && onQuickDownload != null) ...[
          IconButton.filledTonal(
            style: IconButton.styleFrom(
              fixedSize: const Size.square(48),
              backgroundColor: scheme.surfaceContainerHigh,
              foregroundColor: scheme.onSurfaceVariant,
            ),
            tooltip: '快捷下载',
            onPressed: onQuickDownload,
            icon: const GlyphIcon(AppGlyphs.download, size: 20),
          ),
          const SizedBox(width: 6),
        ],
        IconButton.filledTonal(
          style: IconButton.styleFrom(
            fixedSize: const Size.square(48),
            backgroundColor: bookmarked
                ? scheme.tertiaryContainer
                : scheme.surfaceContainerHighest,
            foregroundColor: bookmarked
                ? scheme.onTertiaryContainer
                : scheme.onSurfaceVariant,
          ),
          tooltip: bookmarked ? '取消收藏' : '收藏',
          onPressed: onToggleBookmark,
          icon: VenireAutoGlyphIcon.fromIconData(bookmarked
                ? Icons.favorite_rounded
                : Icons.favorite_border_rounded, size: 20),
        ),
      ],
    );

    return LayoutBuilder(
      builder: (context, constraints) {
        final narrowThreshold = showQuickDownload ? 182.0 : 130.0;
        if (constraints.maxWidth < narrowThreshold) {
          return Column(
            crossAxisAlignment: CrossAxisAlignment.stretch,
            mainAxisSize: MainAxisSize.min,
            children: [
              metadata,
              const SizedBox(height: 6),
              Align(alignment: Alignment.centerRight, child: actions),
            ],
          );
        }
        return Row(
          crossAxisAlignment: CrossAxisAlignment.center,
          children: [
            Expanded(child: metadata),
            const SizedBox(width: 8),
            actions,
          ],
        );
      },
    );
  }
}

class _SocialPostBadges extends StatelessWidget {
  const _SocialPostBadges({required this.artwork, required this.info});

  final PtiloArtworkItem artwork;
  final PtiloCardInformation info;

  @override
  Widget build(BuildContext context) {
    final scheme = Theme.of(context).colorScheme;
    final badges = <Widget>[
      if (artwork.isR18 && info.showR18Badge)
        _SocialMiniBadge(
          label: 'R-18',
          background: scheme.errorContainer,
          foreground: scheme.onErrorContainer,
        ),
      if (artwork.isAi && info.showAiBadge)
        _SocialMiniBadge(
          label: 'AI',
          background: scheme.tertiaryContainer,
          foreground: scheme.onTertiaryContainer,
        ),
      if (artwork.isAnimatedGif)
        _SocialMiniBadge(
          key: ValueKey('ptilo_social_gif_badge_${artwork.id}'),
          icon: GlyphIcon(
            AppGlyphs.play,
            size: 11,
            color: scheme.onSecondaryContainer,
          ),
          label: 'GIF',
          background: scheme.secondaryContainer,
          foreground: scheme.onSecondaryContainer,
        ),
    ];
    if (badges.isEmpty) return const SizedBox.shrink();
    return Padding(
      padding: const EdgeInsets.only(bottom: 3),
      child: Wrap(spacing: 4, runSpacing: 4, children: badges),
    );
  }
}

class _SocialMiniBadge extends StatelessWidget {
  const _SocialMiniBadge({
    super.key,
    required this.label,
    required this.background,
    required this.foreground,
    this.icon,
  });

  final String label;
  final Color background;
  final Color foreground;
  final Widget? icon;

  @override
  Widget build(BuildContext context) {
    return Container(
      padding: const EdgeInsets.symmetric(horizontal: 7, vertical: 2),
      decoration: ShapeDecoration(
        color: background,
        shape: const StadiumBorder(),
      ),
      child: Row(
        mainAxisSize: MainAxisSize.min,
        children: [
          if (icon != null) ...[icon!, const SizedBox(width: 3)],
          Text(
            label,
            style: Theme.of(context).textTheme.labelSmall?.copyWith(
              color: foreground,
              fontWeight: FontWeight.w700,
            ),
          ),
        ],
      ),
    );
  }
}
