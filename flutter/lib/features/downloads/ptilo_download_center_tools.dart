import 'package:flutter/material.dart';
import 'package:flutter/services.dart';
import 'package:ptilo_bridge/ptilo_bridge.dart';
import 'package:ptilo_flutter/i18n/strings.g.dart';

import 'package:ptilo_flutter/features/downloads/ptilo_download_batch_actions.dart';
import 'package:ptilo_flutter/features/downloads/ptilo_download_history_widgets.dart';
import 'package:ptilo_flutter/workspace/ptilo_workspace_controller.dart';

import 'package:venire_design_system/venire_design_system.dart';
/// 分组方式。
enum PtiloDownloadGrouping { none, work, source }

/// 下载中心文案：由调用方从 slang 注入，组件内不硬编码。
@immutable
class PtiloDownloadCenterLabels {
  const PtiloDownloadCenterLabels({
    required this.all,
    required this.downloading,
    required this.waiting,
    required this.paused,
    required this.failed,
    required this.remaining,
    required this.downloaded,
    required this.storage,
    required this.groupNone,
    required this.groupWork,
    required this.groupSource,
    required this.resumeAll,
    required this.pauseAll,
    required this.cancelAll,
    required this.retryFailed,
    required this.clearCompleted,
    required this.open,
    required this.openFolder,
    required this.copyPath,
    required this.deleteRecord,
    required this.deleteWithFiles,
    required this.errorDetail,
    required this.copied,
    required this.speed,
    required this.deleteConfirmTitle,
    required this.deleteConfirmBody,
    required this.cancel,
    required this.confirmDelete,
  });

  final String all, downloading, waiting, paused, failed;
  final String remaining, downloaded, storage, speed;
  final String deleteConfirmTitle, deleteConfirmBody, cancel, confirmDelete;
  final String groupNone, groupWork, groupSource;
  final String resumeAll, pauseAll, cancelAll, retryFailed, clearCompleted;
  final String open, openFolder, copyPath, deleteRecord, deleteWithFiles;
  final String errorDetail, copied;
}

/// 从 slang 翻译表构造文案。
PtiloDownloadCenterLabels ptiloDownloadCenterLabels() =>
    PtiloDownloadCenterLabels(
      all: t.ptilo.download_center_all,
      downloading: t.ptilo.download_center_downloading,
      waiting: t.ptilo.download_center_waiting,
      paused: t.ptilo.download_center_paused,
      failed: t.ptilo.download_center_failed,
      remaining: t.ptilo.download_center_remaining,
      downloaded: t.ptilo.download_center_downloaded,
      storage: t.ptilo.download_center_storage,
      groupNone: t.ptilo.download_center_group_none,
      groupWork: t.ptilo.download_center_group_work,
      groupSource: t.ptilo.download_center_group_source,
      resumeAll: t.ptilo.download_center_resume_all,
      pauseAll: t.ptilo.download_center_pause_all,
      cancelAll: t.ptilo.download_center_cancel_all,
      retryFailed: t.ptilo.download_center_retry_failed,
      clearCompleted: t.ptilo.download_center_clear_completed,
      open: t.ptilo.download_center_open,
      openFolder: t.ptilo.download_center_open_folder,
      copyPath: t.ptilo.download_center_copy_path,
      deleteRecord: t.ptilo.download_center_delete_record,
      deleteWithFiles: t.ptilo.download_center_delete_with_files,
      errorDetail: t.ptilo.download_center_error_detail,
      copied: t.ptilo.download_center_copied,
      speed: t.ptilo.download_center_speed,
      deleteConfirmTitle: t.ptilo.download_center_delete_confirm_title,
      deleteConfirmBody: t.ptilo.download_center_delete_confirm_body,
      cancel: t.ptilo.download_center_cancel,
      confirmDelete: t.ptilo.download_center_confirm_delete,
    );

/// 由两次快照的已下载字节差 / 时间差推导速度（字节/秒），只用于界面显示。
class PtiloDownloadSpeedMeter {
  Map<String, int> _lastBytes = const {};
  DateTime? _lastAt;
  double _bytesPerSec = 0;

  double get bytesPerSec => _bytesPerSec;

