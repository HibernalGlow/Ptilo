import 'package:flutter/material.dart' hide WidgetSpan;
import 'package:ptilo_flutter/i18n/strings.g.dart';
import 'package:ptilo_flutter/shell/ptilo_workspace_switcher.dart';
import 'package:ptilo_bridge/ptilo_bridge.dart';
import 'package:venire_design_system/venire_design_system.dart';
import 'package:venire_shell_ui/venire_shell_ui.dart';

import 'package:ptilo_flutter/core/ptilo_vector_icons.dart';
import 'package:ptilo_flutter/features/detail/ptilo_action_controls.dart';
import 'package:ptilo_flutter/features/downloads/ptilo_download_batch_actions.dart';
import 'package:ptilo_flutter/features/downloads/ptilo_download_center_tools.dart';
import 'package:ptilo_flutter/features/downloads/ptilo_download_thumbnail.dart';
import 'package:ptilo_flutter/features/me/ptilo_me_widgets.dart';
import 'package:ptilo_flutter/features/reader/ptilo_novel_reader_view.dart';
import 'package:ptilo_flutter/features/settings/ptilo_settings_store.dart';
import 'package:ptilo_flutter/shell/ptilo_top_bar.dart';
import 'package:ptilo_flutter/shell/ptilo_top_bar_config.dart';
import 'package:ptilo_flutter/shell/ptilo_top_bar_customizer.dart';
import 'package:ptilo_flutter/workspace/ptilo_workspace_controller.dart';

/// 1:1 对齐原版 `PtiloDownloadsPage.kt`（`18_downloads.png`）：
/// 顶部三联汇总卡 + Rust `download.summarize_queue` 过滤统计 + 任务卡片/画廊视图 + 模板迁移。
class PtiloDownloadsView extends StatefulWidget {
  const PtiloDownloadsView({
    super.key,
    required this.controller,
    this.settingsStore,
    this.showBackButton = false,
    this.onBack,
    this.onSync,
    this.onOpenSettings,
    this.onOpenSearch,
    this.onSubmitSearch,
    this.onOpenQuickReview,
    this.topBarBubble,
  });

  final PtiloWorkspaceController controller;
  final PtiloSettingsStore? settingsStore;
  final bool showBackButton;
  final VoidCallback? onBack;
  final VoidCallback? onSync;
  final VoidCallback? onOpenSettings;
  final VoidCallback? onOpenSearch;
  final ValueChanged<String>? onSubmitSearch;
  final VoidCallback? onOpenQuickReview;
  final Widget? topBarBubble;

  @override
  State<PtiloDownloadsView> createState() => _PtiloDownloadsViewState();
}

class _PtiloDownloadsViewState extends State<PtiloDownloadsView> {
  late final TextEditingController _templateController;
  final Set<String> _selectedTaskIds = <String>{};
  int _filterIndex = 0;
  int _viewMode = 0;
  PtiloDownloadStatusGroup _statusGroup = PtiloDownloadStatusGroup.all;
  PtiloDownloadGrouping _grouping = PtiloDownloadGrouping.none;
  bool _showTemplateEditor = false;
  ({int running, int completed, int failed, Set<String> filteredIds})?
  _rustSummary;
  int _lastQueueSig = -1;

  @override
  void initState() {
    super.initState();
    _templateController = TextEditingController(
      text: widget.controller.downloadPathTemplate,
    );
    widget.controller.refreshDownloadTasks();
  }

  @override
  void dispose() {
    _templateController.dispose();
    super.dispose();
  }

  Future<void> _syncQueueFromRust() async {
    final tasks = widget.controller.downloadTasks;
    final stateFilter = switch (_filterIndex) {
      1 => 'running',
      2 => 'completed',
      3 => 'failed',
      _ => 'all',
    };
    final sig = Object.hash(
      stateFilter,
      Object.hashAll([for (final t in tasks) Object.hash(t.taskId, t.status)]),
    );
    if (sig == _lastQueueSig) return;
    _lastQueueSig = sig;
    try {
      final res = await widget.controller.client.summarizeDownloadQueueRust(
        stateFilter: stateFilter,
        tasks: [
          for (final t in tasks)
            {
              'taskId': t.taskId,
              'workId': t.workId,
              'title': t.title,
              'status': t.status,
              'totalBytes': t.totalBytes,
              'outputPath': t.outputPath,
            },
        ],
      );
      final ids = (res['filteredTaskIds'] as List<Object?>? ?? const [])
          .whereType<String>()
          .toSet();
      if (!mounted) return;
      setState(() {
        _rustSummary = (
          running: (res['running'] as num?)?.toInt() ?? 0,
          completed: (res['completed'] as num?)?.toInt() ?? 0,
          failed: (res['failed'] as num?)?.toInt() ?? 0,
          filteredIds: ids,
        );
      });
    } catch (_) {
      // Loopback fallback handled synchronously in build().
    }
  }

