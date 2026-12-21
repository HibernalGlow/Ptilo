part of 'ptilo_library_and_following_views.dart';

extension _LibraryShelfSelection on _PtiloLibraryViewState {
  _LibraryBookmarks? _selectShelf(bool external, bool enabled) {
    final c = widget.controller;
    final account = c.activeAccountId;
    if (!enabled && _sectionIndex == 9) _sectionIndex = 0;
    final active =
        !external && (_sectionIndex == 0 || _sectionIndex == 9) && account > 0;
    final visible = TickerMode.valuesOf(context).enabled;
    if (active) {
      if (_sectionIndex == 0 && _preferLocal && enabled) _sectionIndex = 9;
    }
    final _ShelfKey? key = !active
        ? null
        : (
            controller: c,
            account: account,
            local: _sectionIndex == 9,
            restrict: _mirrorRestrict == 0 ? 'public' : 'private',
          );
    final initial = _shelf?.key != key;
    if (initial) {
      if (!visible && key != null) {
        // Don't dispose or start fetching while off-screen (e.g. a bubble or
        // another tab is focused); keep any existing shelf and scroll position.
        return _shelf;
      }
      _shelf?.dispose();
      _rustMatchedIds = null;
      _lastFilterSig = -1;
      _shelf = key == null
          ? null
          : _LibraryBookmarks(key, () => _updateState(() {}));
    }
    if (visible) {
      _shelf?.configure(_searchQuery.trim(), _mirrorSort, initial: initial);
    }
    return _shelf;
  }
}

typedef _ShelfKey = ({
  PtiloWorkspaceController controller,
  int account,
  bool local,
  String restrict,
});

/// One view of the Rust shelf. A late response belongs only to this instance.
class _LibraryBookmarks {
  _LibraryBookmarks(this.key, this.changed) {
    revision = key.controller.bookmarkChanges.value;
    key.controller.bookmarkChanges.addListener(_onChange);
  }

  final _ShelfKey key;
  final VoidCallback changed;
  late int revision;
  PtiloCoreClient get client => key.controller.client;
  String get shelf => 'illust_${key.restrict}';
  List<PtiloArtworkItem> items = const [];
  Map<String, Object?> state = const {};
  bool disposed = false;
  bool reading = false;
  bool syncing = false;
  bool failed = false;
  bool readError = false;
  bool polling = false;
  bool get current =>
      !disposed && key.account == key.controller.activeAccountId;
  int get total => (state['totalCount'] as num?)?.toInt() ?? items.length;
  int matched = 0;
  int offset = 0;
  int? next;
  int _request = 0;
  int _stateRequest = 0;
  String query = '';
  String sort = 'recent';
  Timer? _debounce;
  Timer? _timer;

  bool get hasMore => key.local ? offset < matched : next != null;
  bool get busy => syncing || reading;
  bool get activeScan => syncing && state['status'] == 'SYNCING';

  void dispose() {
    disposed = true;
    _timer?.cancel();
    _debounce?.cancel();
    key.controller.bookmarkChanges.removeListener(_onChange);
  }

  void _onChange() {
    if (!current || key.controller.bookmarkChanges.value == revision) return;
    revision = key.controller.bookmarkChanges.value;
    unawaited(reload(preserveWindow: true));
  }

  void configure(String text, String order, {bool initial = false}) {
    if (!key.local && !initial) return;
    if (!initial && query == text && sort == order) return;
    query = text;
    sort = order;
    _request++;
    _debounce?.cancel();
    if (initial) {
      WidgetsBinding.instance.addPostFrameCallback((_) {
        if (current) unawaited(refresh(automatic: true));
      });
    } else {
      _debounce = Timer(const Duration(milliseconds: 200), () {
        if (current) unawaited(load());
      });
    }
  }

  Future<void> _readState() async {
    final request = ++_stateRequest;
    final value = await client.getBookmarkMirrorState(
      shelfKey: shelf,
      accountId: key.account,
    );
    if (!current || request != _stateRequest) return;
    if (value['status'] == null)
      throw const FormatException('Missing mirror status');
    state = value;
  }

  Future<void> reload({bool preserveWindow = false}) async {
    if (!current) return;
    if (key.local) {
      try {
        await _readState();
      } catch (_) {
        if (current) failed = true;
      }
    }
    if (current) await load(preserveWindow: preserveWindow);
  }

  Future<void> _poll() async {
    if (polling || !current || !syncing) return;
    polling = true;
    try {
      await _readState();
      if (current && syncing) {
        changed();
        if (items.isEmpty && total > 0 && !reading && query.isEmpty) {
          await load();
        }
      }
    } catch (_) {
      // The final read after the RPC reports a persistent failure.
    } finally {
      polling = false;
    }
  }

  Future<void> refresh({bool automatic = false}) async {
    if (syncing || !current) return;
    if (!key.local) return load();
    failed = false;
    syncing = true;
    changed();
    try {
      if (automatic) await reload();
      if (!current) return;
      _timer = Timer.periodic(
        const Duration(milliseconds: 500),
        (_) => unawaited(_poll()),
      );
      final report = await client.syncIllustrationMirror(
        accountId: key.account,
        restrict: key.restrict,
        automatic: automatic,
      );
      if (!current) return;
      final result = (report['shelves'] as List?)?.whereType<Map>().firstOrNull;
      failed = result == null || result['action'] == 'error';
      if (result?['action'] == 'fresh' &&
          !readError &&
          state['status'] == 'READY') {
        // The initial SQLite result is current. Don't reset pagination on re-entry.
        _timer?.cancel();
        syncing = false;
        changed();
        return;
      }
    } catch (_) {
      failed = true;
    } finally {
      _timer?.cancel();
      if (current && syncing) {
        syncing = false;
        await reload(preserveWindow: true);
        if (current) changed();
      }
    }
  }

