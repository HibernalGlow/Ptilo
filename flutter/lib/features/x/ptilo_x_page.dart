import 'dart:async';

import 'package:flutter/foundation.dart';
import 'package:flutter/material.dart';
import 'package:ptilo_bridge/ptilo_bridge.dart';
import 'package:venire_design_system/venire_design_system.dart';
import 'package:venire_media_player/venire_media_player.dart';

import '../../core/ptilo_x_client.dart';
import '../../core/ptilo_async_image.dart';
import '../../i18n/strings.g.dart';
import 'x_strings.dart';

part 'ptilo_x_video.dart';

enum PtiloXSection { home, following, search, account }

typedef XSidebarBuilder = Widget Function(
  PtiloXSection active,
  ValueChanged<PtiloXSection> onSelect,
);

enum _XSearchMode { posts, users, timeline }

class PtiloXPage extends StatefulWidget {
  const PtiloXPage({
    super.key,
    required this.client,
    this.xClient,
    this.siteTitle,
    this.sidebar,
  });

  final PtiloCoreClient client;
  final PtiloXClient? xClient;
  final Widget? siteTitle;
  final XSidebarBuilder? sidebar;

  @override
  State<PtiloXPage> createState() => _PtiloXPageState();
}

class _PtiloXPageState extends State<PtiloXPage> {
  late final PtiloXClient _x = widget.xClient ?? PtiloXClient(widget.client);
  final _cookieInput = TextEditingController();
  final _queryInput = TextEditingController();

  PtiloXPayload? _capabilities;
  PtiloXPayload? _sessionAccount;
  List<PtiloXPayload> _browserProfiles = const [];
  String? _selectedProfileId;
  bool _busy = false;
  PtiloXSection _section = PtiloXSection.account;
  String? _errorCode;
  String? _notice;

  bool get _isDesktop =>
      !kIsWeb &&
      (defaultTargetPlatform == TargetPlatform.macOS ||
          defaultTargetPlatform == TargetPlatform.windows ||
          defaultTargetPlatform == TargetPlatform.linux);

  _XSearchMode _searchMode = _XSearchMode.posts;
  List<Map<String, Object?>> _items = const [];
  String? _nextCursor;
  bool _queryCompleted = false;
  List<Map<String, Object?>> _profileItems = const [];
  String? _profileCursor;
  bool _profileLoaded = false;
  final Map<String, bool> _likedOverrides = <String, bool>{};
  final Map<String, bool> _followedOverrides = <String, bool>{};
  final Map<PtiloXSection, List<Map<String, Object?>>> _feedItems = {};
  final Map<PtiloXSection, String?> _feedCursors = {};

  bool get _hasSession => _capabilities?['authenticated'] == true;
  bool get _authenticated => _sessionAccount != null;
  bool get _available => _capabilities?['available'] == true;
  bool get _canInteract => _available && _authenticated && !_busy;
  String get _transport => (_capabilities?['transport'] as String?) ?? 'none';

  bool _cap(String key) => _capabilities?[key] == true;

  @override
  void initState() {
    super.initState();
    unawaited(_bootstrap());
  }

  @override
  void dispose() {
    _cookieInput.clear();
    _cookieInput.dispose();
    _queryInput.dispose();
    super.dispose();
  }

  String _codeOf(Object error) =>
      error is PtiloBridgeError ? error.code : 'X_UNKNOWN';

  Future<PtiloXPayload?> _refreshSessionStatus() async {
    final caps = await _x.capabilities();
    if (!mounted) return null;
    setState(() {
      _capabilities = caps;
      _sessionAccount = null;
      _profileItems = const [];
      _profileCursor = null;
      _profileLoaded = false;
    });
    if (caps['authenticated'] != true) return null;
    final account = await _x.account();
    if (!mounted) return null;
    setState(() {
      _sessionAccount = account;
      _section = PtiloXSection.home;
    });
    return account;
  }

  Future<void> _recordError(Object error) async {
    final code = _codeOf(error);
    var caps = _capabilities;
    if (code == 'X_AUTHENTICATION_REQUIRED') {
      try {
        caps = await _x.capabilities();
      } catch (_) {
        // Keep the last capability snapshot while the invalid session is cleared.
      }
    }
    if (!mounted) return;
    setState(() {
      _errorCode = code;
      if (code == 'X_AUTHENTICATION_REQUIRED') {
        _capabilities = caps;
        _sessionAccount = null;
        _profileItems = const [];
        _profileCursor = null;
        _profileLoaded = false;
      }
    });
  }

