part of 'ptilo_telegram_page.dart';

class _Thread extends StatefulWidget {
  const _Thread({
    super.key,
    required this.chat,
    this.availableChats = const <TelegramChatItem>[],
    required this.client,
    this.workspaceController,
    required this.wide,
    required this.expired,
    required this.onSending,
    required this.onOpenWork,
    this.onOpenLink,
    this.onOpenProfile,
    this.onSaveSearchAsBubble,
    this.onHandoffWorks,
    this.initialSearchQuery,
    this.autoOpenSearchResultsInBubble = false,
    this.initialViewMode = TelegramConversationViewMode.chat,
    this.linkAppearance = const TelegramLinkAppearance(),
    this.initialJumpMessageId,
    required this.drafts,
    this.settingsStore,
    this.topBarBubble,
    this.onSync,
    this.onOpenSettings,
    this.onOpenLayoutPopover,
    this.desktopMoreMenu,
    this.onBack,
  });

  final TelegramChatItem chat;
  final List<TelegramChatItem> availableChats;
  final PtiloCoreClient client;
  final PtiloWorkspaceController? workspaceController;
  final PtiloSettingsStore? settingsStore;
  final Widget? topBarBubble;
  final VoidCallback? onSync;
  final VoidCallback? onOpenSettings;
  final void Function([Rect? Function()? anchorOf])? onOpenLayoutPopover;
  final Widget? desktopMoreMenu;
  final bool wide;
  final VoidCallback expired;
  final VoidCallback? onBack;
  final ValueChanged<bool> onSending;
  final void Function(_Data item, ValueChanged<String> searchTag) onOpenWork;
  final ValueChanged<String>? onOpenLink;
  final VoidCallback? onOpenProfile;
  final TelegramSaveSearchAsBubble? onSaveSearchAsBubble;
  final ValueChanged<PtiloReaderWorks>? onHandoffWorks;
  final String? initialSearchQuery;
  final bool autoOpenSearchResultsInBubble;
  final TelegramConversationViewMode initialViewMode;
  final TelegramLinkAppearance linkAppearance;
  final int? initialJumpMessageId;
  final Map<int, String> drafts;

  @override
  State<_Thread> createState() => _ThreadState();
}

