import 'dart:async';

import 'package:flutter/material.dart';
import 'package:ptilo_bridge/ptilo_bridge.dart';
import 'package:venire_design_system/venire_design_system.dart';

import 'package:ptilo_flutter/core/ptilo_workspace_models.dart';
import 'package:ptilo_flutter/features/reactions/ptilo_reaction_store.dart';
import 'package:ptilo_flutter/i18n/strings.g.dart';

/// Builds a wheel-side vertical rating bar spec bound to [store] and [subjectKey].
VenireReactionWheelRatingSpec buildPtiloWheelRatingSpec(
  BuildContext context, {
  required PtiloReactionStore store,
  required PtiloReactionSubject subject,
  required String subjectKey,
  PtiloArtworkItem? artwork,
}) {
  final labels = context.t.ptilo;
  final current = store.ratingFor(subject, subjectKey);
  return VenireReactionWheelRatingSpec(
    initialRating: current,
    ratingLabel: labels.reaction_rating_label,
    clearLabel: labels.reaction_rating_clear,
    unratedLabel: labels.reaction_rating_unrated,
    onCommitRating: (score) => unawaited(
      store.setRating(
        subject: subject,
        subjectKey: subjectKey,
        rating: score,
        artwork: artwork,
        snackbarContext: context,
      ),
    ),
    onClearRating: () => unawaited(
      store.setRating(
        subject: subject,
        subjectKey: subjectKey,
        rating: null,
        artwork: artwork,
        snackbarContext: context,
      ),
    ),
  );
}

/// Interactive `Cookie12Sided` score seal used on Artwork Detail and Artist
/// Workspace. Opens an anchored vertical rating column popover (no BottomSheet).
class PtiloScoreCookiePopoverButton extends StatefulWidget {
  const PtiloScoreCookiePopoverButton({
    super.key,
    required this.store,
    required this.subject,
    required this.subjectKey,
    this.artwork,
    this.size = 32.0,
  });

  final PtiloReactionStore store;
  final PtiloReactionSubject subject;
  final String subjectKey;
  final PtiloArtworkItem? artwork;
  final double size;

  @override
  State<PtiloScoreCookiePopoverButton> createState() =>
      _PtiloScoreCookiePopoverButtonState();
}

class _PtiloScoreCookiePopoverButtonState
    extends State<PtiloScoreCookiePopoverButton> {
  final GlobalKey _anchorKey = GlobalKey();
  OverlayEntry? _entry;

  @override
  void dispose() {
    _dismiss();
    super.dispose();
  }

  void _dismiss() {
    final entry = _entry;
    _entry = null;
    entry?.remove();
    entry?.dispose();
  }

  void _openPopover() {
    _dismiss();
    final box = _anchorKey.currentContext?.findRenderObject() as RenderBox?;
    if (box == null || !box.hasSize) return;
    final anchorRect = box.localToGlobal(Offset.zero) & box.size;
    final overlay = Overlay.of(context, rootOverlay: true);
    final hostContext = context;
    _entry = OverlayEntry(
      builder: (overlayContext) {
        final media = MediaQuery.of(overlayContext);
        final safe = (media.padding + media.viewInsets)
            .deflateRect(Offset.zero & media.size)
            .deflate(10.0);
        const popW = 72.0;
        const popH = 236.0;
        final left = (anchorRect.center.dx - popW / 2).clamp(
          safe.left,
          safe.right - popW > safe.left ? safe.right - popW : safe.left,
        );
        final preferAbove = anchorRect.top - popH - 8.0 >= safe.top;
        final top = (preferAbove
                ? anchorRect.top - popH - 8.0
                : anchorRect.bottom + 8.0)
            .clamp(
              safe.top,
              safe.bottom - popH > safe.top ? safe.bottom - popH : safe.top,
            );
        final scheme = Theme.of(overlayContext).colorScheme;
        final labels = hostContext.t.ptilo;

        return Stack(
          children: [
            Positioned.fill(
              child: GestureDetector(
                behavior: HitTestBehavior.translucent,
                onTap: _dismiss,
                child: const SizedBox.expand(),
              ),
            ),
            Positioned(
              left: left,
              top: top,
              width: popW,
              child: Material(
                key: ValueKey(
                  'ptilo_score_popover_${widget.subject.wireValue}',
                ),
                elevation: 6,
                color: scheme.surfaceContainerHigh,
                shape: VenireShapes.allShape(VenireShapes.large),
                child: Padding(
                  padding: const EdgeInsets.symmetric(
                    horizontal: 10,
                    vertical: 12,
                  ),
                  child: ListenableBuilder(
                    listenable: widget.store.listenableFor(
                      widget.subject,
                      widget.subjectKey,
                    ),
                    builder: (_, _) {
                      final current = widget.store.ratingFor(
                        widget.subject,
                        widget.subjectKey,
                      );
                      return VenireVerticalRatingColumn(
                        rating: current,
                        width: 46,
                        height: 162,
                        clearSize: 38,
                        clearGap: 8,
                        hapticsEnabled: widget.store.wheelConfig.hapticsEnabled,
                        semanticLabel: labels.reaction_rating_label,
                        clearLabel: labels.reaction_rating_clear,
                        unratedLabel: labels.reaction_rating_unrated,
                        onCommit: (score) => unawaited(
                          widget.store.setRating(
                            subject: widget.subject,
                            subjectKey: widget.subjectKey,
                            rating: score,
                            artwork: widget.artwork,
                            snackbarContext: hostContext,
                          ),
                        ),
                        onClear: () {
                          unawaited(
                            widget.store.setRating(
                              subject: widget.subject,
                              subjectKey: widget.subjectKey,
                              rating: null,
                              artwork: widget.artwork,
                              snackbarContext: hostContext,
                            ),
                          );
                          _dismiss();
                        },
                      );
                    },
                  ),
                ),
              ),
            ),
          ],
        );
      },
    );
    overlay.insert(_entry!);
  }

  @override
  Widget build(BuildContext context) {
    final labels = context.t.ptilo;
    final rating = widget.store.ratingFor(widget.subject, widget.subjectKey);
    final formatted = formatVenireRating(rating);
    return KeyedSubtree(
      key: _anchorKey,
      child: VenireScoreCookieBadge(
        key: ValueKey('ptilo_score_cookie_${widget.subject.wireValue}'),
        rating: rating,
        size: widget.size,
        showUnratedPlaceholder: true,
        tooltip: formatted == null
            ? labels.reaction_rating_unrated_tooltip
            : labels.reaction_rating_badge_tooltip(score: formatted),
        onTap: _openPopover,
      ),
    );
  }
}
