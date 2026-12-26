part of 'ptilo_reaction_store.dart';

extension PtiloReactionStoreRating on PtiloReactionStore {
  double? ratingFor(PtiloReactionSubject subject, String key) =>
      stateFor(subject, key)?.rating;

  Future<PtiloReactionMutationResult> setRating({
    required PtiloReactionSubject subject,
    required String subjectKey,
    required double? rating,
    PtiloArtworkItem? artwork,
    BuildContext? snackbarContext,
    bool showUndo = true,
  }) async {
    final key = subjectKey.trim();
    final account = _accountId;
    final previous = stateFor(subject, key);
    final normalized = rating == null ? null : snapVenireRating(rating);
    final result = await client.setReactionRating(
      subject: subject,
      subjectKey: key,
      rating: normalized,
      accountId: account,
    );
    if (_disposed || account != _accountId) return result;
    final resolvedKey = result.subjectKey.isNotEmpty ? result.subjectKey : key;
    final nextState = PtiloReactionState(
      subject: subject,
      subjectKey: resolvedKey,
      emojiIds: result.emojiIds,
      rating: result.rating,
      isKept: result.isKept,
      explicitKeep: result.explicitKeep,
    );
    final map = _mapFor(subject);
    map[key] = nextState;
    map[resolvedKey] = nextState;

    if (subject == PtiloReactionSubject.artwork) {
      if (normalized != null && autoBookmarkOnReact && artwork != null) {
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
    _notifySubjects(subject, [key, resolvedKey]);
    _notify();

    final ratingChanged = previous?.rating != result.rating;
    if (showUndo &&
        ratingChanged &&
        result.undoToken != null &&
        snackbarContext != null &&
        snackbarContext.mounted) {
      _showRatingUndoSnackBar(
        snackbarContext,
        rating: result.rating,
        undoToken: result.undoToken!,
        autoExitedKeep: result.autoExitedKeep,
        artwork: artwork,
      );
    }
    return result;
  }
}