class _ThreadState extends State<_Thread> {
  final _search = TextEditingController();
  final _scroll = ScrollController();
  late final _draft = TextEditingController(
    text: widget.drafts[widget.chat.id],
  );
  final _items = <TelegramMessageItem>[];
  late TelegramConversationViewMode _viewMode = widget.initialViewMode;
  int? _next;
  int? _highlightedMessageId;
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
    final initialQuery = widget.initialSearchQuery?.trim() ?? '';
    if (initialQuery.isNotEmpty) {
      _searching = true;
      _search.text = initialQuery;
      _load();
    } else if (widget.initialJumpMessageId != null) {
      _jumpToMessage(widget.initialJumpMessageId!);
    } else {
      _load();
    }
  }

  @override
  void didUpdateWidget(covariant _Thread oldWidget) {
    super.didUpdateWidget(oldWidget);
    final jumpId = widget.initialJumpMessageId;
    if (jumpId != null && jumpId != oldWidget.initialJumpMessageId) {
      _jumpToMessage(jumpId);
    }
  }

  Future<void> _jumpToMessage(int messageId) async {
    if (_items.any((m) => m.id == messageId)) {
      setState(() => _highlightedMessageId = messageId);
      return;
    }
    final request = ++_request;
    final id = widget.chat.id;
    setState(() {
      _busy = true;
      _error = null;
      _highlightedMessageId = messageId;
      _items.clear();
      _next = null;
    });
    try {
      final result = await widget.client.telegramHistory(
        id,
        aroundMessageId: messageId,
      );
      if (!mounted || request != _request) return;
      final page = (result['items'] as List).cast<_Data>();
      final next = result['nextBeforeMessageId'] as int?;
      final seen = <int>{};
      for (final raw in page) {
        if (raw['chatId'] == id && seen.add(raw['id'] as int)) {
          _items.add(_toTelegramMessage(raw));
        }
      }
      _next = next;
    } catch (e) {
      if (!mounted || request != _request) return;
      _error = _code(e);
      if (_error == 'AUTHENTICATION_REQUIRED') widget.expired();
    } finally {
      if (mounted && request == _request) setState(() => _busy = false);
    }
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
    final nextQuery = older ? _query : _search.text.trim();
    final isInitialUnfiltered = !older && nextQuery.isEmpty && _items.isEmpty;
    setState(() {
      _busy = true;
      _error = null;
      if (!older) {
        if (nextQuery != _query || nextQuery.isNotEmpty) {
          _items.clear();
        }
        _next = null;
        _query = nextQuery;
      }
    });
    if (!older && _scroll.hasClients) _scroll.jumpTo(0);
    var hydratedFromCache = false;
    if (isInitialUnfiltered) {
      try {
        final cached = await widget.client.socialCacheTelegramHistory(id);
        if (!mounted || request != _request) return;
        final cachedPage = (cached['items'] as List? ?? const [])
            .whereType<Map>()
            .map((e) => Map<String, Object?>.from(e))
            .toList(growable: false);
        if (cachedPage.isNotEmpty) {
          final seen = <int>{};
          final parsed = <TelegramMessageItem>[];
          for (final raw in cachedPage) {
            if (raw['chatId'] == id &&
                raw['id'] is int &&
                seen.add(raw['id'] as int)) {
              parsed.add(_toTelegramMessage(raw));
            }
          }
          if (parsed.isNotEmpty) {
            hydratedFromCache = true;
            setState(() {
              _items
                ..clear()
                ..addAll(parsed);
              _next = cached['nextBeforeMessageId'] as int?;
            });
          }
        }
      } catch (_) {
        // Local cache is best-effort; proceed directly to live fetch.
      }
    }
    try {
      final result = _query.isEmpty
          ? await widget.client.telegramHistory(
              id,
              beforeMessageId: older ? _next : null,
            )
          : await widget.client.telegramSearchMessages(_query, chatId: id);
      if (!mounted || request != _request) return;
      final page = (result['items'] as List).cast<_Data>();
      final next = result['nextBeforeMessageId'] as int?;
      if (!older) {
        final seen = <int>{};
        final refreshed = <TelegramMessageItem>[];
        for (final raw in page) {
          if (raw['chatId'] == id && seen.add(raw['id'] as int)) {
            refreshed.add(_toTelegramMessage(raw));
          }
        }
        _items
          ..clear()
          ..addAll(refreshed);
      } else {
        final seen = {for (final item in _items) item.id};
        for (final raw in page) {
          if (raw['chatId'] == id && seen.add(raw['id'] as int)) {
            _items.add(_toTelegramMessage(raw));
          }
        }
      }
      if (!older &&
          _query.isNotEmpty &&
          page.any((raw) => raw['chatId'] == id && raw['id'] is int) &&
          widget.autoOpenSearchResultsInBubble) {
        widget.onSaveSearchAsBubble?.call(_query, widget.chat);
      }
      _next = older && next == _next ? null : next;
      if (!older && _query.isEmpty && widget.chat.unreadCount > 0) {
        unawaited(
          widget.client
              .telegramMarkChatRead(id)
              .catchError((_) => <String, Object?>{}),
        );
      }
    } catch (e) {
      if (!mounted || request != _request) return;
      final code = _code(e);
      if (code == 'AUTHENTICATION_REQUIRED') {
        _error = code;
        widget.expired();
      } else if (!hydratedFromCache && _items.isEmpty) {
        _error = code;
      }
    } finally {
      if (mounted && request == _request) setState(() => _busy = false);
    }
  }

  Future<void> _send({int? replyToId}) async {
    final text = _draft.text;
    if (_sending || _busy || _searching || text.trim().isEmpty) return;
    final id = widget.chat.id;
    widget.onSending(true);
    setState(() {
      _sending = true;
      _sendError = null;
    });
    try {
      final message = await widget.client.telegramSendText(
        id,
        text,
        replyToId: replyToId,
      );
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
      final parsed = _toTelegramMessage(message);
      _items.removeWhere((item) => item.id == parsed.id);
      _items.insert(0, parsed);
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

  Future<void> _editMessage(TelegramMessageItem item, String newText) async {
    try {
      await widget.client.telegramEditMessage(widget.chat.id, item.id, newText);
      if (!mounted) return;
      final idx = _items.indexWhere((m) => m.id == item.id);
      if (idx >= 0) {
        final cur = _items[idx];
        setState(() {
          _items[idx] = TelegramMessageItem(
            id: cur.id,
            chatId: cur.chatId,
            sentAtMs: cur.sentAtMs,
            senderId: cur.senderId,
            senderName: cur.senderName,
            senderRole: cur.senderRole,
            outgoing: cur.outgoing,
            text: newText,
            replyToId: cur.replyToId,
            replyToSenderName: cur.replyToSenderName,
            replyToPreview: cur.replyToPreview,
            forwardedFromName: cur.forwardedFromName,
            views: cur.views,
            image: cur.image,
            video: cur.video,
            document: cur.document,
            linkPreview: cur.linkPreview,
            reactions: cur.reactions,
            edited: true,
            read: cur.read,
            pinned: cur.pinned,
            mentionsMe: cur.mentionsMe,
            tags: cur.tags,
            raw: {...cur.raw, 'text': newText, 'edited': true},
          );
        });
      }
    } catch (e) {
      if (!mounted) return;
      setState(() => _sendError = _code(e));
    }
  }

  Future<void> _deleteMessage(TelegramMessageItem item) async {
    try {
      await widget.client.telegramDeleteMessage(widget.chat.id, item.id);
      if (!mounted) return;
      setState(() => _items.removeWhere((m) => m.id == item.id));
    } catch (e) {
      if (!mounted) return;
      setState(() => _sendError = _code(e));
    }
  }

  void _reactMessage(TelegramMessageItem item, String emoji) {
    final alreadyChosen = item.reactions.any(
      (r) => r.emoji == emoji && r.chosen,
    );
    unawaited(
      widget.client
          .telegramReactMessage(
            widget.chat.id,
            item.id,
            emoji: alreadyChosen ? null : emoji,
          )
          .catchError((_) => <String, Object?>{}),
    );
  }

  Future<void> _forwardMessage(
    TelegramMessageItem item,
    TelegramChatItem targetChat,
  ) async {
    try {
      await widget.client.telegramForwardMessage(
        widget.chat.id,
        targetChat.id,
        item.id,
      );
    } catch (e) {
      if (!mounted) return;
      setState(() => _sendError = _code(e));
    }
  }

  void _toggleSearch() {
    setState(() => _searching = !_searching);
    if (!_searching) {
      _search.clear();
      _load();
    }
  }

  Widget? _buildSingleMedia(
    BuildContext context,
    TelegramMessageItem item,
    VoidCallback open,
  ) {
    final raw = item.raw;
    final video = raw['video'];
    final image = raw['image'];
    if (video is _Data) {
      return _VideoPreview(
        key: ObjectKey(raw),
        client: widget.client,
        item: raw,
        video: video,
        open: open,
        expired: widget.expired,
      );
    }
    if (image is _Data) {
      return _MessageImage(
        key: ObjectKey(raw),
        client: widget.client,
        chatId: item.chatId,
        messageId: item.id,
        image: image,
        expired: widget.expired,
        open: open,
      );
    }
    return null;
  }

  Widget _wrapGroupBadge(Widget child, int count) {
    return Stack(
      children: [
        child,
        Positioned(
          top: 8,
          right: 8,
          child: IgnorePointer(
            child: Container(
              key: const ValueKey('telegram-media-group-badge'),
              padding: const EdgeInsets.symmetric(horizontal: 7, vertical: 3),
              decoration: BoxDecoration(
                color: Colors.black.withValues(alpha: 0.68),
                borderRadius: BorderRadius.circular(999),
              ),
              child: Text(
                '${count}P',
                style: const TextStyle(
                  color: Colors.white,
                  fontSize: 11,
                  fontWeight: FontWeight.w700,
                ),
              ),
            ),
          ),
        ),
      ],
    );
  }

  Widget? _buildMedia(
    BuildContext context,
    TelegramMessageItem item,
    VoidCallback open,
  ) {
    if (!item.isMediaGroup) {
      return _buildSingleMedia(context, item, open);
    }
    final members = item.effectiveMediaItems;
    final visible = members.take(4).toList(growable: false);
    final overflow = members.length - visible.length;

    Widget buildCell(TelegramMessageItem member, {int extraCount = 0}) {
      final preview = _buildSingleMedia(context, member, open);
      return ClipRRect(
        borderRadius: BorderRadius.circular(8),
        child: AspectRatio(
          aspectRatio: 1,
          child: Stack(
            fit: StackFit.expand,
            children: [
              if (preview != null) FittedBox(fit: BoxFit.cover, child: preview),
              if (extraCount > 0)
                ColoredBox(
                  color: Colors.black.withValues(alpha: 0.52),
                  child: Center(
                    child: Text(
                      '+$extraCount',
                      style: const TextStyle(
                        color: Colors.white,
                        fontSize: 20,
                        fontWeight: FontWeight.w800,
                      ),
                    ),
                  ),
                ),
            ],
          ),
        ),
      );
    }

    final Widget mosaic;
    if (visible.length == 2) {
      mosaic = Row(
        spacing: 4,
        children: [
          Expanded(child: buildCell(visible[0])),
          Expanded(child: buildCell(visible[1])),
        ],
      );
    } else if (visible.length == 3) {
      mosaic = Column(
        mainAxisSize: MainAxisSize.min,
        spacing: 4,
        children: [
          Row(
            spacing: 4,
            children: [
              Expanded(child: buildCell(visible[0])),
              Expanded(child: buildCell(visible[1])),
            ],
          ),
          buildCell(visible[2]),
        ],
      );
    } else {
      mosaic = Column(
        mainAxisSize: MainAxisSize.min,
        spacing: 4,
        children: [
          Row(
            spacing: 4,
            children: [
              Expanded(child: buildCell(visible[0])),
              Expanded(child: buildCell(visible[1])),
            ],
          ),
          Row(
            spacing: 4,
            children: [
              Expanded(child: buildCell(visible[2])),
              Expanded(child: buildCell(visible[3], extraCount: overflow)),
            ],
          ),
        ],
      );
    }
    return KeyedSubtree(
      key: ValueKey('telegram-media-group-${item.id}'),
      child: _wrapGroupBadge(mosaic, members.length),
    );
  }

  Widget _buildUnifiedTopBar(
    BuildContext context,
    TelegramUiStrings uiStrings,
  ) {
    final scheme = Theme.of(context).colorScheme;
    final textTheme = Theme.of(context).textTheme;
    final chat = widget.chat;
    final subtitle = chat.subtitle?.isNotEmpty == true
        ? chat.subtitle!
        : switch (chat.kind) {
            TelegramChatKind.saved => uiStrings.savedMessages,
            TelegramChatKind.user =>
              chat.username != null ? '@${chat.username}' : uiStrings.userKind,
            TelegramChatKind.group => uiStrings.groupKind,
            TelegramChatKind.channel => uiStrings.channelKind,
            TelegramChatKind.forum => uiStrings.forumKind,
          };

    final chatIdentityRow = Row(
      mainAxisSize: MainAxisSize.min,
      children: [
        VenireExpressiveAvatar(
          label: chat.title,
          kind: chat.kind.toAvatarKind(),
          size: 34,
          seed: chat.id,
          online: chat.online,
          image: chat.avatarBytes == null
              ? null
              : Image.memory(chat.avatarBytes!, fit: BoxFit.cover),
          icon: chat.kind == TelegramChatKind.saved
              ? Icons.bookmark_rounded
              : null,
        ),
        const SizedBox(width: 8),
        Flexible(
          child: Column(
            crossAxisAlignment: CrossAxisAlignment.start,
            mainAxisSize: MainAxisSize.min,
            children: [
              Text(
                chat.title,
                maxLines: 1,
                overflow: TextOverflow.ellipsis,
                style: textTheme.titleSmall?.copyWith(
                  fontWeight: FontWeight.w700,
                ),
              ),
              Text(
                subtitle,
                maxLines: 1,
                overflow: TextOverflow.ellipsis,
                style: textTheme.labelSmall?.copyWith(
                  color: scheme.onSurfaceVariant,
                ),
              ),
            ],
          ),
        ),
      ],
    );
    final chatIdentity = widget.onOpenProfile == null
        ? chatIdentityRow
        : InkWell(
            key: const ValueKey('telegram-thread-open-profile'),
            borderRadius: BorderRadius.circular(14),
            onTap: widget.onOpenProfile,
            child: Padding(
              padding: const EdgeInsets.symmetric(horizontal: 4, vertical: 2),
              child: chatIdentityRow,
            ),
          );

    final tabs = <PtiloHeaderTabOption<TelegramConversationViewMode>>[
      PtiloHeaderTabOption<TelegramConversationViewMode>(
        key: const ValueKey('telegram_mode_chat'),
        value: TelegramConversationViewMode.chat,
        label: uiStrings.chatMode,
        iconBuilder: (selected) =>
            GlyphIcon(AppGlyphs.comment, fill: selected ? 1.0 : 0.0, size: 16),
      ),
      PtiloHeaderTabOption<TelegramConversationViewMode>(
        key: const ValueKey('telegram_mode_waterfall'),
        value: TelegramConversationViewMode.waterfall,
        label: uiStrings.waterfallMode,
        iconBuilder: (selected) => GlyphIcon(
          AppGlyphs.dashboard,
          fill: selected ? 1.0 : 0.0,
          size: 16,
        ),
      ),
      PtiloHeaderTabOption<TelegramConversationViewMode>(
        key: const ValueKey('telegram_mode_feed'),
        value: TelegramConversationViewMode.feed,
        label: uiStrings.feedMode,
        iconBuilder: (selected) => GlyphIcon(
          AppGlyphs.viewAgenda,
          fill: selected ? 1.0 : 0.0,
          size: 16,
        ),
      ),
    ];

    final pageActions = <PtiloHeaderActionSpec>[
      if (_searching &&
          widget.onSaveSearchAsBubble != null &&
          (_query.isNotEmpty || _search.text.trim().isNotEmpty))
        PtiloHeaderActionSpec(
          id: 'save_search_bubble',
          key: const ValueKey('telegram_thread_save_search_bubble'),
          label: uiStrings.saveSearchAsBubble,
          tooltip: uiStrings.saveSearchAsBubble,
          icon: const GlyphIcon(AppGlyphs.bookmark, size: 18),
          onPressed: () {
            final q = _search.text.trim().isNotEmpty
                ? _search.text.trim()
                : _query;
            if (q.isNotEmpty) {
              widget.onSaveSearchAsBubble!(q, widget.chat);
            }
          },
        ),
      if (_searching &&
          widget.onHandoffWorks != null &&
          _items.any((item) => item.isMediaWork))
        PtiloHeaderActionSpec(
          id: 'handoff_search_results',
          key: const ValueKey('telegram_channel_search_handoff'),
          label: uiStrings.readerHandoffSearch,
          tooltip: uiStrings.readerHandoffSearch,
          icon: const GlyphIcon(AppGlyphs.book, size: 18),
          onPressed: () async {
            final works = await _buildTelegramReaderWorks(
              context,
              title: _query,
              initialItems: groupTelegramMediaMessages(_items)
                  .where((item) => item.isMediaWork)
                  .map((item) => item.raw),
              client: widget.client,
              workspaceController: widget.workspaceController,
              includeDiscussionMedia:
                  widget.settingsStore?.boolValue(
                    'telegram.reader.includeDiscussionMedia',
                    false,
                  ) ??
                  false,
            );
            if (context.mounted) widget.onHandoffWorks!(works);
          },
        ),
      if (widget.onOpenProfile != null)
        PtiloHeaderActionSpec(
          id: 'profile',
          key: const ValueKey('telegram-thread-profile-btn'),
          label: uiStrings.details,
          tooltip: uiStrings.details,
          icon: const GlyphIcon(AppGlyphs.account, size: 18),
          onPressed: widget.onOpenProfile,
        ),
      PtiloHeaderActionSpec(
        id: 'search',
        key: const ValueKey('telegram-thread-search'),
        label: uiStrings.findInChat,
        tooltip: _searching
            ? MaterialLocalizations.of(context).closeButtonTooltip
            : uiStrings.findInChat,
        selected: _searching,
        enabled: !_sending,
        icon: GlyphIcon(
          _searching ? AppGlyphs.close : AppGlyphs.search,
          size: 18,
        ),
        onPressed: _sending ? null : _toggleSearch,
      ),
      if (widget.onOpenLayoutPopover != null &&
          _viewMode != TelegramConversationViewMode.chat)
        PtiloHeaderActionSpec(
          id: 'layoutDensity',
          key: const ValueKey('telegram-layout-density'),
          label: uiStrings.layoutDensity,
          tooltip: uiStrings.layoutDensity,
          icon: const GlyphIcon(AppGlyphs.sliders, size: 18),
          onPressed: () => widget.onOpenLayoutPopover!(),
        ),
      PtiloHeaderActionSpec(
        id: 'refresh',
        key: const ValueKey('telegram-thread-refresh'),
        label: uiStrings.refresh,
        tooltip: uiStrings.refresh,
        enabled: !_sending,
        icon: const GlyphIcon(AppGlyphs.refresh, size: 18),
        onPressed: _sending ? null : _load,
      ),
    ];

    final showBrand =
        !widget.wide &&
        (widget.topBarBubble != null || widget.onOpenSettings != null);

    return Padding(
      padding: const EdgeInsets.fromLTRB(12, 8, 12, 8),
      child: PtiloTopBarPageHost<TelegramConversationViewMode>(
        pageId: PtiloTopBarPageIds.telegram,
        settingsStore: widget.settingsStore,
        brandTitle: chat.title,
        showBrandBar: showBrand,
        showBackButton: !widget.wide && widget.onBack != null,
        onBack: _sending ? null : widget.onBack,
        brandLeading: chatIdentity,
        desktopLeading: showBrand ? null : chatIdentity,
        desktopTrailing: widget.wide ? widget.desktopMoreMenu : null,
        topBarBubble: widget.topBarBubble,
        onSync: widget.onSync,
        onOpenSettings: widget.onOpenSettings,
        onRefresh: _sending ? null : _load,
        tabs: tabs,
        selectedTab: _viewMode,
        onTabChanged: (mode) => setState(() => _viewMode = mode),
        pageActionSpecs: pageActions,
        brandRowSpacing: 8,
      ),
    );
  }

  Widget _buildPtiloWaterfall(
    BuildContext context,
    List<TelegramMessageItem> mediaItems,
    void Function(TelegramMessageItem item) openWork,
    void Function(String tag) _,
  ) {
    final s = _ptiloTelegramStrings(context);
    final scheme = Theme.of(context).colorScheme;
    final textTheme = Theme.of(context).textTheme;
    return LayoutBuilder(
      builder: (context, constraints) {
        final spacing = resolvePtiloGridSpacing(context);
        final cols = resolvePtiloWaterfallColumns(
          context,
          width: constraints.maxWidth - 24,
          layoutMode: PtiloFeedLayoutMode.masonry,
        );
        return CustomScrollView(
          key: const ValueKey('telegram-waterfall-scroll'),
          slivers: [
            SliverPadding(
              padding: const EdgeInsets.all(12),
              sliver: PtiloSliverMasonryGrid<TelegramMessageItem>(
                items: mediaItems,
                columnCount: cols,
                mainAxisSpacing: spacing,
                crossAxisSpacing: spacing,
                itemBuilder: (context, item, _) {
                  final media = _buildMedia(
                    context,
                    item,
                    () => openWork(item),
                  );
                  final caption = item.text.trim();
                  final sender = item.senderName?.isNotEmpty == true
                      ? item.senderName!
                      : widget.chat.title;
                  return Material(
                    key: ValueKey('telegram-waterfall-card-${item.id}'),
                    color: scheme.surfaceContainerHigh,
                    shape: VenireShapeTokens.all(VenireShapeTokens.large),
                    clipBehavior: Clip.antiAlias,
                    child: InkWell(
                      onTap: () => openWork(item),
                      child: Column(
                        crossAxisAlignment: CrossAxisAlignment.stretch,
                        mainAxisSize: MainAxisSize.min,
                        children: [
                          ?media,
                          Padding(
                            padding: const EdgeInsets.fromLTRB(10, 8, 10, 10),
                            child: Column(
                              crossAxisAlignment: CrossAxisAlignment.start,
                              mainAxisSize: MainAxisSize.min,
                              children: [
                                if (caption.isNotEmpty)
                                  Text(
                                    caption.split('\n').first,
                                    maxLines: 2,
                                    overflow: TextOverflow.ellipsis,
                                    style: textTheme.labelLarge?.copyWith(
                                      fontWeight: FontWeight.w600,
                                    ),
                                  ),
                                const SizedBox(height: 4),
                                Row(
                                  children: [
                                    Expanded(
                                      child: Text(
                                        sender,
                                        maxLines: 1,
                                        overflow: TextOverflow.ellipsis,
                                        style: textTheme.labelSmall?.copyWith(
                                          color: scheme.onSurfaceVariant,
                                        ),
                                      ),
                                    ),
                                    if (item.effectiveMediaItems.any(
                                      (member) => member.video != null,
                                    ))
                                      Icon(
                                        Icons.play_circle_outline_rounded,
                                        size: 14,
                                        color: scheme.primary,
                                      ),
                                  ],
                                ),
                              ],
                            ),
                          ),
                        ],
                      ),
                    ),
                  );
                },
              ),
            ),
            if (_next != null)
              SliverPadding(
                padding: const EdgeInsets.fromLTRB(12, 4, 12, 24),
                sliver: SliverToBoxAdapter(
                  child: Center(
                    child: FilledButton.tonal(
                      onPressed: _busy || _sending
                          ? null
                          : () => _load(older: true),
                      child: Text(s.olderMessages),
                    ),
                  ),
                ),
              ),
          ],
        );
      },
    );
  }

  Widget _buildPtiloFeed(
    BuildContext context,
    List<TelegramMessageItem> mediaItems,
    void Function(TelegramMessageItem item) openWork,
    void Function(String tag) searchTag,
  ) {
    final s = _ptiloTelegramStrings(context);
    final scheme = Theme.of(context).colorScheme;
    final textTheme = Theme.of(context).textTheme;
    final arrangement = resolvePtiloSocialArrangement(context);
    final spacing = resolvePtiloGridSpacing(context, fallback: 14);

    Widget buildPost(TelegramMessageItem item) {
      final media = _buildMedia(context, item, () => openWork(item));
      final sender = item.senderName?.isNotEmpty == true
          ? item.senderName!
          : widget.chat.title;
      final dt = DateTime.fromMillisecondsSinceEpoch(item.sentAtMs).toLocal();
      final loc = MaterialLocalizations.of(context);
      final timeLabel =
          '${loc.formatMediumDate(dt)} · ${loc.formatTimeOfDay(TimeOfDay.fromDateTime(dt))}';
      return Material(
        key: ValueKey('telegram-feed-card-${item.id}'),
        color: scheme.surfaceContainerLow,
        shape: VenireShapeTokens.all(VenireShapeTokens.large),
        clipBehavior: Clip.antiAlias,
        child: Column(
          crossAxisAlignment: CrossAxisAlignment.stretch,
          mainAxisSize: MainAxisSize.min,
          children: [
            Padding(
              padding: const EdgeInsets.fromLTRB(14, 12, 10, 10),
              child: Row(
                children: [
                  VenireExpressiveAvatar(
                    label: sender,
                    kind: widget.chat.kind.toAvatarKind(),
                    size: 36,
                    seed: item.senderId ?? item.id,
                  ),
                  const SizedBox(width: 10),
                  Expanded(
                    child: Column(
                      crossAxisAlignment: CrossAxisAlignment.start,
                      children: [
                        Text(
                          sender,
                          maxLines: 1,
                          overflow: TextOverflow.ellipsis,
                          style: textTheme.titleSmall?.copyWith(
                            fontWeight: FontWeight.w700,
                          ),
                        ),
                        Text(
                          timeLabel,
                          style: textTheme.labelSmall?.copyWith(
                            color: scheme.onSurfaceVariant,
                          ),
                        ),
                      ],
                    ),
                  ),
                  if (item.forwardedFromName != null &&
                      item.forwardedFromName!.isNotEmpty)
                    Padding(
                      padding: const EdgeInsets.only(right: 6),
                      child: Text(
                        s.forwardedPrefix(item.forwardedFromName!),
                        style: textTheme.labelSmall?.copyWith(
                          color: scheme.primary,
                          fontWeight: FontWeight.w600,
                        ),
                      ),
                    ),
                  IconButton(
                    tooltip: s.details,
                    onPressed: () => openWork(item),
                    icon: const Icon(Icons.open_in_new_rounded, size: 18),
                  ),
                ],
              ),
            ),
            if (media != null)
              InkWell(onTap: () => openWork(item), child: media),
            if (item.text.isNotEmpty || item.tags.isNotEmpty)
              Padding(
                padding: const EdgeInsets.fromLTRB(14, 10, 14, 14),
                child: Column(
                  crossAxisAlignment: CrossAxisAlignment.start,
                  children: [
                    if (item.text.isNotEmpty)
                      TelegramRichText(
                        text: item.text,
                        entities: item.entities,
                        linkAppearance: widget.linkAppearance,
                        style:
                            textTheme.bodyMedium ??
                            const TextStyle(fontSize: 14),
                        accentColor: scheme.primary,
                        mentionBackground: scheme.secondaryContainer.withValues(
                          alpha: 0.65,
                        ),
                        onTapTag: searchTag,
                        onTapLink: widget.onOpenLink,
                      ),
                    if (item.tags.isNotEmpty) ...[
                      const SizedBox(height: 8),
                      Wrap(
                        spacing: 6,
                        runSpacing: 6,
                        children: [
                          for (final tag in item.tags)
                            ActionChip(
                              label: Text('#$tag'),
                              visualDensity: VisualDensity.compact,
                              onPressed: () => searchTag(tag),
                            ),
                        ],
                      ),
                    ],
                  ],
                ),
              ),
          ],
        ),
      );
    }

    return LayoutBuilder(
      builder: (context, constraints) {
        final useDouble =
            arrangement != PtiloSocialArrangement.single &&
            constraints.maxWidth >= 720;
        return CustomScrollView(
          key: const ValueKey('telegram-feed-scroll'),
          slivers: [
            if (useDouble)
              SliverPadding(
                padding: const EdgeInsets.all(14),
                sliver: PtiloSliverMasonryGrid<TelegramMessageItem>(
                  items: mediaItems,
                  columnCount: 2,
                  mainAxisSpacing: spacing,
                  crossAxisSpacing: spacing,
                  allowHorizontalMode: false,
                  itemBuilder: (_, item, _) => buildPost(item),
                ),
              )
            else
              SliverPadding(
                padding: const EdgeInsets.fromLTRB(16, 12, 16, 20),
                sliver: SliverList.separated(
                  itemCount: mediaItems.length,
                  separatorBuilder: (_, _) => SizedBox(height: spacing),
                  itemBuilder: (_, index) => Align(
                    alignment: Alignment.topCenter,
                    child: ConstrainedBox(
                      constraints: const BoxConstraints(
                        maxWidth: kPtiloSocialFeedMaxWidth,
                      ),
                      child: buildPost(mediaItems[index]),
                    ),
                  ),
                ),
              ),
            if (_next != null)
              SliverPadding(
                padding: const EdgeInsets.fromLTRB(12, 4, 12, 24),
                sliver: SliverToBoxAdapter(
                  child: Center(
                    child: FilledButton.tonal(
                      onPressed: _busy || _sending
                          ? null
                          : () => _load(older: true),
                      child: Text(s.olderMessages),
                    ),
                  ),
                ),
              ),
          ],
        );
      },
    );
  }

  @override
  Widget build(BuildContext context) {
    final uiStrings = _ptiloTelegramStrings(context);
    return TelegramConversationPane(
      chat: widget.chat,
      messages: _items,
      wide: widget.wide,
      searching: _searching,
      searchController: _search,
      draftController: _draft,
      scrollController: _scroll,
      busy: _busy,
      sending: _sending,
      hasOlder: _next != null,
      error: _error == null ? null : _errorText(context, _error!),
      sendError: _sendError == null ? null : _errorText(context, _sendError!),
      query: _query,
      viewMode: _viewMode,
      onViewModeChanged: (mode) => setState(() => _viewMode = mode),
      topBarOverride: _buildUnifiedTopBar(context, uiStrings),
      waterfallBuilder: _buildPtiloWaterfall,
      feedBuilder: _buildPtiloFeed,
      onBack: widget.onBack,
      onToggleSearch: _toggleSearch,
      onSubmitSearch: _load,
      onRefresh: _load,
      onLoadOlder: () => _load(older: true),
      onSend: _send,
      onSendReply: (replyToId) => _send(replyToId: replyToId),
      onEditMessage: _editMessage,
      onDeleteMessage: _deleteMessage,
      onForwardMessage: _forwardMessage,
      onToggleReaction: _reactMessage,
      availableChats: widget.availableChats,
      onDraftChanged: (text) => widget.drafts[widget.chat.id] = text,
      onOpenWork: (item, _) {
        widget.onOpenWork(item.raw, (tag) {
          if (_sending || !mounted) return;
          setState(() => _searching = true);
          _search.text = '#$tag';
          _load();
        });
      },
      onOpenLink: widget.onOpenLink,
      linkAppearance: widget.linkAppearance,
      onOpenProfile: widget.onOpenProfile,
      onSaveSearchAsBubble: widget.onSaveSearchAsBubble,
      highlightedMessageId: _highlightedMessageId,
      mediaBuilder: _buildMedia,
      strings: uiStrings,
    );
  }
}
