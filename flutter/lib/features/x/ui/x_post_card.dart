import 'package:flutter/material.dart';
import 'package:flutter/services.dart';
import 'package:ptilo_bridge/ptilo_bridge.dart';

import '../../../core/ptilo_async_image.dart';
import '../../../core/ptilo_x_client.dart';
import 'x_post_media_gallery.dart';

export 'x_post_media_gallery.dart';

/// Mirrors Flare's `TimelineItemPresenter.kt` + unified post card UI.
/// Renders repost header, author row, body text, X Article preview,
/// built-in or custom media gallery, inline interactive Poll, nested Quote Post,
/// Community Note (Birdwatch), Audio Space chip, and 5-action interaction bar.
class XPostCard extends StatelessWidget {
  const XPostCard({
    super.key,
    required this.post,
    required this.liked,
    required this.retweeted,
    required this.bookmarked,
    this.coreClient,
    this.isOwnPost = false,
    this.canInteract = true,
    this.mediaSlot,
    this.onTapPost,
    this.onTapMedia,
    this.onOpenUser,
    this.onReply,
    this.onRetweet,
    this.onQuote,
    this.onLike,
    this.onBookmark,
    this.onVotePoll,
    this.onNotInterested,
    this.onDelete,
    this.onOpenQuotedPost,
    this.onOpenArticle,
  });

  final PtiloXPayload post;
  final bool liked;
  final bool retweeted;
  final bool bookmarked;
  final PtiloCoreClient? coreClient;
  final bool isOwnPost;
  final bool canInteract;
  final Widget? mediaSlot;
  final VoidCallback? onTapPost;
  final ValueChanged<int>? onTapMedia;
  final void Function(String userId, String? handle)? onOpenUser;
  final VoidCallback? onReply;
  final VoidCallback? onRetweet;
  final VoidCallback? onQuote;
  final VoidCallback? onLike;
  final VoidCallback? onBookmark;
  final ValueChanged<int>? onVotePoll;
  final VoidCallback? onNotInterested;
  final VoidCallback? onDelete;
  final ValueChanged<PtiloXPayload>? onOpenQuotedPost;
  final VoidCallback? onOpenArticle;

