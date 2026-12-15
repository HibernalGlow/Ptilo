import 'dart:async';
import 'dart:collection';
import 'dart:convert';
import 'dart:io' show File;

import 'package:flutter/foundation.dart' show kIsWeb;
import 'package:flutter/material.dart';
import 'package:ptilo_bridge/ptilo_bridge.dart';
import 'package:venire_design_system/venire_design_system.dart';

import 'package:ptilo_flutter/features/settings/ptilo_settings_store.dart';
import 'package:ptilo_flutter/i18n/strings.g.dart';
import 'package:ptilo_flutter/workspace/ptilo_workspace_controller.dart';

/// Shared state store for Ptilo's Emoji Reaction system, radial wheel config,
/// dual-scope recent lists, and unified local Keep synchronization.
class PtiloReactionStore extends ChangeNotifier {
  PtiloReactionStore({
    required this.client,
    this.controller,
    this.settingsStore,
    this.onAutoBookmarkArtwork,
  }) {
    _replaceCatalog(PtiloReactionEmoji.builtinDefaults, notify: false);
    settingsStore?.addListener(_onSettingsChanged);
  }

  final PtiloCoreClient client;
  final PtiloWorkspaceController? controller;
  final PtiloSettingsStore? settingsStore;
  final Future<void> Function(PtiloArtworkItem artwork)? onAutoBookmarkArtwork;

  static const String wheelConfigSettingKey = 'reactions.wheelConfig';
  static const String autoBookmarkSettingKey = 'reactions.autoBookmarkOnReact';
  static const int maxRecentPerScope = 12;

  bool _disposed = false;
  bool _hydrated = false;
  String? _cachedWheelConfigRaw;
  VenireReactionWheelConfig _wheelConfig = VenireReactionWheelConfig.defaults;
  bool? _localAutoBookmarkOverride;

  final List<PtiloReactionEmoji> _catalog = <PtiloReactionEmoji>[];
  final Map<String, PtiloReactionEmoji> _catalogById =
      <String, PtiloReactionEmoji>{};
  final Map<String, PtiloReactionState> _artworkStates =
      <String, PtiloReactionState>{};
  final Map<String, PtiloReactionState> _artistStates =
      <String, PtiloReactionState>{};
  final List<String> _recentArtworkIds = <String>[];
  final List<String> _recentArtistIds = <String>[];
  final List<PtiloSavedReactionView> _savedViews = <PtiloSavedReactionView>[];

  final Set<String> _pendingArtworkKeys = <String>{};
  final Set<String> _pendingArtistKeys = <String>{};
  final Set<String> _inFlightArtworkKeys = <String>{};
  final Set<String> _inFlightArtistKeys = <String>{};
  final Set<String> _recentlyAutoExitedArtworkKeys = <String>{};
  final Set<String> _externalKeptHints = <String>{};
  bool _batchScheduled = false;

  bool get hydrated => _hydrated;
  List<PtiloReactionEmoji> get catalog => UnmodifiableListView(_catalog);
  List<PtiloSavedReactionView> get savedViews =>
      UnmodifiableListView(_savedViews);

  /// Canonical artwork key matching Rust `normalize_artwork_key`.
  static String artworkSubjectKey(PtiloArtworkItem art) {
    final sid = art.sourceId.trim().isEmpty
        ? 'pixiv'
        : art.sourceId.trim().toLowerCase();
    return '$sid:${art.id.trim()}';
  }

  /// Canonical artist key matching Rust `resolve_artist_subject_key`.
  static String artistSubjectKey(
    String artistId, {
    PtiloArtistIdentitySnapshot? identity,
  }) {
    final id = identity?.identityId.trim() ?? '';
    if (id.isNotEmpty) return 'identity:$id';
    final raw = artistId.trim();
    if (raw.startsWith('identity:')) return raw;
    if (raw.startsWith('artist:')) {
      final uid = raw.substring('artist:'.length).trim();
      if (uid.isNotEmpty) return 'pixiv:$uid';
    }
    if (RegExp(r'^\d+$').hasMatch(raw)) {
      return 'pixiv:$raw';
    }
    return raw;
  }