  Future<void> _bootstrap() async {
    setState(() {
      _busy = true;
      _errorCode = null;
    });
    try {
      try {
        await _x.restore();
      } catch (_) {
        // Keep local restore non-fatal so capability probing still runs.
      }
      try {
        await _refreshSessionStatus();
      } catch (e) {
        await _recordError(e);
      }
      List<PtiloXPayload> profiles = const [];
      String? defaultProfileId;
      if (_isDesktop) {
        try {
          final discovered = await _x.listBrowserProfiles();
          profiles = discovered.profiles;
          defaultProfileId = discovered.defaultProfileId;
        } catch (_) {
          profiles = const [];
        }
      }
      if (!mounted) return;
      setState(() {
        _browserProfiles = profiles;
        _selectedProfileId ??= defaultProfileId;
      });
    } catch (e) {
      await _recordError(e);
    } finally {
      if (mounted) {
        setState(() => _busy = false);
        if (_authenticated && _available) unawaited(_loadFeed(_section));
      }
    }
  }

  Future<void> _refreshCapabilities() async {
    if (_busy) return;
    setState(() {
      _busy = true;
      _errorCode = null;
    });
    try {
      await _refreshSessionStatus();
    } catch (e) {
      await _recordError(e);
    } finally {
      if (mounted) setState(() => _busy = false);
    }
  }

  Future<void> _openLoginInBrowser() async {
    if (_busy) return;
    final s = xStrings(context);
    setState(() {
      _busy = true;
      _errorCode = null;
      _notice = null;
    });
    try {
      await _x.openLoginInBrowser();
      if (!mounted) return;
      setState(() => _notice = s.browserOpenedNotice);
    } catch (e) {
      if (!mounted) return;
      setState(() => _errorCode = _codeOf(e));
    } finally {
      if (mounted) setState(() => _busy = false);
    }
  }

  Future<void> _importFromBrowser() async {
    if (_busy) return;
    final s = xStrings(context);
    setState(() {
      _busy = true;
      _errorCode = null;
      _notice = null;
    });
    try {
      final label = await _x.importFromBrowser(profileId: _selectedProfileId);
      final account = await _refreshSessionStatus();
      if (account == null) {
        throw const PtiloBridgeError(
          code: 'X_AUTHENTICATION_REQUIRED',
          message: 'X account verification failed',
        );
      }
      if (!mounted) return;
      setState(() {
        _notice = '${s.browserImportedPrefix}$label · @${account['handle']}';
      });
    } catch (e) {
      await _recordError(e);
    } finally {
      if (mounted) setState(() => _busy = false);
    }
  }

  Future<void> _importSession() async {
    final raw = _cookieInput.text.trim();
    if (raw.isEmpty || _busy) return;
    _cookieInput.clear();
    final s = xStrings(context);
    setState(() {
      _busy = true;
      _errorCode = null;
      _notice = null;
    });
    try {
      await _x.importBrowserJson(raw);
      final account = await _refreshSessionStatus();
      if (account == null) {
        throw const PtiloBridgeError(
          code: 'X_AUTHENTICATION_REQUIRED',
          message: 'X account verification failed',
        );
      }
      if (!mounted) return;
      setState(() {
        _notice = '${s.importSuccess} · @${account['handle']}';
      });
    } catch (e) {
      await _recordError(e);
    } finally {
      if (mounted) setState(() => _busy = false);
    }
  }

  Future<void> _pushSession() async {
    if (_busy) return;
    final s = xStrings(context);
    setState(() {
      _busy = true;
      _errorCode = null;
      _notice = null;
    });
    try {
      await _x.push();
      if (!mounted) return;
      setState(() => _notice = s.pushSuccess);
    } catch (e) {
      await _recordError(e);
    } finally {
      if (mounted) setState(() => _busy = false);
    }
  }

  Future<void> _pullSession() async {
    if (_busy) return;
    final s = xStrings(context);
    setState(() {
      _busy = true;
      _errorCode = null;
      _notice = null;
    });
    try {
      await _x.pull();
      final account = await _refreshSessionStatus();
      if (account == null) {
        throw const PtiloBridgeError(
          code: 'X_AUTHENTICATION_REQUIRED',
          message: 'X account verification failed',
        );
      }
      if (!mounted) return;
      setState(() {
        _notice = '${s.pullSuccess} · @${account['handle']}';
      });
    } catch (e) {
      await _recordError(e);
    } finally {
      if (mounted) setState(() => _busy = false);
    }
  }

