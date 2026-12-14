import 'dart:async';
import 'dart:convert';

import 'package:flutter/material.dart';
import 'package:ptilo_bridge/ptilo_bridge.dart';
import 'package:venire_design_system/venire_design_system.dart';

import 'package:ptilo_flutter/features/reactions/ptilo_reaction_custom_emoji_sheet.dart';
import 'package:ptilo_flutter/features/reactions/ptilo_reaction_store.dart';
import 'package:ptilo_flutter/features/settings/ptilo_settings_store.dart';
import 'package:ptilo_flutter/i18n/strings.g.dart';

/// Settings panel configuring fixed-angle radial wheel slots, optional second
/// ring, haptics, and `reactions.autoBookmarkOnReact` (default OFF).
class PtiloReactionWheelSettingsSection extends StatelessWidget {
  const PtiloReactionWheelSettingsSection({
    super.key,
    required this.settingsStore,
    this.reactionStore,
  });

  final PtiloSettingsStore settingsStore;
  final PtiloReactionStore? reactionStore;

  VenireReactionWheelConfig _readConfig(PtiloReactionStore? scopeStore) {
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

  Future<void> _saveConfig(
    PtiloReactionStore? scopeStore,
    VenireReactionWheelConfig next,
  ) async {
    if (scopeStore != null) {
      await scopeStore.updateWheelConfig(next);
      return;
    }
    await settingsStore.setValue(
      PtiloReactionStore.wheelConfigSettingKey,
      jsonEncode(next.toJson()),
    );
  }

  Future<void> _pickEmojiForSlot(
    BuildContext context, {
    required PtiloReactionStore? scopeStore,
    required VenireReactionWheelConfig config,
    required bool isOuter,
    required int index,
  }) async {
    final catalog =
        scopeStore?.catalog ?? PtiloReactionEmoji.builtinDefaults;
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
              avatar: PtiloReactionStore.buildEmojiVisual(emoji, size: 16),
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
    await _saveConfig(
      scopeStore,
      isOuter
          ? config.copyWith(outerSlotIds: updated)
          : config.copyWith(innerSlotIds: updated),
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
        final config = _readConfig(scopeStore);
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
                  for (
                    var count = VenireReactionWheelConfig.minSlotsPerRing;
                    count <= VenireReactionWheelConfig.maxSlotsPerRing;
                    count++
                  ) ...[
                    Padding(
                      padding: const EdgeInsets.only(left: 4),
                      child: ChoiceChip(
                        key: ValueKey(
                          'ptilo_wheel_${isOuter ? 'outer' : 'inner'}_count_$count',
                        ),
                        visualDensity: VisualDensity.compact,
                        label: Text('$count'),
                        selected: slotIds.length == count,
                        onSelected: (_) => unawaited(
                          _saveConfig(
                            scopeStore,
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
                          ),
                        ),
                      ),
                    ),
                  ],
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

        return M3ECard(
          key: const ValueKey('ptilo_reaction_wheel_settings_section'),
          variant: M3ECardVariant.outlined,
          child: Material(
            type: MaterialType.transparency,
            child: Padding(
              padding: const EdgeInsets.all(14),
              child: Column(
              crossAxisAlignment: CrossAxisAlignment.stretch,
              children: [
                Row(
                  children: [
                    Icon(
                      Icons.add_reaction_rounded,
                      size: 20,
                      color: scheme.primary,
                    ),
                    const SizedBox(width: 8),
                    Expanded(
                      child: Column(
                        crossAxisAlignment: CrossAxisAlignment.start,
                        children: [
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
                        _saveConfig(
                          scopeStore,
                          VenireReactionWheelConfig.defaults,
                        ),
                      ),
                      icon: const Icon(Icons.restart_alt_rounded, size: 16),
                      label: Text(labels.reaction_settings_reset),
                    ),
                  ],
                ),
                const SizedBox(height: 8),
                SwitchListTile.adaptive(
                  key: const ValueKey('ptilo_reaction_auto_bookmark_switch'),
                  contentPadding: EdgeInsets.zero,
                  value: autoBookmark,
                  title: Text(labels.reaction_settings_auto_bookmark_title),
                  subtitle: Text(labels.reaction_settings_auto_bookmark_desc),
                  onChanged: (value) => unawaited(
                    scopeStore != null
                        ? scopeStore.setAutoBookmarkOnReact(value)
                        : settingsStore.setValue(
                            PtiloReactionStore.autoBookmarkSettingKey,
                            value,
                          ),
                  ),
                ),
                const Divider(height: 16),
                buildRingEditor(
                  title: labels.reaction_settings_inner_ring,
                  slotIds: config.innerSlotIds,
                  isOuter: false,
                ),
                const SizedBox(height: 8),
                SwitchListTile.adaptive(
                  key: const ValueKey('ptilo_reaction_second_ring_switch'),
                  contentPadding: EdgeInsets.zero,
                  value: config.secondRingEnabled,
                  title: Text(labels.reaction_settings_second_ring_title),
                  subtitle: Text(labels.reaction_settings_second_ring_desc),
                  onChanged: (value) => unawaited(
                    _saveConfig(
                      scopeStore,
                      config.copyWith(secondRingEnabled: value),
                    ),
                  ),
                ),
                if (config.secondRingEnabled) ...[
                  const SizedBox(height: 6),
                  buildRingEditor(
                    title: labels.reaction_settings_outer_ring,
                    slotIds: config.outerSlotIds,
                    isOuter: true,
                  ),
                ],
                SwitchListTile.adaptive(
                  key: const ValueKey('ptilo_reaction_haptics_switch'),
                  contentPadding: EdgeInsets.zero,
                  value: config.hapticsEnabled,
                  title: Text(labels.reaction_settings_haptics),
                  onChanged: (value) => unawaited(
                    _saveConfig(
                      scopeStore,
                      config.copyWith(hapticsEnabled: value),
                    ),
                  ),
                ),
                if (scopeStore != null) ...[
                  const Divider(height: 20),
                  PtiloReactionCatalogManagerSection(
                    reactionStore: scopeStore,
                  ),
                ],
              ],
            ),
          ),
        ),
        );
      },
    );
  }
}
