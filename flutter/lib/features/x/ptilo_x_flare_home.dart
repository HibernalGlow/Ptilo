part of 'ptilo_x_page.dart';

extension _PtiloXFlareHome on _PtiloXPageState {
  Widget _wrapWithBubbleStage(Widget body) {
    final stage = widget.bubbleStage;
    if (stage == null) return body;
    return VenireRetainedTabSwitcher(
      index: widget.bubbleFocused ? 1 : 0,
      children: [
        ExcludeFocus(excluding: widget.bubbleFocused, child: body),
        ExcludeFocus(excluding: !widget.bubbleFocused, child: stage),
      ],
    );
  }

  bool _isLiked(_XPostData item) =>
      _likedOverrides[_xPostId(item)] ?? item['favorited'] == true;

  bool _isRetweeted(_XPostData item) =>
      _retweetedOverrides[_xPostId(item)] ?? item['retweeted'] == true;

  bool _isBookmarked(_XPostData item) =>
      _bookmarkedOverrides[_xPostId(item)] ?? item['bookmarked'] == true;

  bool _isFollowed(_XPostData item) {
    final authorId = item['authorId']?.toString() ?? '';
    final id = _xPostId(item);
    if (authorId.isNotEmpty && _followedOverrides.containsKey(authorId)) {
      return _followedOverrides[authorId]!;
    }
    if (id.isNotEmpty && _followedOverrides.containsKey(id)) {
      return _followedOverrides[id]!;
    }
    return item['following'] == true || item['authorFollowing'] == true;
  }

  Future<void> _openCompose({
    PtiloXPayload? replyToPost,
    PtiloXPayload? quotePost,
  }) async {
    if (!_authenticated || !_available) return;
    await showModalBottomSheet<bool>(
      context: context,
      isScrollControlled: true,
      useSafeArea: true,
      builder: (ctx) => XComposeSheet(
        client: _x,
        replyToPost: replyToPost,
        quotePost: quotePost,
      ),
    );
  }

  void _openPostDetail(String postId, {PtiloXPayload? initialPost}) {
    if (postId.isEmpty) return;
    Navigator.of(context).push(
      MaterialPageRoute<void>(
        builder: (_) => XPostDetailView(
          client: _x,
          coreClient: widget.client,
          postId: postId,
          initialPost: initialPost,
          onOpenUser: (uid, handle) =>
              _openUserProfile(userId: uid, handle: handle),
          onReply: (p) => _openCompose(replyToPost: p),
          onQuote: (p) => _openCompose(quotePost: p),
          onOpenPost: (post) =>
              _openPostDetail(post['id']?.toString() ?? '', initialPost: post),
        ),
      ),
    );
  }

  void _openArticleReader(PtiloXPayload post) {
    final postId = post['id']?.toString() ?? '';
    if (postId.isEmpty) return;
    Navigator.of(context).push(
      MaterialPageRoute<void>(
        builder: (_) => XArticleReaderSheet(
          client: _x,
          postId: postId,
          initialTitle: post['articleTitle']?.toString(),
          initialPreview: post['articlePreview']?.toString(),
        ),
      ),
    );
  }

  void _openUserProfile({
    String? userId,
    String? handle,
    PtiloXPayload? initialUser,
  }) {
    Navigator.of(context).push(
      MaterialPageRoute<void>(
        builder: (_) => XUserProfileView(
          client: _x,
          coreClient: widget.client,
          settingsStore: widget.settingsStore,
          embedded: widget.embedded,
          userId: userId,
          handle: handle,
          initialUser: initialUser,
          onOpenPost: (post) =>
              _openPostDetail(post['id']?.toString() ?? '', initialPost: post),
          onStartDm: (_, _) {
            Navigator.of(context).pop();
            _selectSection(PtiloXSection.dm);
          },
          onHandoffPosts: (profileId, title, posts, cursor) {
            final loadPage = profileId.isEmpty
                ? null
                : (String next) async {
                    final page = await _x.userTimeline(
                      profileId,
                      tab: 'media',
                      cursor: next,
                    );
                    final rows = (page['items'] as List? ?? const [])
                        .whereType<Map>()
                        .map((post) => Map<String, Object?>.from(post))
                        .where(_xPostHasMedia)
                        .map(
                          (post) => _xPostToArtwork(
                            post,
                            liked: post['favorited'] == true,
                            followed: false,
                          ),
                        );
                    return PtiloPagedResult<PtiloArtworkItem>(
                      items: rows.toList(growable: false),
                      nextCursor: page['nextCursor'] as String?,
                    );
                  };
            widget.onHandoffWorks?.call(
              PtiloReaderWorks(
                title: title,
                items: posts.map(
                  (post) => _xPostToArtwork(
                    post,
                    liked: post['favorited'] == true,
                    followed: false,
                  ),
                ),
                loadPage: loadPage,
                cursor: cursor,
              ),
            );
          },
        ),
      ),
    );
  }