  /// Fixed-angle radial wheel configuration (never reordered by recent picks).
  VenireReactionWheelConfig get wheelConfig {
    final store = settingsStore;
    if (store == null) return _wheelConfig;
    final raw = store.stringValue(wheelConfigSettingKey, '');
    if (raw == _cachedWheelConfigRaw) return _wheelConfig;
    _cachedWheelConfigRaw = raw;
    if (raw.trim().isEmpty) {
      _wheelConfig = VenireReactionWheelConfig.defaults;
      return _wheelConfig;
    }
    try {
      final decoded = jsonDecode(raw);
      if (decoded is Map) {
        _wheelConfig = VenireReactionWheelConfig.fromJson(
          Map<String, Object?>.from(decoded),
        );
      }
    } catch (_) {
      _wheelConfig = VenireReactionWheelConfig.defaults;
    }
    return _wheelConfig;
  }

  /// Whether reacting to an artwork also bookmarks it remotely (default OFF).
  bool get autoBookmarkOnReact =>
      _localAutoBookmarkOverride ??
      settingsStore?.boolValue(autoBookmarkSettingKey, false) ??
      false;

  Future<void> updateWheelConfig(VenireReactionWheelConfig next) async {
    final enabledTwitter =
        next.useTwitterEmojiFont && !_wheelConfig.useTwitterEmojiFont;
    _wheelConfig = next;
    final encoded = jsonEncode(next.toJson());
    _cachedWheelConfigRaw = encoded;
    _notify();
    if (enabledTwitter) _prefetchTwemojiCatalog();
    if (settingsStore != null) {
      await settingsStore!.setValue(wheelConfigSettingKey, encoded);
    }
  }

  void _prefetchTwemojiCatalog() {
    if (!wheelConfig.useTwitterEmojiFont) return;
    unawaited(
      VenireEmojiFont.prefetchGlyphs(
        _catalog.map((e) => e.glyph).where((g) => g.isNotEmpty),
      ),
    );
  }

  Future<void> setAutoBookmarkOnReact(bool enabled) async {
    _localAutoBookmarkOverride = enabled;
    _notify();
    if (settingsStore != null) {
      await settingsStore!.setValue(autoBookmarkSettingKey, enabled);
    }
  }

  void _onSettingsChanged() {
    if (_disposed) return;
    _localAutoBookmarkOverride = null;
    _cachedWheelConfigRaw = null;
    _notify();
  }

  PtiloReactionEmoji? emojiById(String emojiId) => _catalogById[emojiId];

  PtiloReactionState? stateFor(PtiloReactionSubject subject, String key) {
    final normalized = key.trim();
    if (normalized.isEmpty) return null;
    return _mapFor(subject)[normalized];
  }

  bool wasRecentlyAutoExitedArtwork(String key) =>
      _recentlyAutoExitedArtworkKeys.contains(key.trim());

  /// Resolves the effective Keep flag uniting active reactions, stored Keep
  /// flags, external Keep toggles, and recent reaction auto-exits.
  bool isArtworkKeptEffective(
    PtiloArtworkItem art, {
    required bool fallbackKept,
  }) {
    final key = artworkSubjectKey(art);
    final state = stateFor(PtiloReactionSubject.artwork, key);
    if (state != null && state.emojiIds.isNotEmpty) return true;
    return (state?.isKept ?? false) ||
        (fallbackKept && !wasRecentlyAutoExitedArtwork(key));
  }

  /// Synchronizes cached artwork Keep flag when external `widget.isKept` changes
  /// (e.g. legacy Keep button or isolated widget tests).
  void reconcileExternalArtworkKeep(
    PtiloArtworkItem art, {
    required bool isKept,
  }) {
    final key = artworkSubjectKey(art);
    if (isKept) {
      _recentlyAutoExitedArtworkKeys.remove(key);
      _externalKeptHints.add(key);
    } else {
      _externalKeptHints.remove(key);
    }
    final existing = _artworkStates[key];
    if (existing == null) return;
    if (isKept) {
      if (!existing.isKept) {
        _artworkStates[key] = PtiloReactionState(
          subject: PtiloReactionSubject.artwork,
          subjectKey: existing.subjectKey,
          emojiIds: existing.emojiIds,
          isKept: true,
          explicitKeep: true,
        );
      }
    } else if (existing.emojiIds.isEmpty && existing.isKept) {
      _artworkStates[key] = PtiloReactionState(
        subject: PtiloReactionSubject.artwork,
        subjectKey: existing.subjectKey,
        emojiIds: const [],
        isKept: false,
        explicitKeep: false,
      );
    }
  }

