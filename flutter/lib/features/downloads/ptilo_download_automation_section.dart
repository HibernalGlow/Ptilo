import 'package:flutter/material.dart';
import 'package:ptilo_bridge/ptilo_bridge.dart';
import 'package:venire_design_system/venire_design_system.dart';

import 'package:ptilo_flutter/features/downloads/ptilo_download_automation.dart';
import 'package:ptilo_flutter/features/reactions/ptilo_reaction_store.dart';
import 'package:ptilo_flutter/features/settings/ptilo_cards_setting_controls.dart';
import 'package:ptilo_flutter/features/settings/ptilo_settings_l10n.dart';
import 'package:ptilo_flutter/features/settings/ptilo_settings_sections.dart';
import 'package:ptilo_flutter/features/settings/ptilo_settings_store.dart';

/// 根据当前设置生成下载管线演练与状态胶囊文案。
List<String> describePtiloDownloadAutomationSteps(
  BuildContext context,
  PtiloSettingsStore store, {
  List<PtiloReactionEmoji>? catalog,
}) {
  final cfg = PtiloDownloadAutomationConfig.fromSettingsStore(store);
  final effectiveCatalog = catalog ?? PtiloReactionEmoji.builtinDefaults;
  final byId = {for (final e in effectiveCatalog) e.emojiId: e};
  final steps = <String>[];
  if (cfg.autoBookmark) {
    steps.add(ptiloL10n(context, '自动收藏作品', 'Auto Bookmark'));
  }
  if (cfg.autoKeep) {
    steps.add(ptiloL10n(context, '自动加入留存', 'Auto Keep'));
  }
  if (cfg.autoReact && cfg.autoReactEmojiIds.isNotEmpty) {
    final glyphs = [
      for (final id in cfg.autoReactEmojiIds)
        byId[id]?.glyph.isNotEmpty == true ? byId[id]!.glyph : id,
    ].take(4).join(' ');
    steps.add(
      ptiloL10n(context, '自动打 Emoji ($glyphs)', 'Auto React ($glyphs)'),
    );
  }
  if (cfg.autoWatchLater) {
    steps.add(ptiloL10n(context, '自动加入稍后再看', 'Auto Watch Later'));
  }
  return steps;
}

/// 后台下载优化与下载后自动联动（收藏 / 留存 / 自定义 Emoji / 稍后再看）设置区。
class PtiloDownloadAutomationSettingsSection extends StatelessWidget {
  const PtiloDownloadAutomationSettingsSection({
    super.key,
    required this.settingsStore,
    this.showHeader = true,
  });

  final PtiloSettingsStore settingsStore;
  final bool showHeader;

