part of 'ptilo_telegram_page.dart';

class _Thread extends StatefulWidget {
  const _Thread({
    super.key,
    required this.chat,
    required this.client,
    required this.wide,
    required this.expired,
    required this.onSending,
    required this.drafts,
  });

  final _Chat chat;
  final PtiloCoreClient client;
  final bool wide;
  final VoidCallback expired;
  final ValueChanged<bool> onSending;
  final Map<int, String> drafts;

  @override
  State<_Thread> createState() => _ThreadState();
}

class _ThreadState extends State<_Thread> with _WorkOpener<_Thread> {
  final _search = TextEditingController();
  final _scroll = ScrollController();
  late final _draft = TextEditingController(
    text: widget.drafts[widget.chat.id],
  );
  final _items = <_Data>[];
  int? _next;
  int _request = 0;
  bool _busy = false;
  bool _sending = false;
  bool _searching = false;
  String? _error;
  String? _sendError;
  String _query = '';

  @override
  void initState() {
    super.initState();
    _load();
  }

  @override
  void dispose() {
    _draft.dispose();
    _scroll.dispose();
    _search.dispose();
    super.dispose();
  }

  Future<void> _load({bool older = false}) async {
    if (_sending || (older && (_busy || _next == null))) return;
    final request = ++_request;
    final id = widget.chat.id;
    setState(() {
      _busy = true;
      _error = null;
      if (!older) {
        _items.clear();
        _next = null;
        _query = _search.text.trim();
      }
    });
    if (!older && _scroll.hasClients) _scroll.jumpTo(0);
    try {
      final result = _query.isEmpty
          ? await widget.client.telegramHistory(id, beforeMessageId: _next)
          : await widget.client.telegramSearchMessages(_query, chatId: id);
      if (!mounted || request != _request) return;
      final seen = {for (final item in _items) item['id']};
      final page = (result['items'] as List).cast<_Data>();
      final next = result['nextBeforeMessageId'] as int?;
      _items.addAll(
        page.where((item) => item['chatId'] == id && seen.add(item['id'])),
      );
      _next = next == _next ? null : next;
    } catch (e) {
      if (!mounted || request != _request) return;
      _error = _code(e);
      if (_error == 'AUTHENTICATION_REQUIRED') widget.expired();
    } finally {
      if (mounted && request == _request) setState(() => _busy = false);
    }
  }

  Future<void> _send() async {
    final text = _draft.text;
    if (_sending || _busy || _searching || text.trim().isEmpty) return;
    final id = widget.chat.id;
    widget.onSending(true);
    setState(() {
      _sending = true;
      _sendError = null;
    });
    try {
      final message = await widget.client.telegramSendText(id, text);
      if (!mounted) return;
      if (message['chatId'] != id ||
          message['id'] is! int ||
          (message['id'] as int) <= 0 ||
          message['sentAtMs'] is! int) {
        _sendError = 'SEND_RESULT_UNKNOWN';
        return;
      }
      _draft.clear();
      widget.drafts.remove(id);
      _items.removeWhere((item) => item['id'] == message['id']);
      _items.insert(0, message);
      if (_scroll.hasClients) _scroll.jumpTo(0);
    } catch (e) {
      if (!mounted) return;
      _sendError = switch (_code(e)) {
        'AUTHENTICATION_REQUIRED' ||
        'RATE_LIMITED' ||
        'CHAT_UNAVAILABLE' => _code(e),
        'TELEGRAM_REJECTED' || 'INVALID_ARGUMENT' => 'SEND_FAILED',
        _ => 'SEND_RESULT_UNKNOWN',
      };
      if (_sendError == 'AUTHENTICATION_REQUIRED') widget.expired();
    } finally {
      if (mounted) {
        widget.onSending(false);
        setState(() => _sending = false);
      }
    }
  }

