import 'dart:async';

import 'package:flutter/material.dart';
import 'package:ptilo_bridge/ptilo_bridge.dart';
import 'package:venire_design_system/venire_design_system.dart';

import 'package:ptilo_flutter/core/ptilo_workspace_models.dart';
import 'package:ptilo_flutter/features/reactions/ptilo_reaction_custom_emoji_sheet.dart';
import 'package:ptilo_flutter/features/reactions/ptilo_reaction_store.dart';
import 'package:ptilo_flutter/i18n/strings.g.dart';

/// Opens Ptilo's full Emoji Reaction picker dialog (search bar + per-scope
/// recently used up to 12 + 7 Ptilo semantic groups + custom emoji entry).
Future<void> showPtiloReactionPickerSheet(
  BuildContext context, {
  required PtiloReactionStore store,
  required PtiloReactionSubject subject,
  required String subjectKey,
  PtiloArtworkItem? artwork,
  VoidCallback? onCreateCustomEmoji,
}) {
  final translations = context
      .dependOnInheritedWidgetOfExactType<
        InheritedLocaleData<AppLocale, Translations>
      >()
      ?.translations ??
      t;
  final labels = translations.ptilo;
  final title = subject == PtiloReactionSubject.artist
      ? labels.reaction_picker_title_artist
      : labels.reaction_picker_title_artwork;
  return showVenireDialog<void>(
    context: context,
    title: title,
    icon: Icons.add_reaction_rounded,
    maxWidth: 460,
    actionsBuilder: (dialogContext) => [
      TextButton.icon(
        key: const ValueKey('ptilo_reaction_picker_create_custom'),
        icon: const Icon(Icons.add_rounded, size: 18),
        label: Text(labels.reaction_picker_create_custom),
        onPressed:
            onCreateCustomEmoji ??
            () => unawaited(
              showPtiloCustomEmojiEditorDialog(
                dialogContext,
                store: store,
              ),
            ),
      ),
      FilledButton(
        key: const ValueKey('ptilo_reaction_picker_done'),
        onPressed: () => Navigator.of(dialogContext).pop(),
        child: Text(labels.reaction_close),
      ),
    ],
    builder: (dialogContext) => _PtiloReactionPickerBody(
      store: store,
      subject: subject,
      subjectKey: subjectKey,
      artwork: artwork,
      translations: translations,
    ),
  );
}

class _PtiloReactionPickerBody extends StatefulWidget {
  const _PtiloReactionPickerBody({
    required this.store,
    required this.subject,
    required this.subjectKey,
    this.artwork,
    required this.translations,
  });

  final PtiloReactionStore store;
  final PtiloReactionSubject subject;
  final String subjectKey;
  final PtiloArtworkItem? artwork;
  final Translations translations;

  @override
  State<_PtiloReactionPickerBody> createState() =>
      _PtiloReactionPickerBodyState();
}

class _PtiloReactionPickerBodyState extends State<_PtiloReactionPickerBody> {
  final TextEditingController _searchController = TextEditingController();
  String _query = '';

  static const List<String> _canonicalGroups = <String>[
    'favorite',
    'style',
    'composition',
    'color',
    'mood',
    'use',
    'other',
  ];

  @override
  void initState() {
    super.initState();
    widget.store.ensureLoaded(widget.subject, widget.subjectKey);
    if (!widget.store.hydrated) {
      unawaited(widget.store.hydrate());
    }
  }

  @override
  void dispose() {
    _searchController.dispose();
    super.dispose();
  }

  String _normalizeGroup(String raw) {
    final g = raw.trim().toLowerCase();
    return switch (g) {
      'favorite' || 'love' => 'favorite',
      'style' => 'style',
      'composition' => 'composition',
      'color' => 'color',
      'mood' => 'mood',
      'use' || 'utility' => 'use',
      _ => 'other',
    };
  }

