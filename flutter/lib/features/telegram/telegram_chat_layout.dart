part of 'ptilo_telegram_page.dart';

extension _TelegramChatLayout on _ChatsState {
  Widget _buildChats(BuildContext context) {
    final s = context.t.ptilo;
    final uiStrings = _ptiloTelegramStrings(context);
    final scheme = Theme.of(context).colorScheme;
    final chat = _chat;
    final activeWork = _activeWork;
    final openSettings = widget.settingsBuilder != null
        ? () => _selectSection(PtiloTelegramSection.settings)
        : widget.onOpenSettings;
    final tabIndex = switch (_section) {
      PtiloTelegramSection.account => 1,
      PtiloTelegramSection.settings when widget.settingsBuilder != null => 2,
      _ => 0,
    };
    final accountPane = _accountMounted
        ? _TelegramAccountPane(
            chats: _chats,
            defaultViewMode: _defaultViewMode,
            defaultFilter: _filter,
            listPaneWidth: _listPaneWidth,
            onChangeDefaultViewMode: _setDefaultViewMode,
            onChangeDefaultFilter: _setDefaultFilter,
            linkAppearance: _linkAppearance,
            onChangeLinkAppearance: _setLinkAppearance,
            onResetListPaneWidth: () {
              _updateLayout(() => _listPaneWidth = null);
              _persistListPaneWidth();
            },
            onRefreshChats: () {
              _selectSection(PtiloTelegramSection.chats, forceReload: true);
            },
            onLogout: widget.logout,
            settingsStore: widget.settingsStore,
            topBarBubble: widget.topBarBubble,
            onSync: widget.onSync,
            onOpenGlobalSettings: openSettings,
            desktopMoreMenu: widget.desktopMoreMenu,
          )
        : const SizedBox.shrink();
    final settingsPane = (_settingsMounted && widget.settingsBuilder != null)
        ? widget.settingsBuilder!(context)
        : const SizedBox.shrink();
    final chatsBody = LayoutBuilder(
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
        void closeChat() => _updateLayout(() {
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
          showModeSwitcher:
              widget.sidebar == null && widget.shellBuilder == null,
          onSelectMode: _selectMode,
          onSelectFilter: (f) => _updateLayout(() => _filter = f),
          onSubmitSearch: _load,
          onRefresh: _load,
          onSelectChat: _selectChatItem,
          onOpenMessageWork: (msg, onSearchTag) =>
              _openWork(msg.raw, onSearchTag),
          onSaveSearchAsBubble: widget.workspaceController == null
              ? null
              : _saveSearchAsBubble,
          onMarkChatRead: (target) async {
            try {
              await widget.client.telegramMarkChatRead(target.id);
            } catch (_) {}
          },
          onPinChat: (target, pinned) async {
            try {
              await widget.client.telegramPinChat(target.id, pinned: pinned);
            } catch (_) {}
          },
          onMuteChat: (target, muted) async {
            try {
              await widget.client.telegramMuteChat(target.id, muted: muted);
            } catch (_) {}
          },
          siteTitle: widget.siteTitle,
          onLogout: (widget.sidebar == null && widget.shellBuilder == null)
              ? widget.logout
              : null,
          strings: uiStrings,
        );

        final isEmbedded =
            widget.embedded || VenireViewportScope.inSwimlaneOf(context);
        final scaffold = KeyedSubtree(
          key: _contentKey,
          child: ColoredBox(
            color: scheme.surfaceContainer,
            child: SafeArea(
              top:
                  !isEmbedded &&
                  VenireWindowChromeScope.topInsetOf(context) <= 0,
              bottom: false,
              child: LayoutBuilder(
                builder: (context, bodyConstraints) {
                  const minListWidth = 260.0;
                  final maxListWidth = (bodyConstraints.maxWidth - 340.0).clamp(
                    minListWidth,
                    560.0,
                  );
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
                              _updateLayout(() => _hoveringDivider = true),
                          onExit: (_) =>
                              _updateLayout(() => _hoveringDivider = false),
                          child: GestureDetector(
                            key: const ValueKey('telegram-split-divider'),
                            behavior: HitTestBehavior.opaque,
                            onHorizontalDragStart: (_) =>
                                _updateLayout(() => _draggingDivider = true),
                            onHorizontalDragUpdate: (details) =>
                                _updateLayout(() {
                                  _listPaneWidth =
                                      (effectiveListWidth + details.delta.dx)
                                          .clamp(minListWidth, maxListWidth);
                                }),
                            onHorizontalDragEnd: (_) {
                              _updateLayout(() => _draggingDivider = false);
                              _persistListPaneWidth();
                            },
                            onHorizontalDragCancel: () =>
                                _updateLayout(() => _draggingDivider = false),
                            onDoubleTap: () {
                              _updateLayout(() => _listPaneWidth = null);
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
                              ? Column(
                                  crossAxisAlignment:
                                      CrossAxisAlignment.stretch,
                                  children: [
                                    Padding(
                                      padding: const EdgeInsets.fromLTRB(
                                        12,
                                        8,
                                        12,
                                        8,
                                      ),
                                      child: PtiloTopBarPageHost<void>(
                                        pageId: PtiloTopBarPageIds.telegram,
                                        settingsStore: widget.settingsStore,
                                        brandTitle: s.title,
                                        desktopLeading: Row(
                                          mainAxisSize: MainAxisSize.min,
                                          children: [
                                            const GlyphIcon(
                                              AppGlyphs.comment,
                                              fill: 1.0,
                                              size: 18,
                                            ),
                                            const SizedBox(width: 8),
                                            Text(
                                              s.title,
                                              style: Theme.of(context)
                                                  .textTheme
                                                  .titleMedium
                                                  ?.copyWith(
                                                    fontWeight: FontWeight.w800,
                                                  ),
                                            ),
                                          ],
                                        ),
                                        desktopTrailing: widget.desktopMoreMenu,
                                        topBarBubble: widget.topBarBubble,
                                        onSync: widget.onSync,
                                        onOpenSettings: openSettings,
                                        onRefresh: _load,
                                        pageActionSpecs: [
                                          if (_messages &&
                                              widget.onHandoffWorks != null &&
                                              _messageResults.any(
                                                (item) => item.isMediaWork,
                                              ))
                                            PtiloHeaderActionSpec(
                                              id: 'handoff_search_results',
                                              key: const ValueKey(
                                                'telegram_global_search_handoff',
                                              ),
                                              label:
                                                  uiStrings.readerHandoffSearch,
                                              tooltip:
                                                  uiStrings.readerHandoffSearch,
                                              icon: const GlyphIcon(
                                                AppGlyphs.book,
                                                size: 18,
                                              ),
                                              onPressed: () async {
                                                final works =
                                                    await _buildTelegramReaderWorks(
                                                      context,
                                                      title: _search.text
                                                          .trim(),
                                                      initialItems:
                                                          _messageResults
                                                              .where(
                                                                (item) => item
                                                                    .isMediaWork,
                                                              )
                                                              .map(
                                                                (item) =>
                                                                    item.raw,
                                                              ),
                                                      client: widget.client,
                                                      workspaceController: widget
                                                          .workspaceController,
                                                      includeDiscussionMedia:
                                                          widget.settingsStore
                                                              ?.boolValue(
                                                                'telegram.reader.includeDiscussionMedia',
                                                                false,
                                                              ) ??
                                                          false,
                                                    );
                                                if (context.mounted) {
                                                  widget.onHandoffWorks!(works);
                                                }
                                              },
                                            ),
                                        ],
                                      ),
                                    ),
                                    Expanded(
                                      child: VenireContentSheet(
                                        margin: const EdgeInsets.only(
                                          right: 8,
                                          bottom: 8,
                                        ),
                                        bottomRadius: 28,
                                        child: Center(child: Text(s.choose)),
                                      ),
                                    ),
                                  ],
                                )
                              : _Thread(
                                  key: ValueKey(chat.id),
                                  chat: chat,
                                  availableChats: _chats,
                                  wide: wide,
                                  client: widget.client,
                                  workspaceController:
                                      widget.workspaceController,
                                  settingsStore: widget.settingsStore,
                                  topBarBubble: widget.topBarBubble,
                                  onSync: widget.onSync,
                                  onOpenSettings: openSettings,
                                  onOpenLayoutPopover:
                                      widget.onOpenLayoutPopover,
                                  desktopMoreMenu: widget.desktopMoreMenu,
                                  expired: () {
                                    _closeAllWorks();
                                    widget.expired();
                                  },
                                  onBack: detailOnly ? closeChat : null,
                                  onSending: (busy) =>
                                      _updateLayout(() => _sending = busy),
                                  onOpenWork: _openWork,
                                  onHandoffWorks: widget.onHandoffWorks,
                                  onOpenLink: _openLink,
                                  onOpenProfile:
                                      widget.workspaceController == null
                                      ? null
                                      : () => widget.workspaceController!
                                            .openTelegramProfileBubble(
                                              chatId: chat.id,
                                              title: chat.title,
                                              username: chat.username,
                                              subtitle: chat.subtitle,
                                              kind: chat.kind.name,
                                              verified: chat.verified,
                                              online: chat.online,
                                              memberCount: chat.memberCount,
                                              onlineCount: chat.onlineCount,
                                            ),
                                  onSaveSearchAsBubble:
                                      widget.workspaceController == null
                                      ? null
                                      : _saveSearchAsBubble,
                                  initialSearchQuery:
                                      widget.initialChannelSearchId == chat.id
                                      ? widget.initialChannelSearchQuery
                                      : null,
                                  autoOpenSearchResultsInBubble:
                                      widget.autoOpenSearchResultsInBubble,
                                  initialViewMode: _defaultViewMode,
                                  linkAppearance: _linkAppearance,
                                  initialJumpMessageId: _jumpMessageId,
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
                _updateLayout(() => _activeWorkId = tabId),
            onCloseDetailTab: _closeWorkById,
            onReorderDetailTabs: _reorderWorks,
            onCloseAllDetailTabs: _closeAllWorks,
            onClose: _closeActiveWork,
            onOpenArtwork: (_, {int page = 0}) {},
            onOpenTagSearch: activeWork.onSearchTag,
            onSearchTagFromMenu: activeWork.onSearchTag,
            onHandoffToRossi: (_, {int page = 0}) =>
                unawaited(_openWorkInReader(activeWork, page: page)),
            onHandoffNovel: ({
              required novelId,
              required title,
              required contentText,
              authorName,
              seriesId,
              seriesTitle,
            }) async {},
            onSwitchPreviousArtwork: activeIndex > 0
                ? () => _updateLayout(
                    () =>
                        _activeWorkId = _workKey(_works[activeIndex - 1].item),
                  )
                : null,
            onSwitchNextArtwork:
                activeIndex >= 0 && activeIndex < _works.length - 1
                ? () => _updateLayout(
                    () =>
                        _activeWorkId = _workKey(_works[activeIndex + 1].item),
                  )
                : null,
            mediaPageBuilder: (ctx, pageIndex) => _buildTelegramLiveMedia(
              ctx,
              item: activeWork.item,
              pageIndex: pageIndex,
              client: widget.client,
              active: !_readerOpen,
              onOpenReader: () =>
                  unawaited(_openWorkInReader(activeWork, page: pageIndex)),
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
            onResizeSidebarDelta: (delta) => _updateLayout(
              () => _sidebarWidth = (_sidebarWidth + delta).clamp(280.0, 820.0),
            ),
            onResizeSidebarEnd: _persistSidebarWidth,
            onClose: _closeActiveWork,
            background: scaffold,
            detail: _buildDetailShell(context, activeWork),
          );
        }
        final canHandleBack =
            !widget.bubbleFocused &&
            TickerMode.valuesOf(context).enabled &&
            (activeWork != null || detailOnly);
        return PopScope(
          canPop: !canHandleBack,
          onPopInvokedWithResult: (didPop, _) {
            if (didPop || !canHandleBack) return;
            PtiloNestedBackScope.consume(context);
            if (activeWork != null) {
              _closeActiveWork();
            } else if (detailOnly && !_sending) {
              closeChat();
            }
          },
          child: body,
        );
      },
    );
    return _siteFrame(
      context: context,
      sidebar: widget.sidebar,
      shellBuilder: widget.shellBuilder,
      embedded: widget.embedded,
      bubbleStage: widget.bubbleStage,
      bubbleFocused: widget.bubbleFocused,
      settingsStore: widget.settingsStore,
      section: _section,
      select: _selectSection,
      child: VenireRetainedTabSwitcher(
        index: tabIndex,
        children: [chatsBody, accountPane, settingsPane],
      ),
    );
  }
}
