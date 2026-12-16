part of 'ptilo_social_post_card.dart';

/// 复用 Venire 共享 `VenireReactionWheelTrigger` 的帖子互动轮盘按钮：
/// - 点击展开粘性轮盘，长按滑动可快速触发对应操作；
/// - 靠屏幕边缘时自动切换内向扇形，避免裁切。
class PtiloFlareActionWheelButton extends StatefulWidget {
  const PtiloFlareActionWheelButton({
    super.key,
    this.replyCount,
    this.repostCount,
    this.retweeted = false,
    this.xBookmarked = false,
    this.actionsEnabled = true,
    this.includePrimaryActions = true,
    this.size = 30.0,
    this.onReply,
    this.onRetweet,
    this.onQuote,
    this.onToggleXBookmark,
    this.onOpenConversation,
    this.onOpenArticle,
  });

  final int? replyCount;
  final int? repostCount;
  final bool retweeted;
  final bool xBookmarked;
  final bool actionsEnabled;
  final bool includePrimaryActions;
  final double size;
  final VoidCallback? onReply;
  final VoidCallback? onRetweet;
  final VoidCallback? onQuote;
  final VoidCallback? onToggleXBookmark;
  final VoidCallback? onOpenConversation;
  final VoidCallback? onOpenArticle;

  bool get hasAnyAction =>
      (includePrimaryActions &&
          (onReply != null || onRetweet != null || onToggleXBookmark != null)) ||
      onQuote != null ||
      onOpenConversation != null ||
      onOpenArticle != null;

  @override
  State<PtiloFlareActionWheelButton> createState() =>
      _PtiloFlareActionWheelButtonState();
}

class _PtiloFlareActionWheelButtonState
    extends State<PtiloFlareActionWheelButton> {
  final VenireReactionWheelController _wheel = VenireReactionWheelController();

  @override
  void dispose() {
    _wheel.dispose();
    super.dispose();
  }

  List<VenireReactionSlotItem> _buildItems(ColorScheme scheme) {
    final items = <VenireReactionSlotItem>[];
    final replySuffix =
        widget.replyCount != null && widget.replyCount! > 0
        ? ' ${formatPtiloCompactCount(widget.replyCount!)}'
        : '';
    final repostSuffix =
        widget.repostCount != null && widget.repostCount! > 0
        ? ' ${formatPtiloCompactCount(widget.repostCount!)}'
        : '';

    if (widget.includePrimaryActions && widget.onReply != null) {
      items.add(
        VenireReactionSlotItem(
          id: 'reply',
          glyph: '',
          label: '回复$replySuffix',
          imageWidget: GlyphIcon(
            AppGlyphs.comment,
            size: 19,
            color: scheme.onSurface,
          ),
        ),
      );
    }
    if (widget.includePrimaryActions && widget.onRetweet != null) {
      items.add(
        VenireReactionSlotItem(
          id: 'retweet',
          glyph: '',
          label: '${widget.retweeted ? '已转推' : '转推'}$repostSuffix',
          selected: widget.retweeted,
          imageWidget: GlyphIcon(
            AppGlyphs.loop,
            size: 19,
            color: widget.retweeted ? scheme.primary : scheme.onSurface,
          ),
        ),
      );
    }
    if (widget.onQuote != null) {
      items.add(
        VenireReactionSlotItem(
          id: 'quote',
          glyph: '',
          label: '引用',
          imageWidget: GlyphIcon(
            AppGlyphs.textShort,
            size: 19,
            color: scheme.onSurface,
          ),
        ),
      );
    }
    if (widget.includePrimaryActions && widget.onToggleXBookmark != null) {
      items.add(
        VenireReactionSlotItem(
          id: 'bookmark',
          glyph: '',
          label: widget.xBookmarked ? '已书签' : '书签',
          selected: widget.xBookmarked,
          imageWidget: GlyphIcon(
            AppGlyphs.bookmark,
            fill: widget.xBookmarked ? 1.0 : 0.0,
            size: 19,
            color: widget.xBookmarked ? scheme.primary : scheme.onSurface,
          ),
        ),
      );
    }
    if (widget.onOpenConversation != null) {
      items.add(
        VenireReactionSlotItem(
          id: 'conversation',
          glyph: '',
          label: '对话详情',
          imageWidget: GlyphIcon(
            AppGlyphs.reply,
            size: 19,
            color: scheme.onSurface,
          ),
        ),
      );
    }
    if (widget.onOpenArticle != null) {
      items.add(
        VenireReactionSlotItem(
          id: 'article',
          glyph: '',
          label: '长文章',
          imageWidget: GlyphIcon(
            AppGlyphs.article,
            size: 19,
            color: scheme.onSurface,
          ),
        ),
      );
    }
    return items;
  }

  void _handleSlot(String id) {
    switch (id) {
      case 'reply':
        _wheel.dismiss();
        if (widget.actionsEnabled) widget.onReply?.call();
      case 'retweet':
        if (widget.actionsEnabled) widget.onRetweet?.call();
      case 'quote':
        _wheel.dismiss();
        if (widget.actionsEnabled) widget.onQuote?.call();
      case 'bookmark':
        if (widget.actionsEnabled) widget.onToggleXBookmark?.call();
      case 'conversation':
        _wheel.dismiss();
        widget.onOpenConversation?.call();
      case 'article':
        _wheel.dismiss();
        widget.onOpenArticle?.call();
    }
  }

  @override
  Widget build(BuildContext context) {
    if (!widget.hasAnyAction) return const SizedBox.shrink();
    final scheme = Theme.of(context).colorScheme;
    final items = _buildItems(scheme);
    if (items.isEmpty) return const SizedBox.shrink();

    final hasActive =
        widget.includePrimaryActions &&
        (widget.retweeted || widget.xBookmarked);

    return VenireReactionWheelTrigger(
      controller: _wheel,
      innerItems: items,
      config: const VenireReactionWheelConfig(
        innerRadius: 72.0,
        slotSize: 42.0,
        deadzoneRadius: 24.0,
        showSlotLabels: true,
        useTwitterEmojiFont: false,
      ),
      onToggleSlot: _handleSlot,
      onOpenMore: widget.onOpenConversation,
      moreLabel: '对话详情',
      child: Tooltip(
        message: '互动轮盘（点击或长按拖动）',
        child: Container(
          width: widget.size,
          height: widget.size,
          decoration: BoxDecoration(
            color: hasActive
                ? scheme.primaryContainer.withValues(alpha: 0.7)
                : scheme.surfaceContainerHigh,
            shape: BoxShape.circle,
            border: Border.all(
              color: hasActive
                  ? scheme.primary.withValues(alpha: 0.45)
                  : scheme.outlineVariant.withValues(alpha: 0.45),
              width: 0.8,
            ),
          ),
          child: Center(
            child: Icon(
              Icons.more_horiz_rounded,
              size: widget.size * 0.58,
              color: hasActive
                  ? scheme.onPrimaryContainer
                  : scheme.onSurfaceVariant,
            ),
          ),
        ),
      ),
    );
  }
}

