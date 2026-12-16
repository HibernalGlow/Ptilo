import 'package:flutter/material.dart';

import '../../../core/ptilo_x_client.dart';
import '../presenter/x_user_presenter.dart';

/// Pure Venire MD3E view bound 1:1 to `XUserPresenter` (mirrors Flare's UserPage).
class XUserProfileView extends StatefulWidget {
  const XUserProfileView({
    super.key,
    required this.client,
    this.userId,
    this.handle,
    this.initialUser,
    this.onOpenPost,
    this.onStartDm,
  });

  final PtiloXClient client;
  final String? userId;
  final String? handle;
  final PtiloXPayload? initialUser;
  final void Function(PtiloXPayload post)? onOpenPost;
  final void Function(String userId, String title)? onStartDm;

  @override
  State<XUserProfileView> createState() => _XUserProfileViewState();
}

class _XUserProfileViewState extends State<XUserProfileView> {
  late final XUserPresenter _presenter;

  @override
  void initState() {
    super.initState();
    _presenter = XUserPresenter(
      client: widget.client,
      userId: widget.userId,
      handle: widget.handle,
      initialUser: widget.initialUser,
    )..loadProfile();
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
        final user = _presenter.user;
        final timeline = _presenter.activeTimeline;
        final name = user?['name']?.toString() ??
            user?['handle']?.toString() ??
            widget.handle ??
            '用户主页';
        final handle = user?['handle']?.toString() ?? widget.handle ?? '';
        final following = user?['following'] == true;
        final blocking = user?['blocking'] == true;
        final muting = user?['muting'] == true;

        return Scaffold(
          appBar: AppBar(
            title: Text(name),
            actions: [
              PopupMenuButton<String>(
                onSelected: (action) {
                  if (action == 'mute') _presenter.toggleMute();
                  if (action == 'block') _presenter.toggleBlock();
                },
                itemBuilder: (_) => [
                  PopupMenuItem(
                    value: 'mute',
                    child: Text(muting ? '取消屏蔽' : '屏蔽该用户'),
                  ),
                  PopupMenuItem(
                    value: 'block',
                    child: Text(blocking ? '取消拉黑' : '拉黑该用户'),
                  ),
                ],
              ),
            ],
          ),
          body: Column(
            children: [
              if (_presenter.loading) const LinearProgressIndicator(),
              if (user != null)
                Padding(
                  padding: const EdgeInsets.all(16),
                  child: Column(
                    crossAxisAlignment: CrossAxisAlignment.start,
                    children: [
                      Row(
                        children: [
                          CircleAvatar(
                            radius: 28,
                            child: Text(
                              name.isNotEmpty ? name.characters.first : 'X',
                            ),
                          ),
                          const SizedBox(width: 12),
                          Expanded(
                            child: Column(
                              crossAxisAlignment: CrossAxisAlignment.start,
                              children: [
                                Text(name, style: tt.titleLarge),
                                if (handle.isNotEmpty)
                                  Text(
                                    '@$handle',
                                    style: tt.bodyMedium?.copyWith(
                                      color: cs.onSurfaceVariant,
                                    ),
                                  ),
                              ],
                            ),
                          ),
                          if (widget.onStartDm != null &&
                              _presenter.resolvedUserId.isNotEmpty)
                            IconButton.outlined(
                              tooltip: '发送私信',
                              onPressed: () => widget.onStartDm!(
                                _presenter.resolvedUserId,
                                name,
                              ),
                              icon: const Icon(Icons.mail_outline_rounded),
                            ),
                          const SizedBox(width: 8),
                          FilledButton(
                            onPressed: _presenter.toggleFollow,
                            child: Text(following ? '已关注' : '关注'),
                          ),
                        ],
                      ),
                      if ((user['description']?.toString() ?? '').isNotEmpty) ...[
                        const SizedBox(height: 10),
                        Text(user['description'].toString(), style: tt.bodyMedium),
                      ],
                      const SizedBox(height: 10),
                      Wrap(
                        spacing: 16,
                        children: [
                          Text(
                            '正在关注 ${user['followingCount'] ?? 0}',
                            style: tt.labelMedium,
                          ),
                          Text(
                            '关注者 ${user['followersCount'] ?? 0}',
                            style: tt.labelMedium,
                          ),
                          Text(
                            '帖子 ${user['statusesCount'] ?? 0}',
                            style: tt.labelMedium,
                          ),
                        ],
                      ),
                    ],
                  ),
                ),
              SingleChildScrollView(
                scrollDirection: Axis.horizontal,
                padding: const EdgeInsets.symmetric(horizontal: 12),
                child: Row(
                  children: [
                    for (final tab in XUserPresenter.profileTabs)
                      Padding(
                        padding: const EdgeInsets.only(right: 6),
                        child: ChoiceChip(
                          label: Text(tab.$2),
                          selected: _presenter.activeTab == tab.$1,
                          onSelected: (_) => _presenter.selectTab(tab.$1),
                        ),
                      ),
                  ],
                ),
              ),
              const SizedBox(height: 8),
              Expanded(
                child: timeline == null
                    ? const Center(child: Text('暂无内容'))
                    : ListenableBuilder(
                        listenable: timeline,
                        builder: (context, _) {
                          if (timeline.loading && timeline.items.isEmpty) {
                            return const Center(
                              child: CircularProgressIndicator(),
                            );
                          }
                          if (timeline.items.isEmpty) {
                            return const Center(child: Text('该栏目暂无帖子'));
                          }
                          return ListView.builder(
                            padding: const EdgeInsets.all(12),
                            itemCount:
                                timeline.items.length + (timeline.hasMore ? 1 : 0),
                            itemBuilder: (context, index) {
                              if (index >= timeline.items.length) {
                                return Center(
                                  child: TextButton(
                                    onPressed: timeline.loading
                                        ? null
                                        : timeline.loadMore,
                                    child: const Text('加载更多'),
                                  ),
                                );
                              }
                              final post = timeline.items[index];
                              return Card(
                                margin: const EdgeInsets.only(bottom: 8),
                                child: ListTile(
                                  title: Text(
                                    post['authorName']?.toString() ?? name,
                                  ),
                                  subtitle: Text(post['text']?.toString() ?? ''),
                                  onTap: () => widget.onOpenPost?.call(post),
                                ),
                              );
                            },
                          );
                        },
                      ),
              ),
            ],
          ),
        );
      },
    );
  }
}
