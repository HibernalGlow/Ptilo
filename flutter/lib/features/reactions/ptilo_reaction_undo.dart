part of 'ptilo_reaction_store.dart';

extension _ReactionUndo on PtiloReactionStore {
  static const _reactionUndoTopic = VenireNotifyTopic(
    id: 'ptilo.reaction.undo',
    policy: VenireNotifyPolicy.actionFeedback,
    throttle: Duration.zero,
  );

  void _offerUndo(
    BuildContext context, {
    required String? undoToken,
    required String message,
    PtiloArtworkItem? artwork,
    Map<String, PtiloArtworkItem> byKey = const {},
  }) {
    if (undoToken == null || !context.mounted) return;
    final labels = context.t.ptilo;
    final account = _accountId;
    bool current() => !_disposed && account == _accountId;
    var consumed = false;
    final action = VenireDelegatedUndo(
      available: () => !consumed && current(),
      perform: () async {
        consumed = true;
        try {
          if (await undo(undoToken, artwork: artwork, artworksByKey: byKey)) {
            return;
          }
        } on Exception {
          // A rejected or expired token cannot be replayed.
        }
        if (current()) {
          VenireNotifyGateway.instance.submit(
            VenireNotifyEvent(
              topic: _reactionUndoTopic,
              title: labels.failed,
              tone: VenireTone.error,
              duration: const Duration(seconds: 3),
              userInitiated: true,
              context: context.mounted ? context : null,
            ),
          );
        }
      },
    );
    VenireNotifyGateway.instance.submit(
      VenireNotifyEvent(
        topic: _reactionUndoTopic,
        title: message,
        tone: VenireTone.info,
        icon: Icons.undo_rounded,
        actionLabel: labels.reaction_undo,
        onAction: action.undo,
        onDismiss: () {
          consumed = true;
        },
        duration: const Duration(seconds: 5),
        userInitiated: true,
        context: context,
      ),
    );
  }

  void _showUndoSnackBar(
    BuildContext context, {
    required String emojiId,
    required String undoToken,
    required bool autoExitedKeep,
    PtiloArtworkItem? artwork,
  }) {
    final emoji = _catalogById[emojiId];
    final emojiText = emoji == null
        ? emojiId
        : (emoji.glyph.isNotEmpty ? emoji.glyph : emoji.label);
    final labels = context.t.ptilo;
    final msg = autoExitedKeep
        ? labels.reaction_removed_with_keep_exit(emoji: emojiText)
        : labels.reaction_removed(emoji: emojiText);
    _offerUndo(context, undoToken: undoToken, message: msg, artwork: artwork);
  }

  void _showRatingUndoSnackBar(
    BuildContext context, {
    required double? rating,
    required String undoToken,
    required bool autoExitedKeep,
    PtiloArtworkItem? artwork,
  }) {
    final labels = context.t.ptilo;
    final formatted = formatVenireRating(rating);
    final msg = formatted != null
        ? labels.reaction_rating_set_toast(score: formatted)
        : autoExitedKeep
        ? labels.reaction_rating_cleared_with_keep_exit
        : labels.reaction_rating_cleared_toast;
    _offerUndo(context, undoToken: undoToken, message: msg, artwork: artwork);
  }
}