  /// Active emojis ordered by user catalog priority (`sortOrder`).
  List<PtiloReactionEmoji> activeEmojisFor(
    PtiloReactionSubject subject,
    String key,
  ) {
    final state = stateFor(subject, key);
    if (state == null || state.emojiIds.isEmpty) return const [];
    final out = <PtiloReactionEmoji>[];
    final seen = <String>{};
    for (final id in state.emojiIds) {
      if (!seen.add(id)) continue;
      final emoji = _catalogById[id];
      if (emoji != null && !emoji.isDeleted) {
        out.add(emoji);
      }
    }
    out.sort((a, b) {
      final byOrder = a.sortOrder.compareTo(b.sortOrder);
      if (byOrder != 0) return byOrder;
      return a.emojiId.compareTo(b.emojiId);
    });
    return List<PtiloReactionEmoji>.unmodifiable(out);
  }

  /// Per-scope recently used list (max 12), rendered only in the Full Picker.
  List<PtiloReactionEmoji> recentEmojisFor(PtiloReactionSubject subject) {
    final ids = subject == PtiloReactionSubject.artist
        ? _recentArtistIds
        : _recentArtworkIds;
    final out = <PtiloReactionEmoji>[];
    for (final id in ids) {
      final emoji = _catalogById[id];
      if (emoji != null && !emoji.isDeleted) {
        out.add(emoji);
      }
      if (out.length >= maxRecentPerScope) break;
    }
    return List<PtiloReactionEmoji>.unmodifiable(out);
  }

  /// Converts active emoji items into display slots for pills or radial wheel.
  List<VenireReactionSlotItem> toPillItems(
    List<PtiloReactionEmoji> emojis, {
    double imageSize = 14,
  }) => [
    for (final e in emojis)
      VenireReactionSlotItem(
        id: e.emojiId,
        glyph: e.glyph,
        label: e.label,
        selected: true,
        imageWidget: _buildImageWidget(e, size: imageSize),
      ),
  ];

  /// Builds fixed-order radial wheel slots (never reordered by recent picks).
  List<VenireReactionSlotItem> buildWheelSlots(
    List<String> slotIds,
    Set<String> activeEmojiIds, {
    double imageSize = 20,
  }) {
    final out = <VenireReactionSlotItem>[];
    for (final id in slotIds) {
      final emoji = _catalogById[id];
      if (emoji == null || emoji.isDeleted) continue;
      out.add(
        VenireReactionSlotItem(
          id: emoji.emojiId,
          glyph: emoji.glyph,
          label: emoji.label,
          selected: activeEmojiIds.contains(emoji.emojiId),
          imageWidget: _buildImageWidget(emoji, size: imageSize),
        ),
      );
    }
    return List<VenireReactionSlotItem>.unmodifiable(out);
  }

  static Widget buildEmojiVisual(
    PtiloReactionEmoji emoji, {
    double size = 16,
    bool useTwitterEmojiFont = true,
  }) =>
      _buildImageWidget(
        emoji,
        size: size,
        useTwitterEmojiFont: useTwitterEmojiFont,
      ) ??
      VenireEmojiGlyph(
        emoji.glyph,
        size: size,
        height: 1,
        useTwitterEmojiFont: useTwitterEmojiFont,
      );

  static Widget? _buildImageWidget(
    PtiloReactionEmoji emoji, {
    required double size,
    bool useTwitterEmojiFont = true,
  }) {
    final ref = emoji.imageRef.trim();
    if (ref.isEmpty || kIsWeb) return null;
    if (ref.startsWith('http://') || ref.startsWith('https://')) {
      return ClipOval(
        child: Image.network(
          ref,
          width: size,
          height: size,
          fit: BoxFit.cover,
          errorBuilder: (_, _, _) => VenireEmojiGlyph(
            emoji.glyph,
            size: size * 0.85,
            height: 1,
            useTwitterEmojiFont: useTwitterEmojiFont,
          ),
        ),
      );
    }
    return ClipOval(
      child: Image.file(
        File(ref),
        width: size,
        height: size,
        fit: BoxFit.cover,
        errorBuilder: (_, _, _) => VenireEmojiGlyph(
          emoji.glyph,
          size: size * 0.85,
          height: 1,
          useTwitterEmojiFont: useTwitterEmojiFont,
        ),
      ),
    );
  }