  void sample(List<PtiloDownloadTaskSummary> tasks, {DateTime? now}) {
    final at = now ?? DateTime.now();
    final bytes = {
      for (final t in tasks)
        if (t.isActive) t.taskId: t.downloadedBytes,
    };
    if (bytes.isEmpty) {
      _bytesPerSec = 0;
    } else if (_lastAt != null) {
      final ms = at.difference(_lastAt!).inMilliseconds;
      if (ms <= 0) return;
      var delta = 0;
      bytes.forEach((id, b) {
        final prev = _lastBytes[id];
        if (prev != null && b > prev) delta += b - prev;
      });
      _bytesPerSec = delta * 1000 / ms;
    }
    _lastBytes = bytes;
    _lastAt = at;
  }
}

/// 分组后按组顺序展平，同组任务相邻。
List<PtiloDownloadTaskSummary> ptiloSortByGroup(
  List<PtiloDownloadTaskSummary> tasks,
  PtiloDownloadGrouping grouping,
) => [for (final g in ptiloGroupDownloads(tasks, grouping).values) ...g];

/// 按筛选档位过滤任务。
List<PtiloDownloadTaskSummary> ptiloFilterDownloads(
  List<PtiloDownloadTaskSummary> tasks,
  PtiloDownloadStatusGroup group,
) => group == PtiloDownloadStatusGroup.all
    ? tasks
    : [
        for (final t in tasks)
          if (t.statusGroup == group) t,
      ];

/// 按作品或来源分组；none 时返回单组。
Map<String, List<PtiloDownloadTaskSummary>> ptiloGroupDownloads(
  List<PtiloDownloadTaskSummary> tasks,
  PtiloDownloadGrouping grouping,
) {
  if (grouping == PtiloDownloadGrouping.none) return {'': tasks};
  final out = <String, List<PtiloDownloadTaskSummary>>{};
  for (final t in tasks) {
    final key = grouping == PtiloDownloadGrouping.work
        ? (t.title.isNotEmpty ? t.title : '#${t.workId}')
        : (t.sourceDisplayName.isNotEmpty ? t.sourceDisplayName : t.sourceId);
    (out[key] ??= []).add(t);
  }
  return out;
}

/// 紧凑单行下载遥测条：替代原先占据半屏的三联大指标卡与两排重复 Chip，
/// 单行展示进行中/已完成/失败/已下载/占用/速度，并支持点击计数快速切换状态。
class PtiloDownloadCompactStatsBar extends StatefulWidget {
  const PtiloDownloadCompactStatsBar({
    super.key,
    required this.controller,
    required this.labels,
    required this.runningCount,
    required this.completedCount,
    required this.failedCount,
    this.historyCount = 0,
    required this.selectedFilterIndex,
    required this.onSelectFilterIndex,
    this.onOpenHistory,
    required this.grouping,
    required this.onCycleGrouping,
  });

  final PtiloWorkspaceController controller;
  final PtiloDownloadCenterLabels labels;
  final int runningCount;
  final int completedCount;
  final int failedCount;
  final int historyCount;
  final int selectedFilterIndex;
  final ValueChanged<int> onSelectFilterIndex;
  final VoidCallback? onOpenHistory;
  final PtiloDownloadGrouping grouping;
  final VoidCallback onCycleGrouping;

  @override
  State<PtiloDownloadCompactStatsBar> createState() =>
      _PtiloDownloadCompactStatsBarState();
}

