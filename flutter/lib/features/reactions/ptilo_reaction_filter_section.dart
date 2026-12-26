import 'package:flutter/material.dart';
import 'package:ptilo_bridge/ptilo_bridge.dart';

import 'package:ptilo_flutter/features/reactions/ptilo_reaction_store.dart';
import 'package:ptilo_flutter/i18n/strings.g.dart';
import 'package:ptilo_flutter/workspace/ptilo_unified_filter.dart';

/// Collection filter card section supporting artwork reactions (`any/all/exclude`),
/// artist reactions (`any/all/exclude`), cross-scope combinations, and keep buckets.
class PtiloReactionFilterSection extends StatefulWidget {
  const PtiloReactionFilterSection({
    super.key,
    required this.value,
    required this.onChanged,
    this.catalog,
  });

  final PtiloReactionFilter value;
  final ValueChanged<PtiloReactionFilter> onChanged;
  final List<PtiloReactionEmoji>? catalog;

  @override
  State<PtiloReactionFilterSection> createState() =>
      _PtiloReactionFilterSectionState();
}

class _PtiloReactionFilterSectionState
    extends State<PtiloReactionFilterSection> {
  late String _artworkMode = widget.value.artworkMatchMode;
  late String _artistMode = widget.value.artistMatchMode;

  @override
  void didUpdateWidget(covariant PtiloReactionFilterSection oldWidget) {
    super.didUpdateWidget(oldWidget);
    if (widget.value.artworkEmojiIds.isNotEmpty) {
      _artworkMode = widget.value.artworkMatchMode;
    }
    if (widget.value.artistEmojiIds.isNotEmpty) {
      _artistMode = widget.value.artistMatchMode;
    }
  }

  List<String> _toggleId(List<String> current, String emojiId) {
    final next = List<String>.of(current);
    if (!next.remove(emojiId)) {
      next.add(emojiId);
    }
    return List<String>.unmodifiable(next);
  }

  Widget _buildScopeBlock(
    BuildContext context, {
    required String scopeName,
    required String title,
    required List<PtiloReactionEmoji> emojis,
    required List<String> selectedIds,
    required String matchMode,
    required ValueChanged<List<String>> onToggleEmojiList,
    required ValueChanged<String> onChangeMode,
  }) {
    final scheme = Theme.of(context).colorScheme;
    final tt = Theme.of(context).textTheme;
    final labels = context.t.ptilo;

    return Column(
      crossAxisAlignment: CrossAxisAlignment.start,
      children: [
        Row(
          children: [
            Text(
              title,
              style: tt.labelMedium?.copyWith(fontWeight: FontWeight.w700),
            ),
            const Spacer(),
            for (final (mode, modeLabel) in [
              ('any', labels.reaction_filter_mode_any),
              ('all', labels.reaction_filter_mode_all),
              ('exclude', labels.reaction_filter_mode_exclude),
            ])
              Padding(
                padding: const EdgeInsets.only(left: 4),
                child: ChoiceChip(
                  key: ValueKey('ptilo_reaction_filter_${scopeName}_mode_$mode'),
                  visualDensity: VisualDensity.compact,
                  selected: matchMode == mode,
                  label: Text(modeLabel),
                  onSelected: (_) => onChangeMode(mode),
                ),
              ),
          ],
        ),
        const SizedBox(height: 6),
        Wrap(
          spacing: 6,
          runSpacing: 6,
          children: [
            for (final emoji in emojis)
              FilterChip(
                key: ValueKey(
                  'ptilo_reaction_filter_${scopeName}_${emoji.emojiId}',
                ),
                visualDensity: VisualDensity.compact,
                selected: selectedIds.contains(emoji.emojiId),
                selectedColor: scheme.primaryContainer,
                avatar: PtiloReactionStore.buildEmojiVisual(emoji, size: 15),
                label: Text(emoji.label),
                onSelected: (_) =>
                    onToggleEmojiList(_toggleId(selectedIds, emoji.emojiId)),
              ),
          ],
        ),
      ],
    );
  }

  @override
  Widget build(BuildContext context) {
    final scopeStore = PtiloReactionScope.maybeOf(context);
    final emojis =
        (widget.catalog ??
                scopeStore?.catalog ??
                PtiloReactionEmoji.builtinDefaults)
            .where((e) => !e.isDeleted)
            .toList(growable: false);
    final tt = Theme.of(context).textTheme;
    final labels = context.t.ptilo;
    final effectiveArtworkMode = widget.value.artworkEmojiIds.isEmpty
        ? _artworkMode
        : widget.value.artworkMatchMode;
    final effectiveArtistMode = widget.value.artistEmojiIds.isEmpty
        ? _artistMode
        : widget.value.artistMatchMode;

    return Column(
      key: const ValueKey('ptilo_reaction_filter_section'),
      crossAxisAlignment: CrossAxisAlignment.start,
      children: [
        Text(
          labels.reaction_filter_section_title,
          style: tt.labelLarge?.copyWith(fontWeight: FontWeight.w800),
        ),
        const SizedBox(height: 8),
        _buildScopeBlock(
          context,
          scopeName: 'artwork',
          title: labels.reaction_filter_artwork_scope,
          emojis: emojis,
          selectedIds: widget.value.artworkEmojiIds,
          matchMode: effectiveArtworkMode,
          onToggleEmojiList: (ids) => widget.onChanged(
            widget.value.copyWith(
              artworkEmojiIds: ids,
              artworkMatchMode: _artworkMode,
            ),
          ),
          onChangeMode: (mode) {
            setState(() => _artworkMode = mode);
            widget.onChanged(
              widget.value.copyWith(artworkMatchMode: mode),
            );
          },
        ),
        const SizedBox(height: 10),
        _buildScopeBlock(
          context,
          scopeName: 'artist',
          title: labels.reaction_filter_artist_scope,
          emojis: emojis,
          selectedIds: widget.value.artistEmojiIds,
          matchMode: effectiveArtistMode,
          onToggleEmojiList: (ids) => widget.onChanged(
            widget.value.copyWith(
              artistEmojiIds: ids,
              artistMatchMode: _artistMode,
            ),
          ),
          onChangeMode: (mode) {
            setState(() => _artistMode = mode);
            widget.onChanged(
              widget.value.copyWith(artistMatchMode: mode),
            );
          },
        ),
        const SizedBox(height: 10),
        Text(
          labels.reaction_filter_keep_scope,
          style: tt.labelMedium?.copyWith(fontWeight: FontWeight.w700),
        ),
        const SizedBox(height: 6),
        Wrap(
          spacing: 6,
          runSpacing: 6,
          children: [
            for (final (keepVal, keepLabel) in [
              ('all', labels.reaction_filter_keep_all),
              ('plain_keep_only', labels.reaction_filter_keep_plain_only),
              ('reacted_only', labels.reaction_filter_keep_reacted_only),
            ])
              ChoiceChip(
                key: ValueKey('ptilo_reaction_filter_keep_$keepVal'),
                visualDensity: VisualDensity.compact,
                selected: widget.value.keepScope == keepVal,
                label: Text(keepLabel),
                onSelected: (_) => widget.onChanged(
                  widget.value.copyWith(keepScope: keepVal),
                ),
              ),
          ],
        ),
        const SizedBox(height: 10),
        Row(
          children: [
            Text(
              labels.reaction_filter_rating_title,
              style: tt.labelMedium?.copyWith(fontWeight: FontWeight.w700),
            ),
            const Spacer(),
            if (widget.value.minRating != null || widget.value.maxRating != null)
              Text(
                labels.reaction_filter_rating_range(
                  min: (widget.value.minRating ?? 0.0).toStringAsFixed(1),
                  max: (widget.value.maxRating ?? 10.0).toStringAsFixed(1),
                ),
                style: tt.labelSmall?.copyWith(
                  fontFeatures: const [FontFeature.tabularFigures()],
                ),
              ),
          ],
        ),
        const SizedBox(height: 6),
        Wrap(
          spacing: 6,
          runSpacing: 6,
          children: [
            for (final (ratingVal, ratingLabel) in [
              ('all', labels.reaction_filter_rating_all),
              ('rated_only', labels.reaction_filter_rating_rated),
              ('unrated_only', labels.reaction_filter_rating_unrated),
            ])
              ChoiceChip(
                key: ValueKey('ptilo_reaction_filter_rating_$ratingVal'),
                visualDensity: VisualDensity.compact,
                selected: widget.value.ratingScope == ratingVal,
                label: Text(ratingLabel),
                onSelected: (_) => widget.onChanged(
                  ratingVal != 'rated_only'
                      ? widget.value.copyWith(
                          ratingScope: ratingVal,
                          clearMinRating: true,
                          clearMaxRating: true,
                        )
                      : widget.value.copyWith(ratingScope: ratingVal),
                ),
              ),
          ],
        ),
        RangeSlider(
          key: const ValueKey('ptilo_reaction_filter_rating_range'),
          min: 0.0,
          max: 10.0,
          divisions: 100,
          values: RangeValues(
            (widget.value.minRating ?? 0.0).clamp(0.0, 10.0),
            (widget.value.maxRating ?? 10.0).clamp(0.0, 10.0),
          ),
          labels: RangeLabels(
            (widget.value.minRating ?? 0.0).toStringAsFixed(1),
            (widget.value.maxRating ?? 10.0).toStringAsFixed(1),
          ),
          onChanged: (values) {
            final fullRange = values.start <= 0.0 && values.end >= 10.0;
            widget.onChanged(
              fullRange
                  ? widget.value.copyWith(
                      clearMinRating: true,
                      clearMaxRating: true,
                    )
                  : widget.value.copyWith(
                      ratingScope: widget.value.ratingScope == 'unrated_only'
                          ? 'rated_only'
                          : widget.value.ratingScope,
                      minRating: values.start,
                      maxRating: values.end,
                    ),
            );
          },
        ),
      ],
    );
  }
}
