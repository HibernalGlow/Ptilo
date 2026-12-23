import 'dart:async';

import 'package:flutter/material.dart' hide WidgetSpan;
import 'package:ptilo_flutter/core/ptilo_native_drag.dart';
import 'package:ptilo_bridge/ptilo_bridge.dart';
import 'package:ptilo_flutter/i18n/strings.g.dart';
import 'package:venire_design_system/venire_design_system.dart';
import 'package:venire_shared_download/venire_shared_download.dart';
import 'package:venire_shell_ui/venire_shell_ui.dart';

import 'package:ptilo_flutter/features/detail/ptilo_action_controls.dart';
import 'package:ptilo_flutter/features/downloads/ptilo_download_batch_actions.dart';
import 'package:ptilo_flutter/features/downloads/ptilo_download_center_tools.dart';
import 'package:ptilo_flutter/features/downloads/ptilo_download_path_planner_card.dart';
import 'package:ptilo_flutter/features/downloads/ptilo_download_thumbnail.dart';
import 'package:ptilo_flutter/features/me/ptilo_me_widgets.dart';
import 'package:ptilo_flutter/features/reader/ptilo_novel_download_studio.dart';
import 'package:ptilo_flutter/features/reader/ptilo_reader_handoff.dart';
import 'package:ptilo_flutter/features/settings/ptilo_settings_store.dart';
import 'package:ptilo_flutter/shell/ptilo_top_bar.dart';
import 'package:ptilo_flutter/shell/ptilo_page_badge.dart';
import 'package:ptilo_flutter/shell/ptilo_top_bar_config.dart';
import 'package:ptilo_flutter/shell/ptilo_active_site_scope.dart';
import 'package:ptilo_flutter/shell/ptilo_top_bar_host.dart';
import 'package:ptilo_flutter/shell/ptilo_workspace_switcher.dart';
import 'package:ptilo_flutter/workspace/ptilo_workspace_controller.dart';

/// 紧凑统一的下载中心：
/// - 接入集中式 [PtiloTopBarPageHost]，消除移动端双层重复顶栏；
/// - 状态 Tab、目录、分组、视图模式、批量操作与路径模板全部收拢进可自定义功能区；
/// - 使用单行 [PtiloDownloadCompactStatsBar] 替代原先占满半屏的大指标卡与双排筛选 Chip。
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
    this.onOpenDetail,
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
  final ValueChanged<PtiloArtworkItem>? onOpenDetail;
  final Widget? topBarBubble;

  @override
  State<PtiloDownloadsView> createState() => _PtiloDownloadsViewState();
}

enum _DownloadSiteFilter { currentSite, allSites, rossiOnly }

class _PtiloDownloadsViewState extends State<PtiloDownloadsView> {
  final Set<String> _selectedTaskIds = <String>{};
  int _filterIndex = 0;
  int _viewMode = 0;
  PtiloDownloadStatusGroup _statusGroup = PtiloDownloadStatusGroup.all;
  PtiloDownloadGrouping _grouping = PtiloDownloadGrouping.none;
  bool _showTemplateEditor = false;
  _DownloadSiteFilter _siteFilter = _DownloadSiteFilter.currentSite;
  StreamSubscription<void>? _sharedSiteSub;
  ({int running, int completed, int failed, Set<String> filteredIds})?
  _rustSummary;
  int _lastQueueSig = -1;

  @override
  void initState() {
    super.initState();
    widget.controller.refreshDownloadTasks();
    _sharedSiteSub = SharedDownloadSiteRegistry.instance.onChanged.listen((_) {
      if (!mounted) return;
      setState(() => _lastQueueSig = -1);
    });
  }

  @override
  void dispose() {
    _sharedSiteSub?.cancel();
    super.dispose();
  }

