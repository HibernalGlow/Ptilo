import 'dart:async';
import 'dart:convert';

import 'package:flutter/material.dart';
import 'package:ptilo_bridge/ptilo_bridge.dart';
import 'package:venire_design_system/venire_design_system.dart';

import 'package:ptilo_flutter/features/reactions/ptilo_reaction_store.dart';
import 'package:ptilo_flutter/i18n/strings.g.dart';
import 'package:ptilo_flutter/workspace/ptilo_workspace_controller.dart';

/// Quick Emoji + "Kept only (no emoji)" filter strip for Emoji Keep Vault.
class PtiloKeepVaultQuickFilterBar extends StatelessWidget {
  const PtiloKeepVaultQuickFilterBar({
    super.key,
    required this.controller,
    this.scopeKey = 'library:keep',
  });

  final PtiloWorkspaceController controller;
  final String scopeKey;

  @override
  Widget build(BuildContext context) {
    final store = PtiloReactionScope.maybeOf(context);
    final emojis =
        (store?.catalog ?? PtiloReactionEmoji.builtinDefaults)
            .where((e) => !e.isDeleted)
            .toList(growable: false);
    final scheme = Theme.of(context).colorScheme;
    final labels = context.t.ptilo;
    final currentFilter = controller.collectionFilterFor(scopeKey);
    final currentRf = currentFilter.reactionFilter;
    final isAll =
        currentRf.artworkEmojiIds.isEmpty &&
        currentRf.artistEmojiIds.isEmpty &&
        currentRf.keepScope == 'all' &&
        !currentRf.hasRatingFilter;
    final isPlainOnly =
        currentRf.keepScope == 'plain_keep_only' &&
        currentRf.artworkEmojiIds.isEmpty &&
        !currentRf.hasRatingFilter;
    final isRatedOnly =
        currentRf.ratingScope == 'rated_only' &&
        currentRf.minRating == null &&
        currentRf.maxRating == null;

    void applyRf(PtiloReactionFilter nextRf) {
      controller.setCollectionFilter(
        scopeKey,
        currentFilter.copyWith(reactionFilter: nextRf),
      );
    }

    return SingleChildScrollView(
      key: const ValueKey('ptilo_keep_vault_quick_filter_bar'),
      scrollDirection: Axis.horizontal,
      child: Row(
        children: [
          FilterChip(
            key: const ValueKey('ptilo_keep_filter_all'),
            selected: isAll,
            selectedColor: scheme.primaryContainer,
            label: Text(labels.reaction_vault_all_kept),
            onSelected: (_) => applyRf(PtiloReactionFilter.empty),
          ),
          const SizedBox(width: 6),
          FilterChip(
            key: const ValueKey('ptilo_keep_filter_plain_only'),
            selected: isPlainOnly,
            selectedColor: scheme.secondaryContainer,
            avatar: const Icon(Icons.inventory_2_outlined, size: 15),
            label: Text(labels.reaction_vault_plain_keep),
            onSelected: (_) => applyRf(
              isPlainOnly
                  ? PtiloReactionFilter.empty
                  : const PtiloReactionFilter(keepScope: 'plain_keep_only'),
            ),
          ),
          const SizedBox(width: 6),
          FilterChip(
            key: const ValueKey('ptilo_keep_filter_rated_only'),
            selected: isRatedOnly,
            selectedColor: scheme.primaryContainer,
            avatar: const Icon(Icons.star_rounded, size: 15),
            label: Text(labels.reaction_vault_rated_only),
            onSelected: (_) => applyRf(
              isRatedOnly
                  ? currentRf.copyWith(ratingScope: 'all')
                  : currentRf.copyWith(
                      ratingScope: 'rated_only',
                      clearMinRating: true,
                      clearMaxRating: true,
                      keepScope: 'all',
                    ),
            ),
          ),
          for (final emoji in emojis) ...[
            const SizedBox(width: 6),
            FilterChip(
              key: ValueKey('ptilo_keep_filter_emoji_${emoji.emojiId}'),
              selected: currentRf.artworkEmojiIds.contains(emoji.emojiId),
              selectedColor: scheme.primaryContainer,
              avatar: PtiloReactionStore.buildEmojiVisual(emoji, size: 15),
              label: Text(emoji.label),
              onSelected: (_) {
                final nextIds = List<String>.of(currentRf.artworkEmojiIds);
                if (!nextIds.remove(emoji.emojiId)) {
                  nextIds.add(emoji.emojiId);
                }
                applyRf(
                  currentRf.copyWith(
                    artworkEmojiIds: nextIds,
                    keepScope: 'all',
                  ),
                );
              },
            ),
          ],
        ],
      ),
    );
  }
}

/// Horizontal dynamic view selector + Save / Manage view controls.
class PtiloSavedViewsStrip extends StatelessWidget {
  const PtiloSavedViewsStrip({
    super.key,
    required this.controller,
    this.scopeKey = 'library:keep',
  });