  Future<void> _openPinnableTabsSheet() async {
    unawaited(_homeTabsPresenter.loadPinnableTabs());
    await showModalBottomSheet<void>(
      context: context,
      isScrollControlled: true,
      useSafeArea: true,
      builder: (_) => XPinnableTabsSheet(presenter: _homeTabsPresenter),
    );
  }

  void _restoreCachedFeeds() {
    final accountId = _feedAccountId;
    if (accountId == null || accountId.isEmpty) return;
    var changed = false;
    for (final entry in const [
      (PtiloXSection.home, 'for_you'),
      (PtiloXSection.following, 'following'),
    ]) {
      final (section, tabId) = entry;
      if ((_feedItems[section] ?? const <_XPostData>[]).isNotEmpty) continue;
      final latest = _recommendHistory.latestBatch(accountId, tabId: tabId);
      if (latest == null || latest.items.isEmpty) continue;
      _feedItems[section] = latest.items;
      _feedCursors[section] = latest.nextCursor;
      _feedBatchMs[section] = latest.fetchedAtMs;
      changed = true;
    }
    if (changed && mounted) {
      // ignore: invalid_use_of_protected_member
      setState(() {});
    }
  }

  Future<void> _hydrateSocialCacheFeeds() async {
    final accountId = _feedAccountId;
    if (accountId == null || accountId.isEmpty) return;
    const entries = [
      (PtiloXSection.home, 'for_you'),
      (PtiloXSection.following, 'following'),
    ];
    final targets = [
      for (final entry in entries)
        if ((_feedItems[entry.$1] ?? const <_XPostData>[]).isEmpty) entry,
    ];
    if (targets.isEmpty) return;
    final results = await Future.wait([
      for (final (_, feedKey) in targets)
        _x
            .cachedTimeline(feedKey, accountId: accountId)
            .catchError((_) => const <String, Object?>{}),
    ]);
    if (!mounted || accountId != _feedAccountId) return;
    var changed = false;
    for (var i = 0; i < targets.length; i++) {
      final (section, _) = targets[i];
      if ((_feedItems[section] ?? const <_XPostData>[]).isNotEmpty) continue;
      final page = results[i];
      final rows = (page['items'] as List? ?? const [])
          .whereType<Map>()
          .map((row) => Map<String, Object?>.from(row))
          .toList(growable: false);
      if (rows.isEmpty) continue;
      _feedItems[section] = rows;
      _feedCursors[section] = page['nextCursor'] as String?;
      final fetchedAt = (page['fetchedAtMs'] as num?)?.toInt();
      if (fetchedAt != null && fetchedAt > 0) {
        _feedBatchMs[section] = fetchedAt;
      }
      changed = true;
    }
    if (changed && mounted) {
      // ignore: invalid_use_of_protected_member
      setState(() {});
    }
  }

  Future<void> _openRecommendHistorySheet() async {
    await showModalBottomSheet<void>(
      context: context,
      isScrollControlled: true,
      useSafeArea: true,
      builder: (_) => XRecommendHistorySheet(
        store: _recommendHistory,
        accountId: _sessionAccount?['id']?.toString(),
        client: widget.client,
        onRestoreBatch: (batch) {
          final targetSection = batch.tabId == 'following'
              ? PtiloXSection.following
              : PtiloXSection.home;
          // ignore: invalid_use_of_protected_member
          setState(() {
            _feedItems[targetSection] = batch.items;
            _feedCursors[targetSection] = batch.nextCursor;
            _feedBatchMs[targetSection] = batch.fetchedAtMs;
            _section = PtiloXSection.home;
          });
          _homeTabsPresenter.selectTab(
            batch.tabId == 'following' ? 'following' : 'forYou',
          );
        },
        onOpenPost: (post) =>
            _openPostDetail(post['id']?.toString() ?? '', initialPost: post),
      ),
    );
  }

