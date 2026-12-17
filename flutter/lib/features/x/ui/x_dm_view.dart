import 'dart:math' as math;

import 'package:flutter/material.dart';

import '../presenter/x_dm_presenter.dart';

/// Pure Venire MD3E view bound 1:1 to `XDmPresenter` (mirrors Flare's DmPage).
class XDmView extends StatefulWidget {
  const XDmView({
    super.key,
    required this.presenter,
    this.myUserId,
  });

  final XDmPresenter presenter;
  final String? myUserId;

  @override
  State<XDmView> createState() => _XDmViewState();
}

class _XDmViewState extends State<XDmView> {
  final _inputCtrl = TextEditingController();

  @override
  void dispose() {
    _inputCtrl.dispose();
    super.dispose();
  }

  @override
  Widget build(BuildContext context) {
    return ListenableBuilder(
      listenable: widget.presenter,
      builder: (context, _) {
        return LayoutBuilder(
          builder: (context, constraints) {
            final wide = constraints.maxWidth >= 720;
            if (wide) {
              return Row(
                children: [
                  SizedBox(width: 300, child: _buildRoomList(context)),
                  const VerticalDivider(width: 1),
                  Expanded(
                    child: widget.presenter.activeRoom == null
                        ? const Center(child: Text('选择一个私信会话'))
                        : _buildConversation(context, showBack: false),
                  ),
                ],
              );
            }
            if (widget.presenter.activeRoom != null) {
              return _buildConversation(context, showBack: true);
            }
            return _buildRoomList(context);
          },
        );
      },
    );
  }

  Widget _buildRoomList(BuildContext context) {
    final p = widget.presenter;
    return Column(
      children: [
        Padding(
          padding: const EdgeInsets.fromLTRB(16, 12, 8, 8),
          child: Row(
            children: [
              Text('私信', style: Theme.of(context).textTheme.titleMedium),
              const Spacer(),
              IconButton(
                tooltip: '刷新会话',
                onPressed: p.loadingRooms ? null : () => p.refreshRooms(),
                icon: const Icon(Icons.refresh_rounded),
              ),
            ],
          ),
        ),
        if (p.loadingRooms) const LinearProgressIndicator(),
        Expanded(
          child: p.rooms.isEmpty && !p.loadingRooms
              ? const Center(child: Text('暂无私信会话'))
              : ListView.builder(
                  padding: EdgeInsets.only(
                    bottom: MediaQuery.paddingOf(context).bottom,
                  ),
                  itemCount: p.rooms.length + (p.hasMoreRooms ? 1 : 0),
                  itemBuilder: (context, index) {
                    if (index >= p.rooms.length) {
                      return Center(
                        child: TextButton(
                          onPressed: p.loadingRooms
                              ? null
                              : () => p.refreshRooms(append: true),
                          child: const Text('加载更多会话'),
                        ),
                      );
                    }
                    final room = p.rooms[index];
                    final id = room['id']?.toString() ?? '';
                    final title = room['title']?.toString() ?? id;
                    final unread = room['unread'] == true;
                    final lastMsg = room['lastMessage'];
                    final preview = lastMsg is Map
                        ? (lastMsg['text']?.toString() ?? '')
                        : '';
                    final selected = p.activeRoom?['id']?.toString() == id;

                    return ListTile(
                      selected: selected,
                      leading: CircleAvatar(
                        child: Icon(
                          room['isGroup'] == true
                              ? Icons.group_rounded
                              : Icons.person_outline_rounded,
                        ),
                      ),
                      title: Text(
                        title,
                        maxLines: 1,
                        overflow: TextOverflow.ellipsis,
                      ),
                      subtitle: preview.isNotEmpty
                          ? Text(
                              preview,
                              maxLines: 1,
                              overflow: TextOverflow.ellipsis,
                            )
                          : null,
                      trailing: unread
                          ? Badge(
                              backgroundColor:
                                  Theme.of(context).colorScheme.primary,
                            )
                          : null,
                      onTap: () => p.openRoom(room),
                    );
                  },
                ),
        ),
      ],
    );
  }