  @override
  Widget build(BuildContext context) {
    final scheme = Theme.of(context).colorScheme;
    final tt = Theme.of(context).textTheme;
    final reactionStore = PtiloReactionScope.maybeOf(context);
    final catalog = reactionStore?.catalog.isNotEmpty == true
        ? reactionStore!.catalog
        : PtiloReactionEmoji.builtinDefaults;
    final useTwitterEmojiFont =
        reactionStore?.wheelConfig.useTwitterEmojiFont ?? true;
    final cfg = PtiloDownloadAutomationConfig.fromSettingsStore(settingsStore);
    final selectedEmojiSet = cfg.autoReactEmojiIds.toSet();

    Future<void> toggleEmoji(String emojiId) async {
      final next = List<String>.from(cfg.autoReactEmojiIds);
      if (next.contains(emojiId)) {
        next.remove(emojiId);
      } else {
        next.add(emojiId);
      }
      await settingsStore.setValue(
        PtiloDownloadAutomationConfig.autoReactEmojiIdsKey,
        PtiloDownloadAutomationConfig.encodeEmojiIds(next),
      );
    }

    Future<void> toggleAutoReact() async {
      final nextEnabled = !cfg.autoReact;
      final updates = <String, Object>{
        PtiloDownloadAutomationConfig.autoReactKey: nextEnabled,
      };
      if (nextEnabled && cfg.autoReactEmojiIds.isEmpty && catalog.isNotEmpty) {
        updates[PtiloDownloadAutomationConfig.autoReactEmojiIdsKey] =
            PtiloDownloadAutomationConfig.encodeEmojiIds([
              catalog.first.emojiId,
            ]);
      }
      await settingsStore.setValues(updates);
    }

    return LayoutBuilder(
      builder: (context, constraints) {
        final isNarrow = constraints.maxWidth < 420;
        final retryGroup = PtiloConnectedPillGroup<int>(
          keyPrefix: 'dl_bg_retries',
          expand: false,
          selectedValue: cfg.effectiveMaxRetries.clamp(0, 3),
          onSelected: (v) => settingsStore.setValue(
            PtiloDownloadAutomationConfig.backgroundMaxRetriesKey,
            v,
          ),
          options: [
            (value: 0, label: ptiloL10n(context, '关闭', 'Off'), icon: null),
            (value: 1, label: ptiloL10n(context, '1次', '1x'), icon: null),
            (value: 2, label: ptiloL10n(context, '2次', '2x'), icon: null),
            (value: 3, label: ptiloL10n(context, '3次', '3x'), icon: null),
          ],
        );
        final triggerGroup = PtiloConnectedPillGroup<String>(
          keyPrefix: 'dl_post_trigger',
          expand: false,
          selectedValue: cfg.trigger.storageValue,
          onSelected: (v) => settingsStore.setValue(
            PtiloDownloadAutomationConfig.triggerKey,
            v,
          ),
          options: [
            (
              value: PtiloDownloadPostActionTrigger.onComplete.storageValue,
              label: ptiloL10n(context, '下载完成后', 'On Complete'),
              icon: null,
            ),
            (
              value: PtiloDownloadPostActionTrigger.onEnqueue.storageValue,
              label: ptiloL10n(context, '加入队列时', 'On Enqueue'),
              icon: null,
            ),
          ],
        );

        return Column(
          key: const ValueKey('download_automation_settings_section'),
          crossAxisAlignment: CrossAxisAlignment.start,
          children: [
            if (showHeader) ...[
              Text(
                ptiloL10n(
                  context,
                  '后台下载调度与自动联动',
                  'Background Queue & Auto-Actions',
                ),
                style: tt.labelLarge?.copyWith(fontWeight: FontWeight.w800),
              ),
              const SizedBox(height: 4),
            ],
            Text(
              ptiloL10n(
                context,
                '按并发槽位后台排队并自动重试，下载时可按需自动收藏、留存、稍后再看或打上自定义 Emoji。',
                'Queues downloads with bounded concurrency & retries, and optionally bookmarks, keeps, or reacts with custom emojis.',
              ),
              style: tt.bodySmall?.copyWith(
                color: scheme.onSurfaceVariant,
                height: 1.35,
              ),
            ),
            const SizedBox(height: 8),
            if (isNarrow) ...[
              Text(
                ptiloL10n(context, '失败自动重试', 'Auto-Retry'),
                style: tt.labelMedium?.copyWith(
                  color: scheme.onSurfaceVariant,
                  fontWeight: FontWeight.w700,
                ),
              ),
              const SizedBox(height: 6),
              retryGroup,
            ] else
              Row(
                children: [
                  Text(
                    ptiloL10n(context, '失败自动重试', 'Auto-Retry'),
                    style: tt.labelMedium?.copyWith(
                      color: scheme.onSurfaceVariant,
                      fontWeight: FontWeight.w700,
                    ),
                  ),
                  const SizedBox(width: 8),
                  Expanded(child: retryGroup),
                ],
              ),
            const SizedBox(height: 8),
            Wrap(
              key: const ValueKey('download_automation_action_chips'),
              spacing: 6,
              runSpacing: 6,
              children: [
                PtiloExpressiveToggleChip(
                  key: const ValueKey('dl_auto_bookmark_chip'),
                  label: ptiloL10n(context, '自动收藏', 'Auto Bookmark'),
                  icon: Icons.favorite_rounded,
                  activeColor: scheme.error,
                  selected: cfg.autoBookmark,
                  onTap: () => settingsStore.setValue(
                    PtiloDownloadAutomationConfig.autoBookmarkKey,
                    !cfg.autoBookmark,
                  ),
                ),
                PtiloExpressiveToggleChip(
                  key: const ValueKey('dl_auto_keep_chip'),
                  label: ptiloL10n(context, '自动留存', 'Auto Keep'),
                  icon: Icons.bookmark_added_rounded,
                  activeColor: scheme.primary,
                  selected: cfg.autoKeep,
                  onTap: () => settingsStore.setValue(
                    PtiloDownloadAutomationConfig.autoKeepKey,
                    !cfg.autoKeep,
                  ),
                ),
                PtiloExpressiveToggleChip(
                  key: const ValueKey('dl_auto_react_chip'),
                  label: ptiloL10n(context, '自动打 Emoji', 'Auto Emoji'),
                  icon: Icons.add_reaction_outlined,
                  activeColor: scheme.tertiary,
                  selected: cfg.autoReact,
                  onTap: toggleAutoReact,
                ),
                PtiloExpressiveToggleChip(
                  key: const ValueKey('dl_auto_watch_later_chip'),
                  label: ptiloL10n(context, '自动稍后再看', 'Watch Later'),
                  icon: Icons.watch_later_outlined,
                  activeColor: scheme.secondary,
                  selected: cfg.autoWatchLater,
                  onTap: () => settingsStore.setValue(
                    PtiloDownloadAutomationConfig.autoWatchLaterKey,
                    !cfg.autoWatchLater,
                  ),
                ),
                PtiloExpressiveToggleChip(
                  key: const ValueKey('dl_auto_include_swr_chip'),
                  label: ptiloL10n(context, '含边看边存', 'Include Auto-Save'),
                  icon: Icons.auto_awesome_rounded,
                  selected: cfg.applyOnSaveWhileReading,
                  onTap: () => settingsStore.setValue(
                    PtiloDownloadAutomationConfig.applyOnSaveWhileReadingKey,
                    !cfg.applyOnSaveWhileReading,
                  ),
                ),
              ],
            ),
            if (cfg.hasAnyPostAction || cfg.autoReact) ...[
              const SizedBox(height: 8),
              if (isNarrow) ...[
                Text(
                  ptiloL10n(context, '触发时机', 'Trigger'),
                  style: tt.labelMedium?.copyWith(
                    color: scheme.onSurfaceVariant,
                    fontWeight: FontWeight.w700,
                  ),
                ),
                const SizedBox(height: 6),
                triggerGroup,
              ] else
                Row(
                  children: [
                    Text(
                      ptiloL10n(context, '触发时机', 'Trigger'),
                      style: tt.labelMedium?.copyWith(
                        color: scheme.onSurfaceVariant,
                        fontWeight: FontWeight.w700,
                      ),
                    ),
                    const SizedBox(width: 8),
                    Expanded(child: triggerGroup),
                  ],
                ),
            ],
            if (cfg.autoReact) ...[
              const SizedBox(height: 8),
              Container(
                key: const ValueKey('dl_auto_react_emoji_picker'),
                width: double.infinity,
                padding: const EdgeInsets.all(10),
                decoration: BoxDecoration(
                  color: scheme.surfaceContainerLow,
                  borderRadius: BorderRadius.circular(14),
                  border: Border.all(
                    color: scheme.outlineVariant.withValues(alpha: 0.45),
                  ),
                ),
                child: Column(
                  crossAxisAlignment: CrossAxisAlignment.start,
                  children: [
                    Row(
                      children: [
                        Expanded(
                          child: Text(
                            ptiloL10n(
                              context,
                              '选择下载后自动打上的 Emoji（可多选，含自定义）',
                              'Select Emojis to Auto-Apply (Multi-Select)',
                            ),
                            style: tt.labelMedium?.copyWith(
                              fontWeight: FontWeight.w700,
                            ),
                          ),
                        ),
                        VenireStageStatusChip(
                          label: ptiloL10n(
                            context,
                            '已选 ${selectedEmojiSet.length}',
                            '${selectedEmojiSet.length} selected',
                          ),
                          emphasized: selectedEmojiSet.isNotEmpty,
                        ),
                      ],
                    ),
                    const SizedBox(height: 8),
                    Wrap(
                      spacing: 6,
                      runSpacing: 6,
                      children: [
                        for (final emoji in catalog)
                          PtiloExpressiveToggleChip(
                            key: ValueKey('dl_auto_emoji_${emoji.emojiId}'),
                            selected: selectedEmojiSet.contains(emoji.emojiId),
                            activeColor: scheme.tertiary,
                            leading: PtiloReactionStore.buildEmojiVisual(
                              emoji,
                              size: 14,
                              useTwitterEmojiFont: useTwitterEmojiFont,
                            ),
                            label: emoji.label,
                            onTap: () => toggleEmoji(emoji.emojiId),
                          ),
                      ],
                    ),
                    if (selectedEmojiSet.isEmpty) ...[
                      const SizedBox(height: 6),
                      Text(
                        ptiloL10n(
                          context,
                          '请至少选择一个 Emoji；打上 Emoji 也会自动加入留存库。',
                          'Pick at least one emoji; reacting also keeps the work automatically.',
                        ),
                        style: tt.bodySmall?.copyWith(color: scheme.error),
                      ),
                    ],
                  ],
                ),
              ),
            ],
          ],
        );
      },
    );
  }
}