  Future<void> _openDiscoverSheet() async {
    unawaited(_discoverPresenter.ensureDiscoverLoaded());
    await showModalBottomSheet<void>(
      context: context,
      isScrollControlled: true,
      useSafeArea: true,
      builder: (ctx) => SizedBox(
        height: MediaQuery.sizeOf(ctx).height * 0.78,
        child: XDiscoverPanel(
          presenter: _discoverPresenter,
          onSelectTrend: (query) {
            Navigator.of(ctx).pop();
            _selectSection(PtiloXSection.search);
            _queryInput.text = query;
            unawaited(_runQuery());
          },
          onOpenUser: (uid, handle) {
            Navigator.of(ctx).pop();
            _openUserProfile(userId: uid, handle: handle);
          },
        ),
      ),
    );
  }

  String _sectionTitle(PtiloXStrings s) => switch (_section) {
    PtiloXSection.home => s.homeTab,
    PtiloXSection.following => s.followingTab,
    PtiloXSection.search => s.searchTab,
    PtiloXSection.notifications => '通知',
    PtiloXSection.lists => '列表',
    PtiloXSection.dm => '私信',
    PtiloXSection.account => s.overviewTab,
    PtiloXSection.settings => t.ptilo.tab_settings,
  };

  Glyph _homeTabGlyph(XHomeTabKind kind) => switch (kind) {
    XHomeTabKind.forYou => AppGlyphs.sparkle,
    XHomeTabKind.following => AppGlyphs.people,
    XHomeTabKind.popular => AppGlyphs.fire,
    XHomeTabKind.bookmarks => AppGlyphs.bookmark,
    XHomeTabKind.likes => AppGlyphs.heart,
    XHomeTabKind.deviceFollow => AppGlyphs.star,
    XHomeTabKind.list => AppGlyphs.layoutList,
    XHomeTabKind.tag => AppGlyphs.globe,
  };

  void _refreshActiveContext() {
    if (_busy) return;
    if (!_hasSession || !_available ||
        (!_authenticated && _section == PtiloXSection.account)) {
      unawaited(_refreshCapabilities());
      return;
    }
    if (_section == PtiloXSection.home) {
      final tab = _homeTabsPresenter.activeTab;
      if (tab.kind == XHomeTabKind.forYou) {
        unawaited(_loadFeed(PtiloXSection.home));
      } else if (tab.kind == XHomeTabKind.following) {
        unawaited(_loadFeed(PtiloXSection.following));
      } else {
        unawaited(_homeTabsPresenter.activePresenter.refresh());
      }
      return;
    }
    if (_section == PtiloXSection.following) {
      unawaited(_loadFeed(PtiloXSection.following));
      return;
    }
    if (_section == PtiloXSection.account) {
      unawaited(_loadProfileTimeline());
      return;
    }
    unawaited(_refreshCapabilities());
  }

