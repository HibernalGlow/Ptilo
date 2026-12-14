import 'package:flutter/material.dart';
import 'package:venire_design_system/venire_design_system.dart';

import 'package:ptilo_flutter/i18n/strings.g.dart';

import 'package:flutter/services.dart';

import 'package:ptilo_flutter/features/settings/ptilo_settings_sections.dart';

/// 同步设置页分区标题。
class PtiloSyncSectionHeading extends StatelessWidget {
  const PtiloSyncSectionHeading({
    super.key,
    required this.icon,
    required this.title,
  });

  final IconData icon;
  final String title;

  @override
  Widget build(BuildContext context) {
    final scheme = Theme.of(context).colorScheme;
    return Padding(
      padding: const EdgeInsets.only(left: 4, bottom: 8),
      child: Row(
        children: [
          VenireAutoGlyphIcon.fromIconData(icon, size: 18, color: scheme.primary),
          const SizedBox(width: 8),
          Expanded(
            child: Text(
              title,
              style: Theme.of(context).textTheme.titleMedium
                  ?.copyWith(color: scheme.primary, fontWeight: FontWeight.w800),
            ),
          ),
        ],
      ),
    );
  }
}

/// 1/4 导出分区（ZIP 打包导出 + 单独导出小组件布局）。
class PtiloSyncExportSection extends StatelessWidget {
  const PtiloSyncExportSection({
    super.key,
    required this.sectionKey,
    required this.busy,
    required this.includeDownloads,
    required this.includeAccount,
    required this.includeWidgets,
    required this.onIncludeDownloadsChanged,
    required this.onIncludeAccountChanged,
    required this.onIncludeWidgetsChanged,
    required this.onExportZip,
    required this.onExportWidgetBoards,
  });

  final GlobalKey sectionKey;
  final bool busy;
  final bool includeDownloads;
  final bool includeAccount;
  final bool includeWidgets;
  final ValueChanged<bool> onIncludeDownloadsChanged;
  final ValueChanged<bool> onIncludeAccountChanged;
  final ValueChanged<bool> onIncludeWidgetsChanged;
  final VoidCallback onExportZip;
  final VoidCallback onExportWidgetBoards;

  @override
  Widget build(BuildContext context) {
    final scheme = Theme.of(context).colorScheme;
    return Column(
      crossAxisAlignment: CrossAxisAlignment.start,
      children: [
        PtiloSyncSectionHeading(
          key: sectionKey,
          icon: Icons.backup_rounded,
          title: t.ptilo.s_export,
        ),
        PtiloSegmentedTile(
          index: 0,
          count: 5,
          padding: const EdgeInsets.symmetric(horizontal: 16, vertical: 4),
          child: VenireSwitchListTile(
            contentPadding: EdgeInsets.zero,
            secondary: const GlyphIcon(AppGlyphs.folder, fill: 1.0),
            title: Text(t.ptilo.include_downloaded_artwork_files),
            subtitle: Text(
              t.ptilo.package_downloaded_illustration_and_manga_files_on_export,
            ),
            value: includeDownloads,
            onChanged: onIncludeDownloadsChanged,
          ),
        ),
        PtiloSegmentedTile(
          index: 1,
          count: 5,
          padding: const EdgeInsets.symmetric(horizontal: 16, vertical: 4),
          child: VenireSwitchListTile(
            contentPadding: EdgeInsets.zero,
            secondary: const GlyphIcon(AppGlyphs.account, fill: 1.0),
            title: Text(t.ptilo.include_the_current_pixiv_account),
            subtitle: Text(
              t
                  .ptilo
                  .write_the_current_account_token_into_the_backup_so_it_can_be_restored_on_another_device_without_sign_in,
            ),
            value: includeAccount,
            onChanged: onIncludeAccountChanged,
          ),
        ),
        PtiloSegmentedTile(
          index: 2,
          count: 5,
          padding: const EdgeInsets.symmetric(horizontal: 16, vertical: 4),
          child: VenireSwitchListTile(
            contentPadding: EdgeInsets.zero,
            secondary: const GlyphIcon(AppGlyphs.dashboard, fill: 1.0),
            title: Text(t.ptilo.include_widget_layout),
            subtitle: Text(
              t
                  .ptilo
                  .include_the_me_discover_data_center_recommended_artists_widget_arrangement_on_sync_and_export,
            ),
            value: includeWidgets,
            onChanged: onIncludeWidgetsChanged,
          ),
        ),
        PtiloSegmentedTile(
          index: 3,
          count: 5,
          onTap: busy ? null : onExportZip,
          child: Row(
            children: [
              const GlyphIcon(AppGlyphs.archive, fill: 1.0),
              const SizedBox(width: 14),
              Expanded(
                child: Column(
                  crossAxisAlignment: CrossAxisAlignment.start,
                  children: [
                    Text(
                      t.ptilo.export_data_zip,
                      style: TextStyle(fontWeight: FontWeight.w600),
                    ),
                    Text(
                      t
                          .ptilo
                          .package_settings_widget_layout_presets_history_and_data_into_a_zip,
                      style: TextStyle(fontSize: 12),
                    ),
                  ],
                ),
              ),
              GlyphIcon(AppGlyphs.chevronForward, color: scheme.onSurfaceVariant),
            ],
          ),
        ),
        PtiloSegmentedTile(
          index: 4,
          count: 5,
          onTap: busy ? null : onExportWidgetBoards,
          child: Row(
            children: [
              const GlyphIcon(AppGlyphs.customize, fill: 1.0),
              const SizedBox(width: 14),
              Expanded(
                child: Column(
                  crossAxisAlignment: CrossAxisAlignment.start,
                  children: [
                    Text(
                      t.ptilo.export_widget_layout_only,
                      style: TextStyle(fontWeight: FontWeight.w600),
                    ),
                    Text(
                      t
                          .ptilo
                          .export_only_the_me_discover_data_center_recommended_artists_arrangement_json,
                      style: TextStyle(fontSize: 12),
                    ),
                  ],
                ),
              ),
              GlyphIcon(AppGlyphs.chevronForward, color: scheme.onSurfaceVariant),
            ],
          ),
        ),
      ],
    );
  }
}

