import 'dart:async';

import 'package:flutter/material.dart';
import 'package:ptilo_bridge/ptilo_bridge.dart';
import 'package:venire_design_system/venire_design_system.dart';

import 'package:ptilo_flutter/features/reactions/ptilo_reaction_picker_sheet.dart';
import 'package:ptilo_flutter/features/reactions/ptilo_reaction_rating_widgets.dart';
import 'package:ptilo_flutter/features/reactions/ptilo_reaction_shortcuts.dart';
import 'package:ptilo_flutter/features/reactions/ptilo_reaction_store.dart';
import 'package:ptilo_flutter/i18n/strings.g.dart';
import 'package:ptilo_flutter/workspace/ptilo_workspace_controller.dart';

/// Wrapping, non-collapsing Emoji Reaction row used on both:
/// - Artwork Detail Identity/Action card (`artwork` scope; empty shows only `[＋]`)
/// - Artist Workspace (`artist` scope; dedicated section above works grid)
class PtiloReactionInlineRow extends StatefulWidget {
  const PtiloReactionInlineRow.artwork({
    super.key,
    required PtiloArtworkItem this.artwork,
    this.trailing,
  }) : subject = PtiloReactionSubject.artwork,
       artistId = null,
       identity = null;

  const PtiloReactionInlineRow.artist({
    super.key,
    required String this.artistId,
    this.identity,
    this.trailing,
  }) : subject = PtiloReactionSubject.artist,
       artwork = null;

  final PtiloReactionSubject subject;
  final PtiloArtworkItem? artwork;
  final String? artistId;
  final PtiloArtistIdentitySnapshot? identity;
  final Widget? trailing;

  @override
  State<PtiloReactionInlineRow> createState() => _PtiloReactionInlineRowState();
}

/// Builds the individual reaction pill widgets (`[🔥 强烈]`, `[🎨 画风]`, `[＋]`)
/// so callers can either place them inside their own `Wrap` (e.g. sharing a
/// row with detail action buttons) or inside [PtiloReactionInlineRow].
List<Widget> ptiloBuildInlineReactionChipWidgets(
  BuildContext context, {
  required PtiloReactionStore store,
  required PtiloReactionSubject subject,
  required String subjectKey,
  required VenireReactionWheelController wheelController,
  PtiloArtworkItem? artwork,
}) {
  final scheme = Theme.of(context).colorScheme;
  final textTheme = Theme.of(context).textTheme;
  final labels = context.t.ptilo;
  final emojis = store.activeEmojisFor(subject, subjectKey);
  final activeIds = emojis.map((e) => e.emojiId).toSet();
  final config = store.wheelConfig;

  return <Widget>[
    PtiloScoreCookiePopoverButton(
      store: store,
      subject: subject,
      subjectKey: subjectKey,
      artwork: artwork,
      size: 32,
    ),
    for (final emoji in emojis)
      Material(
        key: ValueKey(
          'ptilo_inline_reaction_${subject.wireValue}_${emoji.emojiId}',
        ),
        color: scheme.secondaryContainer,
        shape: VenireShapes.pillShape,
        clipBehavior: Clip.antiAlias,
        child: InkWell(
          onTap: () => unawaited(
            store.toggleReaction(
              subject: subject,
              subjectKey: subjectKey,
              emojiId: emoji.emojiId,
              artwork: artwork,
              snackbarContext: context,
              showUndoOnRemove: true,
            ),
          ),
          child: Padding(
            padding: const EdgeInsets.symmetric(horizontal: 10, vertical: 5),
            child: Row(
              mainAxisSize: MainAxisSize.min,
              children: [
                PtiloReactionStore.buildEmojiVisual(
                  emoji,
                  size: 15,
                  useTwitterEmojiFont: config.useTwitterEmojiFont,
                ),
                const SizedBox(width: 5),
                Text(
                  emoji.label,
                  style: textTheme.labelMedium?.copyWith(
                    fontWeight: FontWeight.w600,
                    color: scheme.onSecondaryContainer,
                  ),
                ),
              ],
            ),
          ),
        ),
      ),
    VenireReactionWheelTrigger(
      controller: wheelController,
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
      onOpenMore: () => unawaited(
        showPtiloReactionPickerSheet(
          context,
          store: store,
          subject: subject,
          subjectKey: subjectKey,
          artwork: artwork,
        ),
      ),
      child: Semantics(
        button: true,
        label: labels.reaction_add,
        child: Material(
          key: ValueKey('ptilo_inline_reaction_add_${subject.wireValue}'),
          color: scheme.surfaceContainerHigh,
          shape: VenireShapes.pillShape,
          clipBehavior: Clip.antiAlias,
          child: Padding(
            padding: const EdgeInsets.symmetric(horizontal: 10, vertical: 5),
            child: Row(
              mainAxisSize: MainAxisSize.min,
              children: [
                Icon(
                  Icons.add_rounded,
                  size: 15,
                  color: scheme.onSurfaceVariant,
                ),
                if (emojis.isEmpty) ...[
                  const SizedBox(width: 4),
                  Text(
                    labels.reaction_add,
                    style: textTheme.labelMedium?.copyWith(
                      color: scheme.onSurfaceVariant,
                    ),
                  ),
                ],
              ],
            ),
          ),
        ),
      ),
    ),
  ];
}

class _PtiloReactionInlineRowState extends State<PtiloReactionInlineRow> {
  final VenireReactionWheelController _wheel = VenireReactionWheelController();

  @override
  void dispose() {
    _wheel.dispose();
    super.dispose();
  }

  String _resolveSubjectKey() {
    if (widget.subject == PtiloReactionSubject.artist) {
      return PtiloReactionStore.artistSubjectKey(
        widget.artistId ?? '',
        identity: widget.identity,
      );
    }
    final art = widget.artwork;
    return art == null ? '' : PtiloReactionStore.artworkSubjectKey(art);
  }

  @override
  Widget build(BuildContext context) {
    final store = PtiloReactionScope.maybeOf(context);
    if (store == null) return const SizedBox.shrink();
    final subjectKey = _resolveSubjectKey();
    if (subjectKey.isEmpty) return const SizedBox.shrink();

    store.ensureLoaded(widget.subject, subjectKey);

    final scheme = Theme.of(context).colorScheme;
    final textTheme = Theme.of(context).textTheme;
    final labels = context.t.ptilo;

    return ListenableBuilder(
      listenable: store,
      builder: (context, _) {
        final wrap = Wrap(
          spacing: 6,
          runSpacing: 6,
          crossAxisAlignment: WrapCrossAlignment.center,
          children: ptiloBuildInlineReactionChipWidgets(
            context,
            store: store,
            subject: widget.subject,
            subjectKey: subjectKey,
            wheelController: _wheel,
            artwork: widget.artwork,
          ),
        );

        if (widget.subject == PtiloReactionSubject.artwork) {
          return wrap;
        }

        return Column(
          mainAxisSize: MainAxisSize.min,
          crossAxisAlignment: CrossAxisAlignment.start,
          children: [
            Row(
              children: [
                Icon(
                  Icons.emoji_emotions_outlined,
                  size: 16,
                  color: scheme.onSurfaceVariant,
                ),
                const SizedBox(width: 6),
                Text(
                  labels.reaction_artist_section_title,
                  style: textTheme.labelLarge?.copyWith(
                    fontWeight: FontWeight.w700,
                    color: scheme.onSurfaceVariant,
                  ),
                ),
                if (widget.trailing != null) ...[
                  const Spacer(),
                  widget.trailing!,
                ],
              ],
            ),
            const SizedBox(height: 6),
            wrap,
          ],
        );
      },
    );
  }
}
