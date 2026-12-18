part of 'ptilo_social_post_card.dart';

/// 格式化媒体时长为 `M:SS`（参考 Flare `MediaVideoBadge`）。
String formatPtiloMediaDuration(int durationMs) {
  if (durationMs <= 0) return '0:00';
  final totalSeconds = (durationMs / 1000).round();
  final minutes = totalSeconds ~/ 60;
  final seconds = totalSeconds % 60;
  return '$minutes:${seconds.toString().padLeft(2, '0')}';
}

const Map<String, int> _kTwitterMonthMap = <String, int>{
  'jan': 1,
  'feb': 2,
  'mar': 3,
  'apr': 4,
  'may': 5,
  'jun': 6,
  'jul': 7,
  'aug': 8,
  'sep': 9,
  'oct': 10,
  'nov': 11,
  'dec': 12,
};

final RegExp _kTwitterRfc2822Pattern = RegExp(
  r'^[A-Za-z]{3}\s+([A-Za-z]{3})\s+(\d{1,2})\s+(\d{2}):(\d{2}):(\d{2})\s+([+-]\d{4})\s+(\d{4})$',
);

/// 解析 ISO-8601 或 Twitter/X RFC-2822（如 `Wed Dec 16 13:45:31 +0000 2026`）时间字符串。
DateTime? _parseFlareTimestamp(String raw) {
  final trimmed = raw.trim();
  if (trimmed.isEmpty) return null;
  final iso = DateTime.tryParse(trimmed);
  if (iso != null) return iso;
  final match = _kTwitterRfc2822Pattern.firstMatch(trimmed);
  if (match == null) return null;
  final month = _kTwitterMonthMap[match.group(1)!.toLowerCase()];
  if (month == null) return null;
  final day = int.tryParse(match.group(2)!);
  final hour = int.tryParse(match.group(3)!);
  final minute = int.tryParse(match.group(4)!);
  final second = int.tryParse(match.group(5)!);
  final tzRaw = match.group(6)!;
  final year = int.tryParse(match.group(7)!);
  if (day == null ||
      hour == null ||
      minute == null ||
      second == null ||
      year == null) {
    return null;
  }
  final tzSign = tzRaw.startsWith('-') ? -1 : 1;
  final tzHours = int.tryParse(tzRaw.substring(1, 3)) ?? 0;
  final tzMinutes = int.tryParse(tzRaw.substring(3, 5)) ?? 0;
  final offset = Duration(hours: tzHours, minutes: tzMinutes) * tzSign;
  return DateTime.utc(year, month, day, hour, minute, second).subtract(offset);
}

/// 将 ISO / Twitter RFC-2822 时间字符串压缩为信息流紧凑日期展示。
String _formatFlareTimestamp(String raw) {
  final trimmed = raw.trim();
  if (trimmed.isEmpty) return '';
  final parsed = _parseFlareTimestamp(trimmed);
  if (parsed != null) {
    final local = parsed.toLocal();
    final now = DateTime.now();
    final diff = now.difference(local);
    if (!diff.isNegative) {
      if (diff.inMinutes < 1) return '刚刚';
      if (diff.inHours < 1) return '${diff.inMinutes}m';
      if (diff.inDays < 1) return '${diff.inHours}h';
      if (diff.inDays < 7) return '${diff.inDays}d';
    }
    if (local.year == now.year) {
      return '${local.month}/${local.day}';
    }
    return '${local.year}/${local.month}/${local.day}';
  }
  if (trimmed.length >= 16 && trimmed.contains('T')) {
    return trimmed.substring(0, 10);
  }
  if (trimmed.length > 12) {
    return trimmed.substring(0, 10);
  }
  return trimmed;
}

