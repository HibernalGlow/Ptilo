part of 'ptilo_telegram_page.dart';

TelegramUiStrings _ptiloTelegramStrings(BuildContext context) {
  final s = context.t.ptilo;
  final fallback = TelegramUiStrings.of(context);
  return TelegramUiStrings(
    title: s.title,
    chats: s.chats,
    messages: s.messages,
    allChats: fallback.allChats,
    directChats: s.user,
    groupChats: s.group,
    channels: s.channel,
    pinned: fallback.pinned,
    savedMessages: s.saved,
    userKind: s.user,
    groupKind: s.group,
    channelKind: s.channel,
    forumKind: fallback.forumKind,
    search: s.search,
    findChats: s.findChats,
    findMessages: s.findMessages,
    findInChat: s.findHere,
    chooseChat: s.choose,
    noChats: s.noChats,
    noMessages: s.noMessages,
    noResults: s.noResults,
    composeHint: s.compose,
    send: s.send,
    refresh: s.refresh,
    logout: s.logout,
    logoutConfirmTitle: s.confirmLogout,
    logoutConfirmBody: fallback.logoutConfirmBody,
    cancel: MaterialLocalizations.of(context).cancelButtonLabel,
    retry: s.retry,
    olderMessages: s.older,
    details: s.details,
    photo: s.photo,
    video: s.video,
    media: s.media,
    playVideo: s.play,
    spoilerReveal: s.spoiler,
    welcomeSubtitle: s.notice,
    phoneLabel: s.phone,
    requestCode: s.request,
    codeLabel: s.code,
    verifyCode: s.submit,
    passwordLabel: s.password,
    submitPassword: s.submit,
    backToPhone: s.restart,
    replyPrefix: (id) => s.reply(id: id),
    forwardedPrefix: (source) => s.forwarded(source: source),
    chatIdFallback: (id) => s.chatId(id: id),
    senderIdFallback: (id) => s.sender(id: id),
    unreadSummary: fallback.unreadSummary,
    chatMode: fallback.chatMode,
    waterfallMode: fallback.waterfallMode,
    feedMode: fallback.feedMode,
    noMediaWorks: fallback.noMediaWorks,
    layoutDensity: fallback.layoutDensity,
  );
}

TelegramChatItem _toTelegramChat(_Data item, {Uint8List? avatarBytes}) {
  final id = item['id'] as int;
  final kind = TelegramChatKind.fromWire(item['kind']);
  final title = item['title'] as String? ?? '';
  return TelegramChatItem(
    id: id,
    title: title,
    kind: kind,
    username: item['username'] as String?,
    subtitle: item['subtitle'] as String?,
    lastMessagePreview: item['lastMessagePreview'] as String?,
    lastMessageTimeLabel: item['lastMessageTime'] as String?,
    unreadCount: item['unreadCount'] as int? ?? 0,
    unreadMentionCount: item['unreadMentionCount'] as int? ?? 0,
    pinned: item['pinned'] == true || kind == TelegramChatKind.saved,
    muted: item['muted'] == true,
    online: item['online'] == true,
    verified: item['verified'] == true,
    scam: item['scam'] == true,
    secret: item['secret'] == true,
    typing: item['typing'] == true,
    typingLabel: item['typingLabel'] as String?,
    draftText: item['draftText'] as String?,
    lastMessageOutgoing: item['lastMessageOutgoing'] == true,
    lastMessageRead: item['lastMessageRead'] == true,
    pinnedMessagePreview: item['pinnedMessagePreview'] as String?,
    pinnedMessageCount: item['pinnedMessageCount'] as int? ?? 0,
    onlineCount: item['onlineCount'] as int?,
    memberCount: item['memberCount'] as int?,
    avatarBytes: avatarBytes,
    raw: item,
  );
}

