part of 'ptilo_workspace_controller.dart';

/// Crux (`venire_state_core`) 权威状态投影、屏蔽过滤与下载路径解析桥接层。
extension PtiloWorkspaceStateBridge on PtiloWorkspaceController {
  /// 当 Rust `VenireStateStore` 推送新 revision 快照时，同步权威集合到控制器读视图。
  void _onCruxStateSnapshot(VenireStateSnapshot snap) {
    if (_disposed || snap.revision <= 0) return;
    final guard = snap.libraryGuard;
    var changed = false;

    if (guard.accountId != null) {
      if (guard.keptKeys.length != keptKeys.length ||
          !keptKeys.containsAll(guard.keptKeys)) {
        keptKeys
          ..clear()
          ..addAll(guard.keptKeys);
        keptIds.clear();
        for (final key in keptKeys) {
          if (key.startsWith('pixiv:')) {
            final parsed = int.tryParse(key.substring('pixiv:'.length));
            if (parsed != null) keptIds.add(parsed);
          }
        }
        changed = true;
      }

      if (guard.bookmarkedIds.length != bookmarkedIds.length ||
          !bookmarkedIds.containsAll(guard.bookmarkedIds)) {
        bookmarkedIds
          ..clear()
          ..addAll(guard.bookmarkedIds);
        changed = true;
      }

      final nextMutedTags = guard.mutedTags.toList(growable: false);
      final lowerCurrent = {
        for (final t in mutedTags) t.trim().toLowerCase(),
      };
      if (nextMutedTags.length != lowerCurrent.length ||
          !lowerCurrent.containsAll(nextMutedTags)) {
        mutedTags = nextMutedTags;
        changed = true;
      }

      final nextMutedUsers = {
        for (final id in guard.mutedPixivUserIds)
          ?int.tryParse(id),
      };
      if (nextMutedUsers.length != mutedUserIds.length ||
          !mutedUserIds.containsAll(nextMutedUsers)) {
        mutedUserIds
          ..clear()
          ..addAll(nextMutedUsers);
        changed = true;
      }

      final nextMutedWorks = {
        for (final id in guard.mutedPixivWorkIds)
          ?int.tryParse(id),
      };
      if (nextMutedWorks.length != mutedWorkIds.length ||
          !mutedWorkIds.containsAll(nextMutedWorks)) {
        mutedWorkIds
          ..clear()
          ..addAll(nextMutedWorks);
        changed = true;
      }
    }

    if (snap.artistWorkspace.followedArtistKeys.isNotEmpty) {
      for (final fullKey in snap.artistWorkspace.followedArtistKeys) {
        final colon = fullKey.indexOf(':');
        if (colon > 0 && colon + 1 < fullKey.length) {
          final aid = fullKey.substring(colon + 1);
          if (aid.startsWith('booru:pawchive:') &&
              pawchiveAccount?.settingsStore.hasKey(ptiloPawchiveCreatorsKey) == true) {
            continue;
          }
          if (!_unfollowedArtists.contains((workspace.activeAccountId, aid)) &&
              followedArtistIds.add(aid)) {
            changed = true;
          }
        }
      }
    }

    if (changed && !_disposed) {
      _notifyWorkspaceListeners();
    }
  }

  /// M1/M2: 同步并校验 `venire_state_core`（Crux 状态机）与控制器状态的一致性。
  Future<void> syncCruxStateShadow() async {
    final accountKey = 'pixiv:$activeAccountId';
    await stateStore.upsertAccount(
      accountId: accountKey,
      displayName:
          accounts.where((a) => a.isActive).firstOrNull?.userName ?? 'Local',
      provider: 'pixiv',
      activate: true,
    );
    final snap = await stateStore.hydrateAccountLibrary(
      accountId: accountKey,
      keptKeys: keptKeys,
      bookmarkedIds: bookmarkedIds,
      mutedTags: mutedTags,
      mutedPixivUserIds: [for (final id in mutedUserIds) '$id'],
      mutedPixivWorkIds: [for (final id in mutedWorkIds) '$id'],
    );
    lastStateShadowDiffs = VenireShadowComparator.compare(
      rustSnapshot: snap,
      legacyKeptKeys: keptKeys, // ignore: invalid_use_of_visible_for_testing_member
      legacyBookmarkedIds: bookmarkedIds,
      legacyMutedTags: mutedTags,
      legacyMutedUserIds: mutedUserIds,
      legacyMutedWorkIds: mutedWorkIds,
      legacyDownloadStatuses: const {},
    );
  }

  /// 云同步后从 SQLite 回灌本机收藏状态（含取消收藏墓碑），避免详情页
  /// 在收藏镜像下一次扫描前仍显示旧状态。
  Future<void> reloadBookmarkStatesFromStore() async {
    final aid = activeAccountId;
    if (aid <= 0) return;
    final states = await _safeCall(
      () => client.listBookmarkStates(accountId: aid),
    );
    if (_disposed || states == null) return;
    var changed = false;
    for (final entry in states.entries) {
      final id = entry.key.toString();
      if (entry.value) {
        changed = bookmarkedIds.add(id) || changed;
      } else {
        changed = bookmarkedIds.remove(id) || changed;
      }
    }
    if (stateStore.revision > 0) {
      await _safeCall(
        () => stateStore.hydrateAccountLibrary(
          accountId: 'pixiv:$aid',
          keptKeys: keptKeys,
          bookmarkedIds: bookmarkedIds,
          mutedTags: mutedTags,
          mutedPixivUserIds: [for (final id in mutedUserIds) '$id'],
          mutedPixivWorkIds: [for (final id in mutedWorkIds) '$id'],
          mutedExternalKeys: stateStore.current.libraryGuard.mutedExternalKeys,
        ),
      );
    }
    if (changed && !_disposed) _notifyWorkspaceListeners();
  }