  /// 接入 Ptilo 统一顶部工作区宿主（同 Pixiv `PtiloTopBarPageHost`）：
  /// 单行融合站点标题锚点、连通分段标签组与可自定义页面动作组，彻底消除重复工具栏与红绿灯重叠。
  Widget _buildUnifiedTopBar(
    BuildContext context,
    PtiloXStrings s,
    double gap,
  ) {
    return ListenableBuilder(
      listenable: _homeTabsPresenter,
      builder: (context, _) {
        final showHomeTabs =
            _section == PtiloXSection.home && _hasSession && _available;
        final activeTab = _homeTabsPresenter.activeTab;
        final tabs = showHomeTabs
            ? <PtiloHeaderTabOption<String>>[
                for (final tab in _homeTabsPresenter.tabs)
                  PtiloHeaderTabOption<String>(
                    key: ValueKey('x_home_subtab_${tab.id}'),
                    value: tab.id,
                    label: tab.title,
                    iconBuilder: (selected) => GlyphIcon(
                      _homeTabGlyph(tab.kind),
                      fill: selected ? 1.0 : 0.0,
                      size: 17,
                    ),
                  ),
              ]
            : null;

        final pageActions = <PtiloHeaderActionSpec>[
          if (_section == PtiloXSection.home ||
              _section == PtiloXSection.following)
            PtiloHeaderActionSpec(
              id: 'layout',
              label: _layoutMode == PtiloFeedLayoutMode.stream
                  ? s.waterfallModeLabel
                  : s.feedModeLabel,
              tooltip: '切换布局（长按打开形态与显示样式）',
              icon: PtiloVectorIcon(
                _layoutMode == PtiloFeedLayoutMode.masonry
                    ? PtiloVectorIconData.gridView
                    : PtiloVectorIconData.listView,
                size: 18,
              ),
              onPressed: () => _setLayoutMode(
                _layoutMode == PtiloFeedLayoutMode.stream
                    ? PtiloFeedLayoutMode.masonry
                    : PtiloFeedLayoutMode.stream,
              ),
              onLongPressAnchored: widget.onOpenLayoutPopover != null
                  ? (anchorOf) => widget.onOpenLayoutPopover!(anchorOf)
                  : null,
            ),
          if (_authenticated && _available) ...[
            PtiloHeaderActionSpec(
              id: 'history',
              key: const ValueKey('x_recommend_history_btn'),
              label: '推荐历史',
              tooltip: '推荐历史',
              icon: const GlyphIcon(AppGlyphs.history, size: 18),
              onPressed: _openRecommendHistorySheet,
            ),
            PtiloHeaderActionSpec(
              id: 'discover',
              key: const ValueKey('x_discover_btn'),
              label: '发现与趋势',
              tooltip: '发现与趋势',
              icon: const GlyphIcon(AppGlyphs.compass, size: 18),
              onPressed: _openDiscoverSheet,
            ),
            PtiloHeaderActionSpec(
              id: 'compose',
              key: const ValueKey('x_compose_btn'),
              label: '发帖',
              tooltip: '发帖',
              icon: const GlyphIcon(AppGlyphs.compose, size: 18),
              onPressed: _openCompose,
            ),
            if (showHomeTabs)
              PtiloHeaderActionSpec(
                id: 'manageTabs',
                key: const ValueKey('x_manage_tabs_btn'),
                label: '管理标签',
                tooltip: '管理主页标签',
                icon: const GlyphIcon(AppGlyphs.sliders, size: 18),
                onPressed: _openPinnableTabsSheet,
                defaultPlacement: PtiloHeaderItemPlacement.overflow,
              ),
          ],
          if (widget.onOpenLayoutPopover != null)
            PtiloHeaderActionSpec(
              id: 'density',
              key: const ValueKey('x_top_layout_density_btn'),
              label: '形态与显示样式',
              tooltip: s.layoutDensityTooltip,
              icon: const GlyphIcon(AppGlyphs.sliders, size: 18),
              onPressed: () => widget.onOpenLayoutPopover!(() => null),
              defaultPlacement: PtiloHeaderItemPlacement.overflow,
            ),
          PtiloHeaderActionSpec(
            id: 'refresh',
            key: const ValueKey('x_refresh_capabilities_btn'),
            label: s.refreshCapabilities,
            tooltip: s.refreshCapabilities,
            enabled: !_busy,
            icon: const PtiloVectorIcon(PtiloVectorIconData.refresh, size: 18),
            onPressed: _busy ? null : _refreshActiveContext,
          ),
        ];

        final showBrandBar =
            widget.sidebar == null && widget.shellBuilder == null;
        return Padding(
          padding: EdgeInsets.fromLTRB(
            gap * 2,
            kPtiloDesktopHeaderInset,
            gap * 2,
            gap,
          ),
          child: PtiloTopBarPageHost<String>(
            pageId: PtiloTopBarPageIds.x,
            settingsStore: widget.settingsStore,
            pageTitle: _sectionTitle(s),
            brandTitle: s.title,
            showBrandBar: showBrandBar,
            brandLeading: widget.siteTitle,
            topBarBubble: widget.topBarBubble,
            onSync: widget.onSync,
            onOpenSettings: widget.onOpenSettings,
            onOpenSearch: () => _selectSection(PtiloXSection.search),
            onRefresh: _busy ? null : _refreshActiveContext,
            tabs: tabs,
            selectedTab: showHomeTabs ? activeTab.id : null,
            onTabChanged: showHomeTabs
                ? (id) {
                    _homeTabsPresenter.selectTab(id);
                    _restoreCachedFeeds();
                    if (widget.autoRefreshOnOpen) {
                      final next = _homeTabsPresenter.activeTab;
                      if (next.kind == XHomeTabKind.forYou &&
                          !_feedItems.containsKey(PtiloXSection.home)) {
                        unawaited(_loadFeed(PtiloXSection.home));
                      } else if (next.kind == XHomeTabKind.following &&
                          !_feedItems.containsKey(PtiloXSection.following)) {
                        unawaited(_loadFeed(PtiloXSection.following));
                      }
                    }
                  }
                : null,
            pageActionSpecs: pageActions,
            maxVisibleActions: 5,
            desktopLeading: showBrandBar
                ? null
                : PtiloWorkspaceTitleAnchor(
                    child: Padding(
                      padding: const EdgeInsetsDirectional.only(end: 8),
                      child: Row(
                        mainAxisSize: MainAxisSize.min,
                        children: [
                          const PtiloPageBadge(PtiloTopBarPageIds.x),
                          const SizedBox(width: 6),
                          Flexible(
                            child: Text(
                              _sectionTitle(s),
                              maxLines: 1,
                              overflow: TextOverflow.ellipsis,
                              style: Theme.of(context).textTheme.titleMedium
                                  ?.copyWith(fontWeight: FontWeight.w800),
                            ),
                          ),
                        ],
                      ),
                    ),
                  ),
            desktopTrailing: showBrandBar ? null : widget.desktopMoreMenu,
          ),
        );
      },
    );
  }

