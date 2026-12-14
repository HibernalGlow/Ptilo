import 'dart:async';

import 'package:flutter/material.dart';
import 'package:ptilo_bridge/ptilo_bridge.dart';
import 'package:venire_design_system/venire_design_system.dart';

import 'package:ptilo_flutter/features/detail/ptilo_artist_selection_bar.dart';
import 'package:ptilo_flutter/features/reactions/ptilo_reaction_store.dart';
import 'package:ptilo_flutter/i18n/strings.g.dart';
import 'package:ptilo_flutter/workspace/ptilo_workspace_controller.dart';

Translations _captureTranslations(BuildContext context) =>
    context
        .dependOnInheritedWidgetOfExactType<
          InheritedLocaleData<AppLocale, Translations>
        >()
        ?.translations ??
    t;

/// Batch-appends selected Emoji reactions onto all [artworks] without
/// overwriting each artwork's existing reactions, showing a 5-second Undo bar.
Future<void> showPtiloBatchAddReactionsDialog(
  BuildContext context, {
  required PtiloReactionStore store,
  required List<PtiloArtworkItem> artworks,
}) async {
  if (artworks.isEmpty) return;
  final labels = _captureTranslations(context).ptilo;
  final emojis = store.catalog
      .where((e) => !e.isDeleted)
      .toList(growable: false);

  final chosen = await _showBatchEmojiSelectionDialog(
    context,
    title: labels.reaction_batch_add_title(count: artworks.length),
    hint: labels.reaction_batch_add_hint,
    icon: Icons.add_reaction_outlined,
    emojis: emojis,
    chipKeyPrefix: 'ptilo_batch_add_emoji_',
    confirmKey: const ValueKey('ptilo_batch_add_confirm_btn'),
    confirmLabel: labels.confirm,
    cancelLabel: labels.reaction_cancel,
  );
  if (chosen == null || chosen.isEmpty || !context.mounted) return;
  await store.batchApplyReactions(
    subject: PtiloReactionSubject.artwork,
    artworks: artworks,
    addEmojiIds: chosen,
    snackbarContext: context,
  );
}

/// Batch-removes selected Emoji reactions from [artworks], presenting ONLY
/// the exact union of reactions currently assigned across selected works.
Future<void> showPtiloBatchRemoveReactionsDialog(
  BuildContext context, {
  required PtiloReactionStore store,
  required List<PtiloArtworkItem> artworks,
}) async {
  if (artworks.isEmpty) return;
  final labels = _captureTranslations(context).ptilo;
  final keys = [
    for (final art in artworks) PtiloReactionStore.artworkSubjectKey(art),
  ];
  final unionIds = <String>{};
  try {
    final states = await store.client.batchGetReactions(
      subject: PtiloReactionSubject.artwork,
      subjectKeys: keys,
    );
    for (final st in states.values) {
      unionIds.addAll(st.emojiIds);
    }
  } catch (_) {
    for (final key in keys) {
      final st = store.stateFor(PtiloReactionSubject.artwork, key);
      if (st != null) unionIds.addAll(st.emojiIds);
    }
  }
  if (!context.mounted) return;

  final byId = {for (final e in store.catalog) e.emojiId: e};
  final unionEmojis = <PtiloReactionEmoji>[
    for (final emoji in store.catalog)
      if (!emoji.isDeleted && unionIds.contains(emoji.emojiId)) emoji,
    for (final id in unionIds)
      if (!byId.containsKey(id))
        PtiloReactionEmoji(emojiId: id, glyph: '✨', label: id),
  ];

  if (unionEmojis.isEmpty) {
    await showVenireDialog<void>(
      context: context,
      title: labels.reaction_batch_remove_title(count: artworks.length),
      icon: Icons.remove_circle_outline_rounded,
      maxWidth: 420,
      actionsBuilder: (dialogContext) => [
        FilledButton(
          onPressed: () => Navigator.of(dialogContext).pop(),
          child: Text(labels.reaction_close),
        ),
      ],
      builder: (_) => Text(
        labels.reaction_batch_remove_empty,
        key: const ValueKey('ptilo_batch_remove_empty_text'),
      ),
    );
    return;
  }

  final chosen = await _showBatchEmojiSelectionDialog(
    context,
    title: labels.reaction_batch_remove_title(count: artworks.length),
    hint: labels.reaction_batch_remove_hint,
    icon: Icons.remove_circle_outline_rounded,
    emojis: unionEmojis,
    chipKeyPrefix: 'ptilo_batch_remove_emoji_',
    confirmKey: const ValueKey('ptilo_batch_remove_confirm_btn'),
    confirmLabel: labels.confirm,
    cancelLabel: labels.reaction_cancel,
  );
  if (chosen == null || chosen.isEmpty || !context.mounted) return;
  await store.batchApplyReactions(
    subject: PtiloReactionSubject.artwork,
    artworks: artworks,
    removeEmojiIds: chosen,
    snackbarContext: context,
  );
}