TelegramMessageItem _toTelegramMessage(_Data item) {
  final imageRaw = item['image'];
  final videoRaw = item['video'];
  TelegramMediaAttachment? image;
  TelegramMediaAttachment? video;
  if (imageRaw is _Data) {
    image = TelegramMediaAttachment(
      isVideo: false,
      width: imageRaw['width'] as int?,
      height: imageRaw['height'] as int?,
      hasSpoiler: imageRaw['spoiler'] == true,
    );
  }
  if (videoRaw is _Data) {
    video = TelegramMediaAttachment(
      isVideo: true,
      width: videoRaw['width'] as int?,
      height: videoRaw['height'] as int?,
      durationMs: videoRaw['durationMs'] as int?,
      sizeBytes: videoRaw['sizeBytes'] as int?,
      hasSpoiler: videoRaw['spoiler'] == true,
      hasCover: imageRaw is _Data,
    );
  }
  final workRaw = item['work'];
  final summaryRaw = workRaw is _Data ? workRaw['summary'] : null;
  final tagsRaw = summaryRaw is _Data ? summaryRaw['tags'] : null;
  final tags = tagsRaw is List
      ? tagsRaw.whereType<String>().toList()
      : const <String>[];
  return TelegramMessageItem(
    id: item['id'] as int,
    chatId: item['chatId'] as int,
    sentAtMs: item['sentAtMs'] as int? ?? 0,
    senderId: item['senderId'] as int?,
    senderName: item['senderName'] as String?,
    senderRole: item['senderRole'] as String?,
    outgoing: item['outgoing'] == true,
    text: item['text'] as String? ?? '',
    replyToId: item['replyToId'] as int?,
    replyToSenderName: item['replyToSenderName'] as String?,
    replyToPreview: item['replyToPreview'] as String?,
    forwardedFromName: item['forwardedFromName'] as String?,
    views: item['views'] as int?,
    image: image,
    video: video,
    edited: item['edited'] == true,
    read: item['read'] != false,
    pinned: item['pinned'] == true,
    mentionsMe: item['mentionsMe'] == true,
    tags: tags,
    raw: item,
  );
}

class _Chats extends StatefulWidget {
  const _Chats({
    required this.client,
    this.workspaceController,
    this.dispatcher,
    this.embedded = false,
    this.onOpenWorkInReader,
    required this.settingsStore,
    required this.logout,
    required this.expired,
    required this.siteTitle,
    required this.sidebar,
    this.topBarBubble,
    this.onSync,
    this.onOpenSettings,
    this.onOpenLayoutPopover,
    this.desktopMoreMenu,
  });
  final PtiloCoreClient client;
  final PtiloWorkspaceController? workspaceController;
  final CapabilityDispatcher? dispatcher;
  final bool embedded;
  final Future<void> Function(Map<String, Object?> item)? onOpenWorkInReader;
  final PtiloSettingsStore? settingsStore;
  final VoidCallback logout;
  final VoidCallback expired;
  final Widget? siteTitle;
  final TelegramSidebarBuilder? sidebar;
  final Widget? topBarBubble;
  final VoidCallback? onSync;
  final VoidCallback? onOpenSettings;
  final void Function([Rect? Function()? anchorOf])? onOpenLayoutPopover;
  final Widget? desktopMoreMenu;

  @override
  State<_Chats> createState() => _ChatsState();
}

class _ChatsState extends State<_Chats> {
  final _search = TextEditingController();
  final _contentKey = GlobalKey();
  final _drafts = <int, String>{};
  final _savedIds = <int>{};
  final _titles = <int, String>{};
  final _kinds = <int, TelegramChatKind>{};
  final List<_TelegramWorkEntry> _works = [];
  String? _activeWorkId;
  List<TelegramChatItem> _chats = const [];
  List<TelegramMessageItem> _messageResults = const [];
  TelegramChatFilter _filter = TelegramChatFilter.all;
  TelegramConversationViewMode _defaultViewMode =
      TelegramConversationViewMode.chat;
  TelegramChatItem? _chat;
  PtiloTelegramSection _section = PtiloTelegramSection.chats;
  double? _listPaneWidth;
  bool _hoveringDivider = false;
  bool _draggingDivider = false;

  bool get _messages => _section == PtiloTelegramSection.messages;
  bool _busy = false;
  bool _sending = false;
  bool _readerOpen = false;
  int _request = 0;
  String? _error;
  String _query = '';

  late PtiloDetailPresentationStyle _presentationStyle;
  PtiloDetailSidebarSide _sidebarSide = PtiloDetailSidebarSide.right;
  bool _sidebarPinned = true;
  double _sidebarWidth = 420;
  bool _autoAdaptForNarrowWidth = true;
  PtiloDetailPresentationStyle _narrowWidthFallbackStyle =
      PtiloDetailPresentationStyle.floatingCenter;

  _TelegramWorkEntry? get _activeWork {
    final id = _activeWorkId;
    if (id == null) return null;
    for (final entry in _works) {
      if (_workKey(entry.item) == id) return entry;
    }
    return _works.isEmpty ? null : _works.last;
  }