  Future<void> hydrate() async {
    _prefetchTwemojiCatalog();
    try {
      final cat = await client.listReactionCatalog();
      if (cat.items.isNotEmpty) {
        _replaceCatalog(cat.items, notify: false);
        _prefetchTwemojiCatalog();
      }
      final recentArtwork = await client.listRecentReactions(
        subject: PtiloReactionSubject.artwork,
        limit: maxRecentPerScope,
      );
      final recentArtist = await client.listRecentReactions(
        subject: PtiloReactionSubject.artist,
        limit: maxRecentPerScope,
      );
      final views = await client.listSavedReactionViews();
      if (_disposed) return;
      _recentArtworkIds
        ..clear()
        ..addAll(recentArtwork.take(maxRecentPerScope));
      _recentArtistIds
        ..clear()
        ..addAll(recentArtist.take(maxRecentPerScope));
      _savedViews
        ..clear()
        ..addAll(views.where((v) => v.deletedAt == null));
      _hydrated = true;
      _notify();
    } catch (_) {
      // Keep builtin defaults available even before bridge hydration succeeds.
    }
  }

  /// Schedules a coalesced `reactions.batch_get` fetch when [subjectKey] has
  /// not yet been cached for [subject].
  void ensureLoaded(
    PtiloReactionSubject subject,
    String subjectKey, {
    bool initialKeptHint = false,
  }) {
    final key = subjectKey.trim();
    if (_disposed || key.isEmpty) return;
    if (subject == PtiloReactionSubject.artwork && initialKeptHint) {
      _externalKeptHints.add(key);
      _recentlyAutoExitedArtworkKeys.remove(key);
    }
    if (_mapFor(subject).containsKey(key)) return;
    final pending = subject == PtiloReactionSubject.artist
        ? _pendingArtistKeys
        : _pendingArtworkKeys;
    final inFlight = subject == PtiloReactionSubject.artist
        ? _inFlightArtistKeys
        : _inFlightArtworkKeys;
    if (pending.contains(key) || inFlight.contains(key)) return;
    pending.add(key);
    if (_batchScheduled) return;
    _batchScheduled = true;
    scheduleMicrotask(() {
      _batchScheduled = false;
      if (!_disposed) {
        unawaited(_flushPendingBatchLoads());
      }
    });
  }

  Future<void> _flushPendingBatchLoads() async {
    if (_pendingArtworkKeys.isNotEmpty) {
      final batch = _pendingArtworkKeys.toList(growable: false);
      _pendingArtworkKeys.clear();
      _inFlightArtworkKeys.addAll(batch);
      try {
        final fetched = await client.batchGetReactions(
          subject: PtiloReactionSubject.artwork,
          subjectKeys: batch,
          accountId: controller?.activeAccountId ?? 0,
        );
        if (!_disposed) {
          _storeBatchResult(PtiloReactionSubject.artwork, fetched);
        }
      } catch (_) {
        // Leave missing entries uncached so explicit reloads can retry.
      } finally {
        _inFlightArtworkKeys.removeAll(batch);
      }
    }
    if (_pendingArtistKeys.isNotEmpty) {
      final batch = _pendingArtistKeys.toList(growable: false);
      _pendingArtistKeys.clear();
      _inFlightArtistKeys.addAll(batch);
      try {
        final fetched = await client.batchGetReactions(
          subject: PtiloReactionSubject.artist,
          subjectKeys: batch,
          accountId: controller?.activeAccountId ?? 0,
        );
        if (!_disposed) {
          _storeBatchResult(PtiloReactionSubject.artist, fetched);
        }
      } catch (_) {
        // Leave missing entries uncached so explicit reloads can retry.
      } finally {
        _inFlightArtistKeys.removeAll(batch);
      }
    }
  }