Future<List<String>?> _showBatchEmojiSelectionDialog(
  BuildContext context, {
  required String title,
  required String hint,
  required IconData icon,
  required List<PtiloReactionEmoji> emojis,
  required String chipKeyPrefix,
  required Key confirmKey,
  required String confirmLabel,
  required String cancelLabel,
}) async {
  final selected = ValueNotifier<Set<String>>(<String>{});
  ModalRoute<dynamic>? route;
  try {
    return await showVenireDialog<List<String>>(
      context: context,
      title: title,
      icon: icon,
      maxWidth: 440,
      actionsBuilder: (dialogContext) => [
        TextButton(
          onPressed: () => Navigator.of(dialogContext).pop(),
          child: Text(cancelLabel),
        ),
        ValueListenableBuilder<Set<String>>(
          valueListenable: selected,
          builder: (_, ids, _) => FilledButton(
            key: confirmKey,
            onPressed: ids.isEmpty
                ? null
                : () => Navigator.of(
                    dialogContext,
                  ).pop(ids.toList(growable: false)),
            child: Text(confirmLabel),
          ),
        ),
      ],
      builder: (dialogContext) {
        route ??= ModalRoute.of(dialogContext);
        return ValueListenableBuilder<Set<String>>(
          valueListenable: selected,
          builder: (ctx, ids, _) {
            final scheme = Theme.of(ctx).colorScheme;
            return Column(
              mainAxisSize: MainAxisSize.min,
              crossAxisAlignment: CrossAxisAlignment.start,
              children: [
                Text(
                  hint,
                  style: Theme.of(ctx).textTheme.bodySmall?.copyWith(
                    color: scheme.onSurfaceVariant,
                  ),
                ),
                const SizedBox(height: 12),
                Wrap(
                  spacing: 8,
                  runSpacing: 8,
                  children: [
                    for (final emoji in emojis)
                      FilterChip(
                        key: ValueKey('$chipKeyPrefix${emoji.emojiId}'),
                        selected: ids.contains(emoji.emojiId),
                        selectedColor: scheme.primaryContainer,
                        avatar: PtiloReactionStore.buildEmojiVisual(
                          emoji,
                          size: 16,
                        ),
                        label: Text(emoji.label),
                        onSelected: (_) {
                          final next = Set<String>.of(ids);
                          if (!next.remove(emoji.emojiId)) {
                            next.add(emoji.emojiId);
                          }
                          selected.value = next;
                        },
                      ),
                  ],
                ),
              ],
            );
          },
        );
      },
    );
  } finally {
    final completed = route?.completed;
    if (completed != null) {
      unawaited(completed.whenComplete(selected.dispose));
    } else {
      selected.dispose();
    }
  }
}

