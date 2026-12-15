import 'dart:async';

import 'package:flutter/material.dart';
import 'package:ptilo_bridge/ptilo_bridge.dart';
import 'package:venire_design_system/venire_design_system.dart';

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

/// Opens a create/edit dialog for custom Emoji entries supporting Unicode glyph
/// or local image path, required display name, group, and optional `equivalentTag`.
Future<PtiloReactionEmoji?> showPtiloCustomEmojiEditorDialog(
  BuildContext context, {
  required PtiloReactionStore store,
  PtiloReactionEmoji? editing,
}) {
  final translations = _captureTranslations(context);
  final energyFamily = VenireEnergyScope.maybeOf(context);
  return showVenireFloatingDialog<PtiloReactionEmoji>(
    context: context,
    child: _PtiloCustomEmojiEditorDialog(
      store: store,
      editing: editing,
      translations: translations,
      energyFamily: energyFamily,
    ),
  );
}

class _PtiloCustomEmojiEditorDialog extends StatefulWidget {
  const _PtiloCustomEmojiEditorDialog({
    required this.store,
    this.editing,
    required this.translations,
    this.energyFamily,
  });

  final PtiloReactionStore store;
  final PtiloReactionEmoji? editing;
  final Translations translations;
  final VenireEnergyAccentFamily? energyFamily;

  @override
  State<_PtiloCustomEmojiEditorDialog> createState() =>
      _PtiloCustomEmojiEditorDialogState();
}