  List<PtiloDownloadTaskSummary> _rossiSiteTasks() {
    final shared = SharedDownloadSiteRegistry.instance.tasksForSite('rossi');
    return [
      for (final item in shared)
        PtiloDownloadTaskSummary(
          taskId: item.taskId,
          title: item.title,
          workId: int.tryParse(item.workId) ?? 0,
          status: item.status,
          outputPath: item.outputPath,
          progress: item.progress,
          totalBytes: item.totalUnits,
          downloadedBytes: item.completedUnits,
          sourceId: 'rossi',
          sourceDisplayName: item.siteDisplayName,
          nativeId: item.workId,
          mediaUrl: item.coverUrl,
          errorMessage: item.errorMessage,
          downloadedBy: 'rossi',
          tags: item.tags,
          updatedAt: item.updatedAtMs,
        ),
    ];
  }

  List<PtiloDownloadTaskSummary> _resolveVisibleSiteTasks(
    PtiloActiveSiteContext site,
  ) {
    final rossiLive = _rossiSiteTasks();
    final rossiFromController = widget.controller.downloadTasks
        .where((t) => t.isFromRossi)
        .toList(growable: false);
    final seenRossiIds = <String>{};
    final allRossi = <PtiloDownloadTaskSummary>[
      for (final t in [...rossiLive, ...rossiFromController])
        if (seenRossiIds.add(t.taskId)) t,
    ];

    return switch (_siteFilter) {
      _DownloadSiteFilter.rossiOnly => allRossi,
      _DownloadSiteFilter.allSites => () {
        final seen = <String>{};
        return [
          for (final t in [...widget.controller.downloadTasks, ...rossiLive])
            if (seen.add(t.taskId)) t,
        ];
      }(),
      _DownloadSiteFilter.currentSite =>
        site.isRossi
            ? allRossi
            : widget.controller.downloadsForSite(site, lockedToSite: true),
    };
  }

  void _selectFilter(int index) {
    setState(() {
      _filterIndex = index;
      if (index != 1) _statusGroup = PtiloDownloadStatusGroup.all;
      _lastQueueSig = -1;
    });
  }

  void _cycleGrouping() {
    setState(() {
      _grouping = switch (_grouping) {
        PtiloDownloadGrouping.none => PtiloDownloadGrouping.work,
        PtiloDownloadGrouping.work => PtiloDownloadGrouping.source,
        PtiloDownloadGrouping.source => PtiloDownloadGrouping.none,
      };
    });
  }

  Future<void> _openTaskDetail(PtiloDownloadTaskSummary task) async {
    final openDetail = widget.onOpenDetail;
    if (openDetail == null) {
      await widget.controller.openDownloadedFile(task.outputPath);
      return;
    }
    final artwork = await widget.controller.resolveArtworkForDownloadTask(task);
    if (!mounted) return;
    openDetail(artwork);
  }

  Future<void> _openTaskInRossi(PtiloDownloadTaskSummary task) async {
    final handoff = PtiloRossiHandoffScope.maybeOf(context);
    if (handoff == null) return;
    final artwork = await widget.controller.resolveArtworkForDownloadTask(task);
    if (!mounted) return;
    await handoff(artwork);
  }

  VoidCallback? _rossiActionForTask(
    BuildContext context,
    PtiloDownloadTaskSummary task,
  ) {
    if (task.nativeId.startsWith('novel:')) return null;
    if (PtiloRossiHandoffScope.maybeOf(context) == null) return null;
    return () => _openTaskInRossi(task);
  }

  Future<void> _syncQueueFromRust() async {
    final site = PtiloActiveSiteScope.of(context);
    final tasks = _resolveVisibleSiteTasks(site);
    final stateFilter = switch (_filterIndex) {
      1 => 'running',
      2 => 'completed',
      3 => 'failed',
      _ => 'all',
    };
    final sig = Object.hash(
      site.workspaceId,
      _siteFilter,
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
    final site = PtiloActiveSiteScope.of(context);
    final scheme = Theme.of(context).colorScheme;
    final textTheme = Theme.of(context).textTheme;
    final isPhone = VenireViewportScope.isCompactOf(context);
    final padH = isPhone ? 12.0 : 24.0;

    final tasks = _resolveVisibleSiteTasks(site);
    final rossiLiveCount = SharedDownloadSiteRegistry.instance
        .tasksForSite('rossi')
        .length;
    final rossiControllerCount = c.downloadTasks
        .where((t) => t.isFromRossi)
        .length;
    final hasRossiSite =
        SharedDownloadSiteRegistry.instance.hasSite('rossi') ||
        rossiLiveCount > 0 ||
        rossiControllerCount > 0;
    final rossiBadgeCount = rossiLiveCount + rossiControllerCount;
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
          if (task.nativeId.startsWith('novel:'))
            PtiloNovelMergeItem(
              id: task.nativeId,
              title: task.title,
              authorName: '',
            ),
      ];
      showPtiloNovelMergeStudioSheet(
        context,
        items: items,
        client: c.client,
        onDownloadsChanged: c.refreshDownloadTasks,
      );
    }