class _FlareActionBar extends StatelessWidget {
  const _FlareActionBar({
    required this.artwork,
    required this.bookmarked,
    required this.likeEnabled,
    required this.likeLabel,
    required this.unlikeLabel,
    required this.onToggleBookmark,
    required this.onOpenDetail,
    this.likeButtonKey,
    this.replyLabel,
    this.repostLabel,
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
  final bool bookmarked;
  final bool likeEnabled;
  final Key? likeButtonKey;
  final String likeLabel;
  final String unlikeLabel;
  final String? replyLabel;
  final String? repostLabel;
  final VoidCallback onToggleBookmark;
  final VoidCallback onOpenDetail;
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
    final theme = Theme.of(context);
    final scheme = theme.colorScheme;
    final muted = scheme.onSurfaceVariant;
    final activeLikeColor = scheme.error;
    final replyCount = artwork.replyCount;
    final repostCount = artwork.repostCount;
    final likeCount = artwork.bookmarkCount;

    return LayoutBuilder(
      builder: (context, constraints) {
        final maxW = constraints.maxWidth.isFinite
            ? constraints.maxWidth
            : 400.0;
        final collapseToWheel = maxW < 280;
        final compact = maxW < 360;
        final replyText = replyCount != null && replyCount > 0
            ? formatPtiloCompactCount(replyCount)
            : '';
        final repostText = repostCount != null && repostCount > 0
            ? formatPtiloCompactCount(repostCount)
            : '';
        final likeCountText = likeCount > 0
            ? formatPtiloCompactCount(likeCount)
            : '';

        final likePill = _FlareActionPill(
          key: likeButtonKey,
          tooltip: bookmarked ? unlikeLabel : likeLabel,
          icon: Icon(
            bookmarked
                ? Icons.favorite_rounded
                : Icons.favorite_border_rounded,
            size: 16,
            color: bookmarked ? activeLikeColor : muted,
          ),
          countText: likeCountText,
          actionText: compact ? null : (bookmarked ? unlikeLabel : likeLabel),
          color: bookmarked ? activeLikeColor : muted,
          activeBackground: bookmarked
              ? activeLikeColor.withValues(alpha: 0.12)
              : null,
          bold: bookmarked,
          compact: compact,
          onTap: likeEnabled ? onToggleBookmark : null,
        );

        // 窄宽卡片：仅保留核心点赞按钮与简洁计数，其余互动全部收进轮盘
        if (collapseToWheel) {
          return Row(
            children: [
              likePill,
              if (replyText.isNotEmpty) ...[
                const SizedBox(width: 8),
                GlyphIcon(AppGlyphs.comment, size: 14, color: muted),
                const SizedBox(width: 3),
                Text(
                  replyText,
                  style: theme.textTheme.labelSmall?.copyWith(color: muted),
                ),
              ],
              const Spacer(),
              PtiloFlareActionWheelButton(
                replyCount: replyCount,
                repostCount: repostCount,
                retweeted: retweeted,
                xBookmarked: xBookmarked,
                actionsEnabled: actionsEnabled,
                includePrimaryActions: true,
                onReply: onReply,
                onRetweet: onRetweet,
                onQuote: onQuote,
                onToggleXBookmark: onToggleXBookmark,
                onOpenConversation: onOpenConversation ?? onOpenDetail,
                onOpenArticle: onOpenArticle,
              ),
            ],
          );
        }

        final items = <Widget>[
          if (replyCount != null || onReply != null)
            _FlareActionPill(
              tooltip: replyLabel ?? '回复',
              icon: GlyphIcon(AppGlyphs.comment, size: 16, color: muted),
              countText: replyText,
              color: muted,
              compact: compact,
              onTap: onReply != null
                  ? (actionsEnabled ? onReply : null)
                  : (onOpenConversation ?? onOpenDetail),
            ),
          if (repostCount != null || onRetweet != null)
            _FlareActionPill(
              tooltip: retweeted ? '取消转推' : (repostLabel ?? '转推'),
              icon: GlyphIcon(
                AppGlyphs.loop,
                size: 16,
                color: retweeted ? scheme.primary : muted,
              ),
              countText: repostText,
              color: retweeted ? scheme.primary : muted,
              activeBackground: retweeted
                  ? scheme.primary.withValues(alpha: 0.12)
                  : null,
              compact: compact,
              onTap: onRetweet != null && actionsEnabled ? onRetweet : null,
            ),
          likePill,
          if (onToggleXBookmark != null)
            _FlareActionPill(
              tooltip: xBookmarked ? '取消书签' : '书签',
              icon: GlyphIcon(
                AppGlyphs.bookmark,
                fill: xBookmarked ? 1.0 : 0.0,
                size: 16,
                color: xBookmarked ? scheme.primary : muted,
              ),
              color: xBookmarked ? scheme.primary : muted,
              activeBackground: xBookmarked
                  ? scheme.primary.withValues(alpha: 0.12)
                  : null,
              compact: compact,
              onTap: actionsEnabled ? onToggleXBookmark : null,
            ),
          if (onOpenConversation != null ||
              onQuote != null ||
              onOpenArticle != null)
            PtiloFlareActionWheelButton(
              replyCount: replyCount,
              repostCount: repostCount,
              retweeted: retweeted,
              xBookmarked: xBookmarked,
              actionsEnabled: actionsEnabled,
              includePrimaryActions: false,
              onQuote: onQuote,
              onOpenConversation: onOpenConversation,
              onOpenArticle: onOpenArticle,
            ),
        ];

        return Row(
          mainAxisAlignment: MainAxisAlignment.spaceBetween,
          children: [
            for (final item in items)
              Flexible(
                child: FittedBox(
                  fit: BoxFit.scaleDown,
                  alignment: Alignment.centerLeft,
                  child: item,
                ),
              ),
          ],
        );
      },
    );
  }
}

class _FlareActionPill extends StatelessWidget {
  const _FlareActionPill({
    super.key,
    required this.tooltip,
    required this.icon,
    required this.color,
    required this.compact,
    this.countText = '',
    this.actionText,
    this.activeBackground,
    this.bold = false,
    this.onTap,
  });