class _PtiloCustomEmojiEditorDialogState
    extends State<_PtiloCustomEmojiEditorDialog> {
  static const _groups = {
    'favorite',
    'style',
    'composition',
    'color',
    'mood',
    'use',
    'other',
  };

  late bool _useImageMode =
      (widget.editing?.imageRef.trim().isNotEmpty ?? false);
  late final TextEditingController _glyphCtrl = TextEditingController(
    text: widget.editing?.glyph.isNotEmpty == true
        ? widget.editing!.glyph
        : '🌟',
  );
  late final TextEditingController _imageRefCtrl = TextEditingController(
    text: widget.editing?.imageRef ?? '',
  );
  late final TextEditingController _labelCtrl = TextEditingController(
    text: widget.editing?.label ?? '',
  );
  late final TextEditingController _tagCtrl = TextEditingController(
    text: widget.editing?.equivalentTag ?? '',
  );
  late String _selectedGroup = _groups.contains(widget.editing?.groupKey)
      ? widget.editing!.groupKey
      : 'other';

  bool _saving = false;
  String? _errorMessage;

  @override
  void dispose() {
    _glyphCtrl.dispose();
    _imageRefCtrl.dispose();
    _labelCtrl.dispose();
    _tagCtrl.dispose();
    super.dispose();
  }

  Future<void> _submit() async {
    final labels = widget.translations.ptilo;
    final label = _labelCtrl.text.trim();
    if (label.isEmpty) {
      setState(() => _errorMessage = labels.reaction_custom_name_required);
      return;
    }
    final glyph = _useImageMode ? '' : _glyphCtrl.text.trim();
    final imageRef = _useImageMode ? _imageRefCtrl.text.trim() : '';
    if (_useImageMode ? imageRef.isEmpty : glyph.isEmpty) {
      setState(() => _errorMessage = labels.reaction_custom_visual_required);
      return;
    }
    final rawTag = _tagCtrl.text.trim();
    final equivalentTag = widget.editing != null
        ? rawTag
        : (rawTag.isEmpty ? null : rawTag);
    setState(() {
      _saving = true;
      _errorMessage = null;
    });
    try {
      final saved = await widget.store.upsertCustomEmoji(
        emojiId: widget.editing?.emojiId,
        glyph: glyph,
        imageRef: imageRef,
        label: label,
        groupKey: _selectedGroup,
        equivalentTag: equivalentTag,
      );
      if (mounted) Navigator.of(context).pop(saved);
    } catch (e) {
      if (mounted) {
        setState(() {
          _saving = false;
          _errorMessage = e.toString();
        });
      }
    }
  }

  @override
  Widget build(BuildContext context) {
    final labels = widget.translations.ptilo;
    final scheme = Theme.of(context).colorScheme;
    final isEdit = widget.editing != null;

    return VenireDialogShell(
      title: isEdit
          ? labels.reaction_custom_edit_title
          : labels.reaction_custom_dialog_title,
      icon: Icons.emoji_emotions_outlined,
      energyFamily: widget.energyFamily,
      maxWidth: 420,
      actions: [
        TextButton(
          onPressed: _saving ? null : () => Navigator.of(context).pop(),
          child: Text(labels.reaction_cancel),
        ),
        FilledButton(
          key: const ValueKey('ptilo_custom_emoji_save_btn'),
          onPressed: _saving ? null : () => unawaited(_submit()),
          child: Text(labels.reaction_save),
        ),
      ],
      child: Column(
        mainAxisSize: MainAxisSize.min,
        crossAxisAlignment: CrossAxisAlignment.stretch,
        children: [
          Wrap(
            spacing: 8,
            children: [
              ChoiceChip(
                key: const ValueKey('ptilo_custom_emoji_mode_unicode'),
                selected: !_useImageMode,
                label: Text(labels.reaction_custom_mode_unicode),
                onSelected: (_) => setState(() {
                  _useImageMode = false;
                  _errorMessage = null;
                }),
              ),
              ChoiceChip(
                key: const ValueKey('ptilo_custom_emoji_mode_image'),
                selected: _useImageMode,
                label: Text(labels.reaction_custom_mode_image),
                onSelected: (_) => setState(() {
                  _useImageMode = true;
                  _errorMessage = null;
                }),
              ),
            ],
          ),
          const SizedBox(height: 10),
          if (_useImageMode)
            TextField(
              key: const ValueKey('ptilo_custom_emoji_image_ref_input'),
              controller: _imageRefCtrl,
              decoration: InputDecoration(
                labelText: labels.reaction_custom_image_ref_hint,
                isDense: true,
              ),
              onChanged: (_) {
                if (_errorMessage != null) setState(() => _errorMessage = null);
              },
            )
          else
            TextField(
              key: const ValueKey('ptilo_custom_emoji_glyph_input'),
              controller: _glyphCtrl,
              decoration: InputDecoration(
                labelText: labels.reaction_custom_glyph_hint,
                isDense: true,
              ),
              onChanged: (_) {
                if (_errorMessage != null) setState(() => _errorMessage = null);
              },
            ),
          const SizedBox(height: 10),
          TextField(
            key: const ValueKey('ptilo_custom_emoji_name_input'),
            controller: _labelCtrl,
            decoration: InputDecoration(
              labelText: labels.reaction_custom_name_hint,
              isDense: true,
            ),
            onChanged: (_) {
              if (_errorMessage != null) setState(() => _errorMessage = null);
            },
          ),
          const SizedBox(height: 10),
          TextField(
            key: const ValueKey('ptilo_custom_emoji_tag_input'),
            controller: _tagCtrl,
            decoration: InputDecoration(
              labelText: labels.reaction_custom_tag_hint,
              isDense: true,
            ),
          ),
          const SizedBox(height: 10),
          DropdownButtonFormField<String>(
            initialValue: _selectedGroup,
            decoration: const InputDecoration(isDense: true),
            items: [
              DropdownMenuItem(
                value: 'favorite',
                child: Text(labels.reaction_group_love),
              ),
              DropdownMenuItem(
                value: 'style',
                child: Text(labels.reaction_group_style),
              ),
              DropdownMenuItem(
                value: 'composition',
                child: Text(labels.reaction_group_composition),
              ),
              DropdownMenuItem(
                value: 'color',
                child: Text(labels.reaction_group_color),
              ),
              DropdownMenuItem(
                value: 'mood',
                child: Text(labels.reaction_group_mood),
              ),
              DropdownMenuItem(
                value: 'use',
                child: Text(labels.reaction_group_utility),
              ),
              DropdownMenuItem(
                value: 'other',
                child: Text(labels.reaction_group_other),
              ),
            ],
            onChanged: (v) {
              if (v != null) setState(() => _selectedGroup = v);
            },
          ),
          if (_errorMessage != null) ...[
            const SizedBox(height: 8),
            Text(
              _errorMessage!,
              key: const ValueKey('ptilo_custom_emoji_error_text'),
              style: Theme.of(
                context,
              ).textTheme.bodySmall?.copyWith(color: scheme.error),
            ),
          ],
        ],
      ),
    );
  }
}

/// Settings catalog management list allowing custom Emoji CRUD and priority
/// reordering (controlling top-3 display priority on artwork cards).
class PtiloReactionCatalogManagerSection extends StatelessWidget {
  const PtiloReactionCatalogManagerSection({super.key, this.reactionStore});

  final PtiloReactionStore? reactionStore;

