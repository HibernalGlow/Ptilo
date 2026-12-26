part of 'ptilo_reaction_store.dart';

class _SubjectReactionNotifier extends ChangeNotifier {
  _SubjectReactionNotifier({required this.onEmpty});
  final VoidCallback onEmpty;
  void bump() => notifyListeners();
  @override
  void removeListener(VoidCallback listener) {
    super.removeListener(listener);
    if (!hasListeners) onEmpty();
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

  /// Reads the nearest [PtiloReactionStore] without registering a full-store rebuild dependency.
  static PtiloReactionStore? readMaybeOf(BuildContext context) =>
      context.getInheritedWidgetOfExactType<PtiloReactionScope>()?.notifier;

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
  late final Future<void> Function(PtiloArtworkItem, List<String>)
      _batchAddHook;

  @override
  void initState() {
    super.initState();
    _store = PtiloReactionStore(
      client: widget.controller.client,
      controller: widget.controller,
      settingsStore: widget.settingsStore,
    );
    _batchAddHook = (art, emojiIds) async {
      await _store.batchApplyReactions(
        subject: PtiloReactionSubject.artwork,
        artworks: [art],
        addEmojiIds: emojiIds,
      );
    };
    widget.controller.attachReactionBatchAddHook(_batchAddHook);
    unawaited(_store.hydrate());
  }

  @override
  void dispose() {
    widget.controller.detachReactionBatchAddHook(_batchAddHook);
    _store.dispose();
    super.dispose();
  }

  @override
  Widget build(BuildContext context) =>
      PtiloReactionScope(store: _store, child: widget.child);
}
