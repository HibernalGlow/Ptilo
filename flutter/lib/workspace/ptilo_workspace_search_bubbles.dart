part of 'ptilo_workspace_controller.dart';

extension PtiloSearchBubbles on PtiloWorkspaceController {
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