  void _storeBatchResult(
    PtiloReactionSubject subject,
    Map<String, PtiloReactionState> fetched,
  ) {
    final map = _mapFor(subject);
    for (final entry in fetched.entries) {
      var resolved = entry.value;
      if (subject == PtiloReactionSubject.artwork &&
          !resolved.isKept &&
          resolved.emojiIds.isEmpty &&
          !_recentlyAutoExitedArtworkKeys.contains(entry.key) &&
          _externalKeptHints.contains(entry.key)) {
        resolved = PtiloReactionState(
          subject: resolved.subject,
          subjectKey: resolved.subjectKey,
          emojiIds: const [],
          isKept: true,
          explicitKeep: true,
        );
      }
      map[entry.key] = resolved;
      if (resolved.subjectKey.isNotEmpty && resolved.subjectKey != entry.key) {
        map[resolved.subjectKey] = resolved;
      }
    }
    _notify();
  }

  Future<PtiloReactionMutationResult> toggleReaction({
    required PtiloReactionSubject subject,
    required String subjectKey,
    required String emojiId,
    PtiloArtworkItem? artwork,
    BuildContext? snackbarContext,
    bool showUndoOnRemove = false,
  }) async {
    final key = subjectKey.trim();
    final result = await client.toggleReaction(
      subject: subject,
      subjectKey: key,
      emojiId: emojiId,
      accountId: controller?.activeAccountId ?? 0,
    );
    if (_disposed) return result;
    final resolvedKey = result.subjectKey.isNotEmpty ? result.subjectKey : key;
    final nextState = PtiloReactionState(
      subject: subject,
      subjectKey: resolvedKey,
      emojiIds: result.emojiIds,
      isKept: result.isKept,
      explicitKeep: result.explicitKeep,
    );
    final map = _mapFor(subject);
    map[key] = nextState;
    map[resolvedKey] = nextState;

    if (result.active == true) {
      _recordRecent(subject, emojiId);
      if (subject == PtiloReactionSubject.artwork &&
          autoBookmarkOnReact &&
          artwork != null) {
        final alreadyBookmarked =
            controller?.bookmarkedIds.contains(artwork.id) ??
            artwork.initialBookmarked;
        if (!alreadyBookmarked) {
          final hook = onAutoBookmarkArtwork;
          if (hook != null) {
            unawaited(hook(artwork));
          } else if (controller != null) {
            unawaited(controller!.toggleBookmark(artwork));
          }
        }
      }
    }

    if (subject == PtiloReactionSubject.artwork) {
      if (result.autoExitedKeep) {
        _recentlyAutoExitedArtworkKeys.add(key);
        _recentlyAutoExitedArtworkKeys.add(resolvedKey);
        _externalKeptHints.remove(key);
        _externalKeptHints.remove(resolvedKey);
      } else if (result.isKept) {
        _recentlyAutoExitedArtworkKeys.remove(key);
        _recentlyAutoExitedArtworkKeys.remove(resolvedKey);
      }
      if (artwork != null) {
        controller?.syncArtworkKeptFromReaction(artwork, kept: result.isKept);
      }
    }

    controller?.invalidateCollectionFilterCache();
    _notify();

    if (result.active == false &&
        showUndoOnRemove &&
        result.undoToken != null &&
        snackbarContext != null &&
        snackbarContext.mounted) {
      _showUndoSnackBar(
        snackbarContext,
        emojiId: emojiId,
        undoToken: result.undoToken!,
        autoExitedKeep: result.autoExitedKeep,
        artwork: artwork,
      );
    }
    return result;
  }

  Future<bool> undo(
    String undoToken, {
    PtiloArtworkItem? artwork,
    Map<String, PtiloArtworkItem> artworksByKey = const {},
  }) async {
    final res = await client.undoReactions(undoToken);
    if (_disposed || !res.restored) return res.restored;
    for (final item in res.items) {
      _mapFor(item.subject)[item.subjectKey] = item;
      if (item.subject == PtiloReactionSubject.artwork) {
        if (item.isKept) {
          _recentlyAutoExitedArtworkKeys.remove(item.subjectKey);
        } else {
          _recentlyAutoExitedArtworkKeys.add(item.subjectKey);
          _externalKeptHints.remove(item.subjectKey);
        }
        final targetArt =
            artworksByKey[item.subjectKey] ??
            (artwork != null && artworkSubjectKey(artwork) == item.subjectKey
                ? artwork
                : null);
        if (targetArt != null) {
          controller?.syncArtworkKeptFromReaction(
            targetArt,
            kept: item.isKept,
          );
        }
      }
    }
    controller?.invalidateCollectionFilterCache();
    _notify();
    return true;
  }