  Future<void> _revokeSession() async {
    if (_busy) return;
    final s = xStrings(context);
    var removeRemote = false;
    final confirmed = await showDialog<bool>(
      context: context,
      builder: (dialogCtx) => StatefulBuilder(
        builder: (dialogCtx, setDialogState) => AlertDialog(
          title: Text(s.revokeConfirmTitle),
          content: Column(
            mainAxisSize: MainAxisSize.min,
            crossAxisAlignment: CrossAxisAlignment.start,
            children: [
              Text(s.revokeConfirmBody),
              const SizedBox(height: 8),
              CheckboxListTile(
                contentPadding: EdgeInsets.zero,
                value: removeRemote,
                onChanged: (v) =>
                    setDialogState(() => removeRemote = v == true),
                title: Text(s.revokeAlsoRemote),
              ),
            ],
          ),
          actions: [
            TextButton(
              onPressed: () => Navigator.pop(dialogCtx, false),
              child: Text(
                MaterialLocalizations.of(dialogCtx).cancelButtonLabel,
              ),
            ),
            FilledButton(
              onPressed: () => Navigator.pop(dialogCtx, true),
              child: Text(s.revokeButton),
            ),
          ],
        ),
      ),
    );
    if (!mounted || confirmed != true) return;
    setState(() {
      _busy = true;
      _errorCode = null;
      _notice = null;
    });
    try {
      await _x.revoke(removeRemote: removeRemote);
      await _refreshSessionStatus();
      if (!mounted) return;
      setState(() {
        _items = const [];
        _nextCursor = null;
        _profileItems = const [];
        _profileCursor = null;
        _profileLoaded = false;
        _feedItems.clear();
        _feedCursors.clear();
        _likedOverrides.clear();
        _followedOverrides.clear();
        _notice = s.revokeSuccess;
      });
    } catch (e) {
      await _recordError(e);
    } finally {
      if (mounted) setState(() => _busy = false);
    }
  }

  bool get _canRunCurrentQuery {
    if (!_available || !_authenticated || _busy) return false;
    return switch (_searchMode) {
      _XSearchMode.posts => _cap('searchPosts'),
      _XSearchMode.users => _cap('searchUsers'),
      _XSearchMode.timeline => _cap('userTimeline'),
    };
  }

  bool _canLoadFeed(PtiloXSection section) =>
      _available &&
      _authenticated &&
      (section == PtiloXSection.home
          ? _cap('homeTimeline')
          : _cap('followingTimeline'));

  Future<void> _loadFeed(PtiloXSection section, {bool append = false}) async {
    if (section != PtiloXSection.home && section != PtiloXSection.following) {
      return;
    }
    if (!_canLoadFeed(section) || _busy) return;
    final cursor = append ? _feedCursors[section] : null;
    if (append && (cursor == null || cursor.isEmpty)) return;
    setState(() {
      _busy = true;
      _errorCode = null;
      _notice = null;
      if (!append) {
        _feedItems[section] = const [];
        _feedCursors[section] = null;
      }
    });
    try {
      final page = section == PtiloXSection.home
          ? await _x.homeTimeline(cursor: cursor)
          : await _x.followingTimeline(cursor: cursor);
      if (!mounted) return;
      final rows = (page['items'] as List? ?? const [])
          .whereType<Map>()
          .map((row) => Map<String, Object?>.from(row))
          .toList(growable: false);
      setState(() {
        final existing = append
            ? (_feedItems[section] ?? const <Map<String, Object?>>[])
            : const <Map<String, Object?>>[];
        final byId = <String, Map<String, Object?>>{
          for (final row in existing) row['id']?.toString() ?? '': row,
        };
        for (final row in rows) {
          final id = row['id']?.toString() ?? '';
          if (id.isNotEmpty) byId[id] = row;
        }
        _feedItems[section] = byId.values.toList(growable: false);
        _feedCursors[section] = page['nextCursor'] as String?;
      });
    } catch (e) {
      await _recordError(e);
    } finally {
      if (mounted) setState(() => _busy = false);
    }
  }

