import 'dart:async';
import 'dart:convert';

import 'package:flutter/material.dart' hide WidgetSpan;
import 'package:ptilo_bridge/ptilo_bridge.dart';
import 'package:venire_design_system/venire_design_system.dart';
import 'package:venire_settings_kit/venire_settings_kit.dart';
import 'package:venire_widget_board/venire_widget_board.dart';

import 'package:ptilo_flutter/features/reactions/ptilo_reaction_custom_emoji_sheet.dart';
import 'package:ptilo_flutter/features/reactions/ptilo_reaction_store.dart';
import 'package:ptilo_flutter/features/settings/ptilo_cards_setting_controls.dart';
import 'package:ptilo_flutter/features/settings/ptilo_settings_sections.dart';
import 'package:ptilo_flutter/features/settings/ptilo_settings_store.dart';
import 'package:ptilo_flutter/i18n/strings.g.dart';

/// Reads the persisted [VenireReactionWheelConfig] from [scopeStore] or [settingsStore].
VenireReactionWheelConfig readPtiloReactionWheelConfig(
  PtiloSettingsStore settingsStore, {
  PtiloReactionStore? scopeStore,
}) {
  if (scopeStore != null) return scopeStore.wheelConfig;
  final raw = settingsStore.stringValue(
    PtiloReactionStore.wheelConfigSettingKey,
    '',
  );
  if (raw.trim().isEmpty) return VenireReactionWheelConfig.defaults;
  try {
    final decoded = jsonDecode(raw);
    if (decoded is Map) {
      return VenireReactionWheelConfig.fromJson(
        Map<String, Object?>.from(decoded),
      );
    }
  } catch (_) {}
  return VenireReactionWheelConfig.defaults;
}

/// Persists [next] to [scopeStore] (when mounted) or directly to [settingsStore].
Future<void> savePtiloReactionWheelConfig(
  PtiloSettingsStore settingsStore,
  VenireReactionWheelConfig next, {
  PtiloReactionStore? scopeStore,
}) async {
  if (next.useTwitterEmojiFont) {
    unawaited(VenireEmojiFont.ensureLoaded());
  }
  if (scopeStore != null) {
    await scopeStore.updateWheelConfig(next);
    return;
  }
  await settingsStore.setValue(
    PtiloReactionStore.wheelConfigSettingKey,
    jsonEncode(next.toJson()),
  );
}

/// Opens the Expressive Emoji Reaction & Wheel customization dialog from the
/// "画框与卡片" live stage node without duplicating forms on the main canvas.
Future<void> showPtiloReactionWheelSettingsSheet(
  BuildContext context, {
  required PtiloSettingsStore settingsStore,
  PtiloReactionStore? reactionStore,
}) {
  final scopeStore = reactionStore ?? PtiloReactionScope.maybeOf(context);
  final labels = context.t.ptilo;
  return showVenireDialog<void>(
    context: context,
    title: labels.reaction_settings_title,
    icon: Icons.add_reaction_rounded,
    maxWidth: 540,
    actionsBuilder: (dialogContext) => [
      FilledButton(
        onPressed: () => Navigator.of(dialogContext).pop(),
        child: Text(dialogContext.t.ptilo.reaction_close),
      ),
    ],
    builder: (dialogContext) => PtiloReactionWheelSettingsSection(
      settingsStore: settingsStore,
      reactionStore: scopeStore,
      framed: false,
    ),
  );
}

