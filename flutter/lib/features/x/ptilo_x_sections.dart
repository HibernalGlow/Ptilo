part of 'ptilo_x_page.dart';

extension _PtiloXSections on _PtiloXPageState {
  Widget _buildSurfaceCard(
    BuildContext context, {
    required Widget child,
    Color? color,
  }) {
    final scheme = Theme.of(context).colorScheme;
    final gap = CalmMetrics.of(context).compactRowVPadding;
    return Material(
      color: color ?? scheme.surfaceContainerLow,
      shape: RoundedSuperellipseBorder(borderRadius: BorderRadius.circular(16)),
      clipBehavior: Clip.antiAlias,
      child: Padding(padding: EdgeInsets.all(gap * 2), child: child),
    );
  }

  Widget _buildDegradedBanner(
    BuildContext context,
    PtiloXStrings s,
    double gap,
  ) {
    final scheme = Theme.of(context).colorScheme;
    final tt = Theme.of(context).textTheme;
    return _buildSurfaceCard(
      context,
      color: scheme.secondaryContainer,
      child: Row(
        key: const ValueKey('x_degraded_banner'),
        crossAxisAlignment: CrossAxisAlignment.start,
        spacing: gap * 1.5,
        children: [
          Icon(
            Icons.pause_circle_outline_rounded,
            color: scheme.onSecondaryContainer,
          ),
          Expanded(
            child: Column(
              crossAxisAlignment: CrossAxisAlignment.start,
              spacing: gap * 0.5,
              children: [
                Text(
                  s.degradedTitle,
                  style: tt.titleSmall?.copyWith(
                    color: scheme.onSecondaryContainer,
                    fontWeight: FontWeight.w700,
                  ),
                ),
                Text(
                  s.degradedBody,
                  style: tt.bodyMedium?.copyWith(
                    color: scheme.onSecondaryContainer,
                  ),
                ),
              ],
            ),
          ),
        ],
      ),
    );
  }

  Widget _buildFeedbackBanner(BuildContext context, PtiloXStrings s) {
    final scheme = Theme.of(context).colorScheme;
    if (_errorCode != null) {
      return Semantics(
        liveRegion: true,
        child: _buildSurfaceCard(
          context,
          color: scheme.errorContainer,
          child: Text(
            s.errorForCode(_errorCode!),
            key: const ValueKey('x_error_message'),
            style: TextStyle(color: scheme.onErrorContainer),
          ),
        ),
      );
    }
    if (_notice != null) {
      return Semantics(
        liveRegion: true,
        child: _buildSurfaceCard(
          context,
          color: scheme.primaryContainer,
          child: Text(
            _notice!,
            key: const ValueKey('x_notice_message'),
            style: TextStyle(color: scheme.onPrimaryContainer),
          ),
        ),
      );
    }
    return const SizedBox.shrink();
  }

