import 'dart:async';

import 'package:flutter/material.dart';
import 'package:ptilo_flutter/features/downloads/ptilo_download_path_planner_card.dart';
import 'package:ptilo_flutter/features/downloads/ptilo_download_storage_panel.dart';
import 'package:ptilo_flutter/features/downloads/ptilo_save_while_reading.dart';
import 'package:ptilo_flutter/features/settings/ptilo_cards_setting_controls.dart';
import 'package:ptilo_flutter/features/settings/ptilo_settings_l10n.dart';
import 'package:ptilo_flutter/features/settings/ptilo_settings_store.dart';
import 'package:ptilo_flutter/workspace/ptilo_workspace_controller.dart';

/// 打开「可见下载域、多目录与相册管理」底抽工作台。
Future<void> showPtiloDownloadStorageWorkbench(
  BuildContext context, {
  required PtiloWorkspaceController controller,
  required PtiloSettingsStore settingsStore,
}) async {
  final scheme = Theme.of(context).colorScheme;
  final tt = Theme.of(context).textTheme;
  await showModalBottomSheet<void>(
    context: context,
    isScrollControlled: true,
    useSafeArea: true,
    showDragHandle: true,
    backgroundColor: scheme.surface,
    builder: (sheetCtx) => DraggableScrollableSheet(
      expand: false,
      initialChildSize: 0.88,
      minChildSize: 0.55,
      maxChildSize: 0.96,
      builder: (ctx, scrollCtrl) => Column(
        children: [
          Padding(
            padding: const EdgeInsets.fromLTRB(18, 0, 10, 8),
            child: Row(
              children: [
                Expanded(
                  child: Text(
                    ptiloL10n(
                      ctx,
                      '可见下载域、多目录与相册管理',
                      'Visible Storage, Roots & Gallery',
                    ),
                    style: tt.titleMedium?.copyWith(
                      fontWeight: FontWeight.w800,
                    ),
                  ),
                ),
                IconButton(
                  tooltip: ptiloL10n(ctx, '关闭', 'Close'),
                  onPressed: () => Navigator.of(sheetCtx).pop(),
                  icon: const Icon(Icons.close_rounded),
                ),
              ],
            ),
          ),
          Expanded(
            child: ListView(
              controller: scrollCtrl,
              padding: const EdgeInsets.fromLTRB(12, 0, 12, 24),
              children: [
                PtiloDownloadStoragePanel(
                  coreClient: controller.client,
                  settingsStore: settingsStore,
                ),
              ],
            ),
          ),
        ],
      ),
    ),
  );
}

/// 打开「下载路径与命名规划器」底抽工作台。
Future<void> showPtiloDownloadPathPlannerWorkbench(
  BuildContext context, {
  required PtiloWorkspaceController controller,
  required PtiloSettingsStore settingsStore,
}) async {
  final scheme = Theme.of(context).colorScheme;
  final tt = Theme.of(context).textTheme;
  await showModalBottomSheet<void>(
    context: context,
    isScrollControlled: true,
    useSafeArea: true,
    showDragHandle: true,
    backgroundColor: scheme.surface,
    builder: (sheetCtx) => DraggableScrollableSheet(
      expand: false,
      initialChildSize: 0.88,
      minChildSize: 0.55,
      maxChildSize: 0.96,
      builder: (ctx, scrollCtrl) => Column(
        children: [
          Padding(
            padding: const EdgeInsets.fromLTRB(18, 0, 10, 8),
            child: Row(
              children: [
                Expanded(
                  child: Text(
                    ptiloL10n(ctx, '下载路径与命名规划器', 'Download Path Planner'),
                    style: tt.titleMedium?.copyWith(
                      fontWeight: FontWeight.w800,
                    ),
                  ),
                ),
                IconButton(
                  tooltip: ptiloL10n(ctx, '关闭', 'Close'),
                  onPressed: () => Navigator.of(sheetCtx).pop(),
                  icon: const Icon(Icons.close_rounded),
                ),
              ],
            ),
          ),
          Expanded(
            child: ListView(
              controller: scrollCtrl,
              padding: const EdgeInsets.fromLTRB(12, 0, 12, 24),
              children: [
                PtiloDownloadPathPlannerCard(
                  template: settingsStore.stringValue(
                    'download.pathTemplate',
                    controller.downloadPathTemplate,
                  ),
                  previousTemplate: controller.previousPathTemplate,
                  settingsStore: settingsStore,
                  onApply: (tpl) {
                    controller.updateDownloadPathTemplate(tpl);
                    unawaited(
                      settingsStore.setValue('download.pathTemplate', tpl),
                    );
                  },
                  onRollback: () {
                    controller.rollbackDownloadPathTemplate();
                    unawaited(
                      settingsStore.setValue(
                        'download.pathTemplate',
                        controller.downloadPathTemplate,
                      ),
                    );
                  },
                ),
              ],
            ),
          ),
        ],
      ),
    ),
  );
}