  @override
  Widget build(BuildContext context) {
    final scheme = Theme.of(context).colorScheme;
    final tt = Theme.of(context).textTheme;
    final id = post['id']?.toString() ?? '';
    final author = post['author'] is Map
        ? Map<String, Object?>.from(post['author'] as Map)
        : const <String, Object?>{};
    final authorId =
        author['id']?.toString() ?? post['authorId']?.toString() ?? '';
    final authorName =
        author['name']?.toString() ?? post['authorName']?.toString() ?? '';
    final handle =
        author['handle']?.toString() ?? post['authorHandle']?.toString() ?? '';
    final avatarUrl =
        (author['profileImageUrl'] ??
                author['avatarUrl'] ??
                post['authorAvatarUrl'])
            ?.toString()
            .trim() ??
        '';
    final verified =
        author['verified'] == true || post['authorVerified'] == true;
    final text = post['text']?.toString() ?? '';
    final retweetedBy = post['retweetedBy']?.toString();
    final inReplyToHandle = post['inReplyToHandle']?.toString();
    final isArticle = post['isArticle'] == true;
    final articleTitle = post['articleTitle']?.toString();
    final articlePreview = post['articlePreview']?.toString();
    final poll = post['poll'] is Map
        ? Map<String, Object?>.from(post['poll'] as Map)
        : null;
    final quoted = post['quotedPost'] is Map
        ? Map<String, Object?>.from(post['quotedPost'] as Map)
        : null;
    final birdwatch = post['birdwatchNote'] is Map
        ? Map<String, Object?>.from(post['birdwatchNote'] as Map)
        : null;
    final audioSpaceId = post['audioSpaceId']?.toString();
    final feedbackMetadata = post['feedbackMetadata']?.toString();
    final effectiveMedia =
        mediaSlot ??
        XPostMediaGallery.maybeBuild(
          post: post,
          coreClient: coreClient,
          onTapMedia: onTapMedia,
        );

    final replyCount = (post['replyCount'] as num?)?.toInt();
    final retweetCount = (post['retweetCount'] as num?)?.toInt();
    final likeCount = (post['favoriteCount'] as num?)?.toInt();

    return Material(
      color: scheme.surfaceContainerLow,
      shape: RoundedSuperellipseBorder(borderRadius: BorderRadius.circular(16)),
      clipBehavior: Clip.antiAlias,
      child: InkWell(
        onTap: onTapPost,
        child: Padding(
          padding: const EdgeInsets.all(14),
          child: Column(
            crossAxisAlignment: CrossAxisAlignment.start,
            children: [
              if (retweetedBy != null && retweetedBy.isNotEmpty) ...[
                Row(
                  children: [
                    Icon(
                      Icons.repeat_rounded,
                      size: 14,
                      color: scheme.onSurfaceVariant,
                    ),
                    const SizedBox(width: 6),
                    Text(
                      '$retweetedBy 转推了',
                      style: tt.labelSmall?.copyWith(
                        color: scheme.onSurfaceVariant,
                      ),
                    ),
                  ],
                ),
                const SizedBox(height: 6),
              ],
              InkWell(
                borderRadius: BorderRadius.circular(8),
                onTap: (authorId.isEmpty && handle.isEmpty) || onOpenUser == null
                    ? null
                    : () => onOpenUser!(authorId, handle.isEmpty ? null : handle),
                child: Row(
                  children: [
                    PtiloAvatarImage(
                      url: avatarUrl,
                      name: authorName.isNotEmpty
                          ? authorName
                          : (handle.isNotEmpty ? handle : '?'),
                      client: coreClient,
                      size: 32,
                    ),
                    const SizedBox(width: 10),
                    Expanded(
                      child: Wrap(
                        spacing: 4,
                        crossAxisAlignment: WrapCrossAlignment.center,
                        children: [
                          Text(
                            authorName.isEmpty ? '@$handle' : authorName,
                            style: tt.titleSmall,
                          ),
                          if (verified)
                            Icon(
                              Icons.verified_rounded,
                              size: 15,
                              color: scheme.primary,
                            ),
                          if (handle.isNotEmpty)
                            Text(
                              '@$handle',
                              style: tt.bodySmall?.copyWith(
                                color: scheme.onSurfaceVariant,
                              ),
                            ),
                        ],
                      ),
                    ),
                  ],
                ),
              ),
              if (inReplyToHandle != null && inReplyToHandle.isNotEmpty) ...[
                const SizedBox(height: 4),
                Text(
                  '回复 @$inReplyToHandle',
                  style: tt.labelSmall?.copyWith(color: scheme.primary),
                ),
              ],
              if (text.isNotEmpty) ...[
                const SizedBox(height: 8),
                Text(text, style: tt.bodyMedium),
              ],
              if (isArticle &&
                  ((articleTitle?.isNotEmpty ?? false) ||
                      (articlePreview?.isNotEmpty ?? false))) ...[
                const SizedBox(height: 10),
                _buildArticleCard(
                  context,
                  title: articleTitle ?? 'X 长文章',
                  preview: articlePreview,
                ),
              ],
              if (effectiveMedia != null) ...[
                const SizedBox(height: 10),
                effectiveMedia,
              ],
              if (poll != null) ...[
                const SizedBox(height: 10),
                _buildPollCard(context, poll),
              ],
              if (quoted != null) ...[
                const SizedBox(height: 10),
                _buildQuotedCard(context, quoted),
              ],
              if (birdwatch != null) ...[
                const SizedBox(height: 10),
                _buildBirdwatchCard(context, birdwatch),
              ],
              if (audioSpaceId != null && audioSpaceId.isNotEmpty) ...[
                const SizedBox(height: 8),
                Chip(
                  avatar: const Icon(Icons.podcasts_rounded, size: 16),
                  label: Text('语音空间 · $audioSpaceId'),
                  visualDensity: VisualDensity.compact,
                ),
              ],
              const SizedBox(height: 8),
              Row(
                children: [
                  _ActionButton(
                    icon: Icons.chat_bubble_outline_rounded,
                    label: _fmtCount(replyCount),
                    tooltip: '回复',
                    onPressed: canInteract ? onReply : null,
                  ),
                  PopupMenuButton<String>(
                    enabled: canInteract && (onRetweet != null || onQuote != null),
                    tooltip: retweeted ? '取消转推或引用' : '转推或引用',
                    onSelected: (v) {
                      if (v == 'retweet') onRetweet?.call();
                      if (v == 'quote') onQuote?.call();
                    },
                    itemBuilder: (_) => [
                      PopupMenuItem(
                        value: 'retweet',
                        child: Text(retweeted ? '取消转推' : '转推'),
                      ),
                      const PopupMenuItem(
                        value: 'quote',
                        child: Text('引用帖子'),
                      ),
                    ],
                    child: Padding(
                      padding: const EdgeInsets.symmetric(
                        horizontal: 8,
                        vertical: 6,
                      ),
                      child: Row(
                        mainAxisSize: MainAxisSize.min,
                        children: [
                          Icon(
                            Icons.repeat_rounded,
                            size: 18,
                            color: retweeted
                                ? scheme.primary
                                : scheme.onSurfaceVariant,
                          ),
                          if (_fmtCount(retweetCount).isNotEmpty) ...[
                            const SizedBox(width: 4),
                            Text(
                              _fmtCount(retweetCount),
                              style: tt.labelSmall?.copyWith(
                                color: retweeted
                                    ? scheme.primary
                                    : scheme.onSurfaceVariant,
                              ),
                            ),
                          ],
                        ],
                      ),
                    ),
                  ),
                  _ActionButton(
                    key: id.isEmpty ? null : ValueKey('x_like_btn_$id'),
                    icon: liked
                        ? Icons.favorite_rounded
                        : Icons.favorite_border_rounded,
                    color: liked ? scheme.error : null,
                    label: _fmtCount(likeCount),
                    tooltip: liked ? '取消喜欢' : '喜欢',
                    onPressed: canInteract ? onLike : null,
                  ),
                  _ActionButton(
                    icon: bookmarked
                        ? Icons.bookmark_rounded
                        : Icons.bookmark_border_rounded,
                    color: bookmarked ? scheme.primary : null,
                    tooltip: bookmarked ? '取消书签' : '加入书签',
                    onPressed: canInteract ? onBookmark : null,
                  ),
                  const Spacer(),
                  PopupMenuButton<String>(
                    tooltip: '更多操作',
                    icon: Icon(
                      Icons.more_horiz_rounded,
                      size: 18,
                      color: scheme.onSurfaceVariant,
                    ),
                    onSelected: (v) {
                      if (v == 'copy' && id.isNotEmpty) {
                        final link =
                            'https://x'
                            '.com/${handle.isEmpty ? 'i' : handle}/status/$id';
                        Clipboard.setData(ClipboardData(text: link));
                      } else if (v == 'not_interested') {
                        onNotInterested?.call();
                      } else if (v == 'delete') {
                        onDelete?.call();
                      }
                    },
                    itemBuilder: (_) => [
                      if (id.isNotEmpty)
                        const PopupMenuItem(
                          value: 'copy',
                          child: Text('复制帖子链接'),
                        ),
                      if (feedbackMetadata != null &&
                          feedbackMetadata.isNotEmpty &&
                          onNotInterested != null)
                        const PopupMenuItem(
                          value: 'not_interested',
                          child: Text('对此内容不感兴趣'),
                        ),
                      if (isOwnPost && onDelete != null)
                        const PopupMenuItem(
                          value: 'delete',
                          child: Text('删除帖子'),
                        ),
                    ],
                  ),
                ],
              ),
            ],
          ),
        ),
      ),
    );
  }