/// Builds the composable [VenireSettingEntry] for Emoji Reactions & Wheel so
/// it joins the "画框与卡片" live stage, node-canvas connectors, and pin boards.
VenireSettingEntry buildPtiloReactionCardsSettingEntry(
  BuildContext context, {
  required PtiloSettingsStore store,
  required String sectionLabel,
  VoidCallback? onOpenCardsSettings,
}) {
  final scheme = Theme.of(context).colorScheme;
  return VenireSettingEntry(
    id: 'cards.reactions',
    keys: const [
      PtiloReactionStore.wheelConfigSettingKey,
      PtiloReactionStore.autoBookmarkSettingKey,
    ],
    label: context.t.ptilo.reaction_settings_title,
    sectionLabel: sectionLabel,
    icon: Icons.add_reaction_rounded,
    importance: 2,
    bentoWeight: 1.9,
    visible: true,
    supportedSpans: const [
      WidgetSpan(cols: 2, rows: 1),
      WidgetSpan(cols: 2, rows: 2),
    ],
    onOpenInSettings: onOpenCardsSettings,
    editorBuilder: (editorCtx) {
      final scopeStore = PtiloReactionScope.maybeOf(editorCtx);
      final wheelConfig = readPtiloReactionWheelConfig(
        store,
        scopeStore: scopeStore,
      );
      final autoBookmark = store.boolValue(
        PtiloReactionStore.autoBookmarkSettingKey,
        false,
      );
      final labels = editorCtx.t.ptilo;
      final slotSummary = wheelConfig.secondRingEnabled
          ? '${wheelConfig.innerSlotIds.length}+${wheelConfig.outerSlotIds.length}'
          : '${wheelConfig.innerSlotIds.length}';
      return Padding(
        padding: const EdgeInsets.only(top: 6),
        child: Wrap(
          spacing: 6,
          runSpacing: 6,
          crossAxisAlignment: WrapCrossAlignment.center,
          children: [
            PtiloExpressiveToggleChip(
              key: const ValueKey('cards_reaction_twitter_font_chip'),
              label: labels.reaction_settings_twitter_font_short,
              selected: wheelConfig.useTwitterEmojiFont,
              leading: VenireEmojiGlyph(
                '✨',
                size: 12,
                useTwitterEmojiFont: wheelConfig.useTwitterEmojiFont,
              ),
              onTap: () => unawaited(
                savePtiloReactionWheelConfig(
                  store,
                  wheelConfig.copyWith(
                    useTwitterEmojiFont: !wheelConfig.useTwitterEmojiFont,
                  ),
                  scopeStore: scopeStore,
                ),
              ),
            ),
            PtiloExpressiveToggleChip(
              key: const ValueKey('cards_reaction_show_labels_chip'),
              label: labels.reaction_settings_show_labels_short,
              selected: wheelConfig.showSlotLabels,
              leading: Icon(
                Icons.subtitles_rounded,
                size: 12,
                color: wheelConfig.showSlotLabels
                    ? scheme.primary
                    : scheme.onSurfaceVariant,
              ),
              onTap: () => unawaited(
                savePtiloReactionWheelConfig(
                  store,
                  wheelConfig.copyWith(
                    showSlotLabels: !wheelConfig.showSlotLabels,
                  ),
                  scopeStore: scopeStore,
                ),
              ),
            ),
            PtiloExpressiveToggleChip(
              key: const ValueKey('cards_reaction_auto_bookmark_chip'),
              label: labels.reaction_settings_auto_bookmark_short,
              selected: autoBookmark,
              activeColor: scheme.error,
              leading: Icon(
                Icons.favorite_rounded,
                size: 12,
                color: autoBookmark ? scheme.error : scheme.onSurfaceVariant,
              ),
              onTap: () => unawaited(
                scopeStore != null
                    ? scopeStore.setAutoBookmarkOnReact(!autoBookmark)
                    : store.setValue(
                        PtiloReactionStore.autoBookmarkSettingKey,
                        !autoBookmark,
                      ),
              ),
            ),
            PtiloExpressiveToggleChip(
              key: const ValueKey('cards_reaction_second_ring_chip'),
              label: labels.reaction_settings_second_ring_short,
              selected: wheelConfig.secondRingEnabled,
              activeColor: scheme.tertiary,
              leading: Icon(
                Icons.donut_large_rounded,
                size: 12,
                color: wheelConfig.secondRingEnabled
                    ? scheme.tertiary
                    : scheme.onSurfaceVariant,
              ),
              onTap: () => unawaited(
                savePtiloReactionWheelConfig(
                  store,
                  wheelConfig.copyWith(
                    secondRingEnabled: !wheelConfig.secondRingEnabled,
                  ),
                  scopeStore: scopeStore,
                ),
              ),
            ),
            PtiloExpressiveToggleChip(
              key: const ValueKey('cards_reaction_haptics_chip'),
              label: labels.reaction_settings_haptics_short,
              selected: wheelConfig.hapticsEnabled,
              leading: Icon(
                Icons.vibration_rounded,
                size: 12,
                color: wheelConfig.hapticsEnabled
                    ? scheme.primary
                    : scheme.onSurfaceVariant,
              ),
              onTap: () => unawaited(
                savePtiloReactionWheelConfig(
                  store,
                  wheelConfig.copyWith(
                    hapticsEnabled: !wheelConfig.hapticsEnabled,
                  ),
                  scopeStore: scopeStore,
                ),
              ),
            ),
            FilledButton.tonalIcon(
              key: const ValueKey('cards_reaction_open_slots_sheet'),
              style: FilledButton.styleFrom(
                visualDensity: VisualDensity.compact,
                tapTargetSize: MaterialTapTargetSize.shrinkWrap,
                padding: const EdgeInsets.symmetric(
                  horizontal: 9,
                  vertical: 4,
                ),
              ),
              onPressed: () => unawaited(
                showPtiloReactionWheelSettingsSheet(
                  editorCtx,
                  settingsStore: store,
                  reactionStore: scopeStore,
                ),
              ),
              icon: const Icon(Icons.tune_rounded, size: 13),
              label: Text(
                '${labels.reaction_settings_customize_slots} ($slotSummary)',
              ),
            ),
          ],
        ),
      );
    },
  );
}