  void _selectSection(PtiloXSection section) {
    if (_section == section) return;
    setState(() => _section = section);
    if ((section == PtiloXSection.home || section == PtiloXSection.following) &&
        !_feedItems.containsKey(section)) {
      unawaited(_loadFeed(section));
    }
    if (section == PtiloXSection.account && _authenticated && !_profileLoaded) {
      unawaited(_loadProfileTimeline());
    }
  }

  Future<void> _runQuery({bool append = false}) async {
    final value = _queryInput.text.trim();
    if (value.isEmpty || !_canRunCurrentQuery) return;
    setState(() {
      _busy = true;
      _errorCode = null;
      _notice = null;
      _queryCompleted = false;
      if (!append) {
        _items = const [];
        _nextCursor = null;
      }
    });
    try {
      final cursor = append ? _nextCursor : null;
      final page = switch (_searchMode) {
        _XSearchMode.posts => await _x.searchPosts(value, cursor: cursor),
        _XSearchMode.users => await _x.searchUsers(value, cursor: cursor),
        _XSearchMode.timeline => await _x.userTimeline(value, cursor: cursor),
      };
      if (!mounted) return;
      final rawItems = (page['items'] as List? ?? const [])
          .whereType<Map>()
          .map((m) => Map<String, Object?>.from(m))
          .toList(growable: false);
      setState(() {
        _items = append ? [..._items, ...rawItems] : rawItems;
        _nextCursor = page['nextCursor'] as String?;
        _queryCompleted = true;
      });
    } catch (e) {
      await _recordError(e);
    } finally {
      if (mounted) setState(() => _busy = false);
    }
  }

  Future<void> _loadProfileTimeline({bool append = false}) async {
    final account = _sessionAccount;
    if (account == null || !_available || !_cap('userTimeline') || _busy) {
      return;
    }
    final userId = account['id']?.toString() ?? '';
    if (userId.isEmpty) return;
    final cursor = append ? _profileCursor : null;
    if (append && (cursor == null || cursor.isEmpty)) return;
    setState(() {
      _busy = true;
      _errorCode = null;
      _notice = null;
      if (!append) {
        _profileItems = const [];
        _profileCursor = null;
      }
    });
    try {
      final page = await _x.userTimeline(userId, cursor: cursor);
      if (!mounted) return;
      final rows = (page['items'] as List? ?? const [])
          .whereType<Map>()
          .map((row) => Map<String, Object?>.from(row))
          .toList(growable: false);
      setState(() {
        final merged = <Map<String, Object?>>[];
        final seenIds = <String>{};
        for (final row in [if (append) ..._profileItems, ...rows]) {
          final id = row['id']?.toString() ?? '';
          if (id.isEmpty || seenIds.add(id)) {
            merged.add(row);
          }
        }
        _profileItems = merged;
        _profileCursor = page['nextCursor'] as String?;
        _profileLoaded = true;
      });
    } catch (e) {
      await _recordError(e);
    } finally {
      if (mounted) setState(() => _busy = false);
    }
  }

  Future<void> _performAction(PtiloXAction action, String targetId) async {
    if (!_available || !_authenticated || _busy) return;
    final allowed = switch (action) {
      PtiloXAction.like || PtiloXAction.unlike => _cap('like'),
      PtiloXAction.follow || PtiloXAction.unfollow => _cap('follow'),
    };
    if (!allowed) return;
    final s = xStrings(context);
    setState(() {
      _busy = true;
      _errorCode = null;
      _notice = null;
    });
    try {
      await _x.action(action, targetId);
      if (!mounted) return;
      setState(() {
        switch (action) {
          case PtiloXAction.like:
            _likedOverrides[targetId] = true;
          case PtiloXAction.unlike:
            _likedOverrides[targetId] = false;
          case PtiloXAction.follow:
            _followedOverrides[targetId] = true;
          case PtiloXAction.unfollow:
            _followedOverrides[targetId] = false;
        }
        _notice = s.actionSucceeded;
      });
    } catch (e) {
      await _recordError(e);
    } finally {
      if (mounted) setState(() => _busy = false);
    }
  }

  bool _isLiked(Map<String, Object?> item) {
    final id = item['id']?.toString() ?? '';
    return _likedOverrides[id] ?? item['favorited'] == true;
  }

  bool _isFollowed(Map<String, Object?> item) {
    final id = item['id']?.toString() ?? '';
    return _followedOverrides[id] ??
        item['following'] == true || item['authorFollowing'] == true;
  }