  Widget _buildArticleCard(
    BuildContext context, {
    required String title,
    String? preview,
  }) {
    final scheme = Theme.of(context).colorScheme;
    final tt = Theme.of(context).textTheme;
    return Material(
      color: scheme.secondaryContainer.withValues(alpha: 0.45),
      shape: RoundedSuperellipseBorder(borderRadius: BorderRadius.circular(12)),
      clipBehavior: Clip.antiAlias,
      child: InkWell(
        onTap: onOpenArticle ?? onTapPost,
        child: Padding(
          padding: const EdgeInsets.all(12),
          child: Column(
            crossAxisAlignment: CrossAxisAlignment.start,
            children: [
              Row(
                children: [
                  Icon(Icons.article_outlined, size: 16, color: scheme.primary),
                  const SizedBox(width: 6),
                  Text(
                    'X 长文章',
                    style: tt.labelSmall?.copyWith(color: scheme.primary),
                  ),
                ],
              ),
              const SizedBox(height: 4),
              Text(title, style: tt.titleSmall),
              if (preview != null && preview.isNotEmpty) ...[
                const SizedBox(height: 4),
                Text(
                  preview,
                  maxLines: 3,
                  overflow: TextOverflow.ellipsis,
                  style: tt.bodySmall?.copyWith(color: scheme.onSurfaceVariant),
                ),
              ],
            ],
          ),
        ),
      ),
    );
  }

