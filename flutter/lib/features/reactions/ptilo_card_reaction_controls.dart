import 'dart:async';

import 'package:flutter/foundation.dart' show ValueListenable;
import 'package:flutter/material.dart';
import 'package:ptilo_bridge/ptilo_bridge.dart';
import 'package:venire_design_system/venire_design_system.dart';

import 'package:ptilo_flutter/core/ptilo_workspace_models.dart';
import 'package:ptilo_flutter/features/reactions/ptilo_reaction_picker_sheet.dart';
import 'package:ptilo_flutter/features/reactions/ptilo_reaction_rating_widgets.dart';
import 'package:ptilo_flutter/features/reactions/ptilo_reaction_shortcuts.dart';
import 'package:ptilo_flutter/features/reactions/ptilo_reaction_store.dart';
import 'package:ptilo_flutter/i18n/strings.g.dart';

/// Coordinates hold-drag and sticky radial wheel interactions for a single
/// card or action anchor while preventing overlapping popups.
class PtiloCardReactionWheelSession {
  final VenireReactionWheelController controller =
      VenireReactionWheelController();

  void _open({
    required BuildContext context,
    required Offset globalPosition,
    required bool sticky,
    required PtiloReactionStore store,
    required PtiloReactionSubject subject,
    required String subjectKey,
    PtiloArtworkItem? artwork,
  }) {
    final activeIds =
        store.stateFor(subject, subjectKey)?.emojiIds.toSet() ?? const {};
    final config = store.wheelConfig;
    final labels = context.t.ptilo;
    controller.open(
      context: context,
      anchorGlobal: globalPosition,
      sticky: sticky,
      useAccessibleMenu: false,
      innerItems: store.buildWheelSlots(config.innerSlotIds, activeIds),
      outerItems: store.buildWheelSlots(config.outerSlotIds, activeIds),
      shortcutItems: store.wheelShortcuts(subject, activeIds),
      ratingSpec: buildPtiloWheelRatingSpec(
        context,
        store: store,
        subject: subject,
        subjectKey: subjectKey,
        artwork: artwork,
      ),
      config: config,
      moreLabel: labels.reaction_more,
      closeLabel: labels.reaction_close,
      onToggleSlot: (emojiId) => unawaited(
        store.toggleReaction(
          subject: subject,
          subjectKey: subjectKey,
          emojiId: emojiId,
          artwork: artwork,
          snackbarContext: context,
          showUndoOnRemove: true,
        ),
      ),
      onOpenMore: () {
        if (!context.mounted) return;
        unawaited(
          showPtiloReactionPickerSheet(
            context,
            store: store,
            subject: subject,
            subjectKey: subjectKey,
            artwork: artwork,
          ),
        );
      },
    );
  }

  void startHoldDrag(
    BuildContext context, {
    required Offset globalPosition,
    required PtiloReactionStore store,
    required PtiloReactionSubject subject,
    required String subjectKey,
    PtiloArtworkItem? artwork,
  }) {
    store.ensureLoaded(subject, subjectKey);
    _open(
      context: context,
      globalPosition: globalPosition,
      sticky: false,
      store: store,
      subject: subject,
      subjectKey: subjectKey,
      artwork: artwork,
    );
  }

  void updateDrag(
    Offset globalPosition, {
    required VenireReactionWheelConfig config,
  }) {
    controller.updatePointer(globalPosition, config: config);
  }

  void endDrag() => controller.finishDrag();

  void cancelDrag() => controller.dismiss();

  void openSticky(
    BuildContext context, {
    required Offset globalPosition,
    required PtiloReactionStore store,
    required PtiloReactionSubject subject,
    required String subjectKey,
    PtiloArtworkItem? artwork,
  }) {
    store.ensureLoaded(subject, subjectKey);
    _open(
      context: context,
      globalPosition: globalPosition,
      sticky: true,
      store: store,
      subject: subject,
      subjectKey: subjectKey,
      artwork: artwork,
    );
  }

  void dispose() => controller.dispose();
}