  void _syncPresentationFromStore({bool notify = false}) {
    final cfg = loadPtiloDetailCustomization(widget.settingsStore)
        .resolveForContext(PtiloDetailContextIds.other);
    final nextWidth = cfg.sidebarWidth.clamp(280.0, 820.0);
    if (!notify) {
      _presentationStyle = cfg.presentationStyle;
      _sidebarSide = cfg.sidebarSide;
      _sidebarPinned = cfg.sidebarPinned;
      _sidebarWidth = nextWidth;
      _autoAdaptForNarrowWidth = cfg.autoAdaptForNarrowWidth;
      _narrowWidthFallbackStyle = cfg.narrowWidthFallbackStyle;
      return;
    }
    if (_presentationStyle != cfg.presentationStyle ||
        _sidebarSide != cfg.sidebarSide ||
        _sidebarPinned != cfg.sidebarPinned ||
        (_sidebarWidth - nextWidth).abs() >= 1.0 ||
        _autoAdaptForNarrowWidth != cfg.autoAdaptForNarrowWidth ||
        _narrowWidthFallbackStyle != cfg.narrowWidthFallbackStyle) {
      setState(() {
        _presentationStyle = cfg.presentationStyle;
        _sidebarSide = cfg.sidebarSide;
        _sidebarPinned = cfg.sidebarPinned;
        _sidebarWidth = nextWidth;
        _autoAdaptForNarrowWidth = cfg.autoAdaptForNarrowWidth;
        _narrowWidthFallbackStyle = cfg.narrowWidthFallbackStyle;
      });
    }
  }

  void _onSettingsChanged() {
    if (mounted) _syncPresentationFromStore(notify: true);
  }

  void _loadTelegramSiteSettings() {
    final store = widget.settingsStore;
    if (store == null) return;
    final savedWidth = store.doubleValue('telegram.listPaneWidth', 0);
    if (savedWidth >= 240 && savedWidth <= 640) {
      _listPaneWidth = savedWidth;
    }
    final modeRaw = store.stringValue('telegram.defaultViewMode', 'chat');
    _defaultViewMode = TelegramConversationViewMode.values.firstWhere(
      (m) => m.name == modeRaw,
      orElse: () => TelegramConversationViewMode.chat,
    );
    final filterRaw = store.stringValue('telegram.defaultFilter', 'all');
    _filter = TelegramChatFilter.values.firstWhere(
      (f) => f.name == filterRaw,
      orElse: () => TelegramChatFilter.all,
    );
  }

  void _persistListPaneWidth() {
    final store = widget.settingsStore;
    if (store == null) return;
    unawaited(store.setValue('telegram.listPaneWidth', _listPaneWidth ?? 0.0));
  }

  void _setDefaultViewMode(TelegramConversationViewMode mode) {
    setState(() => _defaultViewMode = mode);
    final store = widget.settingsStore;
    if (store != null) {
      unawaited(store.setValue('telegram.defaultViewMode', mode.name));
    }
  }

  void _setDefaultFilter(TelegramChatFilter filter) {
    setState(() => _filter = filter);
    final store = widget.settingsStore;
    if (store != null) {
      unawaited(store.setValue('telegram.defaultFilter', filter.name));
    }
  }

  @override
  void initState() {
    super.initState();
    _syncPresentationFromStore();
    _loadTelegramSiteSettings();
    widget.settingsStore?.addListener(_onSettingsChanged);
    _load();
  }

  @override
  void didUpdateWidget(covariant _Chats oldWidget) {
    super.didUpdateWidget(oldWidget);
    if (oldWidget.settingsStore != widget.settingsStore) {
      oldWidget.settingsStore?.removeListener(_onSettingsChanged);
      widget.settingsStore?.addListener(_onSettingsChanged);
      _syncPresentationFromStore();
    }
  }

  @override
  void dispose() {
    widget.settingsStore?.removeListener(_onSettingsChanged);
    _search.dispose();
    super.dispose();
  }