class _PtiloDownloadCompactStatsBarState
    extends State<PtiloDownloadCompactStatsBar> {
  Future<int>? _storage;
  int _sig = -1;
  final _speed = PtiloDownloadSpeedMeter();
  int _speedSig = -1;

  void _refreshStorage(List<PtiloDownloadTaskSummary> tasks) {
    final sig = Object.hashAll([
      for (final t in tasks) Object.hash(t.taskId, t.status),
    ]);
    if (sig == _sig) return;
    _sig = sig;
    _storage = ptiloDownloadStorageBytes(tasks);
  }

  @override
  Widget build(BuildContext context) {
    final scheme = Theme.of(context).colorScheme;
    final textTheme = Theme.of(context).textTheme;
    final l = widget.labels;
    final tasks = widget.controller.downloadTasks;
    _refreshStorage(tasks);
    final speedSig = Object.hashAll([
      for (final t in tasks) Object.hash(t.taskId, t.downloadedBytes),
    ]);
    if (speedSig != _speedSig) {
      _speedSig = speedSig;
      _speed.sample(tasks);
    }
    final downloadedBytes = tasks.fold<int>(0, (s, t) => s + t.downloadedBytes);
    final speedBytes = _speed.bytesPerSec.round();
    final groupingLabel = switch (widget.grouping) {
      PtiloDownloadGrouping.none => l.groupNone,
      PtiloDownloadGrouping.work => l.groupWork,
      PtiloDownloadGrouping.source => l.groupSource,
    };

    Widget metricPill({
      Key? key,
      required IconData icon,
      required String text,
      Color? bg,
      Color? fg,
      VoidCallback? onTap,
    }) {
      final pill = Container(
        key: key,
        padding: const EdgeInsets.symmetric(horizontal: 9, vertical: 5),
        decoration: BoxDecoration(
          color: bg ?? scheme.surfaceContainerHigh,
          borderRadius: BorderRadius.circular(999),
        ),
        child: Row(
          mainAxisSize: MainAxisSize.min,
          children: [
            VenireAutoGlyphIcon.fromIconData(
              icon,
              size: 13,
              color: fg ?? scheme.onSurfaceVariant,
            ),
            const SizedBox(width: 4),
            Text(
              text,
              style: textTheme.labelSmall?.copyWith(
                color: fg ?? scheme.onSurface,
                fontWeight: FontWeight.w700,
              ),
            ),
          ],
        ),
      );
      if (onTap == null) return pill;
      return InkWell(
        borderRadius: BorderRadius.circular(999),
        onTap: onTap,
        child: pill,
      );
    }

    final pills = <Widget>[
      metricPill(
        icon: Icons.downloading_rounded,
        text: '进行中 ${widget.runningCount}',
        bg: widget.selectedFilterIndex == 1 || widget.runningCount > 0
            ? scheme.primaryContainer
            : scheme.surfaceContainerHigh,
        fg: widget.selectedFilterIndex == 1 || widget.runningCount > 0
            ? scheme.onPrimaryContainer
            : scheme.onSurfaceVariant,
        onTap: () => widget.onSelectFilterIndex(
          widget.selectedFilterIndex == 1 ? 0 : 1,
        ),
      ),
      metricPill(
        icon: Icons.download_done_rounded,
        text: '已完成 ${widget.completedCount}',
        bg: widget.selectedFilterIndex == 2
            ? scheme.secondaryContainer
            : scheme.surfaceContainerHigh,
        fg: widget.selectedFilterIndex == 2
            ? scheme.onSecondaryContainer
            : scheme.onSurfaceVariant,
        onTap: () => widget.onSelectFilterIndex(
          widget.selectedFilterIndex == 2 ? 0 : 2,
        ),
      ),
      if (widget.failedCount > 0 || widget.selectedFilterIndex == 3)
        metricPill(
          icon: Icons.error_outline_rounded,
          text: '${l.failed} ${widget.failedCount}',
          bg: scheme.errorContainer,
          fg: scheme.onErrorContainer,
          onTap: () => widget.onSelectFilterIndex(
            widget.selectedFilterIndex == 3 ? 0 : 3,
          ),
        ),
      if (widget.historyCount > 0 && widget.onOpenHistory != null)
        metricPill(
          key: const ValueKey('ptilo_download_history_pill'),
          icon: Icons.history_rounded,
          text: t.ptilo.download_history_stats_pill(count: widget.historyCount),
          bg: widget.selectedFilterIndex == 4
              ? scheme.secondaryContainer
              : scheme.surfaceContainerHigh,
          fg: widget.selectedFilterIndex == 4
              ? scheme.onSecondaryContainer
              : scheme.onSurfaceVariant,
          onTap: widget.onOpenHistory,
        ),
      metricPill(
        key: const ValueKey('ptilo_download_speed_chip'),
        icon: Icons.speed_rounded,
        text: '${ptiloFormatBytes(speedBytes)}/s',
        bg: speedBytes > 0
            ? scheme.tertiaryContainer
            : scheme.surfaceContainerLow,
        fg: speedBytes > 0
            ? scheme.onTertiaryContainer
            : scheme.onSurfaceVariant,
      ),
      FutureBuilder<int>(
        future: _storage,
        builder: (_, s) => metricPill(
          icon: Icons.sd_storage_outlined,
          text: s.hasData
              ? ptiloFormatBytes(s.data!)
              : ptiloFormatBytes(downloadedBytes),
          bg: scheme.surfaceContainerLow,
          fg: scheme.onSurfaceVariant,
        ),
      ),
      metricPill(
        icon: Icons.view_agenda_outlined,
        text: groupingLabel,
        bg: widget.grouping != PtiloDownloadGrouping.none
            ? scheme.secondaryContainer
            : scheme.surfaceContainerLow,
        fg: widget.grouping != PtiloDownloadGrouping.none
            ? scheme.onSecondaryContainer
            : scheme.onSurfaceVariant,
        onTap: widget.onCycleGrouping,
      ),
    ];

    if (MediaQuery.sizeOf(context).width < 600) {
      return Wrap(
        spacing: 6,
        runSpacing: 6,
        children: pills,
      );
    }

    return SingleChildScrollView(
      scrollDirection: Axis.horizontal,
      child: Row(
        children: [
          for (var i = 0; i < pills.length; i++) ...[
            if (i > 0) const SizedBox(width: 6),
            pills[i],
          ],
        ],
      ),
    );
  }
}

