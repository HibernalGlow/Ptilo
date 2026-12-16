part of 'ptilo_workspace_controller.dart';

extension PtiloSearchBubbles on PtiloWorkspaceController {
  /// Opens one Telegram message in a dedicated profile-style bubble.
  /// The workspace key includes the message so an existing chat bubble cannot
  /// swallow a link to a different post in that same chat.
  void openTelegramMessageBubble({
    required int chatId,
    required int messageId,
    required String title,
    String? username,
    String? subtitle,
    String kind = 'channel',
  }) {
    if (chatId == 0 || messageId <= 0) return;
    final workspaceId = 'telegram_message:$chatId:$messageId';
    if (bubbles.workspaces.any((w) => w.workspaceId == workspaceId)) {
      bubbles.selectWorkspace(workspaceId);
      return;
    }
    final cleanTitle = title.trim().isEmpty ? 'Chat $chatId' : title.trim();
    bubbles.openCustomWorkspace(
      workspaceId: workspaceId,
      displayTitle: cleanTitle,
      customKind: 'telegram_profile',
      preferredWindowMode: WorkspaceWindowMode.floating,
      metadata: {
        'chatId': '$chatId',
        'messageId': '$messageId',
        'title': cleanTitle,
        if (username != null && username.trim().isNotEmpty)
          'username': username.trim(),
        if (subtitle != null && subtitle.trim().isNotEmpty)
          'subtitle': subtitle.trim(),
        'kind': kind,
      },
    );
  }

  void selectTelegramSearchBubble(String workspaceId) {
    if (!workspaceId.startsWith('telegram_search:')) return;
    bubbles.selectWorkspace(workspaceId, collapseBar: true);
    if (bubbles.windowMode != WorkspaceWindowMode.floating) {
      bubbles.setWindowMode(WorkspaceWindowMode.floating);
    }
  }

  void openTelegramSearchBubble(
    String query, {
    int? channelId,
    String? channelTitle,
    String? chatKind,
  }) {
    final clean = query.trim();
    if (clean.isEmpty) return;
    final isChannelSearch = channelId != null;
    final encodedQuery = base64Url
        .encode(utf8.encode(clean))
        .replaceAll('=', '');
    final scope = isChannelSearch ? 'channel:$channelId' : 'global';
    final workspaceId = 'telegram_search:$scope:$encodedQuery';
    final title = channelTitle?.trim();
    if (bubbles.workspaces.any((w) => w.workspaceId == workspaceId)) {
      bubbles.selectWorkspace(workspaceId);
      return;
    }
    bubbles.openCustomWorkspace(
      workspaceId: workspaceId,
      displayTitle: clean,
      customKind: 'telegram_search',
      preferredWindowMode: WorkspaceWindowMode.fullscreen,
      metadata: {
        'scope': isChannelSearch ? 'channel' : 'global',
        'query': clean,
        if (channelId != null) 'chatId': '$channelId',
        if (title?.isNotEmpty == true) 'chatTitle': title!,
        if (chatKind != null && chatKind.trim().isNotEmpty)
          'chatKind': chatKind.trim(),
        'subtitle': title?.isNotEmpty == true ? title! : 'Telegram',
      },
    );
  }

  /// 在独立气泡中打开 Telegram 用户 / 群组 / 频道主页（与 Pixiv 画师气泡一致）。
  void openTelegramProfileBubble({
    required int chatId,
    required String title,
    String? username,
    String? subtitle,
    String kind = 'user',
    bool verified = false,
    bool online = false,
    int? memberCount,
    int? onlineCount,
  }) {
    final cleanTitle = title.trim().isEmpty ? 'Chat $chatId' : title.trim();
    final id = 'telegram_profile:$chatId';
    if (bubbles.workspaces.any((w) => w.workspaceId == id)) {
      bubbles.selectWorkspace(id);
      return;
    }
    bubbles.openCustomWorkspace(
      workspaceId: id,
      displayTitle: cleanTitle,
      customKind: 'telegram_profile',
      preferredWindowMode: WorkspaceWindowMode.floating,
      metadata: {
        'chatId': '$chatId',
        'title': cleanTitle,
        if (username != null && username.trim().isNotEmpty)
          'username': username.trim(),
        if (subtitle != null && subtitle.trim().isNotEmpty)
          'subtitle': subtitle.trim(),
        'kind': kind,
        if (verified) 'verified': 'true',
        if (online) 'online': 'true',
        if (memberCount != null) 'memberCount': '$memberCount',
        if (onlineCount != null) 'onlineCount': '$onlineCount',
      },
    );
  }

