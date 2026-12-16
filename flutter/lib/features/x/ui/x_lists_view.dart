import 'package:flutter/material.dart';

import '../../../core/ptilo_x_client.dart';
import '../presenter/x_list_presenter.dart';

/// Pure Venire MD3E view bound 1:1 to `XListPresenter` (mirrors Flare's ListPage).
class XListsView extends StatelessWidget {
  const XListsView({
    super.key,
    required this.presenter,
    this.onOpenPost,
    this.onOpenUser,
  });

  final XListPresenter presenter;
  final void Function(PtiloXPayload post)? onOpenPost;
  final void Function(String userId, String? handle)? onOpenUser;

  @override
  Widget build(BuildContext context) {
    return ListenableBuilder(
      listenable: presenter,
      builder: (context, _) {
        final active = presenter.activeList;
        if (active != null) {
          return _buildActiveListDetail(context, active);
        }
        return _buildListDirectory(context);
      },
    );
  }

  Widget _buildListDirectory(BuildContext context) {
    final cs = Theme.of(context).colorScheme;
    final tt = Theme.of(context).textTheme;
    return Column(
      children: [
        Padding(
          padding: const EdgeInsets.fromLTRB(16, 12, 16, 8),
          child: Row(
            children: [
              Text('我的列表', style: tt.titleMedium),
              const Spacer(),
              FilledButton.tonalIcon(
                onPressed: () => _showCreateOrEditDialog(context),
                icon: const Icon(Icons.add_rounded, size: 18),
                label: const Text('新建列表'),
              ),
              const SizedBox(width: 8),
              IconButton(
                tooltip: '刷新列表',
                onPressed: presenter.loading ? null : () => presenter.refresh(),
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
              '列表加载失败：${presenter.errorCode}',
              style: tt.bodyMedium?.copyWith(color: cs.error),
            ),
          ),
        Expanded(
          child: presenter.lists.isEmpty && !presenter.loading
              ? const Center(child: Text('暂无列表'))
              : ListView.builder(
                  padding: const EdgeInsets.all(12),
                  itemCount: presenter.lists.length,
                  itemBuilder: (context, index) {
                    final item = presenter.lists[index];
                    final id = item['id']?.toString() ?? '';
                    final name = item['name']?.toString() ?? id;
                    final desc = item['description']?.toString() ?? '';
                    final isPrivate = item['isPrivate'] == true;
                    final members = item['memberCount'] ?? 0;
                    return Card(
                      margin: const EdgeInsets.only(bottom: 8),
                      child: ListTile(
                        leading: Icon(
                          isPrivate
                              ? Icons.lock_outline_rounded
                              : Icons.list_alt_rounded,
                        ),
                        title: Text(name),
                        subtitle: Text(
                          desc.isNotEmpty
                              ? '$desc · $members 成员'
                              : '$members 成员',
                          maxLines: 2,
                          overflow: TextOverflow.ellipsis,
                        ),
                        trailing: PopupMenuButton<String>(
                          onSelected: (act) {
                            if (act == 'edit') {
                              _showCreateOrEditDialog(context, existing: item);
                            } else if (act == 'delete') {
                              presenter.deleteList(id);
                            }
                          },
                          itemBuilder: (_) => const [
                            PopupMenuItem(value: 'edit', child: Text('编辑')),
                            PopupMenuItem(value: 'delete', child: Text('删除')),
                          ],
                        ),
                        onTap: () => presenter.openList(item),
                      ),
                    );
                  },
                ),
        ),
      ],
    );
  }

  Widget _buildActiveListDetail(BuildContext context, PtiloXPayload list) {
    final id = list['id']?.toString() ?? '';
    final name = list['name']?.toString() ?? '列表';
    final timeline = presenter.activeTimeline;

    return Column(
      children: [
        Padding(
          padding: const EdgeInsets.fromLTRB(8, 8, 12, 4),
          child: Row(
            children: [
              IconButton(
                tooltip: '返回列表',
                onPressed: presenter.closeActiveList,
                icon: const Icon(Icons.arrow_back_rounded),
              ),
              Expanded(
                child: Text(
                  name,
                  style: Theme.of(context).textTheme.titleMedium,
                  overflow: TextOverflow.ellipsis,
                ),
              ),
              TextButton.icon(
                onPressed: () {
                  presenter.loadMembers(id);
                  _showMembersDialog(context, id);
                },
                icon: const Icon(Icons.group_outlined, size: 18),
                label: const Text('成员'),
              ),
            ],
          ),
        ),
        Expanded(
          child: timeline == null
              ? const SizedBox.shrink()
              : ListenableBuilder(
                  listenable: timeline,
                  builder: (context, _) {
                    if (timeline.loading && timeline.items.isEmpty) {
                      return const Center(child: CircularProgressIndicator());
                    }
                    if (timeline.items.isEmpty) {
                      return const Center(child: Text('该列表暂无帖子'));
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
                        final author = post['authorName']?.toString() ??
                            post['authorHandle']?.toString() ??
                            '';
                        return Card(
                          margin: const EdgeInsets.only(bottom: 8),
                          child: ListTile(
                            title: Text(author),
                            subtitle: Text(post['text']?.toString() ?? ''),
                            onTap: () => onOpenPost?.call(post),
                          ),
                        );
                      },
                    );
                  },
                ),
        ),
      ],
    );
  }

  Future<void> _showCreateOrEditDialog(
    BuildContext context, {
    PtiloXPayload? existing,
  }) async {
    final nameCtrl = TextEditingController(
      text: existing?['name']?.toString() ?? '',
    );
    final descCtrl = TextEditingController(
      text: existing?['description']?.toString() ?? '',
    );
    var isPrivate = existing?['isPrivate'] == true;

    final saved = await showDialog<bool>(
      context: context,
      builder: (ctx) => StatefulBuilder(
        builder: (ctx, setDlg) => AlertDialog(
          title: Text(existing == null ? '新建列表' : '编辑列表'),
          content: Column(
            mainAxisSize: MainAxisSize.min,
            children: [
              TextField(
                controller: nameCtrl,
                decoration: const InputDecoration(labelText: '列表名称'),
              ),
              const SizedBox(height: 8),
              TextField(
                controller: descCtrl,
                decoration: const InputDecoration(labelText: '简介（可选）'),
              ),
              CheckboxListTile(
                contentPadding: EdgeInsets.zero,
                value: isPrivate,
                onChanged: (v) => setDlg(() => isPrivate = v == true),
                title: const Text('设为私密列表'),
              ),
            ],
          ),
          actions: [
            TextButton(
              onPressed: () => Navigator.pop(ctx, false),
              child: const Text('取消'),
            ),
            FilledButton(
              onPressed: () => Navigator.pop(ctx, true),
              child: const Text('保存'),
            ),
          ],
        ),
      ),
    );
    if (saved == true && nameCtrl.text.trim().isNotEmpty) {
      if (existing == null) {
        await presenter.createList(
          name: nameCtrl.text.trim(),
          description: descCtrl.text.trim(),
          isPrivate: isPrivate,
        );
      } else {
        await presenter.updateList(
          listId: existing['id']?.toString() ?? '',
          name: nameCtrl.text.trim(),
          description: descCtrl.text.trim(),
          isPrivate: isPrivate,
        );
      }
    }
    nameCtrl.dispose();
    descCtrl.dispose();
  }

  void _showMembersDialog(BuildContext context, String listId) {
    showDialog<void>(
      context: context,
      builder: (ctx) => AlertDialog(
        title: const Text('列表成员'),
        content: SizedBox(
          width: 360,
          height: 320,
          child: ListenableBuilder(
            listenable: presenter,
            builder: (ctx, _) {
              if (presenter.members.isEmpty) {
                return const Center(child: Text('暂无成员或正在加载...'));
              }
              return ListView.builder(
                itemCount: presenter.members.length,
                itemBuilder: (ctx, idx) {
                  final u = presenter.members[idx];
                  final uid = u['id']?.toString() ?? '';
                  return ListTile(
                    title: Text(u['name']?.toString() ?? ''),
                    subtitle: Text('@${u['handle'] ?? ''}'),
                    trailing: IconButton(
                      tooltip: '移除成员',
                      onPressed: () => presenter.removeMember(listId, uid),
                      icon: const Icon(Icons.remove_circle_outline_rounded),
                    ),
                    onTap: () {
                      Navigator.pop(ctx);
                      if (uid.isNotEmpty) {
                        onOpenUser?.call(uid, u['handle']?.toString());
                      }
                    },
                  );
                },
              );
            },
          ),
        ),
        actions: [
          TextButton(
            onPressed: () => Navigator.pop(ctx),
            child: const Text('关闭'),
          ),
        ],
      ),
    );
  }
}