  Future<void> load({bool append = false, bool preserveWindow = false}) async {
    if (!current || (append && (reading || !hasMore))) return;
    final request = ++_request;
    reading = true;
    readError = false;
    changed();
    try {
      final start = append ? offset : 0;
      final windowLimit = (!append && preserveWindow && offset > 120)
          ? offset
          : 120;
      final data = key.local
          ? await client.queryBookmarkMirror(
              filter: {
                'accountId': key.account,
                'shelfKey': shelf,
                'keyword': query,
                'sort': sort == 'oldest'
                    ? 'BOOKMARK_OLDEST'
                    : 'BOOKMARK_NEWEST',
              },
              offset: start,
              limit: windowLimit,
            )
          : await client.onlineIllustrationBookmarks(
              accountId: key.account,
              restrict: key.restrict,
              maxBookmarkId: append ? next : null,
            );
      if (!current || request != _request) return;
      final rows = data['items'] as List;
      final c = key.controller;
      final page = <PtiloArtworkItem>[];
      final seen = <String>{
        if (append)
          for (final art in items) art.id,
      };
      final muted = c.mutedTags.toSet();
      for (final row in rows.whereType<Map<String, Object?>>()) {
        final dto = PtiloIllustSummary.fromJson(
          key.local
              ? {
                  ...row,
                  'id': row['targetId'],
                  'type': row['workType'],
                  'previewUrl': row['coverUrl'],
                  'isBookmarked': true,
                  'totalViews': row['totalView'],
                  'isAi': row['aiType'] == 2,
                  'isR18': (row['xRestrict'] as num? ?? 0) > 0,
                  if ((row['createDateMs'] as num? ?? 0) > 0)
                    'createDate': DateTime.fromMillisecondsSinceEpoch(
                      row['createDateMs'] as int,
                    ).toIso8601String(),
                }
              : row,
        );
        if (dto.id <= 0 || !seen.add(dto.id.toString())) continue;
        c.bookmarkedIds.add(dto.id.toString());
        page.add(
          PtiloArtworkItem.fromSummary(
            dto,
            followedArtistIds: c.followedArtistIds,
            bookmarkedIds: c.bookmarkedIds,
            mutedTags: muted,
          ),
        );
      }
      if (!append && preserveWindow && !key.local && items.isNotEmpty) {
        final mergedIds = <String>{for (final art in page) art.id};
        final preservedTail = <PtiloArtworkItem>[
          for (final art in items)
            if (c.bookmarkedIds.contains(art.id) && mergedIds.add(art.id)) art,
        ];
        final hadExtraPages = items.length > rows.length;
        items = [...page, ...preservedTail];
        offset = items.length;
        if (!hadExtraPages) {
          next = (data['nextBookmarkId'] as num?)?.toInt();
        }
      } else {
        items = [if (append) ...items, ...page];
        offset = start + rows.length;
        next = (data['nextBookmarkId'] as num?)?.toInt();
      }
      matched = rows.isEmpty
          ? offset
          : (data['totalCount'] as num?)?.toInt() ?? items.length;
    } catch (_) {
      if (current && request == _request) readError = true;
    } finally {
      if (current && request == _request) {
        reading = false;
        changed();
      }
    }
  }

  String status(BuildContext context) {
    final s = siteStrings(context);
    if (readError) return s.mirrorReadError;
    if (!key.local) {
      return reading && items.isEmpty
          ? s.mirrorBusy
          : s.mirrorOnlineCount(count: items.length);
    }
    if (failed) return s.mirrorFailed(count: total);
    if (activeScan) {
      final count = state['scannedCount'] ?? 0;
      return state['syncMode'] == 'incremental'
          ? s.mirrorChecking(count: count)
          : s.mirrorFull(count: count);
    }
    return switch (state['status']) {
      'READY' when (state['firstCompletedAt'] as num? ?? 0) > 0 =>
        query.isEmpty
            ? s.mirrorReady(count: total)
            : s.mirrorMatched(count: matched),
      'ERROR' => s.mirrorFailed(count: total),
      'PARTIAL' || 'SYNCING' => s.mirrorPartial(count: total),
      'EMPTY_PENDING' => s.mirrorPending(count: total),
      _ => syncing || state.isEmpty ? s.mirrorBusy : s.mirrorIdle(count: total),
    };
  }

  String? lastSync(BuildContext context) {
    final ms = state['lastSyncedAt'] as int? ?? 0;
    if (ms <= 0) return null;
    final time = DateTime.fromMillisecondsSinceEpoch(ms);
    final local = MaterialLocalizations.of(context);
    return siteStrings(context).mirrorLast(
      time:
          '${local.formatCompactDate(time)} ${local.formatTimeOfDay(TimeOfDay.fromDateTime(time))}',
    );
  }
}
