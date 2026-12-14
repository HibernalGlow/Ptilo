part of 'ptilo_telegram_page.dart';

typedef _Chat = ({int id, String title});

class _Chats extends StatefulWidget {
  const _Chats({
    required this.client,
    required this.logout,
    required this.expired,
    required this.siteTitle,
    required this.sidebar,
  });
  final PtiloCoreClient client;
  final VoidCallback logout;
  final VoidCallback expired;
  final Widget? siteTitle;
  final TelegramSidebarBuilder? sidebar;

  @override
  State<_Chats> createState() => _ChatsState();
}

class _ChatsState extends State<_Chats> with _WorkOpener<_Chats> {
  final _search = TextEditingController();
  final _scroll = ScrollController();
  final _drafts = <int, String>{};
  final _savedIds = <int>{};
  final _titles = <int, String>{};
  List<_Data> _items = [];
  _Chat? _chat;
  bool _messages = false;
  bool _busy = false;
  bool _sending = false;
  int _request = 0;
  String? _error;
  String _query = '';

  @override
  void initState() {
    super.initState();
    _load();
  }

  @override
  void dispose() {
    _search.dispose();
    _scroll.dispose();
    super.dispose();
  }

  Future<void> _load() async {
    final request = ++_request;
    final query = _search.text.trim();
    setState(() {
      _busy = !_messages || query.isNotEmpty;
      _query = query;
      _items = [];
      _error = null;
    });
    if (_scroll.hasClients) _scroll.jumpTo(0);
    if (!_busy) return;
    try {
      final client = widget.client;
      final result = _messages
          ? await client.telegramSearchMessages(query)
          : query.isEmpty
          ? await client.telegramChats()
          : await client.telegramSearchChats(query);
      if (!mounted || request != _request) return;
      final items = (result['items'] as List).cast<_Data>();
      for (final item in items) {
        if (!_messages && item['kind'] == 'saved') {
          _savedIds.add(item['id'] as int);
        }
        if (!_messages) _titles[item['id'] as int] = item['title'] as String;
      }
      _items = items;
    } catch (e) {
      if (!mounted || request != _request) return;
      _error = _code(e);
      if (_error == 'AUTHENTICATION_REQUIRED') widget.expired();
    } finally {
      if (mounted && request == _request) setState(() => _busy = false);
    }
  }

  void _selectMode(bool messages) {
    if (_sending) return;
    _messages = messages;
    _chat = null;
    _load();
  }

  Widget _list(BuildContext context) {
    final s = context.t.ptilo;
    final gap = context.gap;
    return Column(
      children: [
        Padding(
          padding: EdgeInsets.all(gap),
          child: Column(
            spacing: gap,
            crossAxisAlignment: CrossAxisAlignment.stretch,
            children: [
              if (widget.sidebar == null)
                SegmentedButton<bool>(
                  segments: [
                    ButtonSegment(value: false, label: Text(s.chats)),
                    ButtonSegment(value: true, label: Text(s.messages)),
                  ],
                  selected: {_messages},
                  onSelectionChanged: (selection) =>
                      _selectMode(selection.single),
                ),
              VenireSearchField(
                controller: _search,
                onSubmit: _load,
                submitLabel: s.search,
                hintText: _messages ? s.findMessages : s.findChats,
              ),
            ],
          ),
        ),
        Expanded(
          child: _items.isEmpty
              ? _LoadState(
                  busy: _busy,
                  error: _error,
                  retry: _load,
                  empty: _query.isNotEmpty
                      ? s.noResults
                      : _messages
                      ? s.findMessages
                      : s.noChats,
                )
              : ListView.builder(
                  controller: _scroll,
                  itemCount: _items.length,
                  itemBuilder: (context, index) {
                    final item = _items[index];
                    final id = item[_messages ? 'chatId' : 'id'] as int;
                    final name = _savedIds.contains(id) ? s.saved : _titles[id];
                    final title = name == null || name.isEmpty
                        ? s.chatId(id: id)
                        : name;
                    final (icon, kind) = switch (item['kind']) {
                      'saved' => (Icons.bookmark_outline, s.saved),
                      'user' => (Icons.person_outline, s.user),
                      'channel' => (Icons.campaign_outlined, s.channel),
                      _ => (Icons.groups_outlined, s.group),
                    };
                    final username = item['username'];
                    final body = item['text'];
                    return ListTile(
                      selected: _chat?.id == id,
                      selectedTileColor: Theme.of(context)
                          .colorScheme
                          .secondaryContainer,
                      leading: Icon(
                        _messages ? Icons.chat_bubble_outline : icon,
                      ),
                      title: Text(
                        title,
                        maxLines: 1,
                        overflow: TextOverflow.ellipsis,
                      ),
                      subtitle: Text(
                        _messages
                            ? body is String && body.isNotEmpty
                                  ? body
                                  : item['video'] is Map
                                  ? s.video
                                  : item['image'] is Map
                                  ? s.photo
                                  : s.media
                            : item['kind'] == 'saved'
                            ? (item['title'] as String)
                            : username is String && username.isNotEmpty
                            ? '$kind · @$username'
                            : kind,
                        maxLines: _messages ? 2 : 1,
                        overflow: TextOverflow.ellipsis,
                      ),
                      trailing: _messages
                          ? IconButton(
                              tooltip: s.details,
                              icon: const Icon(Icons.info_outline),
                              onPressed: () => openWork(
                                item,
                                widget.client,
                                widget.expired,
                                (tag) {
                                  _search.text = '#$tag';
                                  _load();
                                },
                              ),
                            )
                          : null,
                      onTap: _sending
                          ? null
                          : () {
                              FocusScope.of(context).unfocus();
                              setState(() => _chat = (id: id, title: title));
                            },
                    );
                  },
                ),
        ),
      ],
    );
  }