/// 2/4 导入分区（ZIP 恢复 + 本地 JSON 文件导入 + 单独恢复小组件布局）。
class PtiloSyncImportSection extends StatelessWidget {
  const PtiloSyncImportSection({
    super.key,
    required this.sectionKey,
    required this.busy,
    required this.onImportZip,
    required this.onImportJsonFile,
    required this.onImportWidgetBoards,
  });

  final GlobalKey sectionKey;
  final bool busy;
  final VoidCallback onImportZip;
  final VoidCallback onImportJsonFile;
  final VoidCallback onImportWidgetBoards;

  @override
  Widget build(BuildContext context) {
    final scheme = Theme.of(context).colorScheme;
    return Column(
      crossAxisAlignment: CrossAxisAlignment.start,
      children: [
        PtiloSyncSectionHeading(
          key: sectionKey,
          icon: Icons.restore_rounded,
          title: t.ptilo.s_import,
        ),
        PtiloSegmentedTile(
          index: 0,
          count: 3,
          onTap: busy ? null : onImportZip,
          child: Row(
            key: const ValueKey('ptilo_sync_import_zip_tile'),
            children: [
              const GlyphIcon(AppGlyphs.archive),
              const SizedBox(width: 14),
              Expanded(
                child: Column(
                  crossAxisAlignment: CrossAxisAlignment.start,
                  children: [
                    Text(
                      t.ptilo.import_data_zip,
                      style: TextStyle(fontWeight: FontWeight.w600),
                    ),
                    Text(
                      t
                          .ptilo
                          .restore_all_settings_and_data_from_a_zip_backup_exported_by_original_ptilo_or_venire,
                      style: TextStyle(fontSize: 12),
                    ),
                  ],
                ),
              ),
              GlyphIcon(AppGlyphs.chevronForward, color: scheme.onSurfaceVariant),
            ],
          ),
        ),
        PtiloSegmentedTile(
          index: 1,
          count: 3,
          onTap: busy ? null : onImportJsonFile,
          child: Row(
            key: const ValueKey('ptilo_sync_import_json_file_tile'),
            children: [
              const GlyphIcon(AppGlyphs.folder),
              const SizedBox(width: 14),
              Expanded(
                child: Column(
                  crossAxisAlignment: CrossAxisAlignment.start,
                  children: [
                    Text(
                      t.ptilo.import_from_local_json_file,
                      style: TextStyle(fontWeight: FontWeight.w600),
                    ),
                    Text(
                      t
                          .ptilo
                          .read_a_local_ptilo_shaft_settings_json_file_directly_and_write_it_to_the_kotlin_backend,
                      style: TextStyle(fontSize: 12),
                    ),
                  ],
                ),
              ),
              GlyphIcon(AppGlyphs.chevronForward, color: scheme.onSurfaceVariant),
            ],
          ),
        ),
        PtiloSegmentedTile(
          index: 2,
          count: 3,
          onTap: busy ? null : onImportWidgetBoards,
          child: Row(
            key: const ValueKey('ptilo_sync_import_widget_tile'),
            children: [
              const GlyphIcon(AppGlyphs.dashboard, fill: 1.0),
              const SizedBox(width: 14),
              Expanded(
                child: Column(
                  crossAxisAlignment: CrossAxisAlignment.start,
                  children: [
                    Text(
                      t.ptilo.restore_widget_layout_only,
                      style: TextStyle(fontWeight: FontWeight.w600),
                    ),
                    Text(
                      t
                          .ptilo
                          .extract_and_restore_the_arrangement_from_a_standalone_widget_json_or_a_full_ptilo_settings_json,
                      style: TextStyle(fontSize: 12),
                    ),
                  ],
                ),
              ),
              GlyphIcon(AppGlyphs.chevronForward, color: scheme.onSurfaceVariant),
            ],
          ),
        ),
      ],
    );
  }
}