  bool isArtworkMuted(PtiloArtworkItem art) {
    final pixiv = sourceCapabilities.isPixivBacked(art.sourceId);
    if (!pixiv) {
      final muted = tagsForSite(art.sourceId, muted: true)
          .map((tag) => tag.toLowerCase()).toSet();
      return art.tags.any((tag) => muted.contains(tag.trim().toLowerCase()));
    }
    if (stateStore.revision > 0 &&
        stateStore.current.libraryGuard.accountId != null) {
      return stateStore.current.libraryGuard.isArtworkMuted(
        source: pixiv ? 'pixiv' : art.sourceId,
        workId: art.id,
        userId: art.numericArtistId > 0 ? '${art.numericArtistId}' : null,
        tags: art.tags,
      );
    }
    // 作品 / 用户屏蔽表为 Pixiv 数字 id，外部来源同号 nativeId 不得被误伤。
    if (pixiv && art.numericId > 0 && mutedWorkIds.contains(art.numericId)) {
      return true;
    }
    if (pixiv &&
        art.numericArtistId > 0 &&
        mutedUserIds.contains(art.numericArtistId)) {
      return true;
    }
    if (mutedTags.isEmpty) return false;
    final lowerMuted = {for (final m in mutedTags) m.trim().toLowerCase()};
    return art.tags.any((t) => lowerMuted.contains(t.trim().toLowerCase()));
  }

  /// 调用 Rust `mute.filter_works` 按浏览场景过滤作品列表（含大小写不敏感标签、译名、用户与作品屏蔽）。
  Future<List<PtiloArtworkItem>> filterArtworksWithRustMute(
    String context,
    List<PtiloArtworkItem> items,
  ) async {
    if (items.isEmpty) return items;
    final payload = [
      for (var i = 0; i < items.length; i++)
        {
          'idx': i,
          'sourceId': sourceCapabilities.isPixivBacked(items[i].sourceId)
              ? 'pixiv' : tagSourceKey(items[i].sourceId),
          'id': sourceCapabilities.isPixivBacked(items[i].sourceId)
              ? items[i].numericId
              : 0,
          'authorId': sourceCapabilities.isPixivBacked(items[i].sourceId)
              ? items[i].numericArtistId
              : 0,
          'tags': items[i].tags,
        },
    ];
    final res = await _safeCall(
      () => client.filterWorksByMuteContext(context: context, items: payload),
    );
    final keptList = res?['items'];
    if (keptList is! List) {
      return items.where((a) => !isArtworkMuted(a)).toList(growable: false);
    }
    final keptIdx = <int>{
      for (final e in keptList)
        if (e is Map && e['idx'] is num) (e['idx'] as num).toInt(),
    };
    return [
      for (var i = 0; i < items.length; i++)
        if (keptIdx.contains(i)) items[i],
    ];
  }

  static const _kAiHintTags = <String>{
    'ai',
    'ai-generated',
    'aiイラスト',
    'ai生成',
    'novelai',
    'stable diffusion',
    'midjourney',
  };

  bool isBlockedByAiShield(PtiloArtworkItem art) {
    if (aiBlockExemptFollowedAuthors &&
        followedArtistIds.contains(art.artistId)) {
      return false;
    }
    if (!deleteAiIllust && aiBlockStrength <= 0) return false;
    if (art.isAi) return true;
    if (aiBlockStrength >= 1 && aiTagAssistEnabled) {
      return art.tags.any(
        (tag) => _kAiHintTags.contains(tag.trim().toLowerCase()),
      );
    }
    return false;
  }

  String resolveDownloadOutputPath(
    PtiloArtworkItem art, {
    int pageIndex = 0,
    DateTime? now,
  }) {
    final date = now ?? DateTime.now();
    final y = date.year.toString().padLeft(4, '0');
    final m = date.month.toString().padLeft(2, '0');
    final d = date.day.toString().padLeft(2, '0');
    final prefix = <String>[];
    if (downloadR18DivideSave && art.isR18) prefix.add('R18');
    if (downloadAiDivideSave && art.isAi) prefix.add('AI');
    switch (downloadDateGroupingMode) {
      case 'YEAR':
        prefix.add(y);
      case 'YEAR_MONTH':
        prefix.addAll([y, m]);
      case 'YEAR_MONTH_DAY':
        prefix.addAll([y, m, d]);
    }
    if (downloadCreateIllustSubfolder) {
      prefix.add('${art.id}_${art.title}');
    }
    final effectivePage = downloadPageIndexFrom1 ? pageIndex + 1 : pageIndex;
    final pageStr = downloadPadPageNumber
        ? effectivePage.toString().padLeft(2, '0')
        : '$effectivePage';
    final pagePadded3 = effectivePage.toString().padLeft(3, '0');
    final fileName = downloadPathTemplate
        .replaceAll('{source}', art.sourceId)
        .replaceAll('{artist}', art.artistName)
        .replaceAll('{author}', art.artistName)
        .replaceAll('{artist_id}', art.artistId)
        .replaceAll('{id}', art.id)
        .replaceAll('{work_id}', art.id)
        .replaceAll('{title}', art.title)
        .replaceAll('{page:000}', pagePadded3)
        .replaceAll('{page}', pageStr)
        .replaceAll('{ext}', 'png');
    return prefix.isEmpty ? fileName : '${prefix.join('/')}/$fileName';
  }
}