  Widget _buildMobileSectionSwitch(
    BuildContext context,
    PtiloXStrings s,
    double gap,
  ) {
    return ListenableBuilder(
      listenable: _notificationPresenter,
      builder: (context, _) {
        final notifUnread = _notificationPresenter.notificationsUnread;
        final dmUnread = _notificationPresenter.dmUnread;
        return Padding(
          padding: EdgeInsets.fromLTRB(gap * 2, 0, gap * 2, gap),
          child: SizedBox(
            width: double.infinity,
            child: SingleChildScrollView(
              scrollDirection: Axis.horizontal,
              child: ConnectedButtonGroup.singleSelect<PtiloXSection>(
                key: const ValueKey('x_mobile_section_switch'),
                size: ConnectedButtonSize.xs,
                height: 36,
                selected: _section,
                options: [
                  ConnectedButtonOption<PtiloXSection>(
                    value: PtiloXSection.home,
                    label: Text(s.homeTab),
                    icon: GlyphIcon(
                      AppGlyphs.home,
                      fill: _section == PtiloXSection.home ? 1.0 : 0.0,
                      size: 16,
                    ),
                  ),
                  ConnectedButtonOption<PtiloXSection>(
                    value: PtiloXSection.following,
                    label: Text(s.followingTab),
                    icon: GlyphIcon(
                      AppGlyphs.people,
                      fill: _section == PtiloXSection.following ? 1.0 : 0.0,
                      size: 16,
                    ),
                  ),
                  ConnectedButtonOption<PtiloXSection>(
                    value: PtiloXSection.search,
                    label: Text(s.searchTab),
                    icon: GlyphIcon(
                      AppGlyphs.search,
                      fill: _section == PtiloXSection.search ? 1.0 : 0.0,
                      size: 16,
                    ),
                  ),
                  ConnectedButtonOption<PtiloXSection>(
                    value: PtiloXSection.notifications,
                    label: Text(notifUnread > 0 ? '通知 ($notifUnread)' : '通知'),
                    icon: GlyphIcon(
                      AppGlyphs.bell,
                      fill: _section == PtiloXSection.notifications ? 1.0 : 0.0,
                      size: 16,
                    ),
                  ),
                  ConnectedButtonOption<PtiloXSection>(
                    value: PtiloXSection.lists,
                    label: const Text('列表'),
                    icon: GlyphIcon(
                      AppGlyphs.layoutList,
                      fill: _section == PtiloXSection.lists ? 1.0 : 0.0,
                      size: 16,
                    ),
                  ),
                  ConnectedButtonOption<PtiloXSection>(
                    value: PtiloXSection.dm,
                    label: Text(dmUnread > 0 ? '私信 ($dmUnread)' : '私信'),
                    icon: GlyphIcon(
                      AppGlyphs.comment,
                      fill: _section == PtiloXSection.dm ? 1.0 : 0.0,
                      size: 16,
                    ),
                  ),
                  ConnectedButtonOption<PtiloXSection>(
                    value: PtiloXSection.account,
                    label: Text(s.overviewTab),
                    icon: GlyphIcon(
                      AppGlyphs.account,
                      fill: _section == PtiloXSection.account ? 1.0 : 0.0,
                      size: 16,
                    ),
                  ),
                ],
                onChanged: _selectSection,
              ),
            ),
          ),
        );
      },
    );
  }