  Future<PtiloReactionBatchResult> batchApplyReactions({
    required PtiloReactionSubject subject,
    required List<PtiloArtworkItem> artworks,
    List<String> addEmojiIds = const [],
    List<String> removeEmojiIds = const [],
    BuildContext? snackbarContext,
  }) async {
    final keys = [
      for (final art in artworks) artworkSubjectKey(art),
    ];
    final byKey = {
      for (final art in artworks) artworkSubjectKey(art): art,
    };
    final res = await client.batchApplyReactions(
      subject: subject,
      subjectKeys: keys,
      addEmojiIds: addEmojiIds,
      removeEmojiIds: removeEmojiIds,
      accountId: controller?.activeAccountId ?? 0,
    );
    if (_disposed) return res;
    _applyBatchArtworkResult(res, byKey);
    for (final id in addEmojiIds) {
      _recordRecent(subject, id);
    }
    controller?.invalidateCollectionFilterCache();
    _notify();
    if (snackbarContext != null && snackbarContext.mounted) {
      _showBatchUndoSnackBar(
        snackbarContext,
        undoToken: res.undoToken,
        byKey: byKey,
        messageBuilder: (labels) =>
            labels.reaction_batch_apply_done(count: res.updatedCount),
      );
    }
    return res;
  }

  void _applyBatchArtworkResult(
    PtiloReactionBatchResult res,
    Map<String, PtiloArtworkItem> byKey,
  ) {
    for (final item in res.items) {
      _mapFor(item.subject)[item.subjectKey] = item;
      if (item.subject == PtiloReactionSubject.artwork) {
        if (item.isKept) {
          _recentlyAutoExitedArtworkKeys.remove(item.subjectKey);
        } else {
          _recentlyAutoExitedArtworkKeys.add(item.subjectKey);
          _externalKeptHints.remove(item.subjectKey);
        }
        final art = byKey[item.subjectKey];
        if (art != null) {
          controller?.syncArtworkKeptFromReaction(art, kept: item.isKept);
        }
      }
    }
  }

  void _showBatchUndoSnackBar(
    BuildContext? snackbarContext, {
    required String? undoToken,
    required Map<String, PtiloArtworkItem> byKey,
    required String Function(dynamic labels) messageBuilder,
  }) {
    if (undoToken == null ||
        snackbarContext == null ||
        !snackbarContext.mounted) {
      return;
    }
    final messenger = ScaffoldMessenger.maybeOf(snackbarContext);
    if (messenger == null) return;
    final labels = snackbarContext.t.ptilo;
    const undoDuration = Duration(seconds: 5);
    messenger.hideCurrentSnackBar();
    messenger.showSnackBar(
      SnackBar(
        duration: undoDuration,
        content: Text(messageBuilder(labels)),
        action: SnackBarAction(
          label: labels.reaction_undo,
          onPressed: () {
            unawaited(undo(undoToken, artworksByKey: byKey));
          },
        ),
      ),
    );
  }

  Future<PtiloSavedReactionView> upsertSavedView({
    String? viewId,
    required String name,
    required Map<String, Object?> filterJsonMap,
    int? sortOrder,
  }) async {
    final created = await client.upsertSavedReactionView(
      viewId: viewId,
      name: name,
      filterJson: jsonEncode(filterJsonMap),
      sortOrder: sortOrder ?? _savedViews.length,
    );
    if (_disposed) return created;
    final list = await client.listSavedReactionViews();
    if (!_disposed) {
      _savedViews
        ..clear()
        ..addAll(list.where((v) => v.deletedAt == null));
      _notify();
    }
    return created;
  }

  Future<bool> deleteSavedView(String viewId) async {
    final deleted = await client.deleteSavedReactionView(viewId);
    if (_disposed || !deleted) return deleted;
    _savedViews.removeWhere((v) => v.viewId == viewId);
    _notify();
    return true;
  }

