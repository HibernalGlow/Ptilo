part of 'ptilo_telegram_page.dart';

class _Chats extends StatefulWidget {
  const _Chats({
    required this.client,
    this.workspaceController,
    this.dispatcher,
    this.embedded = false,
    this.onOpenWorkInReader,
    this.onHandoffWorks,
    required this.settingsStore,
    required this.logout,
    required this.expired,
    required this.siteTitle,
    required this.sidebar,
    this.shellBuilder,
    this.settingsBuilder,
    this.bubbleStage,
    this.bubbleFocused = false,
    this.topBarBubble,
    this.onSync,
    this.onOpenSettings,
    this.onOpenLayoutPopover,
    this.desktopMoreMenu,
    this.initialGlobalSearchQuery,
    this.initialChannelSearchId,
    this.initialChannelSearchTitle,
    this.initialChannelSearchQuery,
    this.autoOpenSearchResultsInBubble = false,
    this.initialChannelSearchKind,
  });
  final PtiloCoreClient client;
  final PtiloWorkspaceController? workspaceController;
  final CapabilityDispatcher? dispatcher;
  final bool embedded;
  final Future<void> Function(Map<String, Object?> item)? onOpenWorkInReader;
  final ValueChanged<PtiloReaderWorks>? onHandoffWorks;
  final PtiloSettingsStore? settingsStore;
  final VoidCallback logout;
  final VoidCallback expired;
  final Widget? siteTitle;
  final TelegramSidebarBuilder? sidebar;
  final TelegramShellBuilder? shellBuilder;
  final WidgetBuilder? settingsBuilder;
  final Widget? bubbleStage;
  final bool bubbleFocused;
  final Widget? topBarBubble;
  final VoidCallback? onSync;
  final VoidCallback? onOpenSettings;
  final void Function([Rect? Function()? anchorOf])? onOpenLayoutPopover;
  final Widget? desktopMoreMenu;
  final String? initialGlobalSearchQuery;
  final int? initialChannelSearchId;
  final String? initialChannelSearchTitle;
  final String? initialChannelSearchQuery;
  final bool autoOpenSearchResultsInBubble;
  final String? initialChannelSearchKind;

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
  TelegramLinkAppearance _linkAppearance = const TelegramLinkAppearance();
  TelegramChatItem? _chat;
  int? _jumpMessageId;
  PtiloTelegramSection _section = PtiloTelegramSection.chats;
  bool _chatsLoaded = false;
  String _loadedChatsQuery = '';
  bool _messagesLoaded = false;
  String _loadedMessagesQuery = '';
  bool _accountMounted = false;
  bool _settingsMounted = false;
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
    final linkStyleRaw = store.stringValue('telegram.linkStyle', 'underline');
    final linkStyle = TelegramLinkDisplayStyle.values.firstWhere(
      (s) => s.name == linkStyleRaw,
      orElse: () => TelegramLinkDisplayStyle.underline,
    );
    final previewStyleRaw = store.stringValue(
      'telegram.linkPreviewStyle',
      'card',
    );
    final previewStyle = TelegramLinkPreviewStyle.values.firstWhere(
      (p) => p.name == previewStyleRaw,
      orElse: () => TelegramLinkPreviewStyle.card,
    );
    final confirmExt = store.boolValue('telegram.confirmExternalLink', false);
    _linkAppearance = TelegramLinkAppearance(
      linkStyle: linkStyle,
      previewStyle: previewStyle,
      confirmExternalLinks: confirmExt,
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

  void _setLinkAppearance(TelegramLinkAppearance appearance) {
    setState(() => _linkAppearance = appearance);
    final store = widget.settingsStore;
    if (store == null) return;
    unawaited(store.setValue('telegram.linkStyle', appearance.linkStyle.name));
    unawaited(
      store.setValue('telegram.linkPreviewStyle', appearance.previewStyle.name),
    );
    unawaited(
      store.setValue(
        'telegram.confirmExternalLink',
        appearance.confirmExternalLinks,
      ),
    );
  }

  @override
  void initState() {
    super.initState();
    _syncPresentationFromStore();
    _loadTelegramSiteSettings();
    widget.settingsStore?.addListener(_onSettingsChanged);
    final globalQuery = widget.initialGlobalSearchQuery?.trim() ?? '';
    if (globalQuery.isNotEmpty) {
      _section = PtiloTelegramSection.messages;
      _search.text = globalQuery;
      _query = globalQuery;
    } else if (widget.initialChannelSearchId case final channelId?) {
      final channelTitle = widget.initialChannelSearchTitle?.trim();
      _chat = TelegramChatItem(
        id: channelId,
        title: channelTitle?.isNotEmpty == true
            ? channelTitle!
            : context.t.ptilo.chatId(id: channelId),
        kind: widget.initialChannelSearchKind?.trim().isNotEmpty == true
            ? TelegramChatKind.fromWire(widget.initialChannelSearchKind)
            : TelegramChatKind.channel,
      );
    }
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

  Future<void> _openWorkInReader(
    _TelegramWorkEntry entry, {
    int page = 0,
  }) async {
    if (_readerOpen) return;
    setState(() => _readerOpen = true);
    try {
      final custom = widget.onOpenWorkInReader;
      final playback = _TelegramVideoPlaybackHandoff.take();
      if (custom != null) {
        await custom(entry.item);
        return;
      }
      // Telegram bubbles are hosted by the workspace, which owns Reader
      // presentation through onHandoffWorks and does not expose a dispatcher
      // to the embedded page. Keep direct media taps on that same route.
      final handoffWorks = widget.onHandoffWorks;
      if (widget.embedded && handoffWorks != null) {
        handoffWorks(
          await _buildTelegramReaderWorks(
            context,
            title: _workTitle(context, entry.item),
            initialItems: [entry.item],
            client: widget.client,
            workspaceController: widget.workspaceController,
            includeDiscussionMedia:
                widget.settingsStore?.boolValue(
                  'telegram.reader.includeDiscussionMedia',
                  false,
                ) ??
                false,
            playbackSurface: playback?.surface,
            playbackSurfaceWorkId: playback?.workId,
          ),
        );
        return;
      }
      final dispatcher = widget.dispatcher;
      if (dispatcher == null) return;
      await _handoffTelegramWorkToRossi(
        context,
        item: entry.item,
        initialPage: page,
        client: widget.client,
        dispatcher: dispatcher,
        workspaceController: widget.workspaceController,
        inSwimlane: widget.embedded,
        includeDiscussionMedia:
            widget.settingsStore?.boolValue(
              'telegram.reader.includeDiscussionMedia',
              false,
            ) ??
            false,
        playbackSurface: playback?.surface,
        playbackSurfaceWorkId: playback?.workId,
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

  void _saveSearchAsBubble(String query, TelegramChatItem? chat) {
    widget.workspaceController?.openTelegramSearchBubble(
      query,
      channelId: chat?.id,
      channelTitle: chat?.title,
      chatKind: chat?.kind.name,
    );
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
    final targetMessages = _messages;
    final query = _search.text.trim();
    final shouldClear = targetMessages
        ? (!_messagesLoaded || _loadedMessagesQuery != query)
        : (!_chatsLoaded || _loadedChatsQuery != query);
    setState(() {
      _busy = !targetMessages || query.isNotEmpty;
      _query = query;
      if (shouldClear) {
        if (targetMessages) {
          _messageResults = const [];
        } else {
          _chats = const [];
        }
      }
      _error = null;
    });
    if (!_busy) return;
    final client = widget.client;
    var hydratedFromCache = false;
    if (!targetMessages && query.isEmpty && _chats.isEmpty) {
      try {
        final cached = await client.socialCacheTelegramChats();
        if (!mounted || request != _request) return;
        final cachedItems = (cached['items'] as List? ?? const [])
            .whereType<Map>()
            .map((e) => Map<String, Object?>.from(e))
            .toList(growable: false);
        if (cachedItems.isNotEmpty) {
          final parsed = <TelegramChatItem>[];
          for (final item in cachedItems) {
            final chat = _toTelegramChat(item);
            if (chat.kind == TelegramChatKind.saved) _savedIds.add(chat.id);
            _titles[chat.id] = chat.title;
            _kinds[chat.id] = chat.kind;
            parsed.add(chat);
          }
          hydratedFromCache = true;
          setState(() => _chats = parsed);
        }
      } catch (_) {
        // Local cache is best-effort; proceed directly to live fetch.
      }
    }
    try {
      final result = targetMessages
          ? await client.telegramSearchMessages(query)
          : query.isEmpty
          ? await client.telegramChats()
          : await client.telegramSearchChats(query);
      if (!mounted || request != _request) return;
      final items = (result['items'] as List).cast<_Data>();
      if (targetMessages) {
        _messageResults = groupTelegramMediaMessages(
          items.map(_toTelegramMessage).toList(),
        );
        _messagesLoaded = true;
        _loadedMessagesQuery = query;
        if (query.isNotEmpty &&
            _messageResults.isNotEmpty &&
            widget.autoOpenSearchResultsInBubble) {
          _saveSearchAsBubble(query, null);
        }
      } else {
        final parsed = <TelegramChatItem>[];
        for (final item in items) {
          var chat = _toTelegramChat(item);
          if (chat.kind != TelegramChatKind.saved && item['hasPhoto'] == true) {
            try {
              final media = await client.telegramChatPhotoMedia(chat.id);
              Uint8List? avatarBytes = media.bytes;
              if (avatarBytes == null &&
                  !kIsWeb &&
                  media.path != null &&
                  media.path!.isNotEmpty) {
                final file = File(media.path!);
                if (await file.exists()) {
                  avatarBytes = await file.readAsBytes();
                }
              }
              if (avatarBytes != null && avatarBytes.isNotEmpty) {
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
        _chatsLoaded = true;
        _loadedChatsQuery = query;
      }
    } catch (e) {
      if (!mounted || request != _request) return;
      final code = _code(e);
      if (code == 'AUTHENTICATION_REQUIRED') {
        _error = code;
        _closeAllWorks();
        widget.expired();
      } else if (!hydratedFromCache) {
        _error = code;
      }
    } finally {
      if (mounted && request == _request) setState(() => _busy = false);
    }
  }

  void _selectSection(
    PtiloTelegramSection section, {
    bool forceReload = false,
  }) {
    if (_sending || (_section == section && !forceReload)) return;
    setState(() {
      _section = section;
      if (section == PtiloTelegramSection.account) {
        _accountMounted = true;
      } else if (section == PtiloTelegramSection.settings) {
        _settingsMounted = true;
      }
    });
    if (section == PtiloTelegramSection.account ||
        section == PtiloTelegramSection.settings) {
      return;
    }
    final query = _search.text.trim();
    final needsLoad =
        forceReload ||
        (section == PtiloTelegramSection.messages
            ? (query.isNotEmpty &&
                  (!_messagesLoaded || _loadedMessagesQuery != query))
            : (!_chatsLoaded || _loadedChatsQuery != query));
    if (needsLoad) {
      _load();
    }
  }

  void _selectMode(bool messages) => _selectSection(
    messages ? PtiloTelegramSection.messages : PtiloTelegramSection.chats,
  );

  void _selectChatItem(TelegramChatItem next, {int? jumpMessageId}) {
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
      _jumpMessageId = jumpMessageId;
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
            final resolved = await widget.client.telegramResolveUsername(
              username,
            );
            if (!mounted) return;
            if (resolved['id'] is int) {
              matched = _toTelegramChat(resolved);
            }
          } catch (_) {
            // Fall back to dialog search below.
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
      if (matched == null && target.telegramChatId != null && mounted) {
        final chatId = target.telegramChatId!;
        matched = TelegramChatItem(
          id: chatId,
          title: context.t.ptilo.chatId(id: chatId),
          kind: TelegramChatKind.channel,
        );
      }
      if (matched != null && mounted) {
        final messageId = target.telegramMessageId;
        final controller = widget.workspaceController;
        if (messageId != null && controller != null) {
          controller.openTelegramMessageBubble(
            chatId: matched.id,
            messageId: messageId,
            title: matched.title,
            username: matched.username,
            subtitle: matched.subtitle,
            kind: matched.kind.name,
          );
          return;
        }
        if (_section != PtiloTelegramSection.chats) {
          setState(() => _section = PtiloTelegramSection.chats);
        }
        _selectChatItem(matched, jumpMessageId: messageId);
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
        onOpenReader: ({int page = 0}) =>
            unawaited(_openWorkInReader(active, page: page)),
        presentationStyle: _presentationStyle,
        sidebarSide: _sidebarSide,
        sidebarPinned: _sidebarPinned,
        onChangeStyle: _handleChangeStyle,
        onTogglePinned: _handleTogglePinned,
        settingsStore: widget.settingsStore,
      ),
    );
  }

  void _updateLayout(VoidCallback update) => setState(update);

  @override
  Widget build(BuildContext context) => _buildChats(context);
}