  Widget _buildConversation(BuildContext context, {required bool showBack}) {
    final p = widget.presenter;
    final room = p.activeRoom!;
    final title = room['title']?.toString() ?? '私信';
    final cs = Theme.of(context).colorScheme;

    return Column(
      children: [
        Padding(
          padding: const EdgeInsets.fromLTRB(8, 8, 8, 4),
          child: Row(
            children: [
              if (showBack)
                IconButton(
                  tooltip: '返回会话列表',
                  onPressed: p.closeRoom,
                  icon: const Icon(Icons.arrow_back_rounded),
                ),
              Expanded(
                child: Text(
                  title,
                  style: Theme.of(context).textTheme.titleMedium,
                  overflow: TextOverflow.ellipsis,
                ),
              ),
              IconButton(
                tooltip: '刷新消息',
                onPressed: p.loadingMessages ? null : () => p.loadMessages(),
                icon: const Icon(Icons.refresh_rounded),
              ),
              PopupMenuButton<String>(
                onSelected: (v) {
                  if (v == 'leave') p.leaveActiveRoom();
                },
                itemBuilder: (_) => const [
                  PopupMenuItem(value: 'leave', child: Text('删除 / 退出会话')),
                ],
              ),
            ],
          ),
        ),
        if (p.loadingMessages) const LinearProgressIndicator(),
        Expanded(
          child: ListView.builder(
            reverse: true,
            padding: const EdgeInsets.all(12),
            itemCount: p.messages.length + (p.hasMoreMessages ? 1 : 0),
            itemBuilder: (context, index) {
              if (index >= p.messages.length) {
                return Center(
                  child: TextButton(
                    onPressed: p.loadingMessages
                        ? null
                        : () => p.loadMessages(append: true),
                    child: const Text('加载更早消息'),
                  ),
                );
              }
              final msg = p.messages[index];
              final isMe = widget.myUserId != null &&
                  msg['senderId']?.toString() == widget.myUserId;
              return Align(
                alignment: isMe ? Alignment.centerRight : Alignment.centerLeft,
                child: Container(
                  constraints: const BoxConstraints(maxWidth: 420),
                  margin: const EdgeInsets.only(bottom: 8),
                  padding: const EdgeInsets.symmetric(
                    horizontal: 12,
                    vertical: 8,
                  ),
                  decoration: BoxDecoration(
                    color: isMe
                        ? cs.primaryContainer
                        : cs.surfaceContainerHighest,
                    borderRadius: BorderRadius.circular(14),
                  ),
                  child: Row(
                    mainAxisSize: MainAxisSize.min,
                    crossAxisAlignment: CrossAxisAlignment.end,
                    children: [
                      Flexible(
                        child: SelectableText(msg['text']?.toString() ?? ''),
                      ),
                      if (isMe)
                        IconButton(
                          visualDensity: VisualDensity.compact,
                          iconSize: 16,
                          tooltip: '删除消息',
                          onPressed: () {
                            final mid = msg['id']?.toString() ?? '';
                            if (mid.isNotEmpty) p.deleteMessage(mid);
                          },
                          icon: const Icon(Icons.delete_outline_rounded),
                        ),
                    ],
                  ),
                ),
              );
            },
          ),
        ),
        AnimatedPadding(
          duration: const Duration(milliseconds: 180),
          curve: Curves.easeOutCubic,
          padding: EdgeInsets.fromLTRB(
            12,
            12,
            12,
            12 +
                math.max(
                  MediaQuery.paddingOf(context).bottom,
                  MediaQuery.viewInsetsOf(context).bottom,
                ),
          ),
          child: Row(
            children: [
              Expanded(
                child: TextField(
                  controller: _inputCtrl,
                  onSubmitted: (_) => _send(),
                  decoration: const InputDecoration(
                    hintText: '输入私信内容...',
                    border: OutlineInputBorder(),
                    isDense: true,
                  ),
                ),
              ),
              const SizedBox(width: 8),
              FilledButton(
                onPressed: p.sending ? null : _send,
                child: const Text('发送'),
              ),
            ],
          ),
        ),
      ],
    );
  }

  Future<void> _send() async {
    final text = _inputCtrl.text.trim();
    if (text.isEmpty) return;
    _inputCtrl.clear();
    await widget.presenter.sendMessage(text);
  }
}