  Future<void> _moveItem(
    PtiloReactionStore store,
    int index,
    int delta,
  ) async {
    final ids = [for (final e in store.catalog) e.emojiId];
    final target = index + delta;
    if (index < 0 || index >= ids.length || target < 0 || target >= ids.length) {
      return;
    }
    final moved = ids.removeAt(index);
    ids.insert(target, moved);
    await store.reorderCatalog(ids);
  }

  @override
  Widget build(BuildContext context) {
    final store = reactionStore ?? PtiloReactionScope.maybeOf(context);
    if (store == null) return const SizedBox.shrink();
    final labels = _captureTranslations(context).ptilo;
    final scheme = Theme.of(context).colorScheme;
    final textTheme = Theme.of(context).textTheme;

    return ListenableBuilder(
      listenable: store,
      builder: (context, _) {
        final items = store.catalog;
        return Column(
          key: const ValueKey('ptilo_reaction_catalog_manager'),
          crossAxisAlignment: CrossAxisAlignment.stretch,
          children: [
            Row(
              children: [
                Expanded(
                  child: Column(
                    crossAxisAlignment: CrossAxisAlignment.start,
                    children: [
                      Text(
                        labels.reaction_catalog_manage_title,
                        style: textTheme.titleSmall?.copyWith(
                          fontWeight: FontWeight.w700,
                        ),
                      ),
                      Text(
                        labels.reaction_catalog_manage_subtitle,
                        style: textTheme.bodySmall?.copyWith(
                          color: scheme.onSurfaceVariant,
                        ),
                      ),
                    ],
                  ),
                ),
                FilledButton.tonalIcon(
                  key: const ValueKey('ptilo_catalog_add_custom_btn'),
                  onPressed: () => unawaited(
                    showPtiloCustomEmojiEditorDialog(context, store: store),
                  ),
                  icon: const Icon(Icons.add_rounded, size: 16),
                  label: Text(labels.reaction_picker_create_custom),
                ),
              ],
            ),
            const SizedBox(height: 8),
            for (var i = 0; i < items.length; i++)
              _buildCatalogRow(context, store, items, i, labels, scheme, textTheme),
          ],
        );
      },
    );
  }

  Widget _buildCatalogRow(
    BuildContext context,
    PtiloReactionStore store,
    List<PtiloReactionEmoji> items,
    int index,
    dynamic labels,
    ColorScheme scheme,
    TextTheme textTheme,
  ) {
    final emoji = items[index];
    final eqTag = emoji.equivalentTag?.trim() ?? '';
    return Padding(
      key: ValueKey('ptilo_catalog_emoji_row_${emoji.emojiId}'),
      padding: const EdgeInsets.symmetric(vertical: 2),
      child: Row(
        children: [
          SizedBox(
            width: 24,
            child: Center(
              child: PtiloReactionStore.buildEmojiVisual(
                emoji,
                size: 18,
                useTwitterEmojiFont: store.wheelConfig.useTwitterEmojiFont,
              ),
            ),
          ),
          const SizedBox(width: 8),
          Expanded(
            child: Wrap(
              spacing: 6,
              runSpacing: 4,
              crossAxisAlignment: WrapCrossAlignment.center,
              children: [
                Text(
                  emoji.label,
                  style: textTheme.bodyMedium?.copyWith(
                    fontWeight: FontWeight.w600,
                  ),
                ),
                if (emoji.builtin)
                  Container(
                    padding: const EdgeInsets.symmetric(
                      horizontal: 6,
                      vertical: 1,
                    ),
                    decoration: BoxDecoration(
                      color: scheme.surfaceContainerHighest,
                      borderRadius: BorderRadius.circular(6),
                    ),
                    child: Text(
                      labels.reaction_catalog_builtin_badge,
                      style: textTheme.labelSmall?.copyWith(
                        color: scheme.onSurfaceVariant,
                      ),
                    ),
                  ),
                if (eqTag.isNotEmpty)
                  Text(
                    '#$eqTag',
                    style: textTheme.labelSmall?.copyWith(
                      color: scheme.primary,
                    ),
                  ),
              ],
            ),
          ),
          IconButton(
            key: ValueKey('ptilo_catalog_emoji_up_${emoji.emojiId}'),
            tooltip: labels.reaction_catalog_move_up,
            visualDensity: VisualDensity.compact,
            icon: const Icon(Icons.arrow_upward_rounded, size: 16),
            onPressed: index == 0
                ? null
                : () => unawaited(_moveItem(store, index, -1)),
          ),
          IconButton(
            key: ValueKey('ptilo_catalog_emoji_down_${emoji.emojiId}'),
            tooltip: labels.reaction_catalog_move_down,
            visualDensity: VisualDensity.compact,
            icon: const Icon(Icons.arrow_downward_rounded, size: 16),
            onPressed: index >= items.length - 1
                ? null
                : () => unawaited(_moveItem(store, index, 1)),
          ),
          if (!emoji.builtin) ...[
            IconButton(
              key: ValueKey('ptilo_catalog_emoji_edit_${emoji.emojiId}'),
              tooltip: labels.reaction_catalog_edit,
              visualDensity: VisualDensity.compact,
              icon: const Icon(Icons.edit_outlined, size: 16),
              onPressed: () => unawaited(
                showPtiloCustomEmojiEditorDialog(
                  context,
                  store: store,
                  editing: emoji,
                ),
              ),
            ),
            IconButton(
              key: ValueKey('ptilo_catalog_emoji_delete_${emoji.emojiId}'),
              tooltip: labels.reaction_catalog_delete,
              visualDensity: VisualDensity.compact,
              icon: const Icon(Icons.delete_outline_rounded, size: 16),
              onPressed: () => unawaited(store.deleteCustomEmoji(emoji.emojiId)),
            ),
          ],
        ],
      ),
    );
  }
}