  static String suggestSavedViewName({
    required List<String> artworkEmojiIds,
    required List<String> artistEmojiIds,
    required String keepScope,
    required List<PtiloReactionEmoji> catalog,
    required String plainKeepFallback,
    required String defaultFallback,
  }) {
    if (keepScope == 'plain_keep_only' &&
        artworkEmojiIds.isEmpty &&
        artistEmojiIds.isEmpty) {
      return plainKeepFallback;
    }
    final byId = {for (final e in catalog) e.emojiId: e};
    final parts = <String>[];
    for (final id in [...artworkEmojiIds, ...artistEmojiIds]) {
      final emoji = byId[id];
      if (emoji != null) {
        parts.add(
          emoji.glyph.isNotEmpty ? '${emoji.glyph} ${emoji.label}' : emoji.label,
        );
      }
    }
    if (parts.isEmpty) return defaultFallback;
    return parts.take(3).join(' · ');
  }

  Future<PtiloReactionEmoji> upsertCustomEmoji({
    String? emojiId,
    String? glyph,
    String? imageRef,
    required String label,
    String groupKey = 'other',
    String? equivalentTag,
    int? sortOrder,
  }) async {
    final created = await client.upsertReactionEmoji(
      emojiId: emojiId,
      glyph: glyph,
      imageRef: imageRef,
      label: label,
      groupKey: groupKey,
      equivalentTag: equivalentTag,
      sortOrder: sortOrder,
    );
    if (_disposed) return created;
    final cat = await client.listReactionCatalog();
    if (!_disposed && cat.items.isNotEmpty) {
      _replaceCatalog(cat.items, notify: false);
    } else if (!_disposed) {
      _replaceCatalog([
        ..._catalog.where((e) => e.emojiId != created.emojiId),
        created,
      ], notify: false);
    }
    if (!_disposed) {
      controller?.invalidateCollectionFilterCache();
      _notify();
    }
    return created;
  }

  Future<bool> deleteCustomEmoji(String emojiId) async {
    final deleted = await client.deleteReactionEmoji(emojiId);
    if (_disposed || !deleted) return deleted;
    _catalog.removeWhere((e) => e.emojiId == emojiId);
    _catalogById.remove(emojiId);
    for (final map in [_artworkStates, _artistStates]) {
      final updates = <String, PtiloReactionState>{};
      for (final entry in map.entries) {
        if (entry.value.emojiIds.contains(emojiId)) {
          final nextIds = entry.value.emojiIds
              .where((id) => id != emojiId)
              .toList(growable: false);
          updates[entry.key] = PtiloReactionState(
            subject: entry.value.subject,
            subjectKey: entry.value.subjectKey,
            emojiIds: nextIds,
            isKept: entry.value.isKept,
            explicitKeep: entry.value.explicitKeep,
          );
        }
      }
      map.addAll(updates);
    }
    controller?.invalidateCollectionFilterCache();
    _notify();
    return true;
  }

  Future<List<PtiloReactionEmoji>> reorderCatalog(List<String> orderedIds) async {
    final updated = await client.reorderReactionEmojis(orderedIds);
    if (_disposed) return updated;
    if (updated.isNotEmpty) {
      _replaceCatalog(updated, notify: true);
    }
    return catalog;
  }

  Future<PtiloReactionBatchResult> applyArtistReactionsToWorks({
    required String artistKey,
    required List<PtiloArtworkItem> artworks,
    List<String> emojiIds = const [],
    BuildContext? snackbarContext,
  }) async {
    final keys = [
      for (final art in artworks) artworkSubjectKey(art),
    ];
    final byKey = {
      for (final art in artworks) artworkSubjectKey(art): art,
    };
    final res = await client.applyArtistReactionsToWorks(
      artistKey: artistKey,
      artworkKeys: keys,
      emojiIds: emojiIds,
      accountId: controller?.activeAccountId ?? 0,
    );
    if (_disposed) return res;
    _applyBatchArtworkResult(res, byKey);
    controller?.invalidateCollectionFilterCache();
    _notify();
    if (snackbarContext != null && snackbarContext.mounted) {
      _showBatchUndoSnackBar(
        snackbarContext,
        undoToken: res.undoToken,
        byKey: byKey,
        messageBuilder: (labels) =>
            labels.reaction_artist_apply_all_done(count: res.updatedCount),
      );
    }
    return res;
  }