  Widget _buildTimelineTab(
    BuildContext context,
    PtiloXStrings s,
    double gap,
    PtiloXSection feed,
  ) {
    final tt = Theme.of(context).textTheme;
    final scheme = Theme.of(context).colorScheme;
    final rows = _feedItems[feed] ?? const <Map<String, Object?>>[];
    final cursor = _feedCursors[feed];
    final canLoad = _canLoadFeed(feed);
    return ListView(
      key: ValueKey('x_feed_${feed.name}'),
      padding: EdgeInsets.all(gap * 2),
      children: [
        Row(
          children: [
            Expanded(
              child: Text(
                feed == PtiloXSection.home ? s.homeTab : s.followingTab,
                style: tt.headlineSmall,
              ),
            ),
            IconButton(
              key: ValueKey('x_feed_refresh_${feed.name}'),
              tooltip: s.refreshCapabilities,
              onPressed: _busy || !canLoad ? null : () => _loadFeed(feed),
              icon: const Icon(Icons.refresh_rounded),
            ),
          ],
        ),
        if (_sessionAccount != null)
          Align(
            alignment: Alignment.centerLeft,
            child: Chip(
              key: const ValueKey('x_auth_status_chip'),
              avatar: const Icon(Icons.check_circle_outline_rounded, size: 18),
              label: Text('@${_sessionAccount!['handle'] ?? ''}'),
            ),
          ),
        if (_capabilities != null && !_available) ...[
          _buildDegradedBanner(context, s, gap),
          SizedBox(height: gap),
        ],
        if (_errorCode != null || _notice != null) ...[
          _buildFeedbackBanner(context, s),
          SizedBox(height: gap),
        ],
        if (!_authenticated)
          _buildSurfaceCard(
            context,
            child: Text(s.signInRequiredFeedHint, style: tt.bodyMedium),
          )
        else if (!canLoad)
          _buildSurfaceCard(
            context,
            child: Text(s.degradedSearchHint, style: tt.bodyMedium),
          )
        else if (rows.isEmpty && !_busy)
          _buildSurfaceCard(
            context,
            child: Center(
              child: Text(
                s.noResults,
                style: tt.bodyMedium?.copyWith(color: scheme.onSurfaceVariant),
              ),
            ),
          )
        else
          for (final row in rows) ...[
            _buildTimelinePostCard(context, s, row, gap),
            SizedBox(height: gap),
          ],
        if (cursor != null && cursor.isNotEmpty)
          OutlinedButton(
            key: ValueKey('x_feed_more_${feed.name}'),
            onPressed: _busy ? null : () => _loadFeed(feed, append: true),
            child: Text(s.loadMoreButton),
          ),
      ],
    );
  }