  final PtiloWorkspaceController controller;
  final String scopeKey;

  PtiloUnifiedFilter _parseViewFilter(PtiloSavedReactionView view) {
    try {
      final decoded = jsonDecode(view.filterJson);
      return PtiloUnifiedFilter.fromJson(decoded);
    } catch (_) {
      return PtiloUnifiedFilter.empty;
    }
  }

  @override
  Widget build(BuildContext context) {
    final store = PtiloReactionScope.maybeOf(context);
    if (store == null) return const SizedBox.shrink();
    final labels = context.t.ptilo;
    final currentFilter = controller.collectionFilterFor(scopeKey);
    final views = store.savedViews;
    final scheme = Theme.of(context).colorScheme;
    final tt = Theme.of(context).textTheme;

    if (views.isEmpty && !currentFilter.isActive) {
      return const SizedBox.shrink();
    }

    return Wrap(
      key: const ValueKey('ptilo_saved_views_strip'),
      spacing: 6,
      runSpacing: 6,
      crossAxisAlignment: WrapCrossAlignment.center,
      children: [
        Icon(
          Icons.auto_awesome_mosaic_outlined,
          size: 15,
          color: scheme.onSurfaceVariant,
        ),
        Text(
          labels.reaction_saved_views_title,
          style: tt.labelMedium?.copyWith(
            color: scheme.onSurfaceVariant,
            fontWeight: FontWeight.w700,
          ),
        ),
        for (final view in views)
          Builder(
            builder: (context) {
              final viewFilter = _parseViewFilter(view);
              final active =
                  viewFilter.isActive && currentFilter == viewFilter;
              return InputChip(
                key: ValueKey('ptilo_saved_view_chip_${view.viewId}'),
                selected: active,
                selectedColor: scheme.tertiaryContainer,
                label: Text(view.name),
                onPressed: () {
                  controller.setCollectionFilter(
                    scopeKey,
                    active ? PtiloUnifiedFilter.empty : viewFilter,
                  );
                },
              );
            },
          ),
        if (currentFilter.isActive)
          ActionChip(
            key: const ValueKey('ptilo_save_current_view_btn'),
            avatar: const Icon(Icons.bookmark_add_outlined, size: 15),
            label: Text(labels.reaction_saved_view_save_short),
            onPressed: () => unawaited(
              showPtiloSaveReactionViewDialog(
                context,
                store: store,
                filter: currentFilter,
              ),
            ),
          ),
        if (views.isNotEmpty)
          TextButton.icon(
            key: const ValueKey('ptilo_manage_saved_views_btn'),
            style: TextButton.styleFrom(
              visualDensity: VisualDensity.compact,
              padding: const EdgeInsets.symmetric(horizontal: 8),
            ),
            onPressed: () => unawaited(
              showPtiloManageSavedViewsDialog(
                context,
                store: store,
                controller: controller,
                scopeKey: scopeKey,
              ),
            ),
            icon: const Icon(Icons.tune_rounded, size: 15),
            label: Text(labels.reaction_saved_view_manage),
          ),
      ],
    );
  }
}

/// Dialog to save the active [PtiloUnifiedFilter] as a dynamic [PtiloSavedReactionView].
Future<void> showPtiloSaveReactionViewDialog(
  BuildContext context, {
  required PtiloReactionStore store,
  required PtiloUnifiedFilter filter,
  String? existingViewId,
  String? initialName,
}) async {
  final labels = context.t.ptilo;
  final suggested =
      initialName?.trim().isNotEmpty == true
      ? initialName!.trim()
      : PtiloReactionStore.suggestSavedViewName(
          artworkEmojiIds: filter.reactionFilter.artworkEmojiIds,
          artistEmojiIds: filter.reactionFilter.artistEmojiIds,
          keepScope: filter.reactionFilter.keepScope,
          ratingScope: filter.reactionFilter.ratingScope,
          minRating: filter.reactionFilter.minRating,
          maxRating: filter.reactionFilter.maxRating,
          catalog: store.catalog,
          plainKeepFallback: labels.reaction_vault_plain_keep,
          defaultFallback: labels.reaction_saved_view_default_name,
        );
  var currentName = suggested;

  await showVenireDialog<void>(
    context: context,
    title: labels.reaction_saved_view_save,
    icon: Icons.auto_awesome_mosaic_outlined,
    maxWidth: 400,
    actionsBuilder: (dialogContext) => [
      TextButton(
        onPressed: () => Navigator.of(dialogContext).pop(),
        child: Text(labels.reaction_cancel),
      ),
      FilledButton(
        key: const ValueKey('ptilo_save_view_confirm_btn'),
        onPressed: () {
          final name = currentName.trim();
          if (name.isEmpty) return;
          Navigator.of(dialogContext).pop();
          unawaited(
            store
                .upsertSavedView(
                  viewId: existingViewId,
                  name: name,
                  filterJsonMap: filter.toJson(),
                )
                .then((_) {
                  if (context.mounted) {
                    VenireToast.show(
                      context,
                      labels.reaction_saved_view_saved_toast(name: name),
                    );
                  }
                }),
          );
        },
        child: Text(labels.reaction_save),
      ),
    ],
    builder: (dialogContext) => _PtiloSaveViewNameField(
      initialName: suggested,
      labelText: labels.reaction_saved_view_name_label,
      onChanged: (value) => currentName = value,
    ),
  );
}