    final hasBrandHost =
        widget.onSync != null ||
        widget.onOpenSettings != null ||
        widget.topBarBubble != null;

    final statusTabs = <PtiloHeaderTabOption<int>>[
      PtiloHeaderTabOption<int>(
        value: 0,
        label: '${t.ptilo.all} (${tasks.length})',
        iconBuilder: (_) => const GlyphIcon(AppGlyphs.apps, size: 16),
      ),
      PtiloHeaderTabOption<int>(
        value: 1,
        label: '进行中 ($runningCount)',
        iconBuilder: (_) => const VenireAutoGlyphIcon.fromIconData(
          Icons.downloading_rounded,
          size: 16,
        ),
      ),
      PtiloHeaderTabOption<int>(
        value: 2,
        label: '已完成 ($completedCount)',
        iconBuilder: (_) => const GlyphIcon(AppGlyphs.downloadDone, size: 16),
      ),
      PtiloHeaderTabOption<int>(
        value: 3,
        label: '${t.ptilo.failed} ($failedCount)',
        iconBuilder: (_) => const GlyphIcon(AppGlyphs.error, size: 16),
      ),
    ];

    final groupingLabel = switch (_grouping) {
      PtiloDownloadGrouping.none => centerLabels.groupNone,
      PtiloDownloadGrouping.work => centerLabels.groupWork,
      PtiloDownloadGrouping.source => centerLabels.groupSource,
    };

    final downloadActionSpecs = <PtiloHeaderActionSpec>[
      PtiloHeaderActionSpec(
        id: 'openFolder',
        key: const ValueKey('downloads_open_folder_btn'),
        label: '打开下载目录',
        buttonLabel: isPhone ? null : const Text('目录'),
        icon: const GlyphIcon(AppGlyphs.folder, fill: 1.0, size: 16),
        onPressed: () => c.openDownloadDirectory(),
      ),
      PtiloHeaderActionSpec(
        id: 'viewMode',
        label: _viewMode == 0 ? '切换作品画廊' : '切换任务卡片',
        icon: VenireAutoGlyphIcon.fromIconData(
          _viewMode == 0 ? Icons.grid_view_rounded : Icons.view_agenda_rounded,
          size: 16,
        ),
        selected: _viewMode == 1,
        defaultPlacement: isPhone
            ? PtiloHeaderItemPlacement.overflow
            : PtiloHeaderItemPlacement.visible,
        onPressed: () => setState(() => _viewMode = _viewMode == 0 ? 1 : 0),
      ),
      PtiloHeaderActionSpec(
        id: 'grouping',
        label: '分组：$groupingLabel',
        icon: const VenireAutoGlyphIcon.fromIconData(
          Icons.workspaces_outline,
          size: 16,
        ),
        selected: _grouping != PtiloDownloadGrouping.none,
        defaultPlacement: PtiloHeaderItemPlacement.overflow,
        onPressed: _cycleGrouping,
      ),
      PtiloHeaderActionSpec(
        id: 'refresh',
        label: t.ptilo.refresh,
        icon: const GlyphIcon(AppGlyphs.refresh, size: 17),
        defaultPlacement: PtiloHeaderItemPlacement.overflow,
        onPressed: c.refreshDownloadTasks,
      ),
      if (failedCount > 0)
        PtiloHeaderActionSpec(
          id: 'retryAll',
          label: '全部重试',
          buttonLabel: isPhone ? null : const Text('全部重试'),
          icon: const GlyphIcon(AppGlyphs.reset, size: 16),
          onPressed: c.retryAllFailedDownloads,
        ),
      if (completedCount > 0)
        PtiloHeaderActionSpec(
          id: 'clearCompleted',
          label: '清理已完成',
          icon: const GlyphIcon(AppGlyphs.broom, size: 16),
          defaultPlacement: PtiloHeaderItemPlacement.overflow,
          onPressed: c.clearCompletedDownloads,
        ),
      PtiloHeaderActionSpec(
        id: 'novelMerge',
        key: const ValueKey('downloads_batch_novel_merge_btn'),
        label: '小说合并导出',
        icon: const GlyphIcon(AppGlyphs.openBook, fill: 1.0, size: 16),
        defaultPlacement: PtiloHeaderItemPlacement.overflow,
        onPressed: openMergeSheet,
      ),
      PtiloHeaderActionSpec(
        id: 'template',
        label: t.ptilo.downloadpathplanner_path_template,
        icon: const GlyphIcon(AppGlyphs.sliders, size: 17),
        selected: _showTemplateEditor,
        defaultPlacement: PtiloHeaderItemPlacement.overflow,
        onPressed: () =>
            setState(() => _showTemplateEditor = !_showTemplateEditor),
      ),
    ];