  Widget _buildTimelinePostCard(
    BuildContext context,
    PtiloXStrings s,
    Map<String, Object?> item,
    double gap,
  ) {
    final tt = Theme.of(context).textTheme;
    final scheme = Theme.of(context).colorScheme;
    final id = item['id']?.toString() ?? '';
    final authorId = item['authorId']?.toString() ?? '';
    final handle = item['authorHandle']?.toString() ?? '';
    final authorName = item['authorName']?.toString() ?? handle;
    final avatar = item['authorAvatarUrl']?.toString() ?? '';
    final text = item['text']?.toString() ?? '';
    final liked = _isLiked(item);
    final followed = _isFollowed(item);
    final media = (item['media'] as List? ?? const [])
        .whereType<Map>()
        .map((entry) => Map<String, Object?>.from(entry))
        .toList(growable: false);
    return _buildSurfaceCard(
      context,
      child: Column(
        crossAxisAlignment: CrossAxisAlignment.start,
        spacing: gap,
        children: [
          Row(
            children: [
              if (avatar.isNotEmpty)
                Padding(
                  padding: EdgeInsets.only(right: gap),
                  child: CircleAvatar(
                    radius: 18,
                    backgroundColor: scheme.surfaceContainerHighest,
                    child: ClipOval(
                      child: SizedBox(
                        width: 36,
                        height: 36,
                        child: PtiloAsyncImage(
                          url: avatar,
                          client: widget.client,
                          isThumbnail: true,
                          fallbackIcon: Icons.person_outline_rounded,
                        ),
                      ),
                    ),
                  ),
                ),
              Expanded(
                child: Column(
                  crossAxisAlignment: CrossAxisAlignment.start,
                  children: [
                    if (authorName.isNotEmpty)
                      Text(authorName, style: tt.titleSmall),
                    if (handle.isNotEmpty)
                      Text(
                        '@${handle.replaceFirst(RegExp(r'^@'), '')}',
                        style: tt.bodySmall?.copyWith(
                          color: scheme.onSurfaceVariant,
                        ),
                      ),
                  ],
                ),
              ),
              if (authorId.isNotEmpty)
                TextButton(
                  key: ValueKey('x_feed_follow_$authorId'),
                  onPressed: !_canInteract || !_cap('follow')
                      ? null
                      : () => _performAction(
                          followed
                              ? PtiloXAction.unfollow
                              : PtiloXAction.follow,
                          authorId,
                        ),
                  child: Text(followed ? s.unfollowAction : s.followAction),
                ),
            ],
          ),
          if (text.isNotEmpty) SelectableText(text, style: tt.bodyMedium),
          for (final entry in media)
            if (entry['previewUrl'] case final String url when url.isNotEmpty)
              ClipRRect(
                borderRadius: BorderRadius.circular(16),
                child: AspectRatio(
                  aspectRatio: _mediaAspectRatio(entry),
                  child: Stack(
                    fit: StackFit.expand,
                    children: [
                      PtiloAsyncImage(
                        url: url,
                        client: widget.client,
                        isThumbnail: true,
                        fit: BoxFit.contain,
                        fallbackTopColor: scheme.surfaceContainerHighest,
                        fallbackBottomColor: scheme.surfaceContainerLow,
                        fallbackIcon: Icons.image_not_supported_outlined,
                      ),
                      if (entry['kind'] == 'video' ||
                          entry['kind'] == 'animated_gif') ...[
                        Align(
                          alignment: Alignment.center,
                          child: IconButton(
                            key: ValueKey(
                              'x_video_play_${id}_${media.indexOf(entry)}',
                            ),
                            tooltip: context.t.ptilo.x_video_play,
                            onPressed:
                                (entry['playbackUrl'] as String?)?.isNotEmpty ==
                                    true
                                ? () => _openXVideo(context, entry, id)
                                : null,
                            icon: Icon(
                              Icons.play_circle_fill_rounded,
                              size: 56,
                              color: scheme.onSurface.withValues(alpha: .88),
                            ),
                          ),
                        ),
                      ],
                    ],
                  ),
                ),
              ),
          Row(
            children: [
              if (item['replyCount'] is num)
                Text(
                  '${item['replyCount']} ${s.replyLabel}',
                  style: tt.labelMedium?.copyWith(
                    color: scheme.onSurfaceVariant,
                  ),
                ),
              const Spacer(),
              if (item['favoriteCount'] is num)
                Padding(
                  padding: EdgeInsets.only(right: gap),
                  child: Text('${item['favoriteCount']}'),
                ),
              FilledButton.tonalIcon(
                key: ValueKey('x_like_btn_$id'),
                onPressed: !_canInteract || id.isEmpty || !_cap('like')
                    ? null
                    : () => _performAction(
                        liked ? PtiloXAction.unlike : PtiloXAction.like,
                        id,
                      ),
                icon: Icon(
                  liked
                      ? Icons.favorite_rounded
                      : Icons.favorite_border_rounded,
                  size: 18,
                ),
                label: Text(liked ? s.unlikeAction : s.likeAction),
              ),
            ],
          ),
        ],
      ),
    );
  }

  double _mediaAspectRatio(Map<String, Object?> media) {
    final width = media['width'];
    final height = media['height'];
    if (width is num && height is num && width > 0 && height > 0) {
      return (width / height).clamp(.55, 1.9).toDouble();
    }
    return 1.2;
  }