  @override
  Widget build(BuildContext context) {
    final store = widget.settingsStore;
    final listenable = store == null
        ? widget.controller
        : Listenable.merge([widget.controller, store]);
    return ListenableBuilder(
      listenable: listenable,
      builder: (context, _) => _buildContent(context),
    );
  }

  Widget _buildContent(BuildContext context) {
    _syncQueueFromRust();
    final c = widget.controller;
    final scheme = Theme.of(context).colorScheme;
    final textTheme = Theme.of(context).textTheme;
    final width = VenireViewportScope.widthOf(context);
    final isPhone = width < 600;
    final padH = isPhone ? 12.0 : 24.0;

    final tasks = c.downloadTasks;
    final runningCount =
        _rustSummary?.running ??
        tasks
            .where(
              (t) =>
                  t.status == 'downloading' ||
                  t.status == 'queued' ||
                  t.status == 'running' ||
                  t.status == 'paused',
            )
            .length;
    final completedCount =
        _rustSummary?.completed ??
        tasks.where((t) => t.status == 'completed').length;
    final failedCount =
        _rustSummary?.failed ??
        tasks
            .where((t) => t.status == 'failed' || t.status == 'cancelled')
            .length;

    final baseTasks = _rustSummary != null
        ? [
            for (final t in tasks)
              if (_rustSummary!.filteredIds.contains(t.taskId)) t,
          ]
        : switch (_filterIndex) {
            1 =>
              tasks
                  .where(
                    (t) =>
                        t.status == 'downloading' ||
                        t.status == 'queued' ||
                        t.status == 'running' ||
                        t.status == 'paused',
                  )
                  .toList(),
            2 => tasks.where((t) => t.status == 'completed').toList(),
            3 =>
              tasks
                  .where((t) => t.status == 'failed' || t.status == 'cancelled')
                  .toList(),
            _ => tasks,
          };
    final filteredTasks = ptiloSortByGroup(
      ptiloFilterDownloads(baseTasks, _statusGroup),
      _grouping,
    );
    final centerLabels = ptiloDownloadCenterLabels();

    void openMergeSheet() {
      final selectedTasks = _selectedTaskIds.isEmpty
          ? tasks
          : tasks
                .where((t) => _selectedTaskIds.contains(t.taskId))
                .toList(growable: false);
      final items = [
        for (final task in selectedTasks)
          PtiloNovelMergeItem(
            id: '${task.workId}',
            title: task.title,
            authorName: t.ptilo.unknown_author,
            content: task.outputPath,
          ),
      ];
      showPtiloNovelMergeStudioSheet(context, items: items, client: c.client);
    }

    final store = widget.settingsStore;
    final hasBrandHost =
        widget.onSync != null ||
        widget.onOpenSettings != null ||
        widget.topBarBubble != null;
    final headerConfig = store != null
        ? loadPtiloTopBarCustomization(store)
              .resolveForPage(PtiloTopBarPageIds.downloads)
        : null;
    final topBarSpecs = buildPtiloDefaultTopBarSpecs(
      onSync: widget.onSync,
      onOpenSettings: widget.onOpenSettings,
      onOpenSearch: widget.onOpenSearch,
      onOpenQuickReview: widget.onOpenQuickReview,
      onRefresh: c.refreshDownloadTasks,
    );
    final downloadActionSpecs = <PtiloHeaderActionSpec>[
      PtiloHeaderActionSpec(
        id: 'refresh',
        label: t.ptilo.refresh,
        icon: const Icon(Icons.refresh_rounded, size: 18),
        onPressed: c.refreshDownloadTasks,
      ),
      if (failedCount > 0)
        PtiloHeaderActionSpec(
          id: 'retryAll',
          label: '全部重试',
          buttonLabel: isPhone ? null : const Text('全部重试'),
          icon: const Icon(Icons.restart_alt_rounded, size: 16),
          onPressed: c.retryAllFailedDownloads,
        ),
      if (completedCount > 0)
        PtiloHeaderActionSpec(
          id: 'clearCompleted',
          label: '清理已完成',
          buttonLabel: isPhone ? null : const Text('清理已完成'),
          icon: const Icon(Icons.cleaning_services_outlined, size: 16),
          defaultPlacement: PtiloHeaderItemPlacement.overflow,
          onPressed: c.clearCompletedDownloads,
        ),
      PtiloHeaderActionSpec(
        id: 'openFolder',
        key: const ValueKey('downloads_open_folder_btn'),
        label: '打开下载目录',
        buttonLabel: Text(isPhone ? '目录' : '打开下载目录'),
        icon: const Icon(Icons.folder_rounded, size: 16),
        onPressed: () => c.openDownloadDirectory(),
      ),
      PtiloHeaderActionSpec(
        id: 'novelMerge',
        key: const ValueKey('downloads_batch_novel_merge_btn'),
        label: '小说合并导出',
        icon: const Icon(Icons.auto_stories_rounded, size: 16),
        defaultPlacement: PtiloHeaderItemPlacement.overflow,
        onPressed: openMergeSheet,
      ),
      PtiloHeaderActionSpec(
        id: 'template',
        label: t.ptilo.downloadpathplanner_path_template,
        icon: const Icon(Icons.tune_rounded, size: 18),
        selected: _showTemplateEditor,
        defaultPlacement: PtiloHeaderItemPlacement.overflow,
        onPressed: () =>
            setState(() => _showTemplateEditor = !_showTemplateEditor),
      ),
    ];
    final openDownloadsCustomizer = store == null
        ? null
        : () => showPtiloTopBarCustomizer(
            context,
            settingsStore: store,
            pageId: PtiloTopBarPageIds.downloads,
            pageTitle: PtiloTopBarPageIds.labelOf(PtiloTopBarPageIds.downloads),
            topBarSpecs: topBarSpecs,
            pageActionSpecs: downloadActionSpecs,
            showBrandBarPreview: isPhone && hasBrandHost,
            supportsMergeRows: false,
            brandTitle: PtiloTopBarPageIds.labelOf(
              PtiloTopBarPageIds.downloads,
            ),
            sectionHeaderTitle: PtiloTopBarPageIds.labelOf(
              PtiloTopBarPageIds.downloads,
            ),
          );
    final headerRow = Row(
      children: [
        if (widget.showBackButton && widget.onBack != null) ...[
          IconButton.filledTonal(
            onPressed: widget.onBack,
            icon: const Icon(Icons.arrow_back_rounded, size: 18),
            tooltip: t.ptilo.back,
          ),
          const SizedBox(width: 8),
        ],
        M3EShapeContainer(
          kind: M3EShapeKind.softBurst,
          width: 14,
          height: 14,
          color: scheme.primary,
          child: const SizedBox.shrink(),
        ),
        const SizedBox(width: 8),
        Expanded(
          child: Column(
            crossAxisAlignment: CrossAxisAlignment.start,
            children: [
              Row(
                children: [
                  Flexible(
                    child: PtiloWorkspaceTitleAnchor(
                      child: Text(
                        '下载中心',
                        maxLines: 1,
                        overflow: TextOverflow.ellipsis,
                        style: textTheme.headlineSmall?.copyWith(
                          fontWeight: FontWeight.w800,
                        ),
                      ),
                    ),
                  ),
                  const SizedBox(width: 8),
                  Container(
                    padding: const EdgeInsets.symmetric(
                      horizontal: 8,
                      vertical: 2,
                    ),
                    decoration: BoxDecoration(
                      color: scheme.secondaryContainer,
                      borderRadius: BorderRadius.circular(999),
                    ),
                    child: Text(
                      '${filteredTasks.length}/${tasks.length}',
                      style: textTheme.labelSmall?.copyWith(
                        color: scheme.onSecondaryContainer,
                        fontWeight: FontWeight.w700,
                      ),
                    ),
                  ),
                ],
              ),
              Text(
                t.ptilo.download_center_reversible_template_migration,
                maxLines: 1,
                overflow: TextOverflow.ellipsis,
                style: textTheme.labelSmall?.copyWith(
                  color: scheme.onSurfaceVariant,
                ),
              ),
            ],
          ),
        ),
        if (!isPhone) ...[
          const SizedBox(width: 8),
          ConnectedButtonGroup.singleSelect<int>(
            size: ConnectedButtonSize.s,
            selected: _viewMode,
            onChanged: (idx) => setState(() => _viewMode = idx),
            options: const [
              ConnectedButtonOption<int>(value: 0, label: Text('任务卡片')),
              ConnectedButtonOption<int>(value: 1, label: Text('作品画廊')),
            ],
          ),
        ],
        const SizedBox(width: 8),
        if (headerConfig != null)
          PtiloCustomizableActionGroup(
            specs: downloadActionSpecs,
            rules: headerConfig.pageActions,
            onOpenCustomize: openDownloadsCustomizer,
            size: isPhone ? ConnectedButtonSize.xs : ConnectedButtonSize.s,
            height: isPhone ? 36 : kPtiloConnectedTabHeight,
            autoOverflow: headerConfig.pageActions.isEmpty,
          )
        else ...[
          IconButton.filledTonal(
            onPressed: c.refreshDownloadTasks,
            icon: const Icon(Icons.refresh_rounded, size: 18),
            tooltip: t.ptilo.refresh,
          ),
          const SizedBox(width: 6),
          if (failedCount > 0 && !isPhone) ...[
            FilledButton.tonalIcon(
              onPressed: c.retryAllFailedDownloads,
              style: FilledButton.styleFrom(
                backgroundColor: scheme.errorContainer,
                foregroundColor: scheme.onErrorContainer,
                shape: const StadiumBorder(),
              ),
              icon: const Icon(Icons.restart_alt_rounded, size: 16),
              label: const Text('全部重试'),
            ),
            const SizedBox(width: 6),
          ],
          FilledButton.tonalIcon(
            key: const ValueKey('downloads_open_folder_btn'),
            onPressed: () => c.openDownloadDirectory(),
            style: FilledButton.styleFrom(shape: const StadiumBorder()),
            icon: const Icon(Icons.folder_rounded, size: 16),
            label: Text(isPhone ? '目录' : '打开下载目录'),
          ),
        ],
      ],
    );

    return Align(
      alignment: Alignment.topCenter,
      child: ConstrainedBox(
        constraints: const BoxConstraints(maxWidth: 1080),
        child: ListView(
          key: const ValueKey('ptilo_downloads_page'),
          restorationId: 'downloads_scroll',
          padding: EdgeInsets.fromLTRB(
            padH,
            isPhone ? 10 : 16,
            padH,
            isPhone ? 110 : 40,
          ),
          children: [
            if (isPhone && hasBrandHost && headerConfig != null) ...[
              PtiloMobileBrandTopBar(
                config: headerConfig,
                actionSpecs: topBarSpecs,
                workspaceBubble: widget.topBarBubble,
                onOpenSearch: widget.onOpenSearch,
                onSubmitSearch: widget.onSubmitSearch,
                onOpenCustomize: openDownloadsCustomizer,
                leading: Row(
                  mainAxisSize: MainAxisSize.min,
                  children: [
                    const PtiloBrandLogo(size: 30),
                    const SizedBox(width: 8),
                    Flexible(
                      child: Text(
                        PtiloTopBarPageIds.labelOf(
                          PtiloTopBarPageIds.downloads,
                        ),
                        maxLines: 1,
                        overflow: TextOverflow.ellipsis,
                        style: textTheme.titleMedium?.copyWith(
                          fontWeight: FontWeight.w800,
                        ),
                      ),
                    ),
                  ],
                ),
              ),
              const SizedBox(height: 8),
            ],
            if (openDownloadsCustomizer != null)
              GestureDetector(
                behavior: HitTestBehavior.translucent,
                onLongPress: openDownloadsCustomizer,
                onSecondaryTap: openDownloadsCustomizer,
                child: headerRow,
              )
            else
              headerRow,
            const SizedBox(height: 12),
            Row(
              children: [
                Expanded(
                  child: PtiloDownloadMetricCard(
                    label: '进行中',
                    value: runningCount,
                    bg: scheme.primaryContainer,
                    fg: scheme.onPrimaryContainer,
                    selected: _filterIndex == 1,
                    onTap: () => setState(() {
                      _filterIndex = _filterIndex == 1 ? 0 : 1;
                      _lastQueueSig = -1;
                    }),
                  ),
                ),
                const SizedBox(width: 10),
                Expanded(
                  child: PtiloDownloadMetricCard(
                    label: '已完成',
                    value: completedCount,
                    bg: scheme.secondaryContainer,
                    fg: scheme.onSecondaryContainer,
                    selected: _filterIndex == 2,
                    onTap: () => setState(() {
                      _filterIndex = _filterIndex == 2 ? 0 : 2;
                      _lastQueueSig = -1;
                    }),
                  ),
                ),
                const SizedBox(width: 10),
                Expanded(
                  child: PtiloDownloadMetricCard(
                    label: isPhone ? t.ptilo.failed : '失败 / 取消',
                    value: failedCount,
                    bg: scheme.errorContainer,
                    fg: scheme.onErrorContainer,
                    selected: _filterIndex == 3,
                    onTap: () => setState(() {
                      _filterIndex = _filterIndex == 3 ? 0 : 3;
                      _lastQueueSig = -1;
                    }),
                  ),
                ),
              ],
            ),
            const SizedBox(height: 10),
            Row(
              children: [
                Expanded(
                  child: SingleChildScrollView(
                    scrollDirection: Axis.horizontal,
                    child: ConnectedButtonGroup.singleSelect<int>(
                      size: ConnectedButtonSize.s,
                      selected: _filterIndex,
                      onChanged: (idx) => setState(() {
                        _filterIndex = idx;
                        _lastQueueSig = -1;
                      }),
                      options: [
                        ConnectedButtonOption<int>(
                          value: 0,
                          label: Text('${t.ptilo.all} (${tasks.length})'),
                        ),
                        ConnectedButtonOption<int>(
                          value: 1,
                          label: Text('进行中 ($runningCount)'),
                        ),
                        ConnectedButtonOption<int>(
                          value: 2,
                          label: Text('已完成 ($completedCount)'),
                        ),
                        ConnectedButtonOption<int>(
                          value: 3,
                          label: Text('${t.ptilo.failed} ($failedCount)'),
                        ),
                      ],
                    ),
                  ),
                ),
                IconButton(
                  tooltip: t.ptilo.downloadpathplanner_path_template,
                  onPressed: () => setState(
                    () => _showTemplateEditor = !_showTemplateEditor,
                  ),
                  icon: const Icon(Icons.tune_rounded, size: 18),
                ),
              ],
            ),
            const SizedBox(height: 10),
            PtiloDownloadCenterToolbar(
              controller: c,
              labels: centerLabels,
              filter: _statusGroup,
              onFilterChanged: (g) => setState(() => _statusGroup = g),
              grouping: _grouping,
              onGroupingChanged: (g) => setState(() => _grouping = g),
            ),
            if (_showTemplateEditor) ...[
              const SizedBox(height: 8),
              Card(
                child: Padding(
                  padding: const EdgeInsets.all(12),
                  child: Row(
                    children: [
                      Expanded(
                        child: TextField(
                          controller: _templateController,
                          decoration: InputDecoration(
                            isDense: true,
                            labelText:
                                t.ptilo.downloadpathplanner_path_template,
                            border: const OutlineInputBorder(),
                          ),
                        ),
                      ),
                      const SizedBox(width: 8),
                      FilledButton.tonal(
                        onPressed: () => c.updateDownloadPathTemplate(
                          _templateController.text,
                        ),
                        child: Text(t.ptilo.apply_template),
                      ),
                      if (c.previousPathTemplate != null) ...[
                        const SizedBox(width: 6),
                        OutlinedButton(
                          onPressed: () {
                            c.rollbackDownloadPathTemplate();
                            _templateController.text = c.downloadPathTemplate;
                          },
                          child: Text(t.ptilo.rollback),
                        ),
                      ],
                    ],
                  ),
                ),
              ),
            ],
            const SizedBox(height: 12),
            if (filteredTasks.isEmpty)
              Card(
                child: Padding(
                  padding: const EdgeInsets.all(24),
                  child: Center(
                    child: Text(
                      t
                          .ptilo
                          .no_download_tasks_yet_tap_download_original_on_an_artwork_card_or_detail_page,
                    ),
                  ),
                ),
              )
            else if (_viewMode == 1)
              GridView.builder(
                shrinkWrap: true,
                physics: const NeverScrollableScrollPhysics(),
                itemCount: filteredTasks.length,
                gridDelegate: SliverGridDelegateWithFixedCrossAxisCount(
                  crossAxisCount: isPhone ? 2 : 4,
                  crossAxisSpacing: 12,
                  mainAxisSpacing: 12,
                  childAspectRatio: 0.78,
                ),
                itemBuilder: (context, idx) {
                  final task = filteredTasks[idx];
                  return Material(
                    color: scheme.surfaceContainerLow,
                    clipBehavior: Clip.antiAlias,
                    shape: RoundedRectangleBorder(
                      borderRadius: BorderRadius.circular(18),
                    ),
                    child: InkWell(
                      onTap: () => c.openDownloadDirectory(
                        specificPath: task.outputPath,
                      ),
                      onLongPress: () => showPtiloDownloadTaskMenu(
                        context,
                        controller: c,
                        task: task,
                        labels: centerLabels,
                      ),
                      child: Stack(
                        fit: StackFit.expand,
                        children: [
                          PtiloDownloadThumbnail(
                            task: task,
                            client: c.client,
                            cacheWidth: 360,
                            placeholder: Center(
                              child: Icon(
                                task.status == 'failed'
                                    ? Icons.error_outline_rounded
                                    : Icons.download_rounded,
                                size: 32,
                                color: scheme.onSurfaceVariant,
                              ),
                            ),
                          ),
                          Positioned(
                            left: 0,
                            right: 0,
                            bottom: 0,
                            child: Container(
                              padding: const EdgeInsets.fromLTRB(10, 20, 10, 8),
                              decoration: BoxDecoration(
                                gradient: LinearGradient(
                                  begin: Alignment.topCenter,
                                  end: Alignment.bottomCenter,
                                  colors: [
                                    Colors.transparent,
                                    Colors.black.withValues(alpha: 0.76),
                                  ],
                                ),
                              ),
                              child: Text(
                                task.title.isNotEmpty
                                    ? task.title
                                    : '#${task.workId}',
                                maxLines: 1,
                                overflow: TextOverflow.ellipsis,
                                style: const TextStyle(
                                  color: Colors.white,
                                  fontSize: 12,
                                  fontWeight: FontWeight.w700,
                                ),
                              ),
                            ),
                          ),
                        ],
                      ),
                    ),
                  );
                },
              )
            else
              GridView.builder(
                shrinkWrap: true,
                physics: const NeverScrollableScrollPhysics(),
                itemCount: filteredTasks.length,
                gridDelegate: SliverGridDelegateWithFixedCrossAxisCount(
                  crossAxisCount: isPhone ? 1 : 2,
                  crossAxisSpacing: 12,
                  mainAxisSpacing: 10,
                  mainAxisExtent: 150,
                ),
                itemBuilder: (context, idx) {
                  final task = filteredTasks[idx];
                  return GestureDetector(
                    onLongPress: () => showPtiloDownloadTaskMenu(
                      context,
                      controller: c,
                      task: task,
                      labels: centerLabels,
                    ),
                    child: PtiloDownloadTaskCard(
                      task: task,
                      client: c.client,
                      onTogglePause: () => c.togglePauseDownload(task.taskId),
                      onCancel: () => c.cancelDownload(task.taskId),
                      onRetry: () => c.retryDownloadTask(task.taskId),
                      onOpenPath: () => c.openDownloadDirectory(
                        specificPath: task.outputPath,
                      ),
                      onOpenFile: () => c.openDownloadedFile(task.outputPath),
                      onDelete: () => c.deleteDownloadTask(task.taskId),
                    ),
                  );
                },
              ),
          ],
        ),
      ),
    );
  }
}