    final batchOverflowItems = <VenireMoreMenuItem>[
      VenireMoreMenuItem(
        sectionTitle: '批量队列控制',
        icon: Icons.play_arrow_rounded,
        label: centerLabels.resumeAll,
        onPressed: c.resumeAllDownloads,
      ),
      VenireMoreMenuItem(
        icon: Icons.pause_rounded,
        label: centerLabels.pauseAll,
        onPressed: c.pauseAllDownloads,
      ),
      VenireMoreMenuItem(
        icon: Icons.cancel_outlined,
        label: centerLabels.cancelAll,
        onPressed: c.cancelAllDownloads,
      ),
    ];

    final countBadge = Container(
      padding: const EdgeInsets.symmetric(horizontal: 7, vertical: 2),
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
    );

    final titleLeading = Row(
      mainAxisSize: MainAxisSize.min,
      children: [
        if (!widget.showBackButton || widget.onBack == null) ...[
          PtiloPageBadge(PtiloTopBarPageIds.downloads, size: isPhone ? 28 : 26),
          const SizedBox(width: 8),
        ],
        Flexible(
          child: Text(
            PtiloTopBarPageIds.labelOf(PtiloTopBarPageIds.downloads),
            maxLines: 1,
            overflow: TextOverflow.ellipsis,
            style: (isPhone ? textTheme.titleMedium : textTheme.titleLarge)
                ?.copyWith(fontWeight: FontWeight.w800),
          ),
        ),
        const SizedBox(width: 6),
        Flexible(child: countBadge),
      ],
    );

    final showActiveSubFilter =
        _filterIndex == 1 &&
        (tasks.any((t) => t.statusGroup == PtiloDownloadStatusGroup.waiting) ||
            tasks.any((t) => t.statusGroup == PtiloDownloadStatusGroup.paused));