  Widget _buildPollCard(BuildContext context, PtiloXPayload poll) {
    final scheme = Theme.of(context).colorScheme;
    final tt = Theme.of(context).textTheme;
    final choices = (poll['choices'] as List? ?? const [])
        .whereType<Map>()
        .map((m) => Map<String, Object?>.from(m))
        .toList(growable: false);
    final total = (poll['totalVotes'] as num?)?.toInt() ?? 0;
    final ended = poll['votingEnded'] == true;
    final selected = (poll['selectedChoice'] as num?)?.toInt();
    final showResults = ended || selected != null;

    return Container(
      padding: const EdgeInsets.all(10),
      decoration: BoxDecoration(
        color: scheme.surfaceContainerHigh,
        borderRadius: BorderRadius.circular(12),
      ),
      child: Column(
        crossAxisAlignment: CrossAxisAlignment.stretch,
        children: [
          for (var i = 0; i < choices.length; i++) ...[
            if (i > 0) const SizedBox(height: 6),
            _buildPollChoiceRow(
              context,
              index: i + 1,
              label: choices[i]['label']?.toString() ?? '',
              count: (choices[i]['count'] as num?)?.toInt() ?? 0,
              total: total,
              selected: selected == i + 1,
              showResults: showResults,
              canVote: canInteract && !showResults && onVotePoll != null,
            ),
          ],
          const SizedBox(height: 6),
          Text(
            '$total 票 · ${ended ? '已结束' : '进行中'}',
            style: tt.labelSmall?.copyWith(color: scheme.onSurfaceVariant),
          ),
        ],
      ),
    );
  }

  Widget _buildPollChoiceRow(
    BuildContext context, {
    required int index,
    required String label,
    required int count,
    required int total,
    required bool selected,
    required bool showResults,
    required bool canVote,
  }) {
    final scheme = Theme.of(context).colorScheme;
    final tt = Theme.of(context).textTheme;
    final pct = total > 0 ? (count * 100 / total).round() : 0;
    return InkWell(
      borderRadius: BorderRadius.circular(8),
      onTap: canVote ? () => onVotePoll!(index) : null,
      child: Container(
        padding: const EdgeInsets.symmetric(horizontal: 10, vertical: 8),
        decoration: BoxDecoration(
          border: Border.all(
            color: selected ? scheme.primary : scheme.outlineVariant,
          ),
          borderRadius: BorderRadius.circular(8),
          color: selected ? scheme.primaryContainer.withValues(alpha: 0.4) : null,
        ),
        child: Row(
          children: [
            Expanded(
              child: Text(
                label,
                style: tt.bodySmall?.copyWith(
                  fontWeight: selected ? FontWeight.w600 : FontWeight.normal,
                ),
              ),
            ),
            if (showResults)
              Text(
                '$pct%',
                style: tt.labelSmall?.copyWith(color: scheme.onSurfaceVariant),
              ),
          ],
        ),
      ),
    );
  }