/// Top-right card badge slot uniting:
/// - empty resting state (0 chrome)
/// - plain Keep badge `[📦]`
/// - up to 3 prioritized Emoji pills + `+N` (auto-collapsed on narrow cards)
/// - desktop hover / focus ghost `[＋]` wheel trigger
class PtiloCardReactionOverlaySlot extends StatelessWidget {
  const PtiloCardReactionOverlaySlot({
    super.key,
    required this.artwork,
    required this.isKept,
    required this.cardWidth,
    this.hoveredOrFocused = false,
    this.hoveredOrFocusedListenable,
    required this.wheelSession,
    this.isPreviewing = false,
  });

  final PtiloArtworkItem artwork;
  final bool isKept;
  final double cardWidth;
  final bool hoveredOrFocused;
  final ValueListenable<bool>? hoveredOrFocusedListenable;
  final PtiloCardReactionWheelSession wheelSession;
  final bool isPreviewing;

  @override
  Widget build(BuildContext context) {
    final store = PtiloReactionScope.readMaybeOf(context);
    final subjectKey = PtiloReactionStore.artworkSubjectKey(artwork);
    if (store == null) {
      return isKept ? _PlainKeepBadge() : const SizedBox.shrink();
    }
    store.ensureLoaded(
      PtiloReactionSubject.artwork,
      subjectKey,
      initialKeptHint: isKept,
    );

    final listenables = <Listenable>[
      store.listenableFor(PtiloReactionSubject.artwork, subjectKey),
      wheelSession.controller,
      ?hoveredOrFocusedListenable,
    ];

    return ListenableBuilder(
      listenable: Listenable.merge(listenables),
      builder: (context, _) {
        final emojis = store.activeEmojisFor(
          PtiloReactionSubject.artwork,
          subjectKey,
        );
        final rating = store.ratingFor(
          PtiloReactionSubject.artwork,
          subjectKey,
        );
        final formattedRating = formatVenireRating(rating);
        final effectiveKept = store.isArtworkKeptEffective(
          artwork,
          fallbackKept: isKept,
        );
        final effectiveHoveredOrFocused =
            hoveredOrFocusedListenable?.value ?? hoveredOrFocused;
        final showAddButton =
            (effectiveHoveredOrFocused || wheelSession.controller.isOpen) &&
            !isPreviewing;
        if (emojis.isEmpty &&
            rating == null &&
            !effectiveKept &&
            !showAddButton) {
          return const SizedBox.shrink();
        }

        final scheme = Theme.of(context).colorScheme;
        final labels = context.t.ptilo;
        final config = store.wheelConfig;
        final activeIds = emojis.map((e) => e.emojiId).toSet();
        final isNarrowCard = cardWidth < 140.0;
        final badgeSize = isNarrowCard ? 22.0 : 24.0;
        final badgeReserve = rating == null ? 0.0 : (badgeSize + 4.0);
        final addReserve = showAddButton ? 26.0 : 0.0;
        final availableMaxWidth = isNarrowCard
            ? (cardWidth * 0.62).clamp(44.0, 84.0)
            : (cardWidth * 0.80).clamp(48.0, 212.0);
        final stripMaxWidth = (availableMaxWidth - addReserve - badgeReserve)
            .clamp(0.0, 156.0);
        final showPlainKeep = effectiveKept && rating == null;

        return ConstrainedBox(
          constraints: BoxConstraints(maxWidth: availableMaxWidth),
          child: Row(
            mainAxisSize: MainAxisSize.min,
            children: [
              if (rating != null)
                Builder(
                  builder: (badgeCtx) => VenireScoreCookieBadge(
                    key: ValueKey('ptilo_card_rating_badge_${artwork.id}'),
                    rating: rating,
                    size: badgeSize,
                    tooltip: labels.reaction_rating_badge_tooltip(
                      score: formattedRating ?? '',
                    ),
                    onTap: isPreviewing
                        ? null
                        : () {
                            final box =
                                badgeCtx.findRenderObject() as RenderBox?;
                            final origin = box != null && box.hasSize
                                ? box.localToGlobal(
                                    box.size.center(Offset.zero),
                                  )
                                : Offset.zero;
                            wheelSession.openSticky(
                              context,
                              globalPosition: origin,
                              store: store,
                              subject: PtiloReactionSubject.artwork,
                              subjectKey: subjectKey,
                              artwork: artwork,
                            );
                          },
                  ),
                ),
              if (rating != null && (emojis.isNotEmpty || showPlainKeep))
                const SizedBox(width: 4),
              if (emojis.isNotEmpty || showPlainKeep)
                Flexible(
                  child: ConstrainedBox(
                    constraints: BoxConstraints(maxWidth: stripMaxWidth),
                    child: VenireReactionPillStrip(
                      items: store.toPillItems(emojis, imageSize: 13),
                      useTwitterEmojiFont: config.useTwitterEmojiFont,
                      showPlainKeepWhenEmpty: showPlainKeep,
                      plainKeepBadge: Tooltip(
                        message: labels.reaction_plain_keep_tooltip,
                        child: _PlainKeepBadge(),
                      ),
                      onTapItem: (emojiId) => unawaited(
                        store.toggleReaction(
                          subject: PtiloReactionSubject.artwork,
                          subjectKey: subjectKey,
                          emojiId: emojiId,
                          artwork: artwork,
                          snackbarContext: context,
                          showUndoOnRemove: true,
                        ),
                      ),
                      onTapOverflow: () => unawaited(
                        showPtiloReactionPickerSheet(
                          context,
                          store: store,
                          subject: PtiloReactionSubject.artwork,
                          subjectKey: subjectKey,
                          artwork: artwork,
                        ),
                      ),
                    ),
                  ),
                ),
              if (showAddButton) ...[
                if (emojis.isNotEmpty || showPlainKeep || rating != null)
                  const SizedBox(width: 4),
                VenireReactionWheelTrigger(
                  controller: wheelSession.controller,
                  innerItems: store.buildWheelSlots(
                    config.innerSlotIds,
                    activeIds,
                  ),
                  outerItems: store.buildWheelSlots(
                    config.outerSlotIds,
                    activeIds,
                  ),
                  shortcutItems: store.wheelShortcuts(
                    PtiloReactionSubject.artwork,
                    activeIds,
                  ),
                  ratingSpec: buildPtiloWheelRatingSpec(
                    context,
                    store: store,
                    subject: PtiloReactionSubject.artwork,
                    subjectKey: subjectKey,
                    artwork: artwork,
                  ),
                  config: config,
                  moreLabel: labels.reaction_more,
                  closeLabel: labels.reaction_close,
                  onToggleSlot: (emojiId) => unawaited(
                    store.toggleReaction(
                      subject: PtiloReactionSubject.artwork,
                      subjectKey: subjectKey,
                      emojiId: emojiId,
                      artwork: artwork,
                      snackbarContext: context,
                      showUndoOnRemove: true,
                    ),
                  ),
                  onOpenMore: () => unawaited(
                    showPtiloReactionPickerSheet(
                      context,
                      store: store,
                      subject: PtiloReactionSubject.artwork,
                      subjectKey: subjectKey,
                      artwork: artwork,
                    ),
                  ),
                  child: Semantics(
                    button: true,
                    label: labels.reaction_add,
                    child: Material(
                      key: ValueKey('ptilo_card_reaction_add_${artwork.id}'),
                      color: scheme.secondaryContainer.withValues(alpha: 0.94),
                      shape: VenireShapes.pillShape,
                      clipBehavior: Clip.antiAlias,
                      child: SizedBox(
                        width: 22,
                        height: 22,
                        child: Icon(
                          Icons.add_rounded,
                          size: 14,
                          color: scheme.onSecondaryContainer,
                        ),
                      ),
                    ),
                  ),
                ),
              ],
            ],
          ),
        );
      },
    );
  }
}

class _PlainKeepBadge extends StatelessWidget {
  @override
  Widget build(BuildContext context) {
    final scheme = Theme.of(context).colorScheme;
    return Container(
      key: const ValueKey('ptilo_card_plain_keep_badge'),
      padding: const EdgeInsets.symmetric(horizontal: 6, vertical: 3),
      decoration: BoxDecoration(
        color: scheme.secondaryContainer.withValues(alpha: 0.92),
        borderRadius: BorderRadius.circular(8),
      ),
      child: GlyphIcon(
        AppGlyphs.box,
        size: 13,
        color: scheme.onSecondaryContainer,
      ),
    );
  }
}