/// 4/4 JSON 剪贴板互导分区（兼容 Ptilo / Shaft JSON）。
class PtiloSyncJsonSection extends StatelessWidget {
  const PtiloSyncJsonSection({
    super.key,
    required this.sectionKey,
    required this.busy,
    required this.controller,
    required this.onChanged,
    required this.onImportJson,
    required this.onExportJson,
    required this.onCopied,
    required this.onImportWidgetsOnly,
  });

  final GlobalKey sectionKey;
  final bool busy;
  final TextEditingController controller;
  final ValueChanged<String> onChanged;
  final VoidCallback onImportJson;
  final VoidCallback onExportJson;
  final VoidCallback onCopied;
  final VoidCallback onImportWidgetsOnly;

  @override
  Widget build(BuildContext context) {
    final scheme = Theme.of(context).colorScheme;
    return Column(
      crossAxisAlignment: CrossAxisAlignment.start,
      children: [
        PtiloSyncSectionHeading(
          key: sectionKey,
          icon: Icons.data_object_rounded,
          title: t.ptilo.json_clipboard_interop_ptilo_shaft_compatible,
        ),
        PtiloSegmentedTile(
          index: 0,
          count: 1,
          child: Column(
            crossAxisAlignment: CrossAxisAlignment.start,
            children: [
              Text(
                t
                    .ptilo
                    .supports_full_two_way_interop_with_original_ptilo_ptilo_settings_v2_and_shaft_json,
                style: Theme.of(context).textTheme.bodySmall
                    ?.copyWith(color: scheme.onSurfaceVariant),
              ),
              const SizedBox(height: 10),
              TextField(
                key: const ValueKey('ptilo_settings_json_input'),
                controller: controller,
                maxLines: 5,
                onChanged: onChanged,
                style: const TextStyle(fontFamily: 'monospace', fontSize: 12),
                decoration: InputDecoration(
                  labelText: 'Ptilo / Shaft Settings JSON',
                  hintText: t
                      .ptilo
                      .click_export_json_to_view_or_paste_a_config_json_and_click_import_restore,
                ),
              ),
              const SizedBox(height: 10),
              Wrap(
                spacing: 8,
                runSpacing: 8,
                children: [
                  FilledButton(
                    key: const ValueKey('ptilo_settings_import_json_btn'),
                    onPressed: busy || controller.text.trim().isEmpty
                        ? null
                        : onImportJson,
                    child: Text(t.ptilo.import_restore),
                  ),
                  FilledButton.tonalIcon(
                    key: const ValueKey('ptilo_settings_paste_json_btn'),
                    onPressed: busy
                        ? null
                        : () async {
                            final data = await Clipboard.getData(
                              Clipboard.kTextPlain,
                            );
                            final text = data?.text?.trim() ?? '';
                            if (text.isEmpty) return;
                            controller.text = text;
                            onChanged(text);
                          },
                    icon: const GlyphIcon(AppGlyphs.paste, size: 16),
                    label: Text(t.ptilo.paste_from_clipboard),
                  ),
                  FilledButton.tonalIcon(
                    key: const ValueKey('ptilo_settings_export_json_btn'),
                    onPressed: busy ? null : onExportJson,
                    icon: const GlyphIcon(AppGlyphs.upload, size: 16),
                    label: Text(t.ptilo.export_json),
                  ),
                  OutlinedButton.icon(
                    onPressed: controller.text.isEmpty
                        ? null
                        : () {
                            Clipboard.setData(
                              ClipboardData(text: controller.text),
                            );
                            onCopied();
                          },
                    icon: const GlyphIcon(AppGlyphs.copy, size: 16),
                    label: Text(t.ptilo.copy),
                  ),
                  OutlinedButton(
                    key: const ValueKey(
                      'ptilo_settings_import_widgets_only_btn',
                    ),
                    onPressed: busy || controller.text.trim().isEmpty
                        ? null
                        : onImportWidgetsOnly,
                    child: Text(t.ptilo.restore_widgets_only),
                  ),
                ],
              ),
            ],
          ),
        ),
      ],
    );
  }
}

