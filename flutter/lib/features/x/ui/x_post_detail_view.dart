import 'package:flutter/material.dart';
import 'package:ptilo_bridge/ptilo_bridge.dart';

import '../../../core/ptilo_async_image.dart';
import '../../../core/ptilo_x_client.dart';
import '../presenter/x_post_detail_presenter.dart';
import 'x_post_card.dart';

/// Pure Venire MD3E view bound 1:1 to `XPostDetailPresenter` (mirrors Flare's PostDetail).
class XPostDetailView extends StatefulWidget {
  const XPostDetailView({
    super.key,
    required this.client,
    this.coreClient,
    required this.postId,
    this.initialPost,
    this.onOpenUser,
    this.onReply,
    this.onQuote,
    this.onOpenPost,
  });

  final PtiloXClient client;
  final PtiloCoreClient? coreClient;
  final String postId;
  final PtiloXPayload? initialPost;
  final void Function(String userId, String? handle)? onOpenUser;
  final void Function(PtiloXPayload post)? onReply;
  final void Function(PtiloXPayload post)? onQuote;
  final void Function(PtiloXPayload post)? onOpenPost;

  @override
  State<XPostDetailView> createState() => _XPostDetailViewState();
}

class _XPostDetailViewState extends State<XPostDetailView> {
  late final XPostDetailPresenter _presenter;
  int _subTab = 0; // 0: Replies, 1: Quotes, 2: Retweeters

  @override
  void initState() {
    super.initState();
    _presenter = XPostDetailPresenter(
      client: widget.client,
      postId: widget.postId,
      initialPost: widget.initialPost,
    )..load();
  }

  @override
  void dispose() {
    _presenter.dispose();
    super.dispose();
  }

  @override
  Widget build(BuildContext context) {
    final cs = Theme.of(context).colorScheme;
    final tt = Theme.of(context).textTheme;
    return ListenableBuilder(
      listenable: _presenter,
      builder: (context, _) {
        final focal = _presenter.focalPost;
        return Scaffold(
          appBar: AppBar(
            title: const Text('帖子详情'),
            actions: [
              PopupMenuButton<String>(
                tooltip: '回复排序',
                initialValue: _presenter.rankingMode,
                onSelected: _presenter.setRankingMode,
                itemBuilder: (_) => const [
                  PopupMenuItem(value: 'Relevance', child: Text('按相关度')),
                  PopupMenuItem(value: 'Recency', child: Text('按最新')),
                  PopupMenuItem(value: 'Likes', child: Text('按点赞')),
                ],
                icon: const Icon(Icons.sort_rounded),
              ),
              IconButton(
                tooltip: '刷新',
                onPressed: _presenter.loading ? null : () => _presenter.load(),
                icon: const Icon(Icons.refresh_rounded),
              ),
            ],
          ),
          body: Column(
            children: [
              if (_presenter.loading) const LinearProgressIndicator(),
              Expanded(
                child: ListView(
                  padding: const EdgeInsets.all(16),
                  children: [
                    if (_presenter.errorCode != null)
                      Padding(
                        padding: const EdgeInsets.only(bottom: 12),
                        child: Text(
                          '加载失败：${_presenter.errorCode}',
                          style: tt.bodyMedium?.copyWith(color: cs.error),
                        ),
                      ),
                    for (final ancestor in _presenter.ancestors)
                      _buildCompactPost(context, ancestor, isAncestor: true),
                    if (focal != null) _buildFocalCard(context, focal),
                    if (_presenter.article != null)
                      _buildArticleCard(context, _presenter.article!),
                    if (_presenter.audioSpace != null)
                      _buildSpaceCard(context, _presenter.audioSpace!),
                    const SizedBox(height: 12),
                    SegmentedButton<int>(
                      segments: const [
                        ButtonSegment(value: 0, label: Text('回复')),
                        ButtonSegment(value: 1, label: Text('引用')),
                        ButtonSegment(value: 2, label: Text('转发者')),
                      ],
                      selected: {_subTab},
                      onSelectionChanged: (sel) {
                        setState(() => _subTab = sel.first);
                        if (_subTab == 1 && _presenter.quotes.isEmpty) {
                          _presenter.loadQuotes();
                        } else if (_subTab == 2 &&
                            _presenter.retweeters.isEmpty) {
                          _presenter.loadRetweeters();
                        }
                      },
                    ),
                    const SizedBox(height: 12),
                    if (_subTab == 0) ...[
                      for (final reply in _presenter.replies)
                        _buildCompactPost(context, reply),
                      if (_presenter.hasMoreReplies)
                        Center(
                          child: TextButton(
                            onPressed: _presenter.loading
                                ? null
                                : () => _presenter.load(append: true),
                            child: const Text('加载更多回复'),
                          ),
                        ),
                    ] else if (_subTab == 1) ...[
                      for (final quote in _presenter.quotes)
                        _buildCompactPost(context, quote),
                    ] else ...[
                      for (final user in _presenter.retweeters)
                        ListTile(
                          leading: const CircleAvatar(
                            child: Icon(Icons.person_outline),
                          ),
                          title: Text(
                            user['name']?.toString() ??
                                user['handle']?.toString() ??
                                '',
                          ),
                          subtitle: Text('@${user['handle'] ?? ''}'),
                          onTap: () {
                            final uid = user['id']?.toString() ?? '';
                            if (uid.isNotEmpty) {
                              widget.onOpenUser?.call(
                                uid,
                                user['handle']?.toString(),
                              );
                            }
                          },
                        ),
                    ],
                  ],
                ),
              ),
            ],
          ),
        );
      },
    );
  }