/// Wraps an artwork card during multi-select mode, putting the selection badge
/// at top-left so top-right Emoji pills remain unobstructed.
class PtiloSelectableArtworkTile extends StatelessWidget {
  const PtiloSelectableArtworkTile({
    super.key,
    required this.artwork,
    required this.selected,
    required this.onToggle,
    required this.child,
  });

  final PtiloArtworkItem artwork;
  final bool selected;
  final VoidCallback onToggle;
  final Widget child;

  @override
  Widget build(BuildContext context) {
    final scheme = Theme.of(context).colorScheme;
    return GestureDetector(
      key: ValueKey('ptilo_select_tile_${artwork.id}'),
      behavior: HitTestBehavior.opaque,
      onTap: onToggle,
      child: Stack(
        children: [
          IgnorePointer(child: child),
          if (selected)
            Positioned.fill(
              child: IgnorePointer(
                child: DecoratedBox(
                  decoration: BoxDecoration(
                    borderRadius: BorderRadius.circular(14),
                    border: Border.all(color: scheme.primary, width: 2.5),
                    color: scheme.primary.withValues(alpha: 0.08),
                  ),
                ),
              ),
            ),
          Positioned(
            top: 8,
            left: 8,
            child: IgnorePointer(
              child: Container(
                width: 24,
                height: 24,
                decoration: BoxDecoration(
                  shape: BoxShape.circle,
                  color: selected
                      ? scheme.primary
                      : scheme.surface.withValues(alpha: 0.88),
                  border: Border.all(
                    color: selected ? scheme.primary : scheme.outline,
                    width: 1.5,
                  ),
                ),
                alignment: Alignment.center,
                child: selected
                    ? Icon(
                        Icons.check_rounded,
                        size: 15,
                        color: scheme.onPrimary,
                      )
                    : null,
              ),
            ),
          ),
        ],
      ),
    );
  }
}

/// Shared builder wiring [PtiloArtistSelectionBar] with bookmark, Keep,
/// download, batch Emoji add, and batch Emoji remove handlers across Artist
/// Workspace, Emoji Keep Vault, and Library sections.
Widget buildPtiloArtworkBatchSelectionBar(
  BuildContext context, {
  required PtiloWorkspaceController controller,
  required List<PtiloArtworkItem> works,
  required Set<String> selectedIds,
  required VoidCallback onSelectAll,
  required VoidCallback onExitSelection,
  Future<void> Function(List<PtiloArtworkItem> selectedWorks)? onDownloadOverride,
}) {
  final selectedWorks = works
      .where((art) => selectedIds.contains(art.id))
      .toList(growable: false);
  final reactionStore = PtiloReactionScope.maybeOf(context);
  return PtiloArtistSelectionBar(
    selectedCount: selectedWorks.length,
    totalCount: works.length,
    onSelectAll: onSelectAll,
    onBatchBookmark: () async {
      for (final work in selectedWorks) {
        if (!controller.bookmarkedIds.contains(work.id)) {
          await controller.toggleBookmark(work);
        }
      }
    },
    onBatchKeep: () async {
      for (final work in selectedWorks) {
        if (!controller.isArtworkKept(work)) {
          await controller.toggleKeep(work);
        }
      }
    },
    onBatchDownload: () async {
      if (onDownloadOverride != null) {
        await onDownloadOverride(selectedWorks);
        return;
      }
      for (final work in selectedWorks) {
        await controller.enqueueDownload(work);
      }
    },
    onBatchAddReactions: reactionStore == null
        ? null
        : () => unawaited(
            showPtiloBatchAddReactionsDialog(
              context,
              store: reactionStore,
              artworks: selectedWorks,
            ),
          ),
    onBatchRemoveReactions: reactionStore == null
        ? null
        : () => unawaited(
            showPtiloBatchRemoveReactionsDialog(
              context,
              store: reactionStore,
              artworks: selectedWorks,
            ),
          ),
    onExitSelection: onExitSelection,
  );
}