  Widget _buildFlareHomeSection(
    BuildContext context,
    PtiloXStrings s,
    double gap,
  ) {
    return ListenableBuilder(
      listenable: _homeTabsPresenter,
      builder: (context, _) {
        final activeTab = _homeTabsPresenter.activeTab;
        return switch (activeTab.kind) {
          XHomeTabKind.forYou => _buildTimelineTab(
            context,
            s,
            gap,
            PtiloXSection.home,
          ),
          XHomeTabKind.following => _buildTimelineTab(
            context,
            s,
            gap,
            PtiloXSection.following,
          ),
          _ => _buildExtendedTimelineTab(
            context,
            s,
            gap,
            _homeTabsPresenter.activePresenter,
          ),
        };
      },
    );
  }

  Widget _buildExtendedTimelineTab(
    BuildContext context,
    PtiloXStrings s,
    double gap,
    XTimelinePresenter presenter,
  ) {
    final scheme = Theme.of(context).colorScheme;
    final tt = Theme.of(context).textTheme;
    final myUserId = _sessionAccount?['id']?.toString();
    return ListenableBuilder(
      listenable: presenter,
      builder: (context, _) {
        if (presenter.loading && presenter.items.isEmpty) {
          return const Center(child: CircularProgressIndicator());
        }
        if (presenter.errorCode != null && presenter.items.isEmpty) {
          return Center(
            child: Column(
              mainAxisSize: MainAxisSize.min,
              children: [
                Text(
                  s.errorForCode(presenter.errorCode!),
                  style: tt.bodyMedium,
                ),
                const SizedBox(height: 12),
                FilledButton.tonal(
                  onPressed: presenter.refresh,
                  child: const Text('重试'),
                ),
              ],
            ),
          );
        }
        if (presenter.items.isEmpty) {
          return Center(
            child: Column(
              mainAxisSize: MainAxisSize.min,
              spacing: 10,
              children: [
                Text(
                  s.noResults,
                  style: tt.bodyMedium?.copyWith(
                    color: scheme.onSurfaceVariant,
                  ),
                ),
                FilledButton.tonalIcon(
                  onPressed: presenter.refresh,
                  icon: const GlyphIcon(AppGlyphs.refresh, size: 16),
                  label: const Text('拉取内容'),
                ),
              ],
            ),
          );
        }
        return RefreshIndicator(
          onRefresh: presenter.refresh,
          child: ListView.builder(
            padding: EdgeInsets.fromLTRB(
              gap * 2,
              gap * 2,
              gap * 2,
              gap * 2 + MediaQuery.paddingOf(context).bottom,
            ),
            itemCount: presenter.items.length + (presenter.hasMore ? 1 : 0),
            itemBuilder: (context, index) {
              if (index >= presenter.items.length) {
                return Padding(
                  padding: const EdgeInsets.symmetric(vertical: 16),
                  child: Center(
                    child: OutlinedButton(
                      onPressed: presenter.loading ? null : presenter.loadMore,
                      child: Text(
                        presenter.loading ? '加载中...' : s.loadMoreButton,
                      ),
                    ),
                  ),
                );
              }
              final item = presenter.items[index];
              final id = item['id']?.toString() ?? '';
              final authorId = item['authorId']?.toString() ?? '';
              final liked = _isLiked(item);
              final retweeted = item['retweeted'] == true;
              final bookmarked = item['bookmarked'] == true;
              final feedbackMetadata = item['feedbackMetadata']?.toString();
              final media = item['media'] is List
                  ? (item['media'] as List).whereType<Map>().toList()
                  : const <Map>[];
              final mediaUrls = (item['mediaUrls'] as List? ?? const [])
                  .whereType<String>()
                  .where((url) => url.trim().isNotEmpty)
                  .toList(growable: false);
              final mediaEntries = media.isNotEmpty
                  ? media
                  : [
                      for (final url in mediaUrls)
                        <String, Object?>{'kind': 'photo', 'previewUrl': url},
                    ];
              return Padding(
                padding: EdgeInsets.only(bottom: gap),
                child: XPostCard(
                  post: item,
                  coreClient: widget.client,
                  liked: liked,
                  retweeted: retweeted,
                  bookmarked: bookmarked,
                  isOwnPost: myUserId != null && myUserId == authorId,
                  canInteract: _canInteract,
                  mediaSlot: mediaEntries.isEmpty
                      ? null
                      : _buildTimelineMedia(context, item, mediaEntries),
                  onTapPost: id.isEmpty
                      ? null
                      : () => _openPostDetail(id, initialPost: item),
                  onOpenUser: (uid, handle) =>
                      _openUserProfile(userId: uid, handle: handle),
                  onReply: () => _openCompose(replyToPost: item),
                  onQuote: () => _openCompose(quotePost: item),
                  onRetweet: id.isEmpty
                      ? null
                      : () => presenter.toggleRetweet(id, retweeted),
                  onLike: id.isEmpty
                      ? null
                      : () => _toggleLikeOptimistic(item, presenter: presenter),
                  onBookmark: id.isEmpty
                      ? null
                      : () => presenter.toggleBookmark(id, bookmarked),
                  onVotePoll: (choice) {
                    final poll = item['poll'];
                    if (poll is Map && poll['id'] != null) {
                      final choices = poll['choices'] is List
                          ? (poll['choices'] as List).length
                          : 2;
                      unawaited(
                        _x.votePoll(
                          postId: id,
                          cardUri: poll['id'].toString(),
                          cardName: 'poll${choices}choice_text_only',
                          choice: choice,
                        ),
                      );
                    }
                  },
                  onNotInterested:
                      feedbackMetadata == null || feedbackMetadata.isEmpty
                      ? null
                      : () => presenter.markNotInterested(id, feedbackMetadata),
                  onDelete: id.isEmpty ? null : () => presenter.deletePost(id),
                  onOpenQuotedPost: (quoted) => _openPostDetail(
                    quoted['id']?.toString() ?? '',
                    initialPost: quoted,
                  ),
                  onOpenArticle: () => _openArticleReader(item),
                ),
              );
            },
          ),
        );
      },
    );
  }