  String _groupLabel(String canonicalGroup) {
    final labels = widget.translations.ptilo;
    return switch (canonicalGroup) {
      'favorite' => labels.reaction_group_love,
      'style' => labels.reaction_group_style,
      'composition' => labels.reaction_group_composition,
      'color' => labels.reaction_group_color,
      'mood' => labels.reaction_group_mood,
      'use' => labels.reaction_group_utility,
      _ => labels.reaction_group_other,
    };
  }

  bool _matchesQuery(PtiloReactionEmoji emoji, String q) {
    if (q.isEmpty) return true;
    final lower = q.toLowerCase();
    if (emoji.label.toLowerCase().contains(lower)) return true;
    if (emoji.glyph.toLowerCase().contains(lower)) return true;
    if (emoji.emojiId.toLowerCase().contains(lower)) return true;
    final tag = emoji.equivalentTag?.trim().toLowerCase() ?? '';
    return tag.isNotEmpty && tag.contains(lower);
  }

  Widget _buildEmojiChip(
    BuildContext context,
    PtiloReactionEmoji emoji,
    bool selected, {
    String keyPrefix = 'ptilo_picker_emoji',
  }) {
    final scheme = Theme.of(context).colorScheme;
    final textTheme = Theme.of(context).textTheme;
    return Material(
      key: ValueKey('${keyPrefix}_${emoji.emojiId}'),
      color: selected
          ? scheme.primaryContainer
          : scheme.surfaceContainerHigh,
      shape: VenireShapes.pillShape,
      clipBehavior: Clip.antiAlias,
      child: InkWell(
        onTap: () => unawaited(
          widget.store.toggleReaction(
            subject: widget.subject,
            subjectKey: widget.subjectKey,
            emojiId: emoji.emojiId,
            artwork: widget.artwork,
          ),
        ),
        child: Padding(
          padding: const EdgeInsets.symmetric(horizontal: 10, vertical: 6),
          child: Row(
            mainAxisSize: MainAxisSize.min,
            children: [
              PtiloReactionStore.buildEmojiVisual(
                emoji,
                size: 16,
                useTwitterEmojiFont:
                    widget.store.wheelConfig.useTwitterEmojiFont,
              ),
              const SizedBox(width: 6),
              Text(
                emoji.label,
                style: textTheme.labelMedium?.copyWith(
                  fontWeight: selected ? FontWeight.w700 : FontWeight.w500,
                  color: selected
                      ? scheme.onPrimaryContainer
                      : scheme.onSurface,
                ),
              ),
            ],
          ),
        ),
      ),
    );
  }