  Widget _message(_Data item) {
    final theme = Theme.of(context);
    final s = context.t.ptilo;
    final text = item['text'];
    final image = item['image'];
    final video = item['video'];
    void open() => openWork(item, widget.client, widget.expired, (tag) {
      if (_sending) return;
      _searching = true;
      _search.text = '#$tag';
      _load();
    });
    final gap = context.gap;
    return Padding(
      key: ValueKey(item['id']),
      padding: EdgeInsets.symmetric(vertical: gap / 2, horizontal: gap),
      child: VenireListTileSurface(
        child: Column(
          crossAxisAlignment: CrossAxisAlignment.start,
          spacing: gap / 2,
          children: [
            Row(
              children: [
                Expanded(
                  child: Wrap(
                    spacing: gap,
                    children: [
                      Text(
                        _author(context, item),
                        style: theme.textTheme.labelMedium?.copyWith(
                          color: theme.colorScheme.primary,
                        ),
                      ),
                      Text(
                        _timestamp(context, item),
                        style: theme.textTheme.labelMedium?.copyWith(
                          color: theme.colorScheme.onSurfaceVariant,
                        ),
                      ),
                      if (item['replyToId'] case final int reply)
                        Text(
                          s.reply(id: reply),
                          style: theme.textTheme.labelMedium,
                        ),
                    ],
                  ),
                ),
                IconButton(
                  key: ValueKey("telegram-details-${item['id']}"),
                  onPressed: open,
                  tooltip: s.details,
                  icon: const Icon(Icons.info_outline),
                ),
              ],
            ),
            if (video is _Data)
              _VideoPreview(
                key: ObjectKey(item),
                client: widget.client,
                item: item,
                video: video,
                open: open,
                expired: widget.expired,
              )
            else if (image is _Data)
              _MessageImage(
                key: ObjectKey(item),
                client: widget.client,
                chatId: widget.chat.id,
                messageId: item['id'] as int,
                image: image,
                expired: widget.expired,
                open: open,
              ),
            if (text is String && text.isNotEmpty)
              SelectableText(text, style: theme.textTheme.bodyLarge)
            else if (image is! _Data && video is! _Data)
              SelectableText(s.media, style: theme.textTheme.bodyLarge),
          ],
        ),
      ),
    );
  }

  Widget _history() {
    final s = context.t.ptilo;
    if (_items.isEmpty) {
      return _LoadState(
        busy: _busy,
        error: _error,
        retry: _load,
        empty: _query.isEmpty ? s.noMessages : s.noResults,
      );
    }
    return ListView.builder(
      controller: _scroll,
      reverse: true,
      itemCount: _items.length + (_next == null ? 0 : 1),
      itemBuilder: (context, index) {
        if (index < _items.length) return _message(_items[index]);
        if (_busy) return const LinearProgressIndicator();
        return Column(
          children: [
            if (_error != null) _ErrorLabel(_error!),
            TextButton(
              onPressed: _sending ? null : () => _load(older: true),
              child: Text(_error == null ? s.older : s.retry),
            ),
          ],
        );
      },
    );
  }

  @override
  Widget build(BuildContext context) {
    final s = context.t.ptilo;
    final gap = context.gap;
    return Column(
      children: [
        Row(
          children: [
            Expanded(
              child: Padding(
                padding: EdgeInsets.symmetric(horizontal: gap),
                child: Text(
                  widget.wide ? widget.chat.title : s.messages,
                  maxLines: 1,
                  overflow: TextOverflow.ellipsis,
                  style: Theme.of(context).textTheme.titleMedium,
                ),
              ),
            ),
            IconButton(
              tooltip: _searching
                  ? MaterialLocalizations.of(context).closeButtonTooltip
                  : s.findHere,
              icon: Icon(_searching ? Icons.close : Icons.search),
              onPressed: _sending
                  ? null
                  : () {
                      setState(() => _searching = !_searching);
                      if (!_searching) {
                        _search.clear();
                        _load();
                      }
                    },
            ),
            IconButton(
              key: const ValueKey('telegram-thread-refresh'),
              tooltip: s.refresh,
              icon: const Icon(Icons.refresh),
              onPressed: _sending ? null : _load,
            ),
          ],
        ),
        if (_searching)
          Padding(
            padding: EdgeInsets.all(gap),
            child: VenireSearchField(
              controller: _search,
              onSubmit: _load,
              hintText: s.findHere,
              submitLabel: s.search,
            ),
          ),
        Expanded(child: _history()),
        if (!_searching) ...[
          if (_sendError != null)
            Padding(
              padding: EdgeInsets.symmetric(horizontal: gap),
              child: _ErrorLabel(_sendError!),
            ),
          Padding(
            padding: EdgeInsets.all(gap),
            child: Row(
              spacing: gap,
              children: [
                Expanded(
                  child: TextField(
                    key: const ValueKey('telegram-compose'),
                    controller: _draft,
                    enabled: !_sending,
                    enableIMEPersonalizedLearning: false,
                    minLines: 1,
                    maxLines: 4,
                    decoration: venireInputDecoration(
                      context,
                      hintText: s.compose,
                    ),
                    onChanged: (text) => widget.drafts[widget.chat.id] = text,
                  ),
                ),
                ValueListenableBuilder(
                  valueListenable: _draft,
                  builder: (_, value, child) => IconButton.filled(
                    tooltip: s.send,
                    onPressed: _busy || _sending || value.text.trim().isEmpty
                        ? null
                        : _send,
                    icon: child!,
                  ),
                  child: const Icon(Icons.send_rounded),
                ),
              ],
            ),
          ),
          if (_sending) const LinearProgressIndicator(),
        ],
      ],
    );
  }
}