/// 概览胶囊 + 五档筛选 + 分组切换 + 批量操作。
class PtiloDownloadCenterToolbar extends StatefulWidget {
  const PtiloDownloadCenterToolbar({
    super.key,
    required this.controller,
    required this.labels,
    required this.filter,
    required this.onFilterChanged,
    required this.grouping,
    required this.onGroupingChanged,
  });

  final PtiloWorkspaceController controller;
  final PtiloDownloadCenterLabels labels;
  final PtiloDownloadStatusGroup filter;
  final ValueChanged<PtiloDownloadStatusGroup> onFilterChanged;
  final PtiloDownloadGrouping grouping;
  final ValueChanged<PtiloDownloadGrouping> onGroupingChanged;

  @override
  State<PtiloDownloadCenterToolbar> createState() =>
      _PtiloDownloadCenterToolbarState();
}

class _PtiloDownloadCenterToolbarState
    extends State<PtiloDownloadCenterToolbar> {
  Future<int>? _storage;
  int _sig = -1;
  final _speed = PtiloDownloadSpeedMeter();
  int _speedSig = -1;

  void _refreshStorage(List<PtiloDownloadTaskSummary> tasks) {
    final sig = Object.hashAll([
      for (final t in tasks) Object.hash(t.taskId, t.status),
    ]);
    if (sig == _sig) return;
    _sig = sig;
    _storage = ptiloDownloadStorageBytes(tasks);
  }

  @override
  Widget build(BuildContext context) {
    final l = widget.labels;
    final c = widget.controller;
    final tasks = c.downloadTasks;
    _refreshStorage(tasks);
    final speedSig = Object.hashAll([
      for (final t in tasks) Object.hash(t.taskId, t.downloadedBytes),
    ]);
    if (speedSig != _speedSig) {
      _speedSig = speedSig;
      _speed.sample(tasks);
    }
    int count(PtiloDownloadStatusGroup g) =>
        ptiloFilterDownloads(tasks, g).length;
    final remaining = tasks
        .where(
          (t) => t.isActive || t.statusGroup == PtiloDownloadStatusGroup.paused,
        )
        .length;
    final downloadedBytes = tasks.fold<int>(0, (s, t) => s + t.downloadedBytes);
    final failed = count(PtiloDownloadStatusGroup.failed);
    final completedCount = count(PtiloDownloadStatusGroup.completed);
    final filters = <(PtiloDownloadStatusGroup, String)>[
      (PtiloDownloadStatusGroup.all, l.all),
      (PtiloDownloadStatusGroup.downloading, l.downloading),
      (PtiloDownloadStatusGroup.waiting, l.waiting),
      (PtiloDownloadStatusGroup.paused, l.paused),
      (PtiloDownloadStatusGroup.failed, l.failed),
    ];
    return Column(
      crossAxisAlignment: CrossAxisAlignment.start,
      children: [
        Wrap(
          spacing: 8,
          runSpacing: 6,
          children: [
            Chip(
              avatar: const VenireAutoGlyphIcon.fromIconData(Icons.pending_actions_rounded, size: 16),
              label: Text('${l.remaining} $remaining'),
            ),
            Chip(
              avatar: const GlyphIcon(AppGlyphs.downloadDone, size: 16),
              label: Text(
                '${l.downloaded} ${ptiloFormatBytes(downloadedBytes)}',
              ),
            ),
            Chip(
              avatar: const GlyphIcon(AppGlyphs.error, size: 16),
              label: Text('${l.failed} $failed'),
            ),
            Chip(
              key: const ValueKey('ptilo_download_speed_chip'),
              avatar: const GlyphIcon(AppGlyphs.speed, size: 16),
              label: Text(
                '${l.speed} ${ptiloFormatBytes(_speed.bytesPerSec.round())}/s',
              ),
            ),
            FutureBuilder<int>(
              future: _storage,
              builder: (_, s) => Chip(
                avatar: const VenireAutoGlyphIcon.fromIconData(Icons.sd_storage_outlined, size: 16),
                label: Text(
                  '${l.storage} ${s.hasData ? ptiloFormatBytes(s.data!) : '…'}',
                ),
              ),
            ),
          ],
        ),
        const SizedBox(height: 8),
        Wrap(
          spacing: 6,
          runSpacing: 6,
          children: [
            for (final (g, label) in filters)
              FilterChip(
                selected: widget.filter == g,
                label: Text('$label ${count(g)}'),
                onSelected: (_) => widget.onFilterChanged(g),
              ),
          ],
        ),
        const SizedBox(height: 8),
        Row(
          children: [
            Expanded(
              child: ConnectedButtonGroup.singleSelect<PtiloDownloadGrouping>(
                selected: widget.grouping,
                onChanged: widget.onGroupingChanged,
                options: [
                  ConnectedButtonOption(
                    value: PtiloDownloadGrouping.none,
                    label: Text(l.groupNone),
                  ),
                  ConnectedButtonOption(
                    value: PtiloDownloadGrouping.work,
                    label: Text(l.groupWork),
                  ),
                  ConnectedButtonOption(
                    value: PtiloDownloadGrouping.source,
                    label: Text(l.groupSource),
                  ),
                ],
              ),
            ),
            const SizedBox(width: 8),
            MenuAnchor(
              menuChildren: [
                MenuItemButton(
                  leadingIcon: const GlyphIcon(AppGlyphs.play, fill: 1.0),
                  onPressed: c.resumeAllDownloads,
                  child: Text(l.resumeAll),
                ),
                MenuItemButton(
                  leadingIcon: const GlyphIcon(AppGlyphs.pause),
                  onPressed: c.pauseAllDownloads,
                  child: Text(l.pauseAll),
                ),
                MenuItemButton(
                  leadingIcon: const VenireAutoGlyphIcon.fromIconData(Icons.cancel_outlined),
                  onPressed: c.cancelAllDownloads,
                  child: Text(l.cancelAll),
                ),
                MenuItemButton(
                  leadingIcon: const GlyphIcon(AppGlyphs.reset),
                  onPressed: failed > 0 ? c.retryAllFailedDownloads : null,
                  child: Text(l.retryFailed),
                ),
                MenuItemButton(
                  leadingIcon: const GlyphIcon(AppGlyphs.broom),
                  onPressed: completedCount > 0
                      ? () => confirmPtiloClearCompletedDownloads(
                          context,
                          completedCount: completedCount,
                          onConfirmed: c.clearCompletedDownloads,
                        )
                      : null,
                  child: Text(l.clearCompleted),
                ),
              ],
              builder: (context, menu, _) => IconButton.filledTonal(
                tooltip: l.pauseAll,
                onPressed: () => menu.isOpen ? menu.close() : menu.open(),
                icon: const GlyphIcon(AppGlyphs.checklist),
              ),
            ),
          ],
        ),
      ],
    );
  }
}