  @override
  Widget build(BuildContext context) {
    final scheme = Theme.of(context).colorScheme;
    final textTheme = Theme.of(context).textTheme;
    final labels = widget.translations.ptilo;

    return ListenableBuilder(
      listenable: widget.store,
      builder: (context, _) {
        final state = widget.store.stateFor(
          widget.subject,
          widget.subjectKey,
        );
        final activeIds = state?.emojiIds.toSet() ?? const <String>{};
        final trimmedQuery = _query.trim();
        final filtered = widget.store.catalog
            .where((e) => !e.isDeleted && _matchesQuery(e, trimmedQuery))
            .toList(growable: false);
        final recent = trimmedQuery.isEmpty
            ? widget.store.recentEmojisFor(widget.subject)
            : const <PtiloReactionEmoji>[];

        final grouped = <String, List<PtiloReactionEmoji>>{
          for (final g in _canonicalGroups) g: <PtiloReactionEmoji>[],
        };
        for (final emoji in filtered) {
          final bucket = _normalizeGroup(emoji.groupKey);
          grouped[bucket]!.add(emoji);
        }

        return Column(
          mainAxisSize: MainAxisSize.min,
          crossAxisAlignment: CrossAxisAlignment.stretch,
          children: [
            VenireHorizontalRatingBar(
              key: const ValueKey('ptilo_reaction_picker_rating_bar'),
              rating: state?.rating,
              height: 40,
              hapticsEnabled: widget.store.wheelConfig.hapticsEnabled,
              label: labels.reaction_rating_label,
              clearLabel: labels.reaction_rating_clear,
              unratedLabel: labels.reaction_rating_unrated,
              onCommit: (score) => unawaited(
                widget.store.setRating(
                  subject: widget.subject,
                  subjectKey: widget.subjectKey,
                  rating: score,
                  snackbarContext: context,
                  artwork: widget.artwork,
                ),
              ),
              onClear: () => unawaited(
                widget.store.setRating(
                  subject: widget.subject,
                  subjectKey: widget.subjectKey,
                  rating: null,
                  snackbarContext: context,
                  artwork: widget.artwork,
                ),
              ),
            ),
            const SizedBox(height: 12),
            Row(
              children: [
                Expanded(
                  child: TextField(
                    key: const ValueKey('ptilo_reaction_picker_search'),
                    controller: _searchController,
                    onChanged: (v) => setState(() => _query = v),
                    decoration: InputDecoration(
                      isDense: true,
                      hintText: labels.reaction_picker_search_hint,
                      prefixIcon: const Icon(Icons.search_rounded, size: 18),
                      suffixIcon: _query.isEmpty
                          ? null
                          : IconButton(
                              onPressed: () {
                                _searchController.clear();
                                setState(() => _query = '');
                              },
                              icon: const Icon(Icons.close_rounded, size: 16),
                            ),
                      border: OutlineInputBorder(
                        borderRadius: BorderRadius.circular(14),
                      ),
                    ),
                  ),
                ),
                const SizedBox(width: 8),
                Chip(
                  key: const ValueKey('ptilo_reaction_picker_selected_count'),
                  label: Text(
                    labels.reaction_picker_selected_count(
                      count: activeIds.length,
                    ),
                  ),
                ),
              ],
            ),
            const SizedBox(height: 12),
            if (recent.isNotEmpty) ...[
              Text(
                labels.reaction_picker_recent,
                style: textTheme.labelMedium?.copyWith(
                  fontWeight: FontWeight.w700,
                  color: scheme.onSurfaceVariant,
                ),
              ),
              const SizedBox(height: 6),
              SingleChildScrollView(
                key: const ValueKey('ptilo_reaction_picker_recent_row'),
                scrollDirection: Axis.horizontal,
                child: Row(
                  children: [
                    for (var i = 0; i < recent.length; i++) ...[
                      if (i > 0) const SizedBox(width: 6),
                      _buildEmojiChip(
                        context,
                        recent[i],
                        activeIds.contains(recent[i].emojiId),
                        keyPrefix: 'ptilo_picker_recent',
                      ),
                    ],
                  ],
                ),
              ),
              const SizedBox(height: 12),
            ],
            if (filtered.isEmpty)
              Padding(
                padding: const EdgeInsets.symmetric(vertical: 20),
                child: Center(
                  child: Text(
                    labels.reaction_picker_empty_search,
                    style: textTheme.bodyMedium?.copyWith(
                      color: scheme.onSurfaceVariant,
                    ),
                  ),
                ),
              )
            else
              for (final groupKey in _canonicalGroups)
                if (grouped[groupKey]!.isNotEmpty) ...[
                  Padding(
                    padding: const EdgeInsets.only(bottom: 6),
                    child: Text(
                      _groupLabel(groupKey),
                      style: textTheme.labelMedium?.copyWith(
                        fontWeight: FontWeight.w700,
                        color: scheme.onSurfaceVariant,
                      ),
                    ),
                  ),
                  Wrap(
                    spacing: 6,
                    runSpacing: 6,
                    children: [
                      for (final emoji in grouped[groupKey]!)
                        _buildEmojiChip(
                          context,
                          emoji,
                          activeIds.contains(emoji.emojiId),
                        ),
                    ],
                  ),
                  const SizedBox(height: 10),
                ],
          ],
        );
      },
    );
  }
}