  Widget _buildQuotedCard(BuildContext context, PtiloXPayload quoted) {
    final scheme = Theme.of(context).colorScheme;
    final tt = Theme.of(context).textTheme;
    final qName = quoted['authorName']?.toString() ?? '';
    final qHandle = quoted['authorHandle']?.toString() ?? '';
    final qText = quoted['text']?.toString() ?? '';
    return Material(
      color: scheme.surfaceContainerHigh,
      shape: RoundedSuperellipseBorder(
        borderRadius: BorderRadius.circular(12),
        side: BorderSide(color: scheme.outlineVariant.withValues(alpha: 0.6)),
      ),
      clipBehavior: Clip.antiAlias,
      child: InkWell(
        onTap: onOpenQuotedPost == null ? null : () => onOpenQuotedPost!(quoted),
        child: Padding(
          padding: const EdgeInsets.all(10),
          child: Column(
            crossAxisAlignment: CrossAxisAlignment.start,
            children: [
              Row(
                children: [
                  Text(
                    qName.isEmpty ? '@$qHandle' : qName,
                    style: tt.labelMedium?.copyWith(fontWeight: FontWeight.w600),
                  ),
                  if (qHandle.isNotEmpty) ...[
                    const SizedBox(width: 4),
                    Text(
                      '@$qHandle',
                      style: tt.labelSmall?.copyWith(
                        color: scheme.onSurfaceVariant,
                      ),
                    ),
                  ],
                ],
              ),
              if (qText.isNotEmpty) ...[
                const SizedBox(height: 4),
                Text(
                  qText,
                  maxLines: 4,
                  overflow: TextOverflow.ellipsis,
                  style: tt.bodySmall,
                ),
              ],
            ],
          ),
        ),
      ),
    );
  }

  Widget _buildBirdwatchCard(BuildContext context, PtiloXPayload note) {
    final scheme = Theme.of(context).colorScheme;
    final tt = Theme.of(context).textTheme;
    final title = note['title']?.toString() ?? '社区注释';
    final subtitle = note['subtitle']?.toString() ?? '';
    final footer = note['footer']?.toString();
    return Container(
      padding: const EdgeInsets.all(10),
      decoration: BoxDecoration(
        color: scheme.tertiaryContainer.withValues(alpha: 0.45),
        borderRadius: BorderRadius.circular(12),
        border: Border.all(color: scheme.tertiary.withValues(alpha: 0.35)),
      ),
      child: Column(
        crossAxisAlignment: CrossAxisAlignment.start,
        children: [
          Row(
            children: [
              Icon(Icons.groups_2_outlined, size: 15, color: scheme.tertiary),
              const SizedBox(width: 6),
              Expanded(
                child: Text(
                  title,
                  style: tt.labelMedium?.copyWith(
                    color: scheme.onTertiaryContainer,
                    fontWeight: FontWeight.w600,
                  ),
                ),
              ),
            ],
          ),
          if (subtitle.isNotEmpty) ...[
            const SizedBox(height: 4),
            Text(
              subtitle,
              style: tt.bodySmall?.copyWith(color: scheme.onTertiaryContainer),
            ),
          ],
          if (footer != null && footer.isNotEmpty) ...[
            const SizedBox(height: 4),
            Text(
              footer,
              style: tt.labelSmall?.copyWith(color: scheme.onSurfaceVariant),
            ),
          ],
        ],
      ),
    );
  }

  static String _fmtCount(int? count) {
    if (count == null || count <= 0) return '';
    if (count >= 1000000) return '${(count / 1000000).toStringAsFixed(1)}M';
    if (count >= 1000) return '${(count / 1000).toStringAsFixed(1)}K';
    return '$count';
  }
}

class _ActionButton extends StatelessWidget {
  const _ActionButton({
    super.key,
    required this.icon,
    required this.tooltip,
    this.label = '',
    this.color,
    this.onPressed,
  });

  final IconData icon;
  final String tooltip;
  final String label;
  final Color? color;
  final VoidCallback? onPressed;

  @override
  Widget build(BuildContext context) {
    final scheme = Theme.of(context).colorScheme;
    final tt = Theme.of(context).textTheme;
    final effectiveColor = color ?? scheme.onSurfaceVariant;
    return Tooltip(
      message: tooltip,
      child: InkWell(
        borderRadius: BorderRadius.circular(8),
        onTap: onPressed,
        child: Padding(
          padding: const EdgeInsets.symmetric(horizontal: 8, vertical: 6),
          child: Row(
            mainAxisSize: MainAxisSize.min,
            children: [
              Icon(icon, size: 18, color: effectiveColor),
              if (label.isNotEmpty) ...[
                const SizedBox(width: 4),
                Text(
                  label,
                  style: tt.labelSmall?.copyWith(color: effectiveColor),
                ),
              ],
            ],
          ),
        ),
      ),
    );
  }
}