class _PtiloSaveViewNameField extends StatefulWidget {
  const _PtiloSaveViewNameField({
    required this.initialName,
    required this.labelText,
    required this.onChanged,
  });

  final String initialName;
  final String labelText;
  final ValueChanged<String> onChanged;

  @override
  State<_PtiloSaveViewNameField> createState() => _PtiloSaveViewNameFieldState();
}

class _PtiloSaveViewNameFieldState extends State<_PtiloSaveViewNameField> {
  late final TextEditingController _controller = TextEditingController(
    text: widget.initialName,
  );

  @override
  void dispose() {
    _controller.dispose();
    super.dispose();
  }

  @override
  Widget build(BuildContext context) {
    return TextField(
      key: const ValueKey('ptilo_save_view_name_input'),
      controller: _controller,
      autofocus: true,
      onChanged: widget.onChanged,
      decoration: InputDecoration(labelText: widget.labelText, isDense: true),
    );
  }
}

/// Dialog listing saved dynamic views with rename, filter-update, and delete
/// actions (explicitly guaranteeing underlying Reaction & Keep data stay untouched).
Future<void> showPtiloManageSavedViewsDialog(
  BuildContext context, {
  required PtiloReactionStore store,
  required PtiloWorkspaceController controller,
  required String scopeKey,
}) async {
  final labels = context.t.ptilo;
  await showVenireDialog<void>(
    context: context,
    title: labels.reaction_saved_view_manage,
    subtitle: labels.reaction_saved_view_delete_hint,
    icon: Icons.view_list_rounded,
    maxWidth: 460,
    actionsBuilder: (dialogContext) => [
      FilledButton(
        onPressed: () => Navigator.of(dialogContext).pop(),
        child: Text(labels.reaction_close),
      ),
    ],
    builder: (dialogContext) => ListenableBuilder(
      listenable: store,
      builder: (ctx, _) {
        final views = store.savedViews;
        if (views.isEmpty) {
          return Padding(
            padding: const EdgeInsets.symmetric(vertical: 18),
            child: Center(child: Text(labels.reaction_saved_view_empty)),
          );
        }
        final activeFilter = controller.collectionFilterFor(scopeKey);
        return Column(
          mainAxisSize: MainAxisSize.min,
          children: [
            for (final view in views)
              ListTile(
                key: ValueKey('ptilo_manage_view_row_${view.viewId}'),
                contentPadding: EdgeInsets.zero,
                title: Text(view.name),
                trailing: Row(
                  mainAxisSize: MainAxisSize.min,
                  children: [
                    IconButton(
                      key: ValueKey('ptilo_manage_view_rename_${view.viewId}'),
                      tooltip: labels.reaction_saved_view_rename,
                      icon: const Icon(Icons.edit_outlined, size: 18),
                      onPressed: () {
                        PtiloUnifiedFilter currentViewFilter =
                            PtiloUnifiedFilter.empty;
                        try {
                          currentViewFilter = PtiloUnifiedFilter.fromJson(
                            jsonDecode(view.filterJson),
                          );
                        } catch (_) {}
                        unawaited(
                          showPtiloSaveReactionViewDialog(
                            ctx,
                            store: store,
                            filter: currentViewFilter,
                            existingViewId: view.viewId,
                            initialName: view.name,
                          ),
                        );
                      },
                    ),
                    if (activeFilter.isActive)
                      IconButton(
                        key: ValueKey(
                          'ptilo_manage_view_update_${view.viewId}',
                        ),
                        tooltip: labels.reaction_saved_view_update_conditions,
                        icon: const Icon(Icons.sync_alt_rounded, size: 18),
                        onPressed: () => unawaited(
                          store.upsertSavedView(
                            viewId: view.viewId,
                            name: view.name,
                            filterJsonMap: activeFilter.toJson(),
                            sortOrder: view.sortOrder,
                          ),
                        ),
                      ),
                    IconButton(
                      key: ValueKey('ptilo_manage_view_delete_${view.viewId}'),
                      tooltip: labels.reaction_saved_view_delete,
                      icon: const Icon(Icons.delete_outline_rounded, size: 18),
                      onPressed: () => unawaited(
                        store.deleteSavedView(view.viewId),
                      ),
                    ),
                  ],
                ),
              ),
          ],
        );
      },
    ),
  );
}