/// 同步域名范围筛选芯片组（独立拆出以保证同步设置主文件精简）。
class PtiloSyncDomainChipsWrap extends StatelessWidget {
  const PtiloSyncDomainChipsWrap({
    super.key,
    required this.includeSettings,
    required this.includeSearchPresets,
    required this.includeHistory,
    required this.includeWatchLater,
    required this.includeMutes,
    required this.includeCollections,
    required this.includeTagDictionary,
    this.includeEmojiReactions = true,
    required this.onSettingsChanged,
    required this.onSearchPresetsChanged,
    required this.onHistoryChanged,
    required this.onWatchLaterChanged,
    required this.onMutesChanged,
    required this.onCollectionsChanged,
    required this.onTagDictionaryChanged,
    this.onEmojiReactionsChanged,
  });

  final bool includeSettings;
  final bool includeSearchPresets;
  final bool includeHistory;
  final bool includeWatchLater;
  final bool includeMutes;
  final bool includeCollections;
  final bool includeTagDictionary;
  final bool includeEmojiReactions;
  final ValueChanged<bool> onSettingsChanged;
  final ValueChanged<bool> onSearchPresetsChanged;
  final ValueChanged<bool> onHistoryChanged;
  final ValueChanged<bool> onWatchLaterChanged;
  final ValueChanged<bool> onMutesChanged;
  final ValueChanged<bool> onCollectionsChanged;
  final ValueChanged<bool> onTagDictionaryChanged;
  final ValueChanged<bool>? onEmojiReactionsChanged;

  @override
  Widget build(BuildContext context) {
    final l10n = context.t.ptilo;
    return Wrap(
      spacing: 6,
      children: [
        FilterChip(
          key: const ValueKey('sync_include_settings_switch'),
          label: Text(l10n.settings),
          selected: includeSettings,
          onSelected: onSettingsChanged,
        ),
        FilterChip(
          key: const ValueKey('sync_include_search_presets_switch'),
          label: Text(l10n.preset_gallery_layout_list),
          selected: includeSearchPresets,
          onSelected: onSearchPresetsChanged,
        ),
        FilterChip(
          key: const ValueKey('sync_include_history_switch'),
          label: Text(l10n.browse_stage_footprint),
          selected: includeHistory,
          onSelected: onHistoryChanged,
        ),
        FilterChip(
          key: const ValueKey('sync_include_watch_later_switch'),
          label: Text(l10n.watch_later),
          selected: includeWatchLater,
          onSelected: onWatchLaterChanged,
        ),
        FilterChip(
          key: const ValueKey('sync_include_mutes_switch'),
          label: Text(l10n.bookmarks_mutes_2),
          selected: includeMutes,
          onSelected: onMutesChanged,
        ),
        FilterChip(
          key: const ValueKey('sync_include_collections_switch'),
          label: Text(l10n.tab_library),
          selected: includeCollections,
          onSelected: onCollectionsChanged,
        ),
        FilterChip(
          key: const ValueKey('sync_include_tag_dictionary_switch'),
          label: Text(l10n.tag_dict_sync_include_chip),
          selected: includeTagDictionary,
          onSelected: onTagDictionaryChanged,
        ),
        if (onEmojiReactionsChanged != null)
          FilterChip(
            key: const ValueKey('sync_include_emoji_reactions_switch'),
            label: Text(l10n.reaction_sync_include_chip),
            selected: includeEmojiReactions,
            onSelected: onEmojiReactionsChanged,
          ),
      ],
    );
  }
}