/// 打开「边看边存全部站点选择」底抽工作台（带搜索筛选，避免在设置页底部铺满 20+ 站点按钮）。
Future<void> showPtiloSaveWhileReadingSitesSheet(
  BuildContext context, {
  required List<PtiloSaveWhileReadingSiteDef> allSites,
  required PtiloSettingsStore settingsStore,
  required Future<void> Function(String sourceId, bool enabled) onToggle,
}) async {
  final scheme = Theme.of(context).colorScheme;
  final tt = Theme.of(context).textTheme;
  var query = '';
  await showModalBottomSheet<void>(
    context: context,
    isScrollControlled: true,
    useSafeArea: true,
    showDragHandle: true,
    backgroundColor: scheme.surface,
    builder: (sheetCtx) => StatefulBuilder(
      builder: (ctx, setSheetState) {
        final q = query.trim().toLowerCase();
        final filtered = q.isEmpty
            ? allSites
            : allSites
                  .where(
                    (s) =>
                        s.id.toLowerCase().contains(q) ||
                        s.labelZh.toLowerCase().contains(q) ||
                        s.labelEn.toLowerCase().contains(q),
                  )
                  .toList(growable: false);
        final enabledCount = allSites
            .where((s) => isPtiloSaveWhileReadingEnabled(settingsStore, s.id))
            .length;

        return DraggableScrollableSheet(
          expand: false,
          initialChildSize: 0.78,
          minChildSize: 0.45,
          maxChildSize: 0.94,
          builder: (ctx, scrollCtrl) => Column(
            crossAxisAlignment: CrossAxisAlignment.stretch,
            children: [
              Padding(
                padding: const EdgeInsets.fromLTRB(18, 0, 10, 8),
                child: Row(
                  children: [
                    Expanded(
                      child: Column(
                        crossAxisAlignment: CrossAxisAlignment.start,
                        children: [
                          Text(
                            ptiloL10n(
                              ctx,
                              '边看边存站点 ($enabledCount/${allSites.length})',
                              'Save-While-Reading Sites ($enabledCount/${allSites.length})',
                            ),
                            style: tt.titleMedium?.copyWith(
                              fontWeight: FontWeight.w800,
                            ),
                          ),
                          const SizedBox(height: 2),
                          Text(
                            ptiloL10n(
                              ctx,
                              '已下载作品优先直读本地；未下载直接阅读并后台入队自动续传',
                              'Reads local files first; uncached works open immediately and queue in background',
                            ),
                            style: tt.bodySmall?.copyWith(
                              color: scheme.onSurfaceVariant,
                            ),
                          ),
                        ],
                      ),
                    ),
                    IconButton(
                      tooltip: ptiloL10n(ctx, '关闭', 'Close'),
                      onPressed: () => Navigator.of(sheetCtx).pop(),
                      icon: const Icon(Icons.close_rounded),
                    ),
                  ],
                ),
              ),
              Padding(
                padding: const EdgeInsets.fromLTRB(16, 0, 16, 10),
                child: TextField(
                  onChanged: (v) => setSheetState(() => query = v),
                  decoration: InputDecoration(
                    isDense: true,
                    filled: true,
                    fillColor: scheme.surfaceContainerHigh,
                    prefixIcon: const Icon(Icons.search_rounded, size: 18),
                    hintText: ptiloL10n(ctx, '筛选站点名称…', 'Filter sites…'),
                    border: OutlineInputBorder(
                      borderRadius: BorderRadius.circular(999),
                      borderSide: BorderSide.none,
                    ),
                  ),
                ),
              ),
              Expanded(
                child: ListView(
                  controller: scrollCtrl,
                  padding: const EdgeInsets.fromLTRB(16, 0, 16, 24),
                  children: [
                    Wrap(
                      key: const ValueKey('download_save_while_reading_sites'),
                      spacing: 8,
                      runSpacing: 8,
                      children: [
                        for (final site in filtered)
                          PtiloExpressiveToggleChip(
                            key: ValueKey('dl_save_while_reading_${site.id}'),
                            label: ptiloL10n(ctx, site.labelZh, site.labelEn),
                            selected: isPtiloSaveWhileReadingEnabled(
                              settingsStore,
                              site.id,
                            ),
                            onTap: () {
                              final next = !isPtiloSaveWhileReadingEnabled(
                                settingsStore,
                                site.id,
                              );
                              unawaited(onToggle(site.id, next));
                              setSheetState(() {});
                            },
                          ),
                      ],
                    ),
                  ],
                ),
              ),
            ],
          ),
        );
      },
    ),
  );
}