/// Expressive settings panel configuring fixed-angle radial wheel slots,
/// optional second ring, Twemoji font, slot meaning labels, haptics, and
/// `reactions.autoBookmarkOnReact` (default OFF).
class PtiloReactionWheelSettingsSection extends StatelessWidget {
  const PtiloReactionWheelSettingsSection({
    super.key,
    required this.settingsStore,
    this.reactionStore,
    this.framed = true,
  });

  final PtiloSettingsStore settingsStore;
  final PtiloReactionStore? reactionStore;
  final bool framed;

  Future<void> _pickEmojiForSlot(
    BuildContext context, {
    required PtiloReactionStore? scopeStore,
    required VenireReactionWheelConfig config,
    required bool isOuter,
    required int index,
  }) async {
    final catalog = scopeStore?.catalog ?? PtiloReactionEmoji.builtinDefaults;
    final currentSlots = isOuter ? config.outerSlotIds : config.innerSlotIds;
    final currentId = index < currentSlots.length ? currentSlots[index] : '';
    final labels = context.t.ptilo;

    final chosenId = await showVenireDialog<String>(
      context: context,
      title: labels.reaction_settings_pick_slot_title(index: index + 1),
      icon: Icons.donut_large_rounded,
      maxWidth: 380,
      actionsBuilder: (dialogContext) => [
        TextButton(
          onPressed: () => Navigator.of(dialogContext).pop(),
          child: Text(dialogContext.t.ptilo.reaction_cancel),
        ),
      ],
      builder: (dialogContext) => Wrap(
        spacing: 8,
        runSpacing: 8,
        children: [
          for (final emoji in catalog)
            ChoiceChip(
              key: ValueKey('ptilo_wheel_slot_choice_${emoji.emojiId}'),
              selected: emoji.emojiId == currentId,
              avatar: PtiloReactionStore.buildEmojiVisual(
                emoji,
                size: 16,
                useTwitterEmojiFont: config.useTwitterEmojiFont,
              ),
              label: Text(emoji.label),
              onSelected: (_) =>
                  Navigator.of(dialogContext).pop(emoji.emojiId),
            ),
        ],
      ),
    );
    if (chosenId == null || chosenId.trim().isEmpty) return;
    final updated = List<String>.of(currentSlots);
    final existingIdx = updated.indexOf(chosenId);
    if (existingIdx >= 0 && existingIdx != index) {
      // Swap fixed slots to keep every slot unique without collapsing the ring.
      updated[existingIdx] = currentSlots[index];
    }
    updated[index] = chosenId;
    await savePtiloReactionWheelConfig(
      settingsStore,
      isOuter
          ? config.copyWith(outerSlotIds: updated)
          : config.copyWith(innerSlotIds: updated),
      scopeStore: scopeStore,
    );
  }

  List<String> _resizedSlotIds(
    List<String> current,
    int count,
    List<PtiloReactionEmoji> catalog,
  ) {
    final clamped = count.clamp(
      VenireReactionWheelConfig.minSlotsPerRing,
      VenireReactionWheelConfig.maxSlotsPerRing,
    );
    if (current.length >= clamped) {
      return current.take(clamped).toList(growable: false);
    }
    final out = List<String>.of(current);
    final seen = out.toSet();
    for (final item in catalog) {
      if (out.length >= clamped) break;
      if (seen.add(item.emojiId)) {
        out.add(item.emojiId);
      }
    }
    return out;
  }

