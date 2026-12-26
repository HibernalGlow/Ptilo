part of 'ptilo_workspace_controller.dart';

extension _PtiloWorkspaceHydration on PtiloWorkspaceController {
  Future<void> _hydrateWorkspace() async {
    isBootstrapping = true;
    lastBackendError = null;
    _notifyWorkspaceListeners();

    try {
      await client.connect();
      capabilities = await client.getCapabilities();
      await _safeCall(() => sourceCapabilities.load(client));
      authStatus = await _safeCall(() => client.getAuthStatus());
      final loadedAccounts = await _safeCall(() => client.listAccounts());
      accounts = loadedAccounts ?? accounts;
      if (loadedAccounts != null) await syncQuickReviewForActiveAccount();
      final activeAid = activeAccountId;
      final remoteKeepKeys = await _safeCall(
        () => client.listKeptKeys(accountId: activeAid),
      );
      keptKeys.clear();
      keptIds.clear();
      if (remoteKeepKeys != null) {
        keptKeys.addAll(remoteKeepKeys);
        for (final key in remoteKeepKeys) {
          if (key.startsWith('pixiv:')) {
            final parsed = int.tryParse(key.substring('pixiv:'.length));
            if (parsed != null) keptIds.add(parsed);
          }
        }
      }
      final remoteWatchLater = await _safeCall(
        () => client.listWatchLater(accountId: activeAid),
      );
      watchLaterItems = remoteWatchLater ?? const [];
      const layoutDestinations = [
        'discover',
        'following',
        'artist',
        'library',
        'downloads',
        'watchLater',
        'r18',
        'search',
        'ranking',
        'recommendations',
        'recommendationHistory',
        'localRankingPresets',
      ];
      final layoutResults = await Future.wait([
        for (final dest in layoutDestinations)
          _safeCall(() => client.getFeedLayoutModeRust(dest)),
      ]);
      for (var i = 0; i < layoutDestinations.length; i++) {
        final dest = layoutDestinations[i];
        final modeName = layoutResults[i]?['layoutMode'] as String?;
        if (modeName != null) {
          for (final m in PtiloFeedLayoutMode.values) {
            if (m.name == modeName) {
              // 旧版本持久化的 grid：除本地热度榜预设列表外一律回落为瀑布流。
              layoutModesByDestination[dest] =
                  dest == kPtiloPresetGalleryDestination ? m : m.normalized;
              break;
            }
          }
        }
      }
      final timelineRes = await _safeCall(() => client.getTimelineConfigRust());
      final rawTimelineConfigs = timelineRes?['byDestination'];
      if (rawTimelineConfigs is Map) {
        for (final entry in rawTimelineConfigs.entries) {
          final dest = '${entry.key}'.trim();
          final val = entry.value;
          if (dest.isNotEmpty && val is Map) {
            final parsed = VenireTimelineConfig.fromJson(
              val.map((k, v) => MapEntry('$k', v)),
            );
            timelineConfigsByDestination[dest] = parsed.normalizeFor(
              timelineCapabilitiesFor(dest),
            );
          }
        }
      }
      final mutes = await _safeCall(() => client.getMutes());
      if (mutes != null) {
        mutedTags = mutes.tags;
        allowTagRules = mutes.allowTags;
        mutedUserIds
          ..clear()
          ..addAll(mutes.userIds);
        mutedWorkIds
          ..clear()
          ..addAll(mutes.workIds);
      }
      localPools = await _safeCall(() => client.listLocalPools()) ?? localPools;
      gestureTemplates =
          await _safeCall(() => client.listGestureTemplates()) ??
          gestureTemplates;
      await _safeCall(() => gestureStore.hydrate());
      defaultDownloadDir =
          await _safeCall(() => client.getDefaultDownloadDir()) ??
          defaultDownloadDir;
      downloadTasks =
          await _safeCall(() => client.listDownloadTasks()) ?? downloadTasks;
      if (!_startupDownloadResumeTriggered && isLiveBackend) {
        _startupDownloadResumeTriggered = true;
        unawaited(resumeInterruptedDownloads());
      }
      browseHistory =
          await _safeCall(() => client.listBrowseHistory()) ?? browseHistory;
      await hydrateSearchAndPresetsFromBackend();
      await _safeCall(loadSiteTags);
      // 站点登录凭据只存钥匙串，启动时回灌 registry（对齐 Prisma CredentialStore）。
      await _safeCall(() => siteCredentialVault.hydrate());
      await hydrateExternalFollowsAndBookmarks();
      await _safeCall(() => stateStore.hydrate());
      await _safeCall(syncCruxStateShadow);

      if (isLiveBackend) {
        await Future.wait([
          restoreRecommendations(),
          _loadDiscoverShelves(),
          loadRankingFeed(activeRanking, refresh: true),
          if (authStatus?.authenticated == true)
            loadBookmarksAndHistory(refresh: true),
        ]);
      }
    } catch (e) {
      lastBackendError = '$e';
    } finally {
      isBootstrapping = false;
      _notifyWorkspaceListeners();
    }
  }
}