  Widget _buildTimelineMedia(
    BuildContext context,
    PtiloXPayload post,
    List<Map> mediaEntries,
  ) {
    final scheme = Theme.of(context).colorScheme;
    return Column(
      crossAxisAlignment: CrossAxisAlignment.stretch,
      children: [
        for (var index = 0; index < mediaEntries.length; index++) ...[
          if (index > 0) const SizedBox(height: 8),
          _buildTimelineMediaTile(
            context,
            post,
            mediaEntries[index],
            index,
            scheme,
          ),
        ],
      ],
    );
  }

  Widget _buildTimelineMediaTile(
    BuildContext context,
    PtiloXPayload post,
    Map media,
    int index,
    ColorScheme scheme,
  ) {
    final kind = media['kind']?.toString().toLowerCase() ?? 'photo';
    final previewUrl = media['previewUrl']?.toString().trim() ?? '';
    final playbackUrl = media['playbackUrl']?.toString().trim() ?? '';
    final postId = post['id']?.toString() ?? 'post';
    final imageUrl = previewUrl.isNotEmpty ? previewUrl : playbackUrl;
    final ratio = switch ((media['width'], media['height'])) {
      (num width, num height) when width > 0 && height > 0 =>
        (width / height).clamp(0.62, 1.8).toDouble(),
      _ => 1.5,
    };

    return ClipRSuperellipse(
      borderRadius: BorderRadius.circular(12),
      child: AspectRatio(
        aspectRatio: ratio,
        child: Stack(
          fit: StackFit.expand,
          children: [
            if (imageUrl.isNotEmpty)
              PtiloAsyncImage(
                key: ValueKey('x_timeline_media_${postId}_$index'),
                url: imageUrl,
                client: widget.client,
                isThumbnail: true,
                fit: BoxFit.cover,
                fallbackTopColor: scheme.surfaceContainerHighest,
                fallbackBottomColor: scheme.surfaceContainer,
                fallbackIcon: Icons.image_not_supported_outlined,
              )
            else
              ColoredBox(
                color: scheme.surfaceContainerHighest,
                child: const GlyphIcon(AppGlyphs.brokenImage, size: 28),
              ),
            if (kind == 'video' || kind == 'animated_gif')
              Center(
                child: GlyphIcon(
                  AppGlyphs.playCircle,
                  fill: 1.0,
                  size: 52,
                  color: Colors.white.withValues(alpha: 0.92),
                ),
              ),
          ],
        ),
      ),
    );
  }
}