  Widget _buildFocalCard(BuildContext context, PtiloXPayload post) {
    final cs = Theme.of(context).colorScheme;
    final tt = Theme.of(context).textTheme;
    final author = post['author'] is Map
        ? Map<String, Object?>.from(post['author'] as Map)
        : const <String, Object?>{};
    final authorName =
        author['name']?.toString() ??
        post['authorName']?.toString() ??
        post['authorHandle']?.toString() ??
        '';
    final handle =
        author['handle']?.toString() ?? post['authorHandle']?.toString() ?? '';
    final avatarUrl =
        (author['profileImageUrl'] ??
                author['avatarUrl'] ??
                post['authorAvatarUrl'])
            ?.toString()
            .trim() ??
        '';
    final poll = post['poll'];
    final birdwatch = post['birdwatchNote'];
    final media = XPostMediaGallery.maybeBuild(
      post: post,
      coreClient: widget.coreClient,
    );

    return Card(
      color: cs.surfaceContainerLow,
      child: Padding(
        padding: const EdgeInsets.all(16),
        child: Column(
          crossAxisAlignment: CrossAxisAlignment.start,
          children: [
            InkWell(
              onTap: () {
                final uid = post['authorId']?.toString() ?? '';
                if (uid.isNotEmpty) widget.onOpenUser?.call(uid, handle);
              },
              child: Row(
                children: [
                  PtiloAvatarImage(
                    url: avatarUrl,
                    name: authorName.isNotEmpty ? authorName : 'X',
                    client: widget.coreClient,
                    size: 40,
                  ),
                  const SizedBox(width: 10),
                  Expanded(
                    child: Column(
                      crossAxisAlignment: CrossAxisAlignment.start,
                      children: [
                        Text(authorName, style: tt.titleMedium),
                        if (handle.isNotEmpty)
                          Text('@$handle', style: tt.bodySmall),
                      ],
                    ),
                  ),
                ],
              ),
            ),
            const SizedBox(height: 12),
            SelectableText(
              post['text']?.toString() ?? '',
              style: tt.bodyLarge,
            ),
            if (media != null) ...[
              const SizedBox(height: 12),
              media,
            ],
            if (poll is Map) ...[
              const SizedBox(height: 12),
              _buildPollBox(context, Map<String, Object?>.from(poll)),
            ],
            if (birdwatch is Map) ...[
              const SizedBox(height: 12),
              Container(
                padding: const EdgeInsets.all(12),
                decoration: BoxDecoration(
                  color: cs.secondaryContainer.withValues(alpha: 0.45),
                  borderRadius: BorderRadius.circular(12),
                ),
                child: Column(
                  crossAxisAlignment: CrossAxisAlignment.start,
                  children: [
                    Text(
                      birdwatch['title']?.toString() ?? '社区注释',
                      style: tt.labelLarge,
                    ),
                    const SizedBox(height: 4),
                    Text(
                      birdwatch['subtitle']?.toString() ?? '',
                      style: tt.bodySmall,
                    ),
                  ],
                ),
              ),
            ],
            const SizedBox(height: 12),
            Wrap(
              spacing: 12,
              runSpacing: 6,
              children: [
                Text('回复 ${post['replyCount'] ?? 0}', style: tt.labelMedium),
                Text('转发 ${post['retweetCount'] ?? 0}', style: tt.labelMedium),
                Text('喜欢 ${post['favoriteCount'] ?? 0}', style: tt.labelMedium),
                if (post['viewCount'] != null)
                  Text('浏览 ${post['viewCount']}', style: tt.labelMedium),
              ],
            ),
            const SizedBox(height: 8),
            Wrap(
              spacing: 8,
              children: [
                if (widget.onReply != null)
                  FilledButton.tonalIcon(
                    onPressed: () => widget.onReply!(post),
                    icon: const Icon(Icons.reply_rounded, size: 18),
                    label: const Text('回复'),
                  ),
                if (widget.onQuote != null)
                  OutlinedButton.icon(
                    onPressed: () => widget.onQuote!(post),
                    icon: const Icon(Icons.format_quote_rounded, size: 18),
                    label: const Text('引用'),
                  ),
              ],
            ),
          ],
        ),
      ),
    );
  }

