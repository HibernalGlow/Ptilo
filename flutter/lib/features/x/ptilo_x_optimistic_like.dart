part of 'ptilo_x_page.dart';

/// Optimistic local-first like persistence + background remote X mirror.
///
/// Tapping Like/Unlike immediately updates UI state and persists to Rust SQLite
/// (`source_bookmark.add` / `source_bookmark.remove`) without blocking the page
/// with `_busy`. Remote X sync (`x.like` / `x.unlike`) runs asynchronously in
/// the background; if mirroring fails, local state is preserved and the user is
/// notified via both the inline error banner and a floating SnackBar.
extension _PtiloXOptimisticLike on _PtiloXPageState {
  Future<void> _hydrateLocalLikes() async {
    try {
      final res = await widget.client.listLocalSourceBookmarks(sourceId: 'x');
      if (!mounted) return;
      final items = res['items'];
      if (items is! List || items.isEmpty) return;
      var changed = false;
      for (final raw in items) {
        if (raw is! Map) continue;
        final nativeId = raw['nativeId']?.toString().trim() ?? '';
        if (nativeId.isEmpty || _likedOverrides.containsKey(nativeId)) continue;
        _likedOverrides[nativeId] = true;
        changed = true;
      }
      if (changed) {
        // ignore: invalid_use_of_protected_member
        setState(() {});
      }
    } catch (_) {
      // Non-fatal: fallback transports without source_bookmark.list keep empty local cache.
    }
  }

  Map<String, Object?> _buildLocalXBookmarkPayload(_XPostData post) {
    final id = _xPostId(post);
    final artwork = _xPostToArtwork(
      post,
      liked: true,
      followed: _isFollowed(post),
    );
    final sourceUrl = (post['url']?.toString() ?? '').trim();
    return <String, Object?>{
      'canonicalKey': 'x:$id',
      'sourceId': 'x',
      'nativeId': id,
      'sourceDisplayName': 'X',
      'title': artwork.title,
      'authorName': artwork.artistName,
      'authorTag': artwork.artistId,
      'width': artwork.width > 0 ? artwork.width : 1000,
      'height': artwork.height > 0 ? artwork.height : 1000,
      'pageCount': artwork.pageCount,
      'previewUrl': artwork.previewUrl,
      'pageUrls': artwork.resolvedMediaUrls,
      'tags': artwork.tags,
      'rating': 'SAFE',
      'score': artwork.bookmarkCount,
      'favoriteCount': artwork.bookmarkCount,
      if (sourceUrl.isNotEmpty) 'sourceUrl': sourceUrl,
      'mediaType': artwork.videoUrls.isNotEmpty ? 'video' : 'illust',
      'mediaHeaders': artwork.mediaHeaders,
    };
  }

  Future<void> _persistLocalLike(_XPostData post, bool nextLiked) async {
    final id = _xPostId(post);
    if (id.isEmpty) return;
    try {
      if (nextLiked) {
        await widget.client.addLocalSourceBookmark(
          _buildLocalXBookmarkPayload(post),
        );
      } else {
        await widget.client.removeLocalSourceBookmark(canonicalKey: 'x:$id');
      }
      final ws = widget.workspaceController;
      if (ws != null) {
        if (nextLiked) {
          ws.bookmarkedIds.add(id);
        } else {
          ws.bookmarkedIds.remove(id);
        }
      }
    } catch (_) {
      // Local SQLite write failure is non-fatal for in-memory optimistic state,
      // and background mirror can still proceed.
    }
  }

  void _patchPostFavoriteInLists(String postId, bool nextLiked) {
    void patchList(List<_XPostData> list) {
      for (final row in list) {
        if (_xPostId(row) != postId) continue;
        final prev = row['favorited'] == true;
        if (prev == nextLiked) continue;
        final count = (row['favoriteCount'] as num?)?.toInt();
        row['favorited'] = nextLiked;
        if (count != null) {
          row['favoriteCount'] = (count + (nextLiked ? 1 : -1)).clamp(
            0,
            1 << 30,
          );
        }
      }
    }

    for (final list in _feedItems.values) {
      patchList(list);
    }
    patchList(_items);
    patchList(_profileItems);
  }

  void _toggleLikeOptimistic(
    _XPostData post, {
    XTimelinePresenter? presenter,
  }) {
    final id = _xPostId(post);
    if (id.isEmpty) return;
    final currentlyLiked = _isLiked(post);
    final nextLiked = !currentlyLiked;
    final seq = (_likeMirrorSeq[id] ?? 0) + 1;
    _likeMirrorSeq[id] = seq;

    // 1. Immediate optimistic UI update (never blocks page with _busy).
    // ignore: invalid_use_of_protected_member
    setState(() {
      _likedOverrides[id] = nextLiked;
      _patchPostFavoriteInLists(id, nextLiked);
      _errorCode = null;
      _notice = null;
    });
    presenter?.patchPost(id, (p) {
      final count = (p['favoriteCount'] as num?)?.toInt() ?? 0;
      p['favorited'] = nextLiked;
      p['favoriteCount'] = (count + (nextLiked ? 1 : -1)).clamp(0, 1 << 30);
      return p;
    });

    // 2. Immediate local persistence.
    unawaited(_persistLocalLike(post, nextLiked));

    // 3. Background remote X mirror (non-blocking).
    if (_available && _authenticated && _cap('like')) {
      unawaited(_mirrorLikeToRemote(id, nextLiked, seq));
    }
  }

  Future<void> _mirrorLikeToRemote(
    String postId,
    bool nextLiked,
    int seq,
  ) async {
    try {
      await _x.action(
        nextLiked ? PtiloXAction.like : PtiloXAction.unlike,
        postId,
      );
    } catch (e) {
      if (!mounted || _likeMirrorSeq[postId] != seq) return;
      final code = _codeOf(e);
      if (code == 'X_AUTHENTICATION_REQUIRED') {
        await _recordError(e);
      } else {
        // Keep local optimistic save intact; only report the remote mirror error.
        // ignore: invalid_use_of_protected_member
        setState(() {
          _errorCode = code;
        });
      }
      if (!mounted) return;
      _showLikeMirrorErrorNotice(postId, nextLiked, code, seq);
    }
  }

  void _showLikeMirrorErrorNotice(
    String postId,
    bool nextLiked,
    String code,
    int seq,
  ) {
    final messenger = ScaffoldMessenger.maybeOf(context);
    if (messenger == null) return;
    final s = xStrings(context);
    final message = nextLiked
        ? s.likeMirrorFailed(code)
        : s.unlikeMirrorFailed(code);
    messenger
      ..hideCurrentSnackBar()
      ..showSnackBar(
        SnackBar(
          key: const ValueKey('x_like_mirror_error_snackbar'),
          behavior: SnackBarBehavior.floating,
          duration: const Duration(seconds: 6),
          content: Text(message),
          action: code == 'X_AUTHENTICATION_REQUIRED'
              ? null
              : SnackBarAction(
                  label: s.retryMirrorAction,
                  onPressed: () {
                    if (!mounted || _likeMirrorSeq[postId] != seq) return;
                    // ignore: invalid_use_of_protected_member
                    setState(() => _errorCode = null);
                    unawaited(_mirrorLikeToRemote(postId, nextLiked, seq));
                  },
                ),
        ),
      );
  }
}