  final String tooltip;
  final Widget icon;
  final String countText;
  final String? actionText;
  final Color color;
  final bool compact;
  final Color? activeBackground;
  final bool bold;
  final VoidCallback? onTap;

  @override
  Widget build(BuildContext context) {
    final labelStyle = Theme.of(context).textTheme.labelMedium?.copyWith(
      color: color,
      fontWeight: bold ? FontWeight.w700 : FontWeight.w500,
    );
    return Tooltip(
      message: tooltip,
      child: Material(
        color: activeBackground ?? Colors.transparent,
        shape: const StadiumBorder(),
        clipBehavior: Clip.antiAlias,
        child: InkWell(
          onTap: onTap,
          child: Padding(
            padding: EdgeInsets.symmetric(
              horizontal: compact ? 5 : 8,
              vertical: 5,
            ),
            child: Row(
              mainAxisSize: MainAxisSize.min,
              children: [
                icon,
                if (countText.isNotEmpty) ...[
                  const SizedBox(width: 4),
                  Text(
                    countText,
                    maxLines: 1,
                    style: labelStyle?.copyWith(fontWeight: FontWeight.w600),
                  ),
                ],
                if (actionText != null && actionText!.isNotEmpty) ...[
                  const SizedBox(width: 4),
                  Text(actionText!, maxLines: 1, style: labelStyle),
                ],
              ],
            ),
          ),
        ),
      ),
    );
  }
}
