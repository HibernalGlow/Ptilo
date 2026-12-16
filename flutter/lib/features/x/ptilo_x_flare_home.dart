part of 'ptilo_x_page.dart';

extension _PtiloXFlareHome on _PtiloXPageState {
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
          postId: postId,
          initialPost: initialPost,
          onOpenUser: (uid, handle) =>
              _openUserProfile(userId: uid, handle: handle),
          onReply: (p) => _openCompose(replyToPost: p),
          onQuote: (p) => _openCompose(quotePost: p),
          onOpenPost: (post) => _openPostDetail(
            post['id']?.toString() ?? '',
            initialPost: post,
          ),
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
          userId: userId,
          handle: handle,
          initialUser: initialUser,
          onOpenPost: (post) => _openPostDetail(
            post['id']?.toString() ?? '',
            initialPost: post,
          ),
          onStartDm: (_, _) {
            Navigator.of(context).pop();
            _selectSection(PtiloXSection.dm);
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

  Widget _buildMobileSectionSwitch(
    BuildContext context,
    PtiloXStrings s,
    double gap,
  ) {
    return Padding(
      padding: EdgeInsets.fromLTRB(gap * 2, gap, gap * 2, 0),
      child: SizedBox(
        width: double.infinity,
        child: SingleChildScrollView(
          scrollDirection: Axis.horizontal,
          child: SegmentedButton<PtiloXSection>(
            key: const ValueKey('x_mobile_section_switch'),
            segments: [
              ButtonSegment<PtiloXSection>(
                value: PtiloXSection.home,
                label: Text(s.homeTab),
                icon: const Icon(Icons.home_outlined),
              ),
              ButtonSegment<PtiloXSection>(
                value: PtiloXSection.following,
                label: Text(s.followingTab),
                icon: const Icon(Icons.people_outline),
              ),
              ButtonSegment<PtiloXSection>(
                value: PtiloXSection.search,
                label: Text(s.searchTab),
                icon: const Icon(Icons.search_rounded),
              ),
              const ButtonSegment<PtiloXSection>(
                value: PtiloXSection.notifications,
                label: Text('通知'),
                icon: Icon(Icons.notifications_outlined),
              ),
              const ButtonSegment<PtiloXSection>(
                value: PtiloXSection.lists,
                label: Text('列表'),
                icon: Icon(Icons.list_alt_outlined),
              ),
              const ButtonSegment<PtiloXSection>(
                value: PtiloXSection.dm,
                label: Text('私信'),
                icon: Icon(Icons.mail_outline_rounded),
              ),
              ButtonSegment<PtiloXSection>(
                value: PtiloXSection.account,
                label: Text(s.overviewTab),
                icon: const Icon(Icons.verified_user_outlined),
              ),
            ],
            selected: {_section},
            onSelectionChanged: (selection) => _selectSection(selection.first),
          ),
        ),
      ),
    );
  }

  Widget _buildFlareHomeSection(
    BuildContext context,
    PtiloXStrings s,
    double gap,
  ) {
    final scheme = Theme.of(context).colorScheme;
    return ListenableBuilder(
      listenable: _homeTabsPresenter,
      builder: (context, _) {
        final activeTab = _homeTabsPresenter.activeTab;
        return Column(
          children: [
            if (_authenticated && _available)
              SizedBox(
                height: 48,
                child: ListView(
                  scrollDirection: Axis.horizontal,
                  padding: EdgeInsets.symmetric(horizontal: gap * 2, vertical: 6),
                  children: [
                    for (final tab in _homeTabsPresenter.tabs) ...[
                      ChoiceChip(
                        key: ValueKey('x_home_subtab_${tab.id}'),
                        label: Text(tab.title),
                        selected: activeTab.id == tab.id,
                        onSelected: (_) {
                          _homeTabsPresenter.selectTab(tab.id);
                          if (tab.kind == XHomeTabKind.forYou &&
                              !_feedItems.containsKey(PtiloXSection.home)) {
                            unawaited(_loadFeed(PtiloXSection.home));
                          } else if (tab.kind == XHomeTabKind.following &&
                              !_feedItems.containsKey(PtiloXSection.following)) {
                            unawaited(_loadFeed(PtiloXSection.following));
                          }
                        },
                      ),
                      const SizedBox(width: 8),
                    ],
                    ActionChip(
                      key: const ValueKey('x_manage_tabs_btn'),
                      avatar: Icon(
                        Icons.tune_rounded,
                        size: 16,
                        color: scheme.primary,
                      ),
                      label: const Text('管理标签'),
                      onPressed: _openPinnableTabsSheet,
                    ),
                  ],
                ),
              ),
            Expanded(
              child: switch (activeTab.kind) {
                XHomeTabKind.forYou =>
                  _buildTimelineTab(context, s, gap, PtiloXSection.home),
                XHomeTabKind.following =>
                  _buildTimelineTab(context, s, gap, PtiloXSection.following),
                _ => _buildExtendedTimelineTab(
                  context,
                  s,
                  gap,
                  _homeTabsPresenter.activePresenter,
                ),
              },
            ),
          ],
        );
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
                Text(s.errorForCode(presenter.errorCode!), style: tt.bodyMedium),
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
            child: Text(
              s.noResults,
              style: tt.bodyMedium?.copyWith(color: scheme.onSurfaceVariant),
            ),
          );
        }
        return RefreshIndicator(
          onRefresh: presenter.refresh,
          child: ListView.builder(
            padding: EdgeInsets.all(gap * 2),
            itemCount: presenter.items.length + (presenter.hasMore ? 1 : 0),
            itemBuilder: (context, index) {
              if (index >= presenter.items.length) {
                return Padding(
                  padding: const EdgeInsets.symmetric(vertical: 16),
                  child: Center(
                    child: OutlinedButton(
                      onPressed: presenter.loading
                          ? null
                          : presenter.loadMore,
                      child: Text(presenter.loading ? '加载中...' : s.loadMoreButton),
                    ),
                  ),
                );
              }
              final item = presenter.items[index];
              final id = item['id']?.toString() ?? '';
              final author = item['author'] is Map
                  ? Map<String, Object?>.from(item['author'] as Map)
                  : const <String, Object?>{};
              final authorName =
                  author['name']?.toString() ??
                  item['authorName']?.toString() ??
                  '';
              final handle =
                  author['handle']?.toString() ??
                  item['authorHandle']?.toString() ??
                  '';
              final text = item['text']?.toString() ?? '';
              final liked = item['favorited'] == true;
              final retweeted = item['retweeted'] == true;
              final bookmarked = item['bookmarked'] == true;
              return Padding(
                padding: EdgeInsets.only(bottom: gap),
                child: Material(
                  color: scheme.surfaceContainerLow,
                  shape: RoundedSuperellipseBorder(
                    borderRadius: BorderRadius.circular(16),
                  ),
                  clipBehavior: Clip.antiAlias,
                  child: InkWell(
                    onTap: id.isEmpty
                        ? null
                        : () => _openPostDetail(id, initialPost: item),
                    child: Padding(
                      padding: EdgeInsets.all(gap * 2),
                      child: Column(
                        crossAxisAlignment: CrossAxisAlignment.start,
                        children: [
                          InkWell(
                            onTap: () => _openUserProfile(
                              userId:
                                  author['id']?.toString() ??
                                  item['authorId']?.toString(),
                              handle: handle.isEmpty ? null : handle,
                              initialUser: author.isEmpty ? null : author,
                            ),
                            child: Row(
                              children: [
                                Text(
                                  authorName.isEmpty ? '@$handle' : authorName,
                                  style: tt.titleSmall,
                                ),
                                if (handle.isNotEmpty) ...[
                                  const SizedBox(width: 6),
                                  Text(
                                    '@$handle',
                                    style: tt.bodySmall?.copyWith(
                                      color: scheme.onSurfaceVariant,
                                    ),
                                  ),
                                ],
                              ],
                            ),
                          ),
                          if (text.isNotEmpty) ...[
                            const SizedBox(height: 6),
                            Text(text, style: tt.bodyMedium),
                          ],
                          const SizedBox(height: 8),
                          Wrap(
                            spacing: 4,
                            children: [
                              IconButton(
                                visualDensity: VisualDensity.compact,
                                tooltip: '回复',
                                icon: const Icon(Icons.chat_bubble_outline, size: 18),
                                onPressed: () => _openCompose(replyToPost: item),
                              ),
                              IconButton(
                                visualDensity: VisualDensity.compact,
                                tooltip: retweeted ? '取消转推' : '转推',
                                icon: Icon(
                                  Icons.repeat_rounded,
                                  size: 18,
                                  color: retweeted ? scheme.primary : null,
                                ),
                                onPressed: id.isEmpty
                                    ? null
                                    : () => presenter.toggleRetweet(id, retweeted),
                              ),
                              IconButton(
                                visualDensity: VisualDensity.compact,
                                tooltip: liked ? '取消喜欢' : '喜欢',
                                icon: Icon(
                                  liked
                                      ? Icons.favorite_rounded
                                      : Icons.favorite_border_rounded,
                                  size: 18,
                                  color: liked ? scheme.error : null,
                                ),
                                onPressed: id.isEmpty
                                    ? null
                                    : () => presenter.toggleLike(id, liked),
                              ),
                              IconButton(
                                visualDensity: VisualDensity.compact,
                                tooltip: bookmarked ? '取消书签' : '书签',
                                icon: Icon(
                                  bookmarked
                                      ? Icons.bookmark_rounded
                                      : Icons.bookmark_border_rounded,
                                  size: 18,
                                  color: bookmarked ? scheme.primary : null,
                                ),
                                onPressed: id.isEmpty
                                    ? null
                                    : () => presenter.toggleBookmark(id, bookmarked),
                              ),
                            ],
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
      },
    );
  }
}