/// Confirmable, 5s-undoable button on Artist Workspace that explicitly copies the
/// artist's current private Emoji reactions onto all loaded works by that artist.
class PtiloArtistApplyAllReactionsButton extends StatelessWidget {
  const PtiloArtistApplyAllReactionsButton({
    super.key,
    required this.artistId,
    this.identity,
    required this.artworks,
  });

  final String artistId;
  final PtiloArtistIdentitySnapshot? identity;
  final List<PtiloArtworkItem> artworks;

  @override
  Widget build(BuildContext context) {
    final store = PtiloReactionScope.maybeOf(context);
    if (store == null || artworks.isEmpty) return const SizedBox.shrink();
    final artistKey = PtiloReactionStore.artistSubjectKey(
      artistId,
      identity: identity,
    );
    if (artistKey.isEmpty) return const SizedBox.shrink();

    final translations = _captureTranslations(context);
    final labels = translations.ptilo;

    return ListenableBuilder(
      listenable: store,
      builder: (context, _) {
        final emojis = store.activeEmojisFor(
          PtiloReactionSubject.artist,
          artistKey,
        );
        if (emojis.isEmpty) return const SizedBox.shrink();
        final preview = emojis
            .map((e) => e.glyph.isNotEmpty ? '${e.glyph} ${e.label}' : e.label)
            .join(' ');
        return TextButton.icon(
          key: const ValueKey('ptilo_artist_apply_all_reactions_btn'),
          style: TextButton.styleFrom(
            visualDensity: VisualDensity.compact,
            padding: const EdgeInsets.symmetric(horizontal: 8),
          ),
          onPressed: () => unawaited(
            _confirmAndApply(
              context,
              store: store,
              artistKey: artistKey,
              emojiPreview: preview,
              translations: translations,
            ),
          ),
          icon: const Icon(Icons.done_all_rounded, size: 15),
          label: Text(labels.reaction_artist_apply_all_btn),
        );
      },
    );
  }

  Future<void> _confirmAndApply(
    BuildContext context, {
    required PtiloReactionStore store,
    required String artistKey,
    required String emojiPreview,
    required Translations translations,
  }) async {
    final labels = translations.ptilo;
    final confirmed = await showVenireDialog<bool>(
      context: context,
      title: labels.reaction_artist_apply_all_title,
      icon: Icons.done_all_rounded,
      maxWidth: 420,
      actionsBuilder: (dialogContext) => [
        TextButton(
          onPressed: () => Navigator.of(dialogContext).pop(false),
          child: Text(labels.reaction_cancel),
        ),
        FilledButton(
          key: const ValueKey('ptilo_artist_apply_all_confirm_btn'),
          onPressed: () => Navigator.of(dialogContext).pop(true),
          child: Text(labels.confirm),
        ),
      ],
      builder: (_) => Text(
        labels.reaction_artist_apply_all_body(
          emojis: emojiPreview,
          count: artworks.length,
        ),
      ),
    );
    if (confirmed != true || !context.mounted) return;
    await store.applyArtistReactionsToWorks(
      artistKey: artistKey,
      artworks: artworks,
      snackbarContext: context,
    );
  }
}
