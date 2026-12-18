part of 'ptilo_reaction_store.dart';

extension _ReactionUndo on PtiloReactionStore {
  void _offerUndo(
    BuildContext context, {
    required String? undoToken,
    required String message,
    PtiloArtworkItem? artwork,
    Map<String, PtiloArtworkItem> byKey = const {},
  }) {
    final messenger = ScaffoldMessenger.maybeOf(context);
    if (undoToken == null || messenger == null) return;
    final labels = context.t.ptilo;
    final account = _accountId;
    bool current() => !_disposed && account == _accountId && messenger.mounted;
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
          messenger.showSnackBar(SnackBar(content: Text(labels.failed)));
        }
      },
    );
    messenger.hideCurrentSnackBar();
    final bar = messenger.showSnackBar(
      SnackBar(
        duration: const Duration(seconds: 5),
        content: Text(message),
        action: SnackBarAction(
          label: labels.reaction_undo,
          onPressed: action.undo,
        ),
      ),
    );
    unawaited(
      bar.closed.then((_) {
        consumed = true;
      }),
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
}