  Widget _buildOverviewTab(BuildContext context, PtiloXStrings s, double gap) {
    final scheme = Theme.of(context).colorScheme;
    final tt = Theme.of(context).textTheme;
    final capabilities = [
      (s.capSearchPosts, _cap('searchPosts')),
      (s.capSearchUsers, _cap('searchUsers')),
      (s.capUserTimeline, _cap('userTimeline')),
      (s.capLike, _cap('like')),
      (s.capFollow, _cap('follow')),
    ];
    return Center(
      child: ConstrainedBox(
        constraints: const BoxConstraints(maxWidth: 960),
        child: ListView(
          padding: EdgeInsets.fromLTRB(
            gap * 2,
            gap * 2,
            gap * 2,
            gap * 2 + MediaQuery.paddingOf(context).bottom,
          ),
          children: [
            if (_capabilities != null && !_available) ...[
              _buildDegradedBanner(context, s, gap),
              SizedBox(height: gap * 1.5),
            ],
            if (_errorCode != null || _notice != null) ...[
              _buildFeedbackBanner(context, s),
              SizedBox(height: gap * 1.5),
            ],
            if (_sessionAccount != null) ...[
              _buildSurfaceCard(
                context,
                child: Row(
                  crossAxisAlignment: CrossAxisAlignment.start,
                  children: [
                    if ((_sessionAccount!['profileImageUrl'] as String?)
                        case final String avatar when avatar.isNotEmpty)
                      Padding(
                        padding: EdgeInsets.only(right: gap * 1.5),
                        child: ClipOval(
                          child: SizedBox.square(
                            dimension: 56,
                            child: PtiloAsyncImage(
                              url: avatar,
                              client: widget.client,
                              isThumbnail: true,
                              fallbackIcon: Icons.person_outline_rounded,
                            ),
                          ),
                        ),
                      ),
                    Expanded(
                      child: Column(
                        crossAxisAlignment: CrossAxisAlignment.start,
                        spacing: gap / 2,
                        children: [
                          Text(
                            s.profileTitle,
                            style: tt.titleMedium,
                            key: const ValueKey('x_profile_title'),
                          ),
                          Text(
                            '${_sessionAccount!['name'] ?? ''} '
                            '(@${_sessionAccount!['handle'] ?? ''})',
                            style: tt.bodyMedium,
                            key: const ValueKey('x_profile_identity'),
                          ),
                          if ((_sessionAccount!['description'] as String?)
                              case final String description
                              when description.isNotEmpty)
                            Text(description, style: tt.bodySmall),
                        ],
                      ),
                    ),
                  ],
                ),
              ),
              SizedBox(height: gap),
              Wrap(
                spacing: gap,
                runSpacing: gap,
                alignment: WrapAlignment.spaceBetween,
                crossAxisAlignment: WrapCrossAlignment.center,
                children: [
                  Text(s.profileTimelineTitle, style: tt.titleMedium),
                  _buildViewModeBar(
                    context,
                    s,
                    refreshKey: const ValueKey('x_profile_refresh'),
                    canRefresh: _cap('userTimeline'),
                    onRefresh: () => _loadProfileTimeline(),
                  ),
                ],
              ),
              SizedBox(height: gap),
              if (!_cap('userTimeline'))
                _buildSurfaceCard(
                  context,
                  child: Text(s.degradedSearchHint, style: tt.bodyMedium),
                )
              else if (_profileItems.isEmpty &&
                  _profileLoaded &&
                  !_busy &&
                  _errorCode == null)
                _buildSurfaceCard(
                  context,
                  child: Text(s.noResults, style: tt.bodyMedium),
                )
              else if (_profileItems.isNotEmpty)
                _buildEmbeddedPostsCollection(
                  context,
                  s,
                  _profileItems,
                  gap,
                  sourcePrefix: 'x_profile',
                ),
              if (_profileCursor != null && _profileCursor!.isNotEmpty) ...[
                SizedBox(height: gap),
                OutlinedButton(
                  key: const ValueKey('x_profile_load_more'),
                  onPressed: _busy
                      ? null
                      : () => _loadProfileTimeline(append: true),
                  child: Text(s.loadMoreButton),
                ),
              ],
              SizedBox(height: gap),
            ],
            _buildSurfaceCard(
              context,
              child: Column(
                crossAxisAlignment: CrossAxisAlignment.start,
                spacing: gap,
                children: [
                  Text(s.sessionSectionTitle, style: tt.titleMedium),
                  Wrap(
                    spacing: gap,
                    runSpacing: gap,
                    children: [
                      Chip(
                        key: const ValueKey('x_auth_status_chip'),
                        avatar: Icon(
                          _authenticated
                              ? Icons.check_circle_outline_rounded
                              : _hasSession
                              ? Icons.sync_rounded
                              : Icons.lock_outline_rounded,
                          size: 18,
                        ),
                        label: Text(
                          _authenticated
                              ? s.sessionAuthenticated
                              : _hasSession
                              ? s.sessionNeedsVerification
                              : s.sessionNotAuthenticated,
                        ),
                      ),
                      Chip(
                        key: const ValueKey('x_transport_chip'),
                        label: Text('${s.transportLabel}: $_transport'),
                      ),
                    ],
                  ),
                  if (_sessionAccount != null)
                    Text(
                      '${s.accountLabel}: ${_sessionAccount!['name'] ?? ''} '
                      '(@${_sessionAccount!['handle'] ?? ''})',
                      key: const ValueKey('x_verified_account'),
                      style: tt.bodyMedium,
                    )
                  else if (_hasSession)
                    Text(
                      s.sessionNeedsVerification,
                      key: const ValueKey('x_account_unverified'),
                      style: tt.bodySmall?.copyWith(
                        color: scheme.onSurfaceVariant,
                      ),
                    ),
                  Text(
                    s.capabilitiesTitle,
                    style: tt.labelLarge?.copyWith(
                      color: scheme.onSurfaceVariant,
                    ),
                  ),
                  ListenableBuilder(
                    listenable: _accountsPresenter,
                    builder: (context, _) {
                      final slots = _accountsPresenter.slots;
                      if (slots.isEmpty) return const SizedBox.shrink();
                      final activeId = _sessionAccount?['id']?.toString();
                      return Column(
                        crossAxisAlignment: CrossAxisAlignment.start,
                        spacing: gap * 0.75,
                        children: [
                          Text(
                            '已记录账号 (${slots.length})',
                            style: tt.labelLarge?.copyWith(
                              color: scheme.onSurfaceVariant,
                            ),
                          ),
                          Wrap(
                            spacing: gap,
                            runSpacing: gap,
                            children: [
                              for (final slot in slots)
                                InputChip(
                                  key: ValueKey('x_account_slot_${slot.handle}'),
                                  selected: slot.id == activeId,
                                  label: Text('@${slot.handle}'),
                                  onPressed: () {
                                    if (slot.id == activeId) {
                                      _openUserProfile(
                                        userId: slot.id,
                                        handle: slot.handle,
                                      );
                                    } else if (_isDesktop &&
                                        slot.browserProfileId != null) {
                                      _selectedProfileId = slot.browserProfileId;
                                      unawaited(_importFromBrowser());
                                    }
                                  },
                                  onDeleted: () => _accountsPresenter.removeSlot(
                                    slot.id.isNotEmpty ? slot.id : slot.handle,
                                  ),
                                ),
                            ],
                          ),
                        ],
                      );
                    },
                  ),
                  Wrap(
                    spacing: gap,
                    runSpacing: gap,
                    children: [
                      for (final (label, ok) in capabilities)
                        Chip(
                          avatar: Icon(
                            ok ? Icons.check_rounded : Icons.block_rounded,
                            size: 16,
                            color: ok
                                ? scheme.primary
                                : scheme.onSurfaceVariant,
                          ),
                          label: Text(
                            '$label · ${ok ? s.capAvailable : s.capUnavailable}',
                          ),
                        ),
                    ],
                  ),
                ],
              ),
            ),
            if (_isDesktop) ...[
              SizedBox(height: gap * 1.5),
              _buildSurfaceCard(
                context,
                child: Column(
                  crossAxisAlignment: CrossAxisAlignment.stretch,
                  spacing: gap * 1.5,
                  children: [
                    Text(s.browserLoginTitle, style: tt.titleMedium),
                    Text(
                      s.browserLoginNotice,
                      style: tt.bodySmall?.copyWith(
                        color: scheme.onSurfaceVariant,
                      ),
                    ),
                    if (_browserProfiles.isNotEmpty)
                      DropdownButtonFormField<String?>(
                        key: const ValueKey('x_browser_profile_dropdown'),
                        initialValue: _selectedProfileId,
                        isExpanded: true,
                        decoration: venireInputDecoration(context),
                        items: [
                          DropdownMenuItem<String?>(
                            value: null,
                            child: Text(s.browserProfileAuto),
                          ),
                          for (final profile in _browserProfiles)
                            DropdownMenuItem<String?>(
                              value: profile['id']?.toString(),
                              child: Text(
                                profile['displayLabel']?.toString() ??
                                    profile['id']?.toString() ??
                                    '',
                              ),
                            ),
                        ],
                        onChanged: _busy
                            ? null
                            : (value) =>
                                  setState(() => _selectedProfileId = value),
                      ),
                    Wrap(
                      spacing: gap,
                      runSpacing: gap,
                      children: [
                        OutlinedButton.icon(
                          key: const ValueKey('x_open_browser_btn'),
                          onPressed: _busy ? null : _openLoginInBrowser,
                          icon: const Icon(Icons.open_in_browser_rounded),
                          label: Text(s.openBrowserButton),
                        ),
                        FilledButton.icon(
                          key: const ValueKey('x_import_from_browser_btn'),
                          onPressed: _busy ? null : _importFromBrowser,
                          icon: const Icon(Icons.auto_fix_high_rounded),
                          label: Text(s.importFromBrowserButton),
                        ),
                      ],
                    ),
                  ],
                ),
              ),
            ],
            SizedBox(height: gap * 1.5),
            _buildSurfaceCard(
              context,
              child: Column(
                crossAxisAlignment: CrossAxisAlignment.stretch,
                spacing: gap * 1.5,
                children: [
                  Text(s.importTitle, style: tt.titleMedium),
                  Text(
                    s.importNotice,
                    style: tt.bodySmall?.copyWith(
                      color: scheme.onSurfaceVariant,
                    ),
                  ),
                  TextField(
                    key: const ValueKey('x_cookie_json_input'),
                    controller: _cookieInput,
                    enabled: !_busy,
                    minLines: 2,
                    maxLines: 4,
                    enableIMEPersonalizedLearning: false,
                    autocorrect: false,
                    enableSuggestions: false,
                    decoration: venireInputDecoration(
                      context,
                      labelText: s.importLabel,
                      hintText: s.importHint,
                    ),
                  ),
                  ValueListenableBuilder<TextEditingValue>(
                    valueListenable: _cookieInput,
                    builder: (_, value, child) => FilledButton(
                      key: const ValueKey('x_import_session_btn'),
                      onPressed: _busy || value.text.trim().isEmpty
                          ? null
                          : _importSession,
                      child: child,
                    ),
                    child: Text(s.importButton),
                  ),
                ],
              ),
            ),
            SizedBox(height: gap * 1.5),
            _buildSurfaceCard(
              context,
              child: Column(
                crossAxisAlignment: CrossAxisAlignment.start,
                spacing: gap * 1.5,
                children: [
                  Text(s.syncSectionTitle, style: tt.titleMedium),
                  Text(
                    s.syncNotice,
                    style: tt.bodySmall?.copyWith(
                      color: scheme.onSurfaceVariant,
                    ),
                  ),
                  Wrap(
                    spacing: gap,
                    runSpacing: gap,
                    children: [
                      FilledButton.tonalIcon(
                        key: const ValueKey('x_push_session_btn'),
                        onPressed: _busy || !_hasSession ? null : _pushSession,
                        icon: const Icon(Icons.cloud_upload_outlined),
                        label: Text(s.pushButton),
                      ),
                      FilledButton.tonalIcon(
                        key: const ValueKey('x_pull_session_btn'),
                        onPressed: _busy ? null : _pullSession,
                        icon: const Icon(Icons.cloud_download_outlined),
                        label: Text(s.pullButton),
                      ),
                      OutlinedButton.icon(
                        key: const ValueKey('x_revoke_session_btn'),
                        onPressed: _busy || !_hasSession
                            ? null
                            : _revokeSession,
                        icon: const Icon(Icons.logout_rounded),
                        label: Text(s.revokeButton),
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
  }

  Widget _buildSearchTab(BuildContext context, PtiloXStrings s, double gap) {
    final tt = Theme.of(context).textTheme;
    final scheme = Theme.of(context).colorScheme;
    final onlineReady = _available && _authenticated;
    return Center(
      child: ConstrainedBox(
        constraints: const BoxConstraints(maxWidth: 960),
        child: ListView(
          padding: EdgeInsets.fromLTRB(
            gap * 2,
            gap * 2,
            gap * 2,
            gap * 2 + MediaQuery.paddingOf(context).bottom,
          ),
          children: [
            if (!_available) ...[
              _buildDegradedBanner(context, s, gap),
              SizedBox(height: gap * 1.5),
            ] else if (!_authenticated) ...[
              _buildSurfaceCard(
                context,
                color: scheme.secondaryContainer,
                child: Text(
                  _hasSession
                      ? s.sessionNeedsVerification
                      : s.signInRequiredSearchHint,
                  style: tt.bodyMedium?.copyWith(
                    color: scheme.onSecondaryContainer,
                  ),
                ),
              ),
              SizedBox(height: gap * 1.5),
            ],
            if (_errorCode != null || _notice != null) ...[
              _buildFeedbackBanner(context, s),
              SizedBox(height: gap * 1.5),
            ],
            _buildSurfaceCard(
              context,
              child: Column(
                crossAxisAlignment: CrossAxisAlignment.stretch,
                spacing: gap * 1.5,
                children: [
                  Wrap(
                    spacing: gap,
                    runSpacing: gap,
                    alignment: WrapAlignment.spaceBetween,
                    crossAxisAlignment: WrapCrossAlignment.center,
                    children: [
                      SegmentedButton<_XSearchMode>(
                        key: const ValueKey('x_search_mode_switch'),
                        segments: [
                          ButtonSegment(
                            value: _XSearchMode.posts,
                            label: Text(s.searchPostsMode),
                          ),
                          ButtonSegment(
                            value: _XSearchMode.users,
                            label: Text(s.searchUsersMode),
                          ),
                          ButtonSegment(
                            value: _XSearchMode.timeline,
                            label: Text(s.userTimelineMode),
                          ),
                        ],
                        selected: {_searchMode},
                        onSelectionChanged: (selection) => setState(() {
                          _searchMode = selection.first;
                          _items = const [];
                          _nextCursor = null;
                          _queryCompleted = false;
                          _errorCode = null;
                          _notice = null;
                        }),
                      ),
                      if (_searchMode != _XSearchMode.users)
                        _buildViewModeBar(context, s),
                    ],
                  ),
                  if (_searchMode == _XSearchMode.posts)
                    Wrap(
                      spacing: 8,
                      children: [
                        for (final entry in const [
                          ('Top', '热门'),
                          ('Latest', '最新'),
                          ('Media', '媒体'),
                        ])
                          ChoiceChip(
                            key: ValueKey('x_search_product_${entry.$1}'),
                            label: Text(entry.$2),
                            selected: _searchProduct == entry.$1,
                            onSelected: (_) {
                              _searchProduct = entry.$1;
                              if (_queryInput.text.trim().isNotEmpty) {
                                unawaited(_runQuery());
                              } else {
                                setState(() {});
                              }
                            },
                          ),
                      ],
                    ),
                  ListenableBuilder(
                    listenable: _discoverPresenter,
                    builder: (context, _) {
                      final history = _discoverPresenter.history;
                      if (history.isEmpty) return const SizedBox.shrink();
                      return Wrap(
                        spacing: 6,
                        runSpacing: 6,
                        crossAxisAlignment: WrapCrossAlignment.center,
                        children: [
                          for (final h in history)
                            InputChip(
                              label: Text(h),
                              onPressed: () {
                                _queryInput.text = h;
                                unawaited(_runQuery());
                              },
                              onDeleted: () =>
                                  _discoverPresenter.removeHistory(h),
                            ),
                          TextButton(
                            onPressed: _discoverPresenter.clearHistory,
                            child: const Text('清空历史'),
                          ),
                        ],
                      );
                    },
                  ),
                  TextField(
                    key: const ValueKey('x_search_query_input'),
                    controller: _queryInput,
                    enabled: onlineReady && !_busy,
                    decoration: venireInputDecoration(
                      context,
                      labelText: _searchMode == _XSearchMode.timeline
                          ? s.userIdLabel
                          : s.searchQueryLabel,
                      prefixIcon: const Icon(Icons.search_rounded),
                    ),
                    onSubmitted: (_) => _runQuery(),
                    onChanged: (_) => setState(() {
                      _items = const [];
                      _nextCursor = null;
                      _queryCompleted = false;
                      _errorCode = null;
                      _notice = null;
                    }),
                  ),
                  ValueListenableBuilder<TextEditingValue>(
                    valueListenable: _queryInput,
                    builder: (_, value, child) => FilledButton(
                      key: const ValueKey('x_search_submit_btn'),
                      onPressed:
                          _canRunCurrentQuery && value.text.trim().isNotEmpty
                          ? () => _runQuery()
                          : null,
                      child: child,
                    ),
                    child: Text(s.searchButton),
                  ),
                  if (!_available)
                    Text(
                      s.degradedSearchHint,
                      style: tt.bodySmall?.copyWith(
                        color: scheme.onSurfaceVariant,
                      ),
                    ),
                ],
              ),
            ),
            SizedBox(height: gap * 1.5),
            if (_items.isEmpty && onlineReady && !_busy && _queryCompleted)
              Center(
                child: Padding(
                  padding: EdgeInsets.all(gap * 2),
                  child: Text(
                    s.noResults,
                    style: tt.bodyMedium?.copyWith(
                      color: scheme.onSurfaceVariant,
                    ),
                  ),
                ),
              ),
            if (_items.isEmpty && onlineReady && !_busy && !_queryCompleted)
              _buildSurfaceCard(
                context,
                child: Column(
                  crossAxisAlignment: CrossAxisAlignment.start,
                  spacing: gap,
                  children: [
                    Text(s.searchPrompt, style: tt.titleMedium),
                    Text(
                      s.searchPromptBody,
                      style: tt.bodyMedium?.copyWith(
                        color: scheme.onSurfaceVariant,
                      ),
                    ),
                  ],
                ),
              ),
            if (_items.isNotEmpty)
              if (_searchMode == _XSearchMode.users)
                for (final item in _items) ...[
                  _buildUserResultCard(context, s, item),
                  SizedBox(height: gap),
                ]
              else
                _buildEmbeddedPostsCollection(
                  context,
                  s,
                  _items,
                  gap,
                  sourcePrefix: 'x_search',
                ),
            if (_nextCursor != null && _nextCursor!.isNotEmpty && onlineReady)
              Padding(
                padding: EdgeInsets.only(top: gap),
                child: OutlinedButton(
                  key: const ValueKey('x_load_more_btn'),
                  onPressed: _busy ? null : () => _runQuery(append: true),
                  child: Text(s.loadMoreButton),
                ),
              ),
          ],
        ),
      ),
    );
  }

  Widget _buildUserResultCard(
    BuildContext context,
    PtiloXStrings s,
    _XPostData item,
  ) {
    final tt = Theme.of(context).textTheme;
    final scheme = Theme.of(context).colorScheme;
    final id = _xPostId(item);
    final handle = item['handle']?.toString() ?? '';
    final name = item['name']?.toString() ?? handle;
    final followed = _isFollowed(item);
    return _buildSurfaceCard(
      context,
      child: Row(
        children: [
          Expanded(
            child: InkWell(
              borderRadius: BorderRadius.circular(8),
              onTap: () => _openUserProfile(
                userId: id,
                handle: handle.isEmpty ? null : handle,
                initialUser: item,
              ),
              child: Column(
                crossAxisAlignment: CrossAxisAlignment.start,
                spacing: 2,
                children: [
                  Text(name, style: tt.titleSmall),
                  if (handle.isNotEmpty)
                    Text(
                      '@$handle',
                      style: tt.bodySmall?.copyWith(
                        color: scheme.onSurfaceVariant,
                      ),
                    ),
                ],
              ),
            ),
          ),
          TextButton(
            key: ValueKey('x_view_timeline_btn_$id'),
            onPressed: !_canInteract || id.isEmpty || !_cap('userTimeline')
                ? null
                : () {
                    setState(() {
                      _searchMode = _XSearchMode.timeline;
                      _queryInput.text = id;
                    });
                    unawaited(_runQuery());
                  },
            child: Text(s.viewTimelineAction),
          ),
          FilledButton.tonal(
            key: ValueKey('x_follow_btn_$id'),
            onPressed: !_canInteract || id.isEmpty || !_cap('follow')
                ? null
                : () => _performAction(
                    followed ? PtiloXAction.unfollow : PtiloXAction.follow,
                    id,
                  ),
            child: Text(followed ? s.unfollowAction : s.followAction),
          ),
        ],
      ),
    );
  }
}