  @override
  Widget build(BuildContext context) {
    final s = context.t.ptilo;
    final chat = _chat;
    return _siteFrame(
      sidebar: widget.sidebar,
      messages: _messages,
      select: _selectMode,
      child: LayoutBuilder(
        builder: (context, constraints) {
          final wide = constraints.maxWidth >= 760;
          final detailOnly = !wide && chat != null;
          void closeChat() => setState(() => _chat = null);
          return PopScope(
            canPop: !detailOnly,
            onPopInvokedWithResult: (didPop, _) {
              if (!didPop && detailOnly && !_sending) closeChat();
            },
            child: Scaffold(
              appBar: AppBar(
                automaticallyImplyLeading: !detailOnly,
                leading: detailOnly
                    ? IconButton(
                        tooltip: MaterialLocalizations.of(context)
                            .backButtonTooltip,
                        icon: const BackButtonIcon(),
                        onPressed: _sending ? null : closeChat,
                      )
                    : null,
                title: detailOnly
                    ? Text(chat.title, overflow: TextOverflow.ellipsis)
                    : widget.siteTitle ?? Text(s.title),
                actions: [
                  if (!detailOnly)
                    IconButton(
                      tooltip: s.refresh,
                      onPressed: _load,
                      icon: const Icon(Icons.refresh),
                    ),
                  IconButton(
                    tooltip: s.logout,
                    onPressed: _sending ? null : widget.logout,
                    icon: const Icon(Icons.logout),
                  ),
                ],
              ),
              body: SafeArea(
                child: LayoutBuilder(
                  builder: (context, constraints) => Row(
                    children: [
                      Offstage(
                        offstage: detailOnly,
                        child: SizedBox(
                          width: wide
                              ? constraints.maxWidth * 0.4
                              : constraints.maxWidth,
                          child: ExcludeFocus(
                            excluding: detailOnly,
                            child: _list(context),
                          ),
                        ),
                      ),
                      if (wide) const VerticalDivider(width: 1),
                      if (wide || chat != null)
                        Expanded(
                          key: const ValueKey('telegram-thread-pane'),
                          child: chat == null
                              ? Center(child: Text(s.choose))
                              : _Thread(
                                  key: ValueKey(chat.id),
                                  chat: chat,
                                  wide: wide,
                                  client: widget.client,
                                  expired: widget.expired,
                                  onSending: (busy) =>
                                      setState(() => _sending = busy),
                                  drafts: _drafts,
                                ),
                        ),
                    ],
                  ),
                ),
              ),
            ),
          );
        },
      ),
    );
  }
}