    return VenireTopEdgeRefresh(
      onRefresh: c.refreshDownloadTasks,
      child: Align(
        alignment: Alignment.topCenter,
        child: ConstrainedBox(
          constraints: const BoxConstraints(maxWidth: 1080),
          child: CustomScrollView(
            key: const ValueKey('ptilo_downloads_page'),
            restorationId: 'downloads_scroll',
            slivers: [
              SliverPadding(
                padding: EdgeInsets.fromLTRB(
                  padH,
                  isPhone ? 8 : kPtiloDesktopHeaderInset,
                  padH,
                  filteredTasks.isEmpty ? (isPhone ? 110 : 40) : 10,
                ),
                sliver: SliverToBoxAdapter(
                  child: Column(
                    crossAxisAlignment: CrossAxisAlignment.stretch,
                    children: [
              PtiloTopBarPageHost<int>(
                pageId: PtiloTopBarPageIds.downloads,
                settingsStore: widget.settingsStore,
                showBrandBar: isPhone && hasBrandHost,
                showBackButton: widget.showBackButton,
                onBack: widget.onBack,
                brandLeading: titleLeading,
                desktopLeading: (isPhone && hasBrandHost)
                    ? null
                    : Padding(
                        padding: const EdgeInsetsDirectional.only(end: 12),
                        child: PtiloWorkspaceTitleAnchor(child: titleLeading),
                      ),
                topBarBubble: widget.topBarBubble,
                onSync: widget.onSync,
                onOpenSettings: widget.onOpenSettings,
                onOpenSearch: widget.onOpenSearch,
                onSubmitSearch: widget.onSubmitSearch,
                onOpenQuickReview: widget.onOpenQuickReview,
                onRefresh: c.refreshDownloadTasks,
                tabs: statusTabs,
                selectedTab: _filterIndex,
                onTabChanged: _selectFilter,
                pageActionSpecs: downloadActionSpecs,
                extraOverflowItems: batchOverflowItems,
                tabHeight: isPhone ? 36 : kPtiloConnectedTabHeight,
                actionHeight: isPhone ? 36 : kPtiloConnectedTabHeight,
                actionSize: isPhone
                    ? ConnectedButtonSize.xs
                    : ConnectedButtonSize.s,
                maxVisibleActions: isPhone ? 2 : 4,
              ),
              const SizedBox(height: 8),
              if (!site.isMultiSource || hasRossiSite) ...[
                SingleChildScrollView(
                  scrollDirection: Axis.horizontal,
                  child: ConnectedButtonGroup.singleSelect<_DownloadSiteFilter>(
                    key: const ValueKey('downloads_site_filter_group'),
                    size: ConnectedButtonSize.xs,
                    height: 32,
                    selected: _siteFilter,
                    onChanged: (next) => setState(() {
                      _siteFilter = next;
                      _lastQueueSig = -1;
                    }),
                    options: [
                      if (!site.isMultiSource)
                        ConnectedButtonOption(
                          value: _DownloadSiteFilter.currentSite,
                          icon: const GlyphIcon(AppGlyphs.filter, size: 14),
                          label: Text(
                            isPhone ? site.displayName : '仅看 ${site.displayName}',
                          ),
                        ),
                      const ConnectedButtonOption(
                        value: _DownloadSiteFilter.allSites,
                        icon: GlyphIcon(AppGlyphs.apps, size: 14),
                        label: Text('全部站点'),
                      ),
                      if (hasRossiSite && !site.isRossi)
                        ConnectedButtonOption(
                          value: _DownloadSiteFilter.rossiOnly,
                          icon: const GlyphIcon(AppGlyphs.openBook, size: 14),
                          label: Text(
                            rossiBadgeCount > 0
                                ? 'Rossi 漫画 ($rossiBadgeCount)'
                                : 'Rossi 漫画',
                          ),
                        ),
                    ],
                  ),
                ),
                const SizedBox(height: 8),
              ],
              PtiloDownloadCompactStatsBar(
                controller: c,
                labels: centerLabels,
                runningCount: runningCount,
                completedCount: completedCount,
                failedCount: failedCount,
                selectedFilterIndex: _filterIndex,
                onSelectFilterIndex: _selectFilter,
                grouping: _grouping,
                onCycleGrouping: _cycleGrouping,
              ),
              if (showActiveSubFilter) ...[
                const SizedBox(height: 6),
                SingleChildScrollView(
                  scrollDirection: Axis.horizontal,
                  child: ConnectedButtonGroup.singleSelect<
                    PtiloDownloadStatusGroup
                  >(
                    size: ConnectedButtonSize.xs,
                    height: 30,
                    selected: _statusGroup,
                    onChanged: (g) => setState(() => _statusGroup = g),
                    options: [
                      ConnectedButtonOption(
                        value: PtiloDownloadStatusGroup.all,
                        label: Text(centerLabels.all),
                      ),
                      ConnectedButtonOption(
                        value: PtiloDownloadStatusGroup.downloading,
                        label: Text(centerLabels.downloading),
                      ),
                      ConnectedButtonOption(
                        value: PtiloDownloadStatusGroup.waiting,
                        label: Text(centerLabels.waiting),
                      ),
                      ConnectedButtonOption(
                        value: PtiloDownloadStatusGroup.paused,
                        label: Text(centerLabels.paused),
                      ),
                    ],
                  ),
                ),
              ],
              VenireAutoSize(
                role: VenireMotionRole.surfaceBento,
                alignment: Alignment.topCenter,
                child: !_showTemplateEditor
                    ? const SizedBox.shrink()
                    : Padding(
                        padding: const EdgeInsets.only(top: 10),
                        child: PtiloDownloadPathPlannerCard(
                          template: c.downloadPathTemplate,
                          previousTemplate: c.previousPathTemplate,
                          settingsStore: widget.settingsStore,
                          onApply: (tpl) {
                            c.updateDownloadPathTemplate(tpl);
                            widget.settingsStore?.setValue(
                              'download.pathTemplate',
                              tpl,
                            );
                          },
                          onRollback: () {
                            c.rollbackDownloadPathTemplate();
                            widget.settingsStore?.setValue(
                              'download.pathTemplate',
                              c.downloadPathTemplate,
                            );
                          },
                        ),
                      ),
              ),
                      if (filteredTasks.isEmpty) ...[
                        const SizedBox(height: 10),
                        VenireSurfaceCard(
                          padding: EdgeInsets.zero,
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
                        ),
                      ],
                    ],
                  ),
                ),
              ),
              if (filteredTasks.isNotEmpty && _viewMode == 1)
                SliverPadding(
                  padding: EdgeInsets.fromLTRB(
                    padH,
                    0,
                    padH,
                    isPhone ? 110 : 40,
                  ),
                  sliver: SliverGrid.builder(
                    addAutomaticKeepAlives: false,
                    itemCount: filteredTasks.length,
                    gridDelegate: SliverGridDelegateWithFixedCrossAxisCount(
                      crossAxisCount: isPhone ? 2 : 4,
                      crossAxisSpacing: 12,
                      mainAxisSpacing: 12,
                      childAspectRatio: 0.78,
                    ),
                    itemBuilder: (context, idx) {
                    final task = filteredTasks[idx];
                    return GestureDetector(
                      behavior: HitTestBehavior.opaque,
                      onSecondaryTapUp: (details) => showPtiloDownloadTaskMenu(
                        context,
                        controller: c,
                        task: task,
                        labels: centerLabels,
                        onOpenDetail: () => _openTaskDetail(task),
                        onOpenInRossi: _rossiActionForTask(context, task),
                        anchorPosition: details.globalPosition,
                      ),
                      child: Material(
                        color: scheme.surfaceContainerLow,
                        shape: RoundedRectangleBorder(
                          borderRadius: BorderRadius.circular(18),
                        ),
                        child: InkWell(
                          onTap: () => _openTaskDetail(task),
                          onLongPress: () => showPtiloDownloadTaskMenu(
                            context,
                            controller: c,
                            task: task,
                            labels: centerLabels,
                            onOpenDetail: () => _openTaskDetail(task),
                            onOpenInRossi: _rossiActionForTask(context, task),
                          ),
                          child: Stack(
                            fit: StackFit.expand,
                            children: [
                              PtiloDownloadThumbnail(
                                task: task,
                                client: c.client,
                                cacheWidth: 360,
                                placeholder: Center(
                                  child: VenireAutoGlyphIcon.fromIconData(
                                    task.status == 'failed'
                                        ? Icons.error_outline_rounded
                                        : Icons.download_rounded,
                                    size: 32,
                                    color: scheme.onSurfaceVariant,
                                  ),
                                ),
                              ),
                              if (task.isFromRossi || task.tags.isNotEmpty)
                                Positioned(
                                  top: 6,
                                  left: 6,
                                  child: Container(
                                    padding: const EdgeInsets.symmetric(
                                      horizontal: 7,
                                      vertical: 3,
                                    ),
                                    decoration: BoxDecoration(
                                      color: scheme.tertiaryContainer
                                          .withValues(alpha: 0.92),
                                      borderRadius: BorderRadius.circular(999),
                                    ),
                                    child: Text(
                                      task.tags.isNotEmpty
                                          ? task.tags.first
                                          : 'Rossi 下载',
                                      style: textTheme.labelSmall?.copyWith(
                                        color: scheme.onTertiaryContainer,
                                        fontWeight: FontWeight.w700,
                                        fontSize: 10,
                                      ),
                                    ),
                                  ),
                                ),
                              Positioned(
                                top: 6,
                                right: 6,
                                child: Row(
                                  mainAxisSize: MainAxisSize.min,
                                  children: [
                                    if (task.outputPath.isNotEmpty)
                                      _GalleryOverlayActionButton(
                                        tooltip: centerLabels.open,
                                        icon: const GlyphIcon(
                                          AppGlyphs.openExternal,
                                          size: 14,
                                          color: Colors.white,
                                        ),
                                        onPressed: () => c.openDownloadedFile(
                                          task.outputPath,
                                        ),
                                      ),
                                    const SizedBox(width: 4),
                                    _GalleryOverlayActionButton(
                                      tooltip: '更多操作',
                                      icon: const Icon(
                                        Icons.more_horiz_rounded,
                                        size: 15,
                                        color: Colors.white,
                                      ),
                                      onPressed: () =>
                                          showPtiloDownloadTaskMenu(
                                            context,
                                            controller: c,
                                            task: task,
                                            labels: centerLabels,
                                            onOpenDetail: () =>
                                                _openTaskDetail(task),
                                            onOpenInRossi: _rossiActionForTask(
                                              context,
                                              task,
                                            ),
                                          ),
                                    ),
                                  ],
                                ),
                              ),
                              Positioned(
                                left: 0,
                                right: 0,
                                bottom: 0,
                                child: Container(
                                  padding: const EdgeInsets.fromLTRB(
                                    10,
                                    20,
                                    10,
                                    8,
                                  ),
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
                      ),
                    );
                    },
                  ),
                )
              else if (filteredTasks.isNotEmpty)
                SliverPadding(
                  padding: EdgeInsets.fromLTRB(
                    padH,
                    0,
                    padH,
                    isPhone ? 110 : 40,
                  ),
                  sliver: SliverGrid.builder(
                    addAutomaticKeepAlives: false,
                    itemCount: filteredTasks.length,
                    gridDelegate: SliverGridDelegateWithFixedCrossAxisCount(
                      crossAxisCount: isPhone ? 1 : 2,
                      crossAxisSpacing: 12,
                      mainAxisSpacing: 10,
                      mainAxisExtent: 150,
                    ),
                    itemBuilder: (context, idx) {
                    final task = filteredTasks[idx];
                    final card = PtiloDownloadTaskCard(
                      task: task,
                      client: c.client,
                      onOpenDetail: () => _openTaskDetail(task),
                      onTogglePause: () => c.togglePauseDownload(task.taskId),
                      onCancel: () => c.cancelDownload(task.taskId),
                      onRetry: () => c.retryDownloadTask(task.taskId),
                      onOpenPath: () => c.openDownloadDirectory(
                        specificPath: task.outputPath,
                      ),
                      onOpenFile: () => c.openDownloadedFile(task.outputPath),
                      onDelete: () => c.deleteDownloadTask(task.taskId),
                      onMoreMenu: (anchorPosition) => showPtiloDownloadTaskMenu(
                        context,
                        controller: c,
                        task: task,
                        labels: centerLabels,
                        onOpenDetail: () => _openTaskDetail(task),
                        onOpenInRossi: _rossiActionForTask(context, task),
                        anchorPosition: anchorPosition,
                      ),
                    );
                      return wrapDownloadDrag(task.status, task.outputPath, card);
                    },
                  ),
                ),
            ],
          ),
        ),
      ),
    );
  }
}

class _GalleryOverlayActionButton extends StatelessWidget {
  const _GalleryOverlayActionButton({
    required this.tooltip,
    required this.icon,
    required this.onPressed,
  });

  final String tooltip;
  final Widget icon;
  final VoidCallback onPressed;

  @override
  Widget build(BuildContext context) {
    return Tooltip(
      message: tooltip,
      child: Material(
        color: Colors.black.withValues(alpha: 0.56),
        shape: const CircleBorder(),
        child: InkWell(
          onTap: onPressed,
          child: SizedBox(width: 28, height: 28, child: Center(child: icon)),
        ),
      ),
    );
  }
}