  void openDetailTagSearch(String tag, PtiloArtworkItem artwork) {
    final query = tag.trim().replaceFirst(RegExp(r'^#+'), '').trim();
    if (query.isEmpty) return;
    final mode = artwork.mediaType == PtiloMediaLens.novel ? 2 : 0;
    final source = activeSearchSourceId;
    final id = 'search_tag:$source:$mode:$query';
    if (bubbles.workspaces.any((w) => w.workspaceId == id)) {
      bubbles.selectWorkspace(id);
      return;
    }
    bubbles.openCustomWorkspace(
      workspaceId: id,
      displayTitle: query,
      customKind: 'search_query',
      preferredWindowMode: WorkspaceWindowMode.floating,
      metadata: {'query': query, 'sourceId': source, 'mode': '$mode'},
    );
  }

  /// 在独立浮动气泡中以 Pixiv 画师检索模式搜索指定画师名。
  void openPixivArtistSearch(String query) {
    final clean = query.trim();
    if (clean.isEmpty) return;
    final id = 'search_artist:pixiv:$clean';
    if (bubbles.workspaces.any((w) => w.workspaceId == id)) {
      bubbles.selectWorkspace(id);
      return;
    }
    bubbles.openCustomWorkspace(
      workspaceId: id,
      displayTitle: clean,
      customKind: 'search_query',
      preferredWindowMode: WorkspaceWindowMode.floating,
      metadata: {'query': clean, 'sourceId': 'pixiv', 'mode': '1'},
    );
  }

  PtiloWorkspaceController createBubbleSearch(WorkspaceBubbleItem item) {
    final source = item.metadata['sourceId'] ?? '';
    final mode = int.tryParse(item.metadata['mode'] ?? '') ?? 0;
    final search = PtiloWorkspaceController._search(workspace)
      ..activeSearchSourceId = source.isEmpty ? activeSearchSourceId : source
      ..searchMode = mode.clamp(0, 2)
      ..searchQuery = item.metadata['query'] ?? ''
      ..searchSort = searchSort
      ..searchTarget = searchTarget
      ..searchTimeRange = searchTimeRange
      ..searchStartDate = searchStartDate
      ..searchEndDate = searchEndDate
      ..searchHideAi = searchHideAi
      ..searchHideR18 = searchHideR18
      ..searchHideBookmarked = searchHideBookmarked
      ..searchApplyMutes = searchApplyMutes
      ..searchHistory.addAll(searchHistory)
      ..pinnedKeywords.addAll(pinnedKeywords)
      ..searchPresets.addAll(searchPresets)
      ..activeSearchPresetId = activeSearchPresetId
      ..syncSearchWorkspace();
    return search;
  }

  void syncSearchWorkspace() {
    final owner = _owner;
    if (owner == null) return;
    authStatus = owner.authStatus;
    accounts = owner.accounts;
    mutedTags = owner.mutedTags;
    hideBookmarkedInSearch = owner.hideBookmarkedInSearch;
    trendingTags = owner.trendingTags;
  }

  void startBubbleSearch() {
    if (_disposed) return;
    if (activeSearchSourceId != workspace.activeSearchSourceId) {
      unawaited(reloadSearchHistoryForActiveSource());
    }
    setSearchQuery(searchQuery, triggerExternal: false);
    unawaited(executeRemoteSearch());
  }
}