/// 参考 Flare `CommonStatusComponent` 打造的共享社交信息流卡片：
/// - 左侧头像 + 右侧正文/媒体/互动双栏排布（窄宽自动回退行内头像）；
/// - 头部展示作者昵称、`@handle`、紧凑时间与可选关注按钮；
/// - 正文支持长文本折叠与「展开全文 / 收起」；
/// - 1/2/3/4+ 自适应外圆角媒体拼图（含视频时长/GIF 徽标与逐项点击打开详情页）；
/// - 底部对齐 Flare `StatusActionButton` 的回复 / 转发 / 点赞 / 书签 / 更多互动条。
class _FlareSocialPostCard extends StatelessWidget {
  const _FlareSocialPostCard({
    required this.artwork,
    required this.client,
    required this.bookmarked,
    required this.highlighted,
    required this.info,
    required this.onOpenDetail,
    required this.onOpenPage,
    required this.onToggleBookmark,
    required this.onOpenArtist,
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
    this.headerWidget,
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
  final PtiloCoreClient? client;
  final bool bookmarked;
  final bool highlighted;
  final PtiloCardInformation info;
  final VoidCallback onOpenDetail;
  final ValueChanged<int>? onOpenPage;
  final VoidCallback onToggleBookmark;
  final VoidCallback onOpenArtist;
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
  final Widget? headerWidget;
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
    final baseCorner = _resolveCardCornerRadiusDp(context).clamp(14.0, 24.0);
    final corner = baseCorner + (highlighted ? 4.0 : 0.0);
    final bgColor = highlighted
        ? Color.alphaBlend(
            scheme.primaryContainer.withValues(alpha: 0.28),
            scheme.surfaceContainerLow,
          )
        : scheme.surfaceContainerLow;
    final border = highlighted
        ? BorderSide(color: scheme.primary, width: 2.0)
        : BorderSide(
            color: scheme.outlineVariant.withValues(alpha: 0.35),
            width: info.borderWidth > 0 ? info.borderWidth : 0.75,
          );
    final slots = artwork.resolvedMediaSlots;
    final bodyText = artwork.caption.trim().isNotEmpty
        ? artwork.caption.trim()
        : artwork.title.trim();

    return Material(
      color: bgColor,
      shape: RoundedRectangleBorder(
        borderRadius: BorderRadius.circular(corner),
        side: border,
      ),
      clipBehavior: Clip.antiAlias,
      child: InkWell(
        onTap: onOpenDetail,
        child: Padding(
          padding: const EdgeInsets.fromLTRB(14, 12, 14, 8),
          child: LayoutBuilder(
            builder: (context, constraints) {
              final useSideAvatar =
                  info.showAuthorAvatar && constraints.maxWidth >= 340;
              final avatar = GestureDetector(
                onTap: onOpenArtist,
                child: PtiloAvatarImage(
                  url: artwork.authorAvatarUrl,
                  name: artwork.artistName.isNotEmpty
                      ? artwork.artistName
                      : artwork.authorHandle,
                  client: client,
                  size: useSideAvatar ? 44 : 36,
                ),
              );

              final contentColumn = Column(
                crossAxisAlignment: CrossAxisAlignment.stretch,
                mainAxisSize: MainAxisSize.min,
                children: [
                  if (headerWidget != null) ...[
                    headerWidget!,
                    const SizedBox(height: 6),
                  ],
                  _FlareStatusHeader(
                    artwork: artwork,
                    inlineAvatar: !useSideAvatar && info.showAuthorAvatar
                        ? avatar
                        : null,
                    isFollowed: onToggleFollow != null
                        ? isFollowed
                        : isFollowed ||
                              PtiloFeedArtistScope.statusOf(
                                    context,
                                    artwork,
                                  ).state ==
                                  ArtistRelationshipState.followed,
                    onToggleFollow: onToggleFollow,
                    followEnabled: followEnabled,
                    followButtonKey: followButtonKey,
                    followLabel: followLabel ?? '关注',
                    unfollowLabel: unfollowLabel ?? '已关注',
                    onTapAuthor: onOpenArtist,
                  ),
                  if (bodyText.isNotEmpty) ...[
                    const SizedBox(height: 6),
                    PtiloTranslatedText(
                      bodyText,
                      kind: artwork.caption.trim().isEmpty
                          ? PtiloTranslationContext.title
                          : PtiloTranslationContext.body,
                      siteId: artwork.sourceId,
                      knownTranslation: artwork.caption.trim().isEmpty
                          ? artwork.translatedTitle
                          : null,
                      builder: (label) => _FlareCollapsibleBody(
                        text: label,
                        expandLabel: expandTextLabel ?? '展开全文',
                        collapseLabel: collapseTextLabel ?? '收起',
                      ),
                    ),
                  ],
                  if (slots.isNotEmpty) ...[
                    const SizedBox(height: 10),
                    _FlareMediaCollage(
                      artwork: artwork,
                      slots: slots,
                      client: client,
                      onOpenPage: (idx) {
                        if (onOpenPage != null) {
                          onOpenPage!(idx);
                        } else {
                          onOpenDetail();
                        }
                      },
                      videoPlayKeyBuilder: videoPlayKeyBuilder,
                      mediaTileKeyBuilder: mediaTileKeyBuilder,
                    ),
                  ],
                  if (extraContent != null) ...[
                    const SizedBox(height: 8),
                    extraContent!,
                  ],
                  const SizedBox(height: 6),
                  _FlareActionBar(
                    artwork: artwork,
                    bookmarked: bookmarked,
                    likeEnabled: likeEnabled,
                    likeButtonKey: likeButtonKey,
                    likeLabel: likeLabel ?? '点赞',
                    unlikeLabel: unlikeLabel ?? '取消点赞',
                    replyLabel: replyLabel,
                    repostLabel: repostLabel,
                    onToggleBookmark: onToggleBookmark,
                    onOpenDetail: onOpenDetail,
                    retweeted: retweeted,
                    xBookmarked: xBookmarked,
                    actionsEnabled: actionsEnabled,
                    onReply: onReply,
                    onRetweet: onRetweet,
                    onQuote: onQuote,
                    onToggleXBookmark: onToggleXBookmark,
                    onOpenConversation: onOpenConversation,
                    onOpenArticle: onOpenArticle,
                  ),
                ],
              );

              if (!useSideAvatar) return contentColumn;
              return Row(
                crossAxisAlignment: CrossAxisAlignment.start,
                children: [
                  Padding(
                    padding: const EdgeInsets.only(top: 2),
                    child: avatar,
                  ),
                  const SizedBox(width: 12),
                  Expanded(child: contentColumn),
                ],
              );
            },
          ),
        ),
      ),
    );
  }
}

class _FlareStatusHeader extends StatelessWidget {
  const _FlareStatusHeader({
    required this.artwork,
    required this.isFollowed,
    required this.followEnabled,
    required this.followLabel,
    required this.unfollowLabel,
    required this.onTapAuthor,
    this.inlineAvatar,
    this.onToggleFollow,
    this.followButtonKey,
  });