  void _showUndoSnackBar(
    BuildContext context, {
    required String emojiId,
    required String undoToken,
    required bool autoExitedKeep,
    PtiloArtworkItem? artwork,
  }) {
    final messenger = ScaffoldMessenger.maybeOf(context);
    if (messenger == null) return;
    final emoji = _catalogById[emojiId];
    final emojiText = emoji == null
        ? emojiId
        : (emoji.glyph.isNotEmpty ? emoji.glyph : emoji.label);
    final labels = context.t.ptilo;
    final msg = autoExitedKeep
        ? labels.reaction_removed_with_keep_exit(emoji: emojiText)
        : labels.reaction_removed(emoji: emojiText);
    const undoDuration = Duration(seconds: 5);
    messenger.hideCurrentSnackBar();
    messenger.showSnackBar(
      SnackBar(
        duration: undoDuration,
        content: Text(msg),
        action: SnackBarAction(
          label: labels.reaction_undo,
          onPressed: () {
            unawaited(undo(undoToken, artwork: artwork));
          },
        ),
      ),
    );
  }

  void _recordRecent(PtiloReactionSubject subject, String emojiId) {
    final list = subject == PtiloReactionSubject.artist
        ? _recentArtistIds
        : _recentArtworkIds;
    list.remove(emojiId);
    list.insert(0, emojiId);
    if (list.length > maxRecentPerScope) {
      list.removeRange(maxRecentPerScope, list.length);
    }
  }

  Map<String, PtiloReactionState> _mapFor(PtiloReactionSubject subject) =>
      subject == PtiloReactionSubject.artist ? _artistStates : _artworkStates;

  void _replaceCatalog(
    List<PtiloReactionEmoji> items, {
    required bool notify,
  }) {
    final active = items.where((e) => !e.isDeleted).toList()
      ..sort((a, b) {
        final byOrder = a.sortOrder.compareTo(b.sortOrder);
        if (byOrder != 0) return byOrder;
        return a.emojiId.compareTo(b.emojiId);
      });
    _catalog
      ..clear()
      ..addAll(active);
    _catalogById
      ..clear()
      ..addEntries(active.map((e) => MapEntry(e.emojiId, e)));
    if (notify) _notify();
  }

  void _notify() {
    if (!_disposed) notifyListeners();
  }

  @override
  void dispose() {
    _disposed = true;
    settingsStore?.removeListener(_onSettingsChanged);
    super.dispose();
  }
}

/// Provides [PtiloReactionStore] across cards, detail pages, artist workspaces,
/// keep vault, and settings panels.
class PtiloReactionScope extends InheritedNotifier<PtiloReactionStore> {
  const PtiloReactionScope({
    super.key,
    required PtiloReactionStore store,
    required super.child,
  }) : super(notifier: store);

  static PtiloReactionStore? maybeOf(BuildContext context) =>
      context.dependOnInheritedWidgetOfExactType<PtiloReactionScope>()?.notifier;

  static PtiloReactionStore of(BuildContext context) {
    final store = maybeOf(context);
    assert(store != null, 'PtiloReactionScope not found in widget tree');
    return store!;
  }
}

/// Lifecycle host creating, hydrating, and disposing a [PtiloReactionStore].
class PtiloReactionScopeHost extends StatefulWidget {
  const PtiloReactionScopeHost({
    super.key,
    required this.controller,
    required this.settingsStore,
    required this.child,
  });

  final PtiloWorkspaceController controller;
  final PtiloSettingsStore settingsStore;
  final Widget child;

  @override
  State<PtiloReactionScopeHost> createState() => _PtiloReactionScopeHostState();
}

class _PtiloReactionScopeHostState extends State<PtiloReactionScopeHost> {
  late final PtiloReactionStore _store;

  @override
  void initState() {
    super.initState();
    _store = PtiloReactionStore(
      client: widget.controller.client,
      controller: widget.controller,
      settingsStore: widget.settingsStore,
    );
    unawaited(_store.hydrate());
  }

  @override
  void dispose() {
    _store.dispose();
    super.dispose();
  }

  @override
  Widget build(BuildContext context) =>
      PtiloReactionScope(store: _store, child: widget.child);
}
