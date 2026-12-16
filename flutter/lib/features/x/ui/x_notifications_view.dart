import 'package:flutter/material.dart';

import '../../../core/ptilo_x_client.dart';
import '../presenter/x_notification_presenter.dart';

/// Pure Venire MD3E view bound 1:1 to `XNotificationPresenter` (mirrors Flare's NotificationPage).
class XNotificationsView extends StatelessWidget {
  const XNotificationsView({
    super.key,
    required this.presenter,
    this.onOpenPost,
    this.onOpenUser,
  });

  final XNotificationPresenter presenter;
  final void Function(PtiloXPayload post)? onOpenPost;
  final void Function(String userId, String? handle)? onOpenUser;

  @override
  Widget build(BuildContext context) {
    final cs = Theme.of(context).colorScheme;
    final tt = Theme.of(context).textTheme;
    return ListenableBuilder(
      listenable: presenter,
      builder: (context, _) {
        return Column(
          children: [
            Padding(
              padding: const EdgeInsets.fromLTRB(16, 12, 16, 8),
              child: Row(
                children: [
                  SegmentedButton<bool>(
                    segments: const [
                      ButtonSegment(value: false, label: Text('全部通知')),
                      ButtonSegment(value: true, label: Text('提及')),
                    ],
                    selected: {presenter.mentionsOnly},
                    onSelectionChanged: (sel) =>
                        presenter.setMentionsOnly(sel.first),
                  ),
                  const Spacer(),
                  IconButton(
                    tooltip: '刷新通知',
                    onPressed: presenter.loading ? null : presenter.refresh,
                    icon: const Icon(Icons.refresh_rounded),
                  ),
                ],
              ),
            ),
            if (presenter.loading) const LinearProgressIndicator(),
            if (presenter.errorCode != null)
              Padding(
                padding: const EdgeInsets.all(12),
                child: Text(
                  '通知加载失败：${presenter.errorCode}',
                  style: tt.bodyMedium?.copyWith(color: cs.error),
                ),
              ),
            Expanded(
              child: presenter.items.isEmpty && !presenter.loading
                  ? const Center(child: Text('暂无通知'))
                  : ListView.builder(
                      padding: const EdgeInsets.all(12),
                      itemCount:
                          presenter.items.length + (presenter.hasMore ? 1 : 0),
                      itemBuilder: (context, index) {
                        if (index >= presenter.items.length) {
                          return Center(
                            child: TextButton(
                              onPressed: presenter.loading
                                  ? null
                                  : presenter.loadMore,
                              child: const Text('加载更多'),
                            ),
                          );
                        }
                        final item = presenter.items[index];
                        final kind = item['kind']?.toString() ?? '';
                        final msg = item['message']?.toString() ?? '';
                        final targetPost = item['targetPost'];
                        final users = (item['users'] as List? ?? const [])
                            .whereType<Map>()
                            .map((m) => Map<String, Object?>.from(m))
                            .toList(growable: false);

                        return Card(
                          margin: const EdgeInsets.only(bottom: 8),
                          child: ListTile(
                            leading: Icon(_iconForKind(kind)),
                            title: Text(msg.isNotEmpty ? msg : kind),
                            subtitle: targetPost is Map
                                ? Text(
                                    targetPost['text']?.toString() ?? '',
                                    maxLines: 2,
                                    overflow: TextOverflow.ellipsis,
                                  )
                                : null,
                            onTap: () {
                              if (targetPost is Map) {
                                onOpenPost?.call(
                                  Map<String, Object?>.from(targetPost),
                                );
                              } else if (users.isNotEmpty) {
                                final u = users.first;
                                final uid = u['id']?.toString() ?? '';
                                if (uid.isNotEmpty) {
                                  onOpenUser?.call(
                                    uid,
                                    u['handle']?.toString(),
                                  );
                                }
                              }
                            },
                          ),
                        );
                      },
                    ),
            ),
          ],
        );
      },
    );
  }

  IconData _iconForKind(String kind) {
    final lower = kind.toLowerCase();
    if (lower.contains('heart') || lower.contains('like')) {
      return Icons.favorite_rounded;
    }
    if (lower.contains('retweet') || lower.contains('repost')) {
      return Icons.repeat_rounded;
    }
    if (lower.contains('person') || lower.contains('follow')) {
      return Icons.person_add_rounded;
    }
    if (lower.contains('mention') || lower.contains('reply')) {
      return Icons.alternate_email_rounded;
    }
    return Icons.notifications_outlined;
  }
}