  Widget _buildPollBox(BuildContext context, PtiloXPayload poll) {
    final choices = (poll['choices'] as List? ?? const [])
        .whereType<Map>()
        .map((m) => Map<String, Object?>.from(m))
        .toList(growable: false);
    final total = (poll['totalVotes'] as num?)?.toInt() ?? 0;
    final ended = poll['votingEnded'] == true;
    final selected = (poll['selectedChoice'] as num?)?.toInt();

    return Column(
      crossAxisAlignment: CrossAxisAlignment.start,
      children: [
        for (var i = 0; i < choices.length; i++)
          Padding(
            padding: const EdgeInsets.only(bottom: 6),
            child: OutlinedButton(
              onPressed: ended || selected != null
                  ? null
                  : () => _presenter.votePoll(i + 1),
              child: Row(
                mainAxisAlignment: MainAxisAlignment.spaceBetween,
                children: [
                  Expanded(child: Text(choices[i]['label']?.toString() ?? '')),
                  Text(
                    total > 0
                        ? '${(((choices[i]['count'] as num?)?.toInt() ?? 0) * 100 / total).round()}%'
                        : '${choices[i]['count'] ?? 0}',
                  ),
                ],
              ),
            ),
          ),
        Text(
          '共 $total 票${ended ? ' · 已结束' : ''}',
          style: Theme.of(context).textTheme.labelSmall,
        ),
      ],
    );
  }

  Widget _buildArticleCard(BuildContext context, PtiloXPayload article) {
    final tt = Theme.of(context).textTheme;
    return Card(
      margin: const EdgeInsets.only(top: 12),
      child: Padding(
        padding: const EdgeInsets.all(16),
        child: Column(
          crossAxisAlignment: CrossAxisAlignment.start,
          children: [
            Text(article['title']?.toString() ?? '长文', style: tt.titleMedium),
            const SizedBox(height: 8),
            SelectableText(
              article['bodyMarkdown']?.toString() ?? '',
              style: tt.bodyMedium,
            ),
          ],
        ),
      ),
    );
  }

  Widget _buildSpaceCard(BuildContext context, PtiloXPayload space) {
    return Card(
      margin: const EdgeInsets.only(top: 12),
      child: ListTile(
        leading: const Icon(Icons.podcasts_rounded),
        title: Text(space['title']?.toString() ?? 'Audio Space'),
        subtitle: Text(
          '状态：${space['state'] ?? 'Unknown'} · 听众：${space['listenerCount'] ?? 0}',
        ),
      ),
    );
  }

  Widget _buildCompactPost(
    BuildContext context,
    PtiloXPayload post, {
    bool isAncestor = false,
  }) {
    final handle = post['authorHandle']?.toString() ?? '';
    final name = post['authorName']?.toString() ?? handle;
    final media = XPostMediaGallery.maybeBuild(
      post: post,
      coreClient: widget.coreClient,
    );
    return Card(
      margin: const EdgeInsets.only(bottom: 8),
      child: InkWell(
        borderRadius: BorderRadius.circular(12),
        onTap: () => widget.onOpenPost?.call(post),
        child: Padding(
          padding: const EdgeInsets.all(12),
          child: Column(
            crossAxisAlignment: CrossAxisAlignment.start,
            children: [
              Row(
                children: [
                  Icon(
                    isAncestor
                        ? Icons.subdirectory_arrow_right
                        : Icons.chat_bubble_outline,
                    size: 16,
                  ),
                  const SizedBox(width: 8),
                  Expanded(
                    child: Text(
                      '$name ${handle.isNotEmpty ? '@$handle' : ''}',
                      style: Theme.of(context).textTheme.titleSmall,
                    ),
                  ),
                ],
              ),
              if ((post['text']?.toString() ?? '').isNotEmpty) ...[
                const SizedBox(height: 6),
                Text(post['text']?.toString() ?? ''),
              ],
              if (media != null) ...[
                const SizedBox(height: 8),
                media,
              ],
            ],
          ),
        ),
      ),
    );
  }
}