  final PtiloArtworkItem artwork;
  final Widget? inlineAvatar;
  final bool isFollowed;
  final VoidCallback? onToggleFollow;
  final bool followEnabled;
  final Key? followButtonKey;
  final String followLabel;
  final String unfollowLabel;
  final VoidCallback onTapAuthor;

  @override
  Widget build(BuildContext context) {
    final theme = Theme.of(context);
    final scheme = theme.colorScheme;
    final cleanHandle = artwork.authorHandle.trim().replaceFirst(
      RegExp(r'^@+'),
      '',
    );
    final displayName = artwork.artistName.trim().isNotEmpty
        ? artwork.artistName.trim()
        : (cleanHandle.isNotEmpty ? cleanHandle : 'X');
    final timestamp = _formatFlareTimestamp(artwork.createDate);

    return Row(
      crossAxisAlignment: CrossAxisAlignment.center,
      children: [
        if (inlineAvatar != null) ...[inlineAvatar!, const SizedBox(width: 8)],
        Expanded(
          child: GestureDetector(
            onTap: onTapAuthor,
            behavior: HitTestBehavior.opaque,
            child: LayoutBuilder(
              builder: (context, constraints) {
                final avail = constraints.maxWidth.isFinite
                    ? constraints.maxWidth
                    : 200.0;
                return Column(
                  crossAxisAlignment: CrossAxisAlignment.start,
                  mainAxisSize: MainAxisSize.min,
                  children: [
                    PtiloFollowDecoration(
                      check:
                          isFollowed &&
                          PtiloCardSettingsScope.of(context).followCheck,
                      tint:
                          isFollowed &&
                          PtiloCardSettingsScope.of(context).followTint,
                      child: PtiloTranslatedText(
                        displayName,
                        kind: PtiloTranslationContext.author,
                        siteId: artwork.sourceId,
                        knownTranslation: artwork.translatedArtistName,
                        enabled: artwork.artistName.trim().isNotEmpty,
                        maxLines: 1,
                        overflow: TextOverflow.ellipsis,
                        style: theme.textTheme.titleSmall?.copyWith(
                          fontWeight: FontWeight.w700,
                        ),
                      ),
                    ),
                    if (cleanHandle.isNotEmpty || timestamp.isNotEmpty)
                      Row(
                        children: [
                          if (cleanHandle.isNotEmpty)
                            Flexible(
                              child: Text(
                                '@$cleanHandle',
                                maxLines: 1,
                                overflow: TextOverflow.ellipsis,
                                style: theme.textTheme.bodySmall?.copyWith(
                                  color: scheme.onSurfaceVariant,
                                ),
                              ),
                            ),
                          if (timestamp.isNotEmpty && avail >= 72) ...[
                            if (cleanHandle.isNotEmpty)
                              const SizedBox(width: 4),
                            ConstrainedBox(
                              constraints: BoxConstraints(
                                maxWidth: cleanHandle.isNotEmpty
                                    ? avail * 0.45
                                    : avail,
                              ),
                              child: Text(
                                cleanHandle.isNotEmpty
                                    ? '· $timestamp'
                                    : timestamp,
                                maxLines: 1,
                                overflow: TextOverflow.ellipsis,
                                style: theme.textTheme.labelSmall?.copyWith(
                                  color: scheme.onSurfaceVariant,
                                ),
                              ),
                            ),
                          ],
                        ],
                      ),
                  ],
                );
              },
            ),
          ),
        ),
        if (onToggleFollow != null) ...[
          const SizedBox(width: 6),
          TextButton(
            key: followButtonKey,
            style: TextButton.styleFrom(
              visualDensity: VisualDensity.compact,
              padding: const EdgeInsets.symmetric(horizontal: 10, vertical: 4),
              minimumSize: const Size(0, 30),
              tapTargetSize: MaterialTapTargetSize.shrinkWrap,
              backgroundColor: isFollowed
                  ? scheme.surfaceContainerHigh
                  : scheme.primaryContainer.withValues(alpha: 0.65),
              foregroundColor: isFollowed
                  ? scheme.onSurfaceVariant
                  : scheme.onPrimaryContainer,
              shape: const StadiumBorder(),
            ),
            onPressed: followEnabled ? onToggleFollow : null,
            child: Text(
              isFollowed ? unfollowLabel : followLabel,
              style: theme.textTheme.labelMedium?.copyWith(
                fontWeight: FontWeight.w600,
              ),
            ),
          ),
        ],
      ],
    );
  }
}

class _FlareCollapsibleBody extends StatefulWidget {
  const _FlareCollapsibleBody({
    required this.text,
    required this.expandLabel,
    required this.collapseLabel,
  });