  Future<void> _openWorkInReader(_TelegramWorkEntry entry) async {
    if (_readerOpen) return;
    setState(() => _readerOpen = true);
    try {
      final custom = widget.onOpenWorkInReader;
      if (custom != null) {
        await custom(entry.item);
        return;
      }
      final dispatcher = widget.dispatcher;
      if (dispatcher == null) return;
      await _handoffTelegramWorkToRossi(
        context,
        item: entry.item,
        client: widget.client,
        dispatcher: dispatcher,
        workspaceController: widget.workspaceController,
        inSwimlane: widget.embedded,
        expired: () {
          _closeAllWorks();
          widget.expired();
        },
        onOpenTag: entry.onSearchTag,
      );
    } finally {
      if (mounted) setState(() => _readerOpen = false);
    }
  }

  void _openWork(_Data item, ValueChanged<String> onSearchTag) {
    if (!_isMediaWork(item)) return;
    final id = _workKey(item);
    setState(() {
      final index = _works.indexWhere((e) => _workKey(e.item) == id);
      final entry = (item: item, onSearchTag: onSearchTag);
      if (index >= 0) {
        _works[index] = entry;
      } else {
        _works.add(entry);
      }
      _activeWorkId = id;
    });
  }

  void _closeWorkById(String id) {
    setState(() {
      final index = _works.indexWhere((e) => _workKey(e.item) == id);
      if (index < 0) return;
      _works.removeAt(index);
      if (_works.isEmpty) {
        _activeWorkId = null;
      } else if (_activeWorkId == id) {
        final nextIdx = index.clamp(0, _works.length - 1);
        _activeWorkId = _workKey(_works[nextIdx].item);
      }
    });
  }

  void _closeActiveWork() {
    final id = _activeWorkId;
    if (id != null) _closeWorkById(id);
  }

  void _closeAllWorks() {
    if (_works.isEmpty && _activeWorkId == null) return;
    setState(() {
      _works.clear();
      _activeWorkId = null;
    });
  }

  void _reorderWorks(int oldIndex, int newIndex) {
    if (oldIndex == newIndex ||
        oldIndex < 0 ||
        oldIndex >= _works.length ||
        newIndex < 0 ||
        newIndex >= _works.length) {
      return;
    }
    setState(() {
      final item = _works.removeAt(oldIndex);
      _works.insert(newIndex, item);
    });
  }

  void _handleChangeStyle(
    PtiloDetailPresentationStyle style,
    PtiloDetailSidebarSide side,
  ) {
    setState(() {
      _presentationStyle = style;
      _sidebarSide = side;
    });
    final store = widget.settingsStore;
    if (store != null) {
      final current = loadPtiloDetailCustomization(store);
      savePtiloDetailCustomization(
        store,
        current.updateEffectiveForContext(
          PtiloDetailContextIds.other,
          (c) => c.copyWith(presentationStyle: style, sidebarSide: side),
        ),
      );
    }
  }

  void _handleTogglePinned() {
    final nextPinned = !_sidebarPinned;
    setState(() => _sidebarPinned = nextPinned);
    final store = widget.settingsStore;
    if (store != null) {
      final current = loadPtiloDetailCustomization(store);
      savePtiloDetailCustomization(
        store,
        current.updateEffectiveForContext(
          PtiloDetailContextIds.other,
          (c) => c.copyWith(sidebarPinned: nextPinned),
        ),
      );
    }
  }

  void _persistSidebarWidth() {
    final store = widget.settingsStore;
    if (store == null) return;
    final current = loadPtiloDetailCustomization(store);
    savePtiloDetailCustomization(
      store,
      current.updateEffectiveForContext(
        PtiloDetailContextIds.other,
        (c) => c.copyWith(sidebarWidth: _sidebarWidth),
      ),
    );
  }

