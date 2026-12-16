import 'package:flutter/material.dart';

import '../../../core/ptilo_x_client.dart';
import '../presenter/x_compose_presenter.dart';

/// Pure Venire MD3E sheet bound 1:1 to `XComposePresenter` (mirrors Flare's Compose).
class XComposeSheet extends StatefulWidget {
  const XComposeSheet({
    super.key,
    required this.client,
    this.replyToPost,
    this.quotePost,
  });

  final PtiloXClient client;
  final PtiloXPayload? replyToPost;
  final PtiloXPayload? quotePost;

  static Future<PtiloXPayload?> show(
    BuildContext context, {
    required PtiloXClient client,
    PtiloXPayload? replyToPost,
    PtiloXPayload? quotePost,
  }) {
    return showModalBottomSheet<PtiloXPayload>(
      context: context,
      isScrollControlled: true,
      useSafeArea: true,
      builder: (_) => XComposeSheet(
        client: client,
        replyToPost: replyToPost,
        quotePost: quotePost,
      ),
    );
  }

  @override
  State<XComposeSheet> createState() => _XComposeSheetState();
}

class _XComposeSheetState extends State<XComposeSheet> {
  late final XComposePresenter _presenter;
  final _textCtrl = TextEditingController();

  @override
  void initState() {
    super.initState();
    _presenter = XComposePresenter(
      client: widget.client,
      replyToPost: widget.replyToPost,
      quotePost: widget.quotePost,
    );
  }

  @override
  void dispose() {
    _textCtrl.dispose();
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
        final remaining = _presenter.remaining;
        return Padding(
          padding: EdgeInsets.fromLTRB(
            16,
            16,
            16,
            16 + MediaQuery.viewInsetsOf(context).bottom,
          ),
          child: SingleChildScrollView(
            child: Column(
              mainAxisSize: MainAxisSize.min,
              crossAxisAlignment: CrossAxisAlignment.stretch,
              children: [
                Row(
                  children: [
                    Text(
                      widget.replyToPost != null
                          ? '回复帖子'
                          : widget.quotePost != null
                              ? '引用帖子'
                              : '发布新帖',
                      style: tt.titleMedium,
                    ),
                    const Spacer(),
                    Text(
                      '$remaining',
                      style: tt.labelLarge?.copyWith(
                        color: remaining < 0 ? cs.error : cs.onSurfaceVariant,
                      ),
                    ),
                    const SizedBox(width: 12),
                    FilledButton(
                      key: const ValueKey('x_compose_submit_btn'),
                      onPressed: _presenter.canSubmit
                          ? () async {
                              final created = await _presenter.submit();
                              if (created != null && context.mounted) {
                                Navigator.pop(context, created);
                              }
                            }
                          : null,
                      child: _presenter.submitting
                          ? const SizedBox(
                              width: 16,
                              height: 16,
                              child: CircularProgressIndicator(strokeWidth: 2),
                            )
                          : const Text('发布'),
                    ),
                  ],
                ),
                if (widget.replyToPost != null) ...[
                  const SizedBox(height: 8),
                  Text(
                    '回复 @${widget.replyToPost!['authorHandle'] ?? ''}：${widget.replyToPost!['text'] ?? ''}',
                    maxLines: 2,
                    overflow: TextOverflow.ellipsis,
                    style: tt.bodySmall?.copyWith(color: cs.onSurfaceVariant),
                  ),
                ],
                const SizedBox(height: 12),
                TextField(
                  key: const ValueKey('x_compose_text_field'),
                  controller: _textCtrl,
                  minLines: 4,
                  maxLines: 8,
                  onChanged: _presenter.setText,
                  decoration: const InputDecoration(
                    hintText: '有什么新鲜事？',
                    border: OutlineInputBorder(),
                  ),
                ),
                const SizedBox(height: 12),
                Wrap(
                  spacing: 8,
                  runSpacing: 8,
                  crossAxisAlignment: WrapCrossAlignment.center,
                  children: [
                    FilterChip(
                      label: const Text('添加投票'),
                      selected: _presenter.pollEnabled,
                      onSelected: _presenter.togglePoll,
                    ),
                    DropdownButton<String>(
                      value: _presenter.conversationControl,
                      items: const [
                        DropdownMenuItem(value: 'all', child: Text('所有人可回复')),
                        DropdownMenuItem(
                          value: 'Community',
                          child: Text('仅关注的人可回复'),
                        ),
                        DropdownMenuItem(
                          value: 'ByInvitation',
                          child: Text('仅提及的人可回复'),
                        ),
                      ],
                      onChanged: (v) {
                        if (v != null) _presenter.setConversationControl(v);
                      },
                    ),
                  ],
                ),
                if (_presenter.pollEnabled) ...[
                  const SizedBox(height: 10),
                  for (var i = 0; i < _presenter.pollChoices.length; i++)
                    Padding(
                      padding: const EdgeInsets.only(bottom: 8),
                      child: Row(
                        children: [
                          Expanded(
                            child: TextField(
                              onChanged: (v) => _presenter.setPollChoice(i, v),
                              decoration: InputDecoration(
                                labelText: '选项 ${i + 1}',
                                border: const OutlineInputBorder(),
                                isDense: true,
                              ),
                            ),
                          ),
                          if (_presenter.pollChoices.length > 2)
                            IconButton(
                              onPressed: () => _presenter.removePollChoice(i),
                              icon: const Icon(Icons.close_rounded),
                            ),
                        ],
                      ),
                    ),
                  if (_presenter.pollChoices.length < 4)
                    Align(
                      alignment: Alignment.centerLeft,
                      child: TextButton.icon(
                        onPressed: _presenter.addPollChoice,
                        icon: const Icon(Icons.add_rounded),
                        label: const Text('添加选项'),
                      ),
                    ),
                ],
                if (_presenter.errorCode != null) ...[
                  const SizedBox(height: 8),
                  Text(
                    '发送失败：${_presenter.errorCode}',
                    style: tt.bodySmall?.copyWith(color: cs.error),
                  ),
                ],
              ],
            ),
          ),
        );
      },
    );
  }
}