  @override
  Widget build(BuildContext context) {
    final s = xStrings(context);
    final gap = CalmMetrics.of(context).compactRowVPadding;
    final content = Scaffold(
      appBar: AppBar(
        title: widget.siteTitle ?? Text(s.title),
        actions: [
          IconButton(
            key: const ValueKey('x_refresh_capabilities_btn'),
            tooltip: s.refreshCapabilities,
            onPressed: _busy ? null : _refreshCapabilities,
            icon: const Icon(Icons.refresh_rounded),
          ),
        ],
      ),
      body: SafeArea(
        child: Column(
          children: [
            if (_busy) const LinearProgressIndicator(),
            if (widget.sidebar == null)
              Padding(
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
                        ButtonSegment<PtiloXSection>(
                          value: PtiloXSection.account,
                          label: Text(s.overviewTab),
                          icon: const Icon(Icons.verified_user_outlined),
                        ),
                      ],
                      selected: {_section},
                      onSelectionChanged: (selection) =>
                          _selectSection(selection.first),
                    ),
                  ),
                ),
              ),
            Expanded(
              child: switch (_section) {
                PtiloXSection.home || PtiloXSection.following =>
                  _buildTimelineTab(context, s, gap, _section),
                PtiloXSection.search => _buildSearchTab(context, s, gap),
                PtiloXSection.account => _buildOverviewTab(context, s, gap),
              },
            ),
          ],
        ),
      ),
    );

    return Row(
      children: [
        if (widget.sidebar != null) widget.sidebar!(_section, _selectSection),
        Expanded(key: const ValueKey('x-content'), child: content),
      ],
    );
  }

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
        constraints: const BoxConstraints(maxWidth: 720),
        child: ListView(
          padding: EdgeInsets.all(gap * 2),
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
              Row(
                children: [
                  Expanded(
                    child: Text(s.profileTimelineTitle, style: tt.titleMedium),
                  ),
                  IconButton(
                    key: const ValueKey('x_profile_refresh'),
                    tooltip: s.profileRefresh,
                    onPressed: _busy || !_cap('userTimeline')
                        ? null
                        : () => _loadProfileTimeline(),
                    icon: const Icon(Icons.refresh_rounded),
                  ),
                ],
              ),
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
              else
                for (final post in _profileItems) ...[
                  _buildTimelinePostCard(context, s, post, gap),
                  SizedBox(height: gap),
                ],
              if (_profileCursor != null && _profileCursor!.isNotEmpty)
                OutlinedButton(
                  key: const ValueKey('x_profile_load_more'),
                  onPressed: _busy
                      ? null
                      : () => _loadProfileTimeline(append: true),
                  child: Text(s.loadMoreButton),
                ),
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
        constraints: const BoxConstraints(maxWidth: 720),
        child: ListView(
          padding: EdgeInsets.all(gap * 2),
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
            for (final item in _items) ...[
              _buildResultCard(context, s, item, gap),
              SizedBox(height: gap),
            ],
            if (_nextCursor != null && _nextCursor!.isNotEmpty && onlineReady)
              OutlinedButton(
                key: const ValueKey('x_load_more_btn'),
                onPressed: _busy ? null : () => _runQuery(append: true),
                child: Text(s.loadMoreButton),
              ),
          ],
        ),
      ),
    );
  }

  Widget _buildResultCard(
    BuildContext context,
    PtiloXStrings s,
    Map<String, Object?> item,
    double gap,
  ) {
    final tt = Theme.of(context).textTheme;
    final scheme = Theme.of(context).colorScheme;
    final id = item['id']?.toString() ?? '';
    if (_searchMode == _XSearchMode.users) {
      final handle = item['handle']?.toString() ?? '';
      final name = item['name']?.toString() ?? handle;
      final followed = _isFollowed(item);
      return _buildSurfaceCard(
        context,
        child: Row(
          children: [
            Expanded(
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
    final author =
        item['authorHandle']?.toString() ?? item['authorId']?.toString() ?? '';
    final text = item['text']?.toString() ?? '';
    final liked = _isLiked(item);
    return _buildSurfaceCard(
      context,
      child: Column(
        crossAxisAlignment: CrossAxisAlignment.start,
        spacing: gap,
        children: [
          if (author.isNotEmpty)
            Text(
              author.startsWith('@') ? author : '@$author',
              style: tt.labelLarge?.copyWith(color: scheme.primary),
            ),
          if (text.isNotEmpty) Text(text, style: tt.bodyMedium),
          Align(
            alignment: Alignment.centerRight,
            child: FilledButton.tonalIcon(
              key: ValueKey('x_like_btn_$id'),
              onPressed: !_canInteract || id.isEmpty || !_cap('like')
                  ? null
                  : () => _performAction(
                      liked ? PtiloXAction.unlike : PtiloXAction.like,
                      id,
                    ),
              icon: Icon(
                liked ? Icons.favorite_rounded : Icons.favorite_border_rounded,
                size: 18,
              ),
              label: Text(liked ? s.unlikeAction : s.likeAction),
            ),
          ),
        ],
      ),
    );
  }
}