  final String text;
  final String expandLabel;
  final String collapseLabel;

  @override
  State<_FlareCollapsibleBody> createState() => _FlareCollapsibleBodyState();
}

class _FlareCollapsibleBodyState extends State<_FlareCollapsibleBody> {
  static const int _kMaxCollapsedLines = 6;
  bool _expanded = false;

  @override
  void didUpdateWidget(covariant _FlareCollapsibleBody oldWidget) {
    super.didUpdateWidget(oldWidget);
    if (oldWidget.text != widget.text && _expanded) {
      _expanded = false;
    }
  }

  @override
  Widget build(BuildContext context) {
    final theme = Theme.of(context);
    final scheme = theme.colorScheme;
    final bodyStyle = theme.textTheme.bodyMedium?.copyWith(
      height: 1.45,
      color: scheme.onSurface,
    );

    return LayoutBuilder(
      builder: (context, constraints) {
        final maxWidth = constraints.maxWidth.isFinite
            ? constraints.maxWidth
            : 480.0;
        final painter = TextPainter(
          text: TextSpan(text: widget.text, style: bodyStyle),
          maxLines: _kMaxCollapsedLines,
          textDirection: Directionality.of(context),
          textScaler: MediaQuery.textScalerOf(context),
        )..layout(maxWidth: maxWidth);
        final exceedsLimit = painter.didExceedMaxLines;
        painter.dispose();

        return Column(
          crossAxisAlignment: CrossAxisAlignment.start,
          mainAxisSize: MainAxisSize.min,
          children: [
            Text(
              widget.text,
              style: bodyStyle,
              maxLines: _expanded ? null : _kMaxCollapsedLines,
              overflow: _expanded
                  ? TextOverflow.visible
                  : TextOverflow.ellipsis,
            ),
            if (exceedsLimit)
              Padding(
                padding: const EdgeInsets.only(top: 4),
                child: InkWell(
                  onTap: () => setState(() => _expanded = !_expanded),
                  borderRadius: BorderRadius.circular(6),
                  child: Padding(
                    padding: const EdgeInsets.symmetric(vertical: 2),
                    child: Text(
                      _expanded ? widget.collapseLabel : widget.expandLabel,
                      style: theme.textTheme.labelMedium?.copyWith(
                        color: scheme.primary,
                        fontWeight: FontWeight.w600,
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
}

/// 参考 Flare `StatusMediaComponent` + `forGridMedia`：
/// 1/2/3/4+ 媒体自适应外圆角网格，视频与动图带左下角时长/GIF 胶囊与居中播放按钮，
/// 点击任意图片或视频均按索引回调 [onOpenPage] 打开详情页。
class _FlareMediaCollage extends StatelessWidget {
  const _FlareMediaCollage({
    required this.artwork,
    required this.slots,
    required this.client,
    required this.onOpenPage,
    this.videoPlayKeyBuilder,
    this.mediaTileKeyBuilder,
  });

  final PtiloArtworkItem artwork;
  final List<PtiloMediaSlot> slots;
  final PtiloCoreClient? client;
  final ValueChanged<int> onOpenPage;
  final Key? Function(int mediaIndex)? videoPlayKeyBuilder;
  final Key? Function(int mediaIndex)? mediaTileKeyBuilder;

  static const double _kOuterRadius = 14.0;
  static const double _kInnerRadius = 4.0;
  static const double _kSeamGap = 3.0;

  Widget _tile(
    BuildContext context,
    PtiloMediaSlot slot, {
    required BorderRadius borderRadius,
    int extraCount = 0,
  }) {
    final scheme = Theme.of(context).colorScheme;
    final hasDuration = slot.durationMs != null && slot.durationMs! > 0;
    final badgeLabel = slot.isAnimatedGif
        ? 'GIF'
        : (hasDuration ? formatPtiloMediaDuration(slot.durationMs!) : 'VIDEO');

    return ClipRRect(
      borderRadius: borderRadius,
      child: Material(
        color: scheme.surfaceContainerHigh,
        child: InkWell(
          key: mediaTileKeyBuilder?.call(slot.index),
          onTap: () => onOpenPage(slot.index),
          child: Stack(
            fit: StackFit.expand,
            children: [
              if (slot.previewUrl.isNotEmpty)
                PtiloAsyncImage(
                  url: slot.previewUrl,
                  client: client,
                  isThumbnail: true,
                  fit: slots.length == 1 ? BoxFit.cover : BoxFit.cover,
                  headers: artwork.mediaHeaders.isEmpty
                      ? null
                      : artwork.mediaHeaders,
                  fallbackTopColor: artwork.topColor,
                  fallbackBottomColor: artwork.bottomColor,
                  fallbackIcon: Icons.image_not_supported_outlined,
                )
              else
                ColoredBox(
                  color: scheme.surfaceContainerHighest,
                  child: Icon(
                    slot.isVideo
                        ? Icons.videocam_outlined
                        : Icons.image_outlined,
                    color: scheme.onSurfaceVariant,
                  ),
                ),
              if (slot.isVideo || slot.isAnimatedGif) ...[
                Center(
                  child: DecoratedBox(
                    decoration: BoxDecoration(
                      color: Colors.black.withValues(alpha: 0.45),
                      shape: BoxShape.circle,
                    ),
                    child: IconButton(
                      key: videoPlayKeyBuilder?.call(slot.index),
                      onPressed: () => onOpenPage(slot.index),
                      icon: const Icon(
                        Icons.play_arrow_rounded,
                        size: 32,
                        color: Colors.white,
                      ),
                    ),
                  ),
                ),
                Positioned(
                  left: 8,
                  bottom: 8,
                  child: IgnorePointer(
                    child: _SocialMiniBadge(
                      icon: const GlyphIcon(
                        AppGlyphs.play,
                        size: 10,
                        color: Colors.white,
                      ),
                      label: badgeLabel,
                      background: Colors.black.withValues(alpha: 0.72),
                      foreground: Colors.white,
                    ),
                  ),
                ),
              ],
              if (extraCount > 0)
                IgnorePointer(
                  child: ColoredBox(
                    color: Colors.black.withValues(alpha: 0.46),
                    child: Center(
                      child: Text(
                        '+$extraCount',
                        style: Theme.of(context).textTheme.headlineSmall
                            ?.copyWith(
                              color: Colors.white,
                              fontWeight: FontWeight.w700,
                            ),
                      ),
                    ),
                  ),
                ),
            ],
          ),
        ),
      ),
    );
  }

  @override
  Widget build(BuildContext context) {
    final socialDensityDp = _resolveSocialDensityDp(context);
    final singleMaxHeight = math.min(socialDensityDp * 0.85, 420.0);

    if (slots.length == 1) {
      final ratio = artwork.hasKnownDimensions
          ? (artwork.width / artwork.height).clamp(0.62, 1.9)
          : 1.45;
      return LayoutBuilder(
        builder: (context, constraints) {
          final maxW = constraints.maxWidth.isFinite
              ? constraints.maxWidth
              : 540.0;
          final height = (maxW / ratio).clamp(160.0, singleMaxHeight);
          return SizedBox(
            height: height,
            width: double.infinity,
            child: _tile(
              context,
              slots.first,
              borderRadius: BorderRadius.circular(_kOuterRadius),
            ),
          );
        },
      );
    }

    if (slots.length == 2) {
      return AspectRatio(
        aspectRatio: 16 / 9,
        child: Row(
          children: [
            Expanded(
              child: _tile(
                context,
                slots[0],
                borderRadius: const BorderRadius.only(
                  topLeft: Radius.circular(_kOuterRadius),
                  bottomLeft: Radius.circular(_kOuterRadius),
                  topRight: Radius.circular(_kInnerRadius),
                  bottomRight: Radius.circular(_kInnerRadius),
                ),
              ),
            ),
            const SizedBox(width: _kSeamGap),
            Expanded(
              child: _tile(
                context,
                slots[1],
                borderRadius: const BorderRadius.only(
                  topLeft: Radius.circular(_kInnerRadius),
                  bottomLeft: Radius.circular(_kInnerRadius),
                  topRight: Radius.circular(_kOuterRadius),
                  bottomRight: Radius.circular(_kOuterRadius),
                ),
              ),
            ),
          ],
        ),
      );
    }

    if (slots.length == 3) {
      return AspectRatio(
        aspectRatio: 16 / 10,
        child: Row(
          children: [
            Expanded(
              child: _tile(
                context,
                slots[0],
                borderRadius: const BorderRadius.only(
                  topLeft: Radius.circular(_kOuterRadius),
                  bottomLeft: Radius.circular(_kOuterRadius),
                  topRight: Radius.circular(_kInnerRadius),
                  bottomRight: Radius.circular(_kInnerRadius),
                ),
              ),
            ),
            const SizedBox(width: _kSeamGap),
            Expanded(
              child: Column(
                children: [
                  Expanded(
                    child: _tile(
                      context,
                      slots[1],
                      borderRadius: const BorderRadius.only(
                        topLeft: Radius.circular(_kInnerRadius),
                        bottomLeft: Radius.circular(_kInnerRadius),
                        topRight: Radius.circular(_kOuterRadius),
                        bottomRight: Radius.circular(_kInnerRadius),
                      ),
                    ),
                  ),
                  const SizedBox(height: _kSeamGap),
                  Expanded(
                    child: _tile(
                      context,
                      slots[2],
                      borderRadius: const BorderRadius.only(
                        topLeft: Radius.circular(_kInnerRadius),
                        bottomLeft: Radius.circular(_kInnerRadius),
                        topRight: Radius.circular(_kInnerRadius),
                        bottomRight: Radius.circular(_kOuterRadius),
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

    final extra = slots.length > 4 ? slots.length - 4 : 0;
    return AspectRatio(
      aspectRatio: 16 / 10,
      child: Column(
        children: [
          Expanded(
            child: Row(
              children: [
                Expanded(
                  child: _tile(
                    context,
                    slots[0],
                    borderRadius: const BorderRadius.only(
                      topLeft: Radius.circular(_kOuterRadius),
                      topRight: Radius.circular(_kInnerRadius),
                      bottomLeft: Radius.circular(_kInnerRadius),
                      bottomRight: Radius.circular(_kInnerRadius),
                    ),
                  ),
                ),
                const SizedBox(width: _kSeamGap),
                Expanded(
                  child: _tile(
                    context,
                    slots[1],
                    borderRadius: const BorderRadius.only(
                      topLeft: Radius.circular(_kInnerRadius),
                      topRight: Radius.circular(_kOuterRadius),
                      bottomLeft: Radius.circular(_kInnerRadius),
                      bottomRight: Radius.circular(_kInnerRadius),
                    ),
                  ),
                ),
              ],
            ),
          ),
          const SizedBox(height: _kSeamGap),
          Expanded(
            child: Row(
              children: [
                Expanded(
                  child: _tile(
                    context,
                    slots[2],
                    borderRadius: const BorderRadius.only(
                      topLeft: Radius.circular(_kInnerRadius),
                      topRight: Radius.circular(_kInnerRadius),
                      bottomLeft: Radius.circular(_kOuterRadius),
                      bottomRight: Radius.circular(_kInnerRadius),
                    ),
                  ),
                ),
                const SizedBox(width: _kSeamGap),
                Expanded(
                  child: _tile(
                    context,
                    slots[3],
                    borderRadius: const BorderRadius.only(
                      topLeft: Radius.circular(_kInnerRadius),
                      topRight: Radius.circular(_kInnerRadius),
                      bottomLeft: Radius.circular(_kInnerRadius),
                      bottomRight: Radius.circular(_kOuterRadius),
                    ),
                    extraCount: extra,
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