  @override
  Widget build(BuildContext context) {
    final scopeStore = reactionStore ?? PtiloReactionScope.maybeOf(context);
    final scheme = Theme.of(context).colorScheme;
    final textTheme = Theme.of(context).textTheme;
    final labels = context.t.ptilo;

    return ListenableBuilder(
      listenable: Listenable.merge([
        settingsStore,
        ?scopeStore,
      ]),
      builder: (context, _) {
        final config = readPtiloReactionWheelConfig(
          settingsStore,
          scopeStore: scopeStore,
        );
        final autoBookmark = settingsStore.boolValue(
          PtiloReactionStore.autoBookmarkSettingKey,
          false,
        );
        final catalog =
            scopeStore?.catalog ?? PtiloReactionEmoji.builtinDefaults;
        final byId = {for (final e in catalog) e.emojiId: e};

        Widget buildRingEditor({
          required String title,
          required List<String> slotIds,
          required bool isOuter,
        }) {
          return Column(
            crossAxisAlignment: CrossAxisAlignment.start,
            children: [
              Row(
                children: [
                  Expanded(
                    child: Text(
                      title,
                      style: textTheme.titleSmall?.copyWith(
                        fontWeight: FontWeight.w700,
                      ),
                    ),
                  ),
                  Text(
                    labels.reaction_settings_slot_count,
                    style: textTheme.labelSmall?.copyWith(
                      color: scheme.onSurfaceVariant,
                    ),
                  ),
                  const SizedBox(width: 8),
                  PtiloConnectedPillGroup<int>(
                    expand: false,
                    selectedValue: slotIds.length,
                    onSelected: (count) => unawaited(
                      savePtiloReactionWheelConfig(
                        settingsStore,
                        isOuter
                            ? config.copyWith(
                                outerSlotIds: _resizedSlotIds(
                                  slotIds,
                                  count,
                                  catalog,
                                ),
                              )
                            : config.copyWith(
                                innerSlotIds: _resizedSlotIds(
                                  slotIds,
                                  count,
                                  catalog,
                                ),
                              ),
                        scopeStore: scopeStore,
                      ),
                    ),
                    options: [
                      for (
                        var count = VenireReactionWheelConfig.minSlotsPerRing;
                        count <= VenireReactionWheelConfig.maxSlotsPerRing;
                        count++
                      )
                        (value: count, label: '$count', icon: null),
                    ],
                  ),
                ],
              ),
              const SizedBox(height: 8),
              Wrap(
                spacing: 6,
                runSpacing: 6,
                children: [
                  for (var i = 0; i < slotIds.length; i++)
                    ActionChip(
                      key: ValueKey(
                        'ptilo_wheel_${isOuter ? 'outer' : 'inner'}_slot_$i',
                      ),
                      avatar: byId[slotIds[i]] != null
                          ? PtiloReactionStore.buildEmojiVisual(
                              byId[slotIds[i]]!,
                              size: 16,
                              useTwitterEmojiFont: config.useTwitterEmojiFont,
                            )
                          : null,
                      label: Text(
                        '#${i + 1} ${byId[slotIds[i]]?.label ?? slotIds[i]}',
                      ),
                      onPressed: () => unawaited(
                        _pickEmojiForSlot(
                          context,
                          scopeStore: scopeStore,
                          config: config,
                          isOuter: isOuter,
                          index: i,
                        ),
                      ),
                    ),
                ],
              ),
            ],
          );
        }

        final content = Column(
          key: const ValueKey('ptilo_reaction_wheel_settings_section'),
          crossAxisAlignment: CrossAxisAlignment.stretch,
          mainAxisSize: MainAxisSize.min,
          children: [
            Row(
              children: [
                if (framed) ...[
                  Icon(
                    Icons.add_reaction_rounded,
                    size: 20,
                    color: scheme.primary,
                  ),
                  const SizedBox(width: 8),
                ],
                Expanded(
                  child: Column(
                    crossAxisAlignment: CrossAxisAlignment.start,
                    children: [
                      if (framed)
                        Text(
                          labels.reaction_settings_title,
                          style: textTheme.titleMedium?.copyWith(
                            fontWeight: FontWeight.w800,
                          ),
                        ),
                      Text(
                        labels.reaction_settings_subtitle,
                        style: textTheme.bodySmall?.copyWith(
                          color: scheme.onSurfaceVariant,
                        ),
                      ),
                    ],
                  ),
                ),
                TextButton.icon(
                  key: const ValueKey('ptilo_reaction_wheel_reset'),
                  onPressed: () => unawaited(
                    savePtiloReactionWheelConfig(
                      settingsStore,
                      VenireReactionWheelConfig.defaults,
                      scopeStore: scopeStore,
                    ),
                  ),
                  icon: const Icon(Icons.restart_alt_rounded, size: 16),
                  label: Text(labels.reaction_settings_reset),
                ),
              ],
            ),
            const SizedBox(height: 10),
            Wrap(
              spacing: 6,
              runSpacing: 6,
              children: [
                PtiloExpressiveToggleChip(
                  key: const ValueKey('ptilo_reaction_twitter_font_switch'),
                  label: labels.reaction_settings_twitter_font,
                  selected: config.useTwitterEmojiFont,
                  leading: VenireEmojiGlyph(
                    '✨',
                    size: 13,
                    useTwitterEmojiFont: config.useTwitterEmojiFont,
                  ),
                  onTap: () => unawaited(
                    savePtiloReactionWheelConfig(
                      settingsStore,
                      config.copyWith(
                        useTwitterEmojiFont: !config.useTwitterEmojiFont,
                      ),
                      scopeStore: scopeStore,
                    ),
                  ),
                ),
                PtiloExpressiveToggleChip(
                  key: const ValueKey('ptilo_reaction_show_labels_switch'),
                  label: labels.reaction_settings_show_labels,
                  selected: config.showSlotLabels,
                  leading: Icon(
                    Icons.subtitles_rounded,
                    size: 13,
                    color: config.showSlotLabels
                        ? scheme.primary
                        : scheme.onSurfaceVariant,
                  ),
                  onTap: () => unawaited(
                    savePtiloReactionWheelConfig(
                      settingsStore,
                      config.copyWith(showSlotLabels: !config.showSlotLabels),
                      scopeStore: scopeStore,
                    ),
                  ),
                ),
                PtiloExpressiveToggleChip(
                  key: const ValueKey('ptilo_reaction_auto_bookmark_switch'),
                  label: labels.reaction_settings_auto_bookmark_title,
                  selected: autoBookmark,
                  activeColor: scheme.error,
                  leading: Icon(
                    Icons.favorite_rounded,
                    size: 13,
                    color: autoBookmark
                        ? scheme.error
                        : scheme.onSurfaceVariant,
                  ),
                  onTap: () => unawaited(
                    scopeStore != null
                        ? scopeStore.setAutoBookmarkOnReact(!autoBookmark)
                        : settingsStore.setValue(
                            PtiloReactionStore.autoBookmarkSettingKey,
                            !autoBookmark,
                          ),
                  ),
                ),
                PtiloExpressiveToggleChip(
                  key: const ValueKey('ptilo_reaction_second_ring_switch'),
                  label: labels.reaction_settings_second_ring_title,
                  selected: config.secondRingEnabled,
                  activeColor: scheme.tertiary,
                  leading: Icon(
                    Icons.donut_large_rounded,
                    size: 13,
                    color: config.secondRingEnabled
                        ? scheme.tertiary
                        : scheme.onSurfaceVariant,
                  ),
                  onTap: () => unawaited(
                    savePtiloReactionWheelConfig(
                      settingsStore,
                      config.copyWith(
                        secondRingEnabled: !config.secondRingEnabled,
                      ),
                      scopeStore: scopeStore,
                    ),
                  ),
                ),
                PtiloExpressiveToggleChip(
                  key: const ValueKey('ptilo_reaction_haptics_switch'),
                  label: labels.reaction_settings_haptics,
                  selected: config.hapticsEnabled,
                  leading: Icon(
                    Icons.vibration_rounded,
                    size: 13,
                    color: config.hapticsEnabled
                        ? scheme.primary
                        : scheme.onSurfaceVariant,
                  ),
                  onTap: () => unawaited(
                    savePtiloReactionWheelConfig(
                      settingsStore,
                      config.copyWith(hapticsEnabled: !config.hapticsEnabled),
                      scopeStore: scopeStore,
                    ),
                  ),
                ),
              ],
            ),
            const SizedBox(height: 12),
            buildRingEditor(
              title: labels.reaction_settings_inner_ring,
              slotIds: config.innerSlotIds,
              isOuter: false,
            ),
            if (config.secondRingEnabled) ...[
              const SizedBox(height: 10),
              buildRingEditor(
                title: labels.reaction_settings_outer_ring,
                slotIds: config.outerSlotIds,
                isOuter: true,
              ),
            ],
            if (scopeStore != null) ...[
              const SizedBox(height: 12),
              PtiloReactionCatalogManagerSection(
                reactionStore: scopeStore,
              ),
            ],
          ],
        );

        if (!framed) return content;

        return M3ECard(
          variant: M3ECardVariant.outlined,
          child: Material(
            type: MaterialType.transparency,
            child: Padding(
              padding: const EdgeInsets.all(14),
              child: content,
            ),
          ),
        );
      },
    );
  }
}