/// 长按（移动端）或右键（桌面端）任务的操作菜单：
/// 查看作品详情 / 系统打开 / 打开所在目录 / 复制路径 / 重试 / 失败详情 / 删除记录 / 连文件删除。
Future<void> showPtiloDownloadTaskMenu(
  BuildContext context, {
  required PtiloWorkspaceController controller,
  required PtiloDownloadTaskSummary task,
  required PtiloDownloadCenterLabels labels,
  VoidCallback? onOpenDetail,
  VoidCallback? onOpenInRossi,
  Offset? anchorPosition,
}) async {
  final error = task.errorMessage?.trim() ?? '';
  final canRetry = task.status == 'failed' || task.status == 'cancelled';
  final paused = task.statusGroup == PtiloDownloadStatusGroup.paused;
  final canControl = task.isActive || paused;
  final toggleLabel = paused ? t.ptilo.start : t.ptilo.x_video_pause;
  final toggleIcon = paused ? AppGlyphs.play : AppGlyphs.pause;
  final hasPath = task.outputPath.isNotEmpty;

  Future<void> copyPath() async {
    if (!hasPath) return;
    await Clipboard.setData(ClipboardData(text: task.outputPath));
    if (context.mounted) {
      CalmToast.show(
        context,
        title: labels.copied,
        tone: CalmTone.success,
      );
    }
  }

  Future<void> confirmDeleteWithFiles() async {
    final ok = await showVenireDialog<bool>(
      context: context,
      title: labels.deleteConfirmTitle,
      icon: Icons.delete_forever_rounded,
      builder: (_) => Text('${labels.deleteConfirmBody}\n${task.outputPath}'),
      actionsBuilder: (d) => [
        TextButton(
          onPressed: () => Navigator.of(d).pop(false),
          child: Text(labels.cancel),
        ),
        FilledButton(
          key: const ValueKey('ptilo_download_confirm_delete'),
          onPressed: () => Navigator.of(d).pop(true),
          child: Text(labels.confirmDelete),
        ),
      ],
    );
    if (ok == true) {
      await controller.deleteDownloadTaskWithFiles(task);
    }
  }

  if (anchorPosition != null) {
    final anchorRect = Rect.fromLTWH(
      anchorPosition.dx,
      anchorPosition.dy,
      1,
      1,
    );
    await showVenireAnchoredMenu(
      context: context,
      anchorOf: () => anchorRect,
      items: [
        if (onOpenDetail != null)
          VenireMoreMenuItem(
            label: '查看作品详情',
            icon: Icons.image_outlined,
            onPressed: onOpenDetail,
          ),
        if (onOpenInRossi != null)
          VenireMoreMenuItem(
            key: const ValueKey('ptilo_download_ctx_open_in_rossi'),
            label: '移交 Rossi 阅读器',
            leading: const GlyphIcon(AppGlyphs.openBook, size: 18),
            onPressed: onOpenInRossi,
          ),
        VenireMoreMenuItem(
          label: labels.open,
          leading: const GlyphIcon(AppGlyphs.openExternal, size: 18),
          onPressed: hasPath
              ? () => controller.openDownloadedFile(task.outputPath)
              : null,
        ),
        VenireMoreMenuItem(
          label: labels.openFolder,
          leading: const GlyphIcon(AppGlyphs.folder, size: 18),
          onPressed: hasPath
              ? () => controller.openDownloadDirectory(
                  specificPath: task.outputPath,
                )
              : null,
        ),
        VenireMoreMenuItem(
          label: labels.copyPath,
          leading: const GlyphIcon(AppGlyphs.copy, size: 18),
          onPressed: hasPath ? () => copyPath() : null,
        ),
        if (canControl) ...[
          VenireMoreMenuItem(
            label: toggleLabel,
            leading: GlyphIcon(toggleIcon, size: 18),
            onPressed: () => controller.togglePauseDownload(task.taskId),
          ),
          VenireMoreMenuItem(
            label: labels.cancel,
            icon: Icons.cancel_outlined,
            onPressed: () => controller.cancelDownload(task.taskId),
          ),
        ],
        if (canRetry)
          VenireMoreMenuItem(
            label: '重试下载',
            leading: const GlyphIcon(AppGlyphs.reset, size: 18),
            onPressed: () => controller.retryDownloadTask(task.taskId),
          ),
        if (task.statusGroup == PtiloDownloadStatusGroup.completed)
          VenireMoreMenuItem(
            label: t.ptilo.download_center_redownload,
            leading: const GlyphIcon(AppGlyphs.download, size: 18),
            onPressed: () => controller.redownloadTask(task, context: context),
          ),
        VenireMoreMenuItem(
          label: labels.deleteRecord,
          icon: Icons.playlist_remove_rounded,
          dividerBefore: true,
          onPressed: () => controller.deleteDownloadTask(task.taskId),
        ),
        VenireMoreMenuItem(
          label: labels.deleteWithFiles,
          icon: Icons.delete_forever_rounded,
          danger: true,
          onPressed: () => confirmDeleteWithFiles(),
        ),
      ],
    );
    return;
  }

  return VenireAdaptiveSheet.show<void>(
    context: context,
    fitsContent: true,
    builder: (sheet, scrollController) {
      void run(Future<void> Function() action) {
        Navigator.of(sheet).pop();
        action();
      }

      return SingleChildScrollView(
        controller: scrollController,
          child: Column(
            mainAxisSize: MainAxisSize.min,
            children: [
              if (error.isNotEmpty)
                ListTile(
                  leading: GlyphIcon(
                    AppGlyphs.error,
                    color: Theme.of(sheet).colorScheme.error,
                  ),
                  title: Text(labels.errorDetail),
                  subtitle: SelectableText(error),
                ),
              if (onOpenDetail != null)
                ListTile(
                  leading: const VenireAutoGlyphIcon.fromIconData(
                    Icons.image_outlined,
                  ),
                  title: const Text('查看作品详情'),
                  onTap: () {
                    Navigator.of(sheet).pop();
                    onOpenDetail();
                  },
                ),
              if (onOpenInRossi != null)
                ListTile(
                  leading: const GlyphIcon(AppGlyphs.openBook),
                  title: const Text('移交 Rossi 阅读器'),
                  onTap: () {
                    Navigator.of(sheet).pop();
                    onOpenInRossi();
                  },
                ),
              ListTile(
                leading: const GlyphIcon(AppGlyphs.openExternal),
                title: Text(labels.open),
                enabled: hasPath,
                onTap: () =>
                    run(() => controller.openDownloadedFile(task.outputPath)),
              ),
              ListTile(
                leading: const GlyphIcon(AppGlyphs.folder),
                title: Text(labels.openFolder),
                enabled: hasPath,
                onTap: () => run(
                  () => controller.openDownloadDirectory(
                    specificPath: task.outputPath,
                  ),
                ),
              ),
              ListTile(
                leading: const GlyphIcon(AppGlyphs.copy),
                title: Text(labels.copyPath),
                enabled: hasPath,
                onTap: () => run(copyPath),
              ),
              if (canControl) ...[
                ListTile(
                  leading: GlyphIcon(toggleIcon),
                  title: Text(toggleLabel),
                  onTap: () =>
                      run(() => controller.togglePauseDownload(task.taskId)),
                ),
                ListTile(
                  leading: const VenireAutoGlyphIcon.fromIconData(
                    Icons.cancel_outlined,
                  ),
                  title: Text(labels.cancel),
                  onTap: () => run(() => controller.cancelDownload(task.taskId)),
                ),
              ],
              if (canRetry)
                ListTile(
                  leading: const GlyphIcon(AppGlyphs.reset),
                  title: const Text('重试下载'),
                  onTap: () =>
                      run(() => controller.retryDownloadTask(task.taskId)),
                ),
              if (task.statusGroup == PtiloDownloadStatusGroup.completed)
                ListTile(
                  leading: const GlyphIcon(AppGlyphs.download),
                  title: Text(t.ptilo.download_center_redownload),
                  onTap: () => run(
                    () => controller.redownloadTask(task, context: context),
                  ),
                ),
              ListTile(
                leading: const VenireAutoGlyphIcon.fromIconData(
                  Icons.playlist_remove_rounded,
                ),
                title: Text(labels.deleteRecord),
                onTap: () =>
                    run(() => controller.deleteDownloadTask(task.taskId)),
              ),
              ListTile(
                leading: VenireAutoGlyphIcon.fromIconData(
                  Icons.delete_forever_rounded,
                  color: Theme.of(sheet).colorScheme.error,
                ),
                title: Text(labels.deleteWithFiles),
                onTap: () => run(confirmDeleteWithFiles),
              ),
            ],
          ),
        );
      },
    );
}