  Future<void> _load() async {
    final request = ++_request;
    final query = _search.text.trim();
    setState(() {
      _busy = !_messages || query.isNotEmpty;
      _query = query;
      if (_messages) {
        _messageResults = const [];
      } else {
        _chats = const [];
      }
      _error = null;
    });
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
      if (_messages) {
        _messageResults = items.map(_toTelegramMessage).toList();
      } else {
        final parsed = <TelegramChatItem>[];
        for (final item in items) {
          var chat = _toTelegramChat(item);
          if (chat.kind != TelegramChatKind.saved && item['hasPhoto'] == true) {
            try {
              final avatarBytes = await client.telegramChatPhoto(chat.id);
              if (avatarBytes != null) {
                chat = _toTelegramChat(item, avatarBytes: avatarBytes);
              }
            } catch (_) {
              // Keep the semantic placeholder when a profile photo is unavailable.
            }
          }
          if (!mounted || request != _request) return;
          if (chat.kind == TelegramChatKind.saved) _savedIds.add(chat.id);
          _titles[chat.id] = chat.title;
          _kinds[chat.id] = chat.kind;
          parsed.add(chat);
        }
        _chats = parsed;
      }
    } catch (e) {
      if (!mounted || request != _request) return;
      _error = _code(e);
      if (_error == 'AUTHENTICATION_REQUIRED') {
        _closeAllWorks();
        widget.expired();
      }
    } finally {
      if (mounted && request == _request) setState(() => _busy = false);
    }
  }

  void _selectSection(PtiloTelegramSection section) {
    if (_sending || _section == section) return;
    setState(() {
      _section = section;
      if (section != PtiloTelegramSection.chats) {
        _chat = null;
        _works.clear();
        _activeWorkId = null;
      }
    });
    if (section != PtiloTelegramSection.account) {
      _load();
    }
  }

  void _selectMode(bool messages) => _selectSection(
    messages ? PtiloTelegramSection.messages : PtiloTelegramSection.chats,
  );

  void _selectChatItem(TelegramChatItem next) {
    FocusScope.of(context).unfocus();
    final s = context.t.ptilo;
    final displayTitle =
        _savedIds.contains(next.id) || next.kind == TelegramChatKind.saved
        ? s.saved
        : (_titles[next.id] ?? next.title);
    setState(() {
      if (_chat?.id != next.id) {
        _works.clear();
        _activeWorkId = null;
      }
      final resolvedTitle = displayTitle.isEmpty
          ? s.chatId(id: next.id)
          : displayTitle;
      _chat = TelegramChatItem(
        id: next.id,
        title: resolvedTitle,
        kind: _kinds[next.id] ?? next.kind,
        username: next.username,
        subtitle: next.subtitle,
        lastMessagePreview: next.lastMessagePreview,
        lastMessageTimeLabel: next.lastMessageTimeLabel,
        unreadCount: next.unreadCount,
        unreadMentionCount: next.unreadMentionCount,
        pinned: next.pinned,
        muted: next.muted,
        online: next.online,
        verified: next.verified,
        scam: next.scam,
        secret: next.secret,
        typing: next.typing,
        typingLabel: next.typingLabel,
        draftText: next.draftText,
        lastMessageOutgoing: next.lastMessageOutgoing,
        lastMessageRead: next.lastMessageRead,
        pinnedMessagePreview: next.pinnedMessagePreview,
        pinnedMessageCount: next.pinnedMessageCount,
        onlineCount: next.onlineCount,
        memberCount: next.memberCount,
        avatarBytes: next.avatarBytes,
        raw: next.raw,
      );
    });
  }

  Future<void> _openLink(String rawUrl) async {
    final target = TelegramLinkParser.parse(rawUrl);
    if (target.isTelegramInternal) {
      TelegramChatItem? matched;
      if (target.telegramChatId != null) {
        for (final c in _chats) {
          if (c.id == target.telegramChatId) {
            matched = c;
            break;
          }
        }
      }
      final username = target.telegramUsername;
      if (matched == null && username != null) {
        final lower = username.toLowerCase();
        for (final c in _chats) {
          if (c.username?.toLowerCase() == lower) {
            matched = c;
            break;
          }
        }
        if (matched == null) {
          try {
            final res = await widget.client.telegramSearchChats(username);
            if (!mounted) return;
            final items = (res['items'] as List).cast<_Data>();
            for (final raw in items) {
              final candidate = _toTelegramChat(raw);
              if (candidate.username?.toLowerCase() == lower) {
                matched = candidate;
                break;
              }
            }
          } catch (_) {
            // Fall through to opening externally in the browser.
          }
        }
      }
      if (matched != null && mounted) {
        _selectChatItem(matched);
        return;
      }
    }

    final url = target.externalUrl ?? rawUrl.trim();
    if (url.isEmpty) return;
    final controller = widget.workspaceController;
    if (controller != null) {
      final ok = await controller.openExternalUrl(url);
      if (!ok && mounted) {
        ScaffoldMessenger.of(context).showSnackBar(
          SnackBar(content: Text(url), duration: const Duration(seconds: 2)),
        );
      }
      return;
    }
    final outcome = await PtiloDownloadOpener.openExternalUrl(url);
    if (!outcome.ok && mounted) {
      ScaffoldMessenger.of(context).showSnackBar(
        SnackBar(
          content: Text(outcome.reason ?? url),
          duration: const Duration(seconds: 2),
        ),
      );
    }
  }

  Widget _buildDetailShell(BuildContext context, _TelegramWorkEntry active) {
    final activeId = _workKey(active.item);
    return VenireSideDetailShell(
      stripKey: const ValueKey('telegram_detail_tabs'),
      tabs: [
        for (final entry in _works)
          VenireSideDetailTab(
            id: _workKey(entry.item),
            label: _workTitle(context, entry.item),
            leading: VenireSideDetailTabCover(
              fallbackIcon: entry.item['video'] is _Data
                  ? Icons.videocam_rounded
                  : Icons.image_rounded,
              selected: _workKey(entry.item) == activeId,
            ),
            closable: true,
            itemKey: ValueKey('telegram_detail_tab_${_workKey(entry.item)}'),
          ),
      ],
      activeTabId: activeId,
      onSelectTab: (tabId) => setState(() => _activeWorkId = tabId),
      onCloseTab: _closeWorkById,
      onReorderTabs: _reorderWorks,
      trailing: [
        if (_works.length > 1)
          IconButton(
            key: const ValueKey('telegram_detail_close_all'),
            tooltip: MaterialLocalizations.of(context).closeButtonTooltip,
            onPressed: _closeAllWorks,
            icon: Badge.count(
              count: _works.length,
              child: const Icon(Icons.close_rounded),
            ),
          ),
      ],
      body: _WorkDetailPane(
        key: ValueKey(activeId),
        item: active.item,
        client: widget.client,
        expired: () {
          _closeAllWorks();
          widget.expired();
        },
        onSearchTag: (tag) {
          active.onSearchTag(tag);
        },
        onClose: _closeActiveWork,
        presentationStyle: _presentationStyle,
        sidebarSide: _sidebarSide,
        sidebarPinned: _sidebarPinned,
        onChangeStyle: _handleChangeStyle,
        onTogglePinned: _handleTogglePinned,
      ),
    );
  }

  @override
  Widget build(BuildContext context) {
    final s = context.t.ptilo;
    final uiStrings = _ptiloTelegramStrings(context);
    final scheme = Theme.of(context).colorScheme;
    final chat = _chat;
    final activeWork = _activeWork;
    if (_section == PtiloTelegramSection.account) {
      return _siteFrame(
        sidebar: widget.sidebar,
        section: _section,
        select: _selectSection,
        child: _TelegramAccountPane(
          chatCount: _chats.length,
          defaultViewMode: _defaultViewMode,
          defaultFilter: _filter,
          listPaneWidth: _listPaneWidth,
          onChangeDefaultViewMode: _setDefaultViewMode,
          onChangeDefaultFilter: _setDefaultFilter,
          onResetListPaneWidth: () {
            setState(() => _listPaneWidth = null);
            _persistListPaneWidth();
          },
          onRefreshChats: () {
            _selectSection(PtiloTelegramSection.chats);
          },
          onLogout: widget.logout,
          onOpenGlobalSettings: widget.onOpenSettings,
        ),
      );
    }
    return _siteFrame(
      sidebar: widget.sidebar,
      section: _section,
      select: _selectSection,
      child: LayoutBuilder(
        builder: (context, constraints) {
          final isPhone = constraints.maxWidth < 600;
          final placement = activeWork == null
              ? null
              : resolvePtiloDetailPlacement(
                  presentationStyle: _presentationStyle,
                  sidebarSide: _sidebarSide,
                  sidebarPinned: _sidebarPinned,
                  autoAdaptForNarrowWidth: _autoAdaptForNarrowWidth,
                  narrowWidthFallbackStyle: _narrowWidthFallbackStyle,
                  availableWidth: constraints.maxWidth,
                  sidebarWidth: _sidebarWidth,
                  isPhone: isPhone,
                );
          final contentWidth = placement != null && placement.isDocked
              ? (constraints.maxWidth -
                        _sidebarWidth.clamp(
                          280.0,
                          (constraints.maxWidth - 160).clamp(280.0, 820.0),
                        ))
                    .clamp(0.0, constraints.maxWidth)
              : constraints.maxWidth;
          final wide = contentWidth >= 760;
          final detailOnly = !wide && chat != null;
          void closeChat() => setState(() {
            _works.clear();
            _activeWorkId = null;
            _chat = null;
          });

          final listPane = TelegramChatListPane(
            chats: _chats,
            messageResults: _messageResults,
            messagesMode: _messages,
            activeFilter: _filter,
            selectedChatId: chat?.id,
            searchController: _search,
            searchQuery: _query,
            busy: _busy,
            sending: _sending,
            error: _error == null ? null : _errorText(context, _error!),
            showModeSwitcher: widget.sidebar == null,
            onSelectMode: _selectMode,
            onSelectFilter: (f) => setState(() => _filter = f),
            onSubmitSearch: _load,
            onRefresh: _load,
            onSelectChat: _selectChatItem,
            onOpenMessageWork: (msg, onSearchTag) =>
                _openWork(msg.raw, onSearchTag),
            siteTitle: widget.siteTitle,
            onLogout: widget.sidebar == null ? widget.logout : null,
            strings: uiStrings,
          );

          final scaffold = KeyedSubtree(
            key: _contentKey,
            child: ColoredBox(
              color: scheme.surfaceContainer,
              child: SafeArea(
                child: LayoutBuilder(
                  builder: (context, bodyConstraints) {
                    const minListWidth = 260.0;
                    final maxListWidth = (bodyConstraints.maxWidth - 340.0)
                        .clamp(minListWidth, 560.0);
                    final effectiveListWidth = wide
                        ? (_listPaneWidth ?? (bodyConstraints.maxWidth * 0.36))
                              .clamp(minListWidth, maxListWidth)
                        : bodyConstraints.maxWidth;
                    return Row(
                    children: [
                      Offstage(
                        offstage: detailOnly,
                        child: SizedBox(
                          width: effectiveListWidth,
                          child: ExcludeFocus(
                            excluding: detailOnly,
                            child: listPane,
                          ),
                        ),
                      ),
                      if (wide)
                        MouseRegion(
                          cursor: SystemMouseCursors.resizeColumn,
                          onEnter: (_) =>
                              setState(() => _hoveringDivider = true),
                          onExit: (_) =>
                              setState(() => _hoveringDivider = false),
                          child: GestureDetector(
                            key: const ValueKey('telegram-split-divider'),
                            behavior: HitTestBehavior.opaque,
                            onHorizontalDragStart: (_) =>
                                setState(() => _draggingDivider = true),
                            onHorizontalDragUpdate: (details) => setState(() {
                              _listPaneWidth =
                                  (effectiveListWidth + details.delta.dx)
                                      .clamp(minListWidth, maxListWidth);
                            }),
                            onHorizontalDragEnd: (_) {
                              setState(() => _draggingDivider = false);
                              _persistListPaneWidth();
                            },
                            onHorizontalDragCancel: () =>
                                setState(() => _draggingDivider = false),
                            onDoubleTap: () {
                              setState(() => _listPaneWidth = null);
                              _persistListPaneWidth();
                            },
                            child: SizedBox(
                              width: 12,
                              height: double.infinity,
                              child: Center(
                                child: AnimatedContainer(
                                  duration: const Duration(milliseconds: 140),
                                  width: _draggingDivider || _hoveringDivider
                                      ? 5
                                      : 4,
                                  height: _draggingDivider
                                      ? 64
                                      : (_hoveringDivider ? 54 : 44),
                                  decoration: BoxDecoration(
                                    color: _draggingDivider
                                        ? scheme.primary
                                        : (_hoveringDivider
                                              ? scheme.primary.withValues(
                                                  alpha: 0.72,
                                                )
                                              : scheme.outlineVariant
                                                    .withValues(alpha: 0.7)),
                                    borderRadius: BorderRadius.circular(999),
                                  ),
                                ),
                              ),
                            ),
                          ),
                        ),
                      if (wide || chat != null)
                        Expanded(
                          key: const ValueKey('telegram-thread-pane'),
                          child: chat == null
                              ? VenireContentSheet(
                                  margin: const EdgeInsets.only(
                                    top: 56,
                                    right: 8,
                                    bottom: 8,
                                  ),
                                  bottomRadius: 28,
                                  child: Center(child: Text(s.choose)),
                                )
                              : _Thread(
                                  key: ValueKey(chat.id),
                                  chat: chat,
                                  wide: wide,
                                  client: widget.client,
                                  settingsStore: widget.settingsStore,
                                  topBarBubble: widget.topBarBubble,
                                  onSync: widget.onSync,
                                  onOpenSettings: widget.onOpenSettings,
                                  onOpenLayoutPopover:
                                      widget.onOpenLayoutPopover,
                                  desktopMoreMenu: widget.desktopMoreMenu,
                                  expired: () {
                                    _closeAllWorks();
                                    widget.expired();
                                  },
                                  onBack: detailOnly ? closeChat : null,
                                  onSending: (busy) =>
                                      setState(() => _sending = busy),
                                  onOpenWork: _openWork,
                                  onOpenLink: _openLink,
                                  initialViewMode: _defaultViewMode,
                                  drafts: _drafts,
                                ),
                        ),
                    ],
                  );
                  },
                ),
              ),
            ),
          );
          final controller = widget.workspaceController;
          final Widget body;
          if (activeWork == null || placement == null) {
            body = scaffold;
          } else if (controller != null) {
            final activeId = _workKey(activeWork.item);
            final activeIndex = _works.indexWhere(
              (e) => _workKey(e.item) == activeId,
            );
            body = PtiloLiveDetailHost(
              artwork: _telegramWorkToArtwork(context, activeWork.item),
              controller: controller,
              settingsStore: widget.settingsStore,
              detailContextId: PtiloDetailContextIds.other,
              isPhone: isPhone,
              initialPage: 0,
              availableWidth: constraints.maxWidth,
              background: scaffold,
              detailStripKey: const ValueKey('telegram_detail_tabs'),
              detailTabs: [
                for (final entry in _works)
                  VenireSideDetailTab(
                    id: _workKey(entry.item),
                    label: _workTitle(context, entry.item),
                    leading: VenireSideDetailTabCover(
                      fallbackIcon: entry.item['video'] is _Data
                          ? Icons.videocam_rounded
                          : Icons.image_rounded,
                      selected: _workKey(entry.item) == activeId,
                    ),
                    closable: true,
                    itemKey: ValueKey(
                      'telegram_detail_tab_${_workKey(entry.item)}',
                    ),
                  ),
              ],
              activeDetailTabId: activeId,
              onSelectDetailTab: (tabId) =>
                  setState(() => _activeWorkId = tabId),
              onCloseDetailTab: _closeWorkById,
              onReorderDetailTabs: _reorderWorks,
              onCloseAllDetailTabs: _closeAllWorks,
              onClose: _closeActiveWork,
              onOpenArtwork: (_, {int page = 0}) {},
              onOpenTagSearch: activeWork.onSearchTag,
              onSearchTagFromMenu: activeWork.onSearchTag,
              onHandoffToRossi: (_, {int page = 0}) =>
                  unawaited(_openWorkInReader(activeWork)),
              onHandoffNovel: ({
                required novelId,
                required title,
                required contentText,
                authorName,
                seriesId,
                seriesTitle,
              }) async {},
              onSwitchPreviousArtwork: activeIndex > 0
                  ? () => setState(
                      () => _activeWorkId = _workKey(
                        _works[activeIndex - 1].item,
                      ),
                    )
                  : null,
              onSwitchNextArtwork:
                  activeIndex >= 0 && activeIndex < _works.length - 1
                  ? () => setState(
                      () => _activeWorkId = _workKey(
                        _works[activeIndex + 1].item,
                      ),
                    )
                  : null,
              mediaPageBuilder: (ctx, _) => _buildTelegramLiveMedia(
                ctx,
                item: activeWork.item,
                client: widget.client,
                active: !_readerOpen,
                onOpenReader: () => unawaited(_openWorkInReader(activeWork)),
                expired: () {
                  _closeAllWorks();
                  widget.expired();
                },
              ),
            );
          } else {
            body = PtiloDetailOverlayHost(
              placement: placement,
              isPhone: isPhone,
              sidebarWidth: _sidebarWidth,
              availableWidth: constraints.maxWidth,
              onResizeSidebarDelta: (delta) => setState(
                () =>
                    _sidebarWidth = (_sidebarWidth + delta).clamp(280.0, 820.0),
              ),
              onResizeSidebarEnd: _persistSidebarWidth,
              onClose: _closeActiveWork,
              background: scaffold,
              detail: _buildDetailShell(context, activeWork),
            );
          }
          return PopScope(
            canPop: activeWork == null && !detailOnly,
            onPopInvokedWithResult: (didPop, _) {
              if (didPop) return;
              if (activeWork != null) {
                _closeActiveWork();
              } else if (detailOnly && !_sending) {
                closeChat();
              }
            },
            child: body,
          );
        },
      ),
    );
  }
}
