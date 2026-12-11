import 'package:flutter/material.dart';
import 'package:flutter/services.dart';
import 'package:ptilo_bridge/ptilo_bridge.dart';
import 'package:ptilo_flutter/i18n/strings.g.dart';

import 'package:ptilo_flutter/features/downloads/ptilo_download_batch_actions.dart';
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
              child: SegmentedButton<PtiloDownloadGrouping>(
                showSelectedIcon: false,
                segments: [
                  ButtonSegment(
                    value: PtiloDownloadGrouping.none,
                    label: Text(l.groupNone),
                  ),
                  ButtonSegment(
                    value: PtiloDownloadGrouping.work,
                    label: Text(l.groupWork),
                  ),
                  ButtonSegment(
                    value: PtiloDownloadGrouping.source,
                    label: Text(l.groupSource),
                  ),
                ],
                selected: {widget.grouping},
                onSelectionChanged: (s) => widget.onGroupingChanged(s.first),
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
                  onPressed: c.clearCompletedDownloads,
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

/// 长按任务的操作菜单：打开 / 打开目录 / 复制路径 / 失败详情 / 删除记录 / 连文件删除。
Future<void> showPtiloDownloadTaskMenu(
  BuildContext context, {
  required PtiloWorkspaceController controller,
  required PtiloDownloadTaskSummary task,
  required PtiloDownloadCenterLabels labels,
}) {
  final error = task.errorMessage?.trim() ?? '';
  return showModalBottomSheet<void>(
    context: context,
    showDragHandle: true,
    builder: (sheet) {
      void run(Future<void> Function() action) {
        Navigator.of(sheet).pop();
        action();
      }

      return SafeArea(
        child: SingleChildScrollView(
          child: Column(
            mainAxisSize: MainAxisSize.min,
            children: [
              if (error.isNotEmpty)
                ListTile(
                  leading: GlyphIcon(AppGlyphs.error, color: Theme.of(sheet).colorScheme.error),
                  title: Text(labels.errorDetail),
                  subtitle: SelectableText(error),
                ),
              ListTile(
                leading: const GlyphIcon(AppGlyphs.openExternal),
                title: Text(labels.open),
                onTap: () =>
                    run(() => controller.openDownloadedFile(task.outputPath)),
              ),
              ListTile(
                leading: const GlyphIcon(AppGlyphs.folder),
                title: Text(labels.openFolder),
                onTap: () => run(
                  () => controller.openDownloadDirectory(
                    specificPath: task.outputPath,
                  ),
                ),
              ),
              ListTile(
                leading: const GlyphIcon(AppGlyphs.copy),
                title: Text(labels.copyPath),
                enabled: task.outputPath.isNotEmpty,
                onTap: () => run(() async {
                  await Clipboard.setData(ClipboardData(text: task.outputPath));
                  if (context.mounted) {
                    ScaffoldMessenger.maybeOf(context)
                        ?.showSnackBar(SnackBar(content: Text(labels.copied)));
                  }
                }),
              ),
              ListTile(
                leading: const VenireAutoGlyphIcon.fromIconData(Icons.playlist_remove_rounded),
                title: Text(labels.deleteRecord),
                onTap: () =>
                    run(() => controller.deleteDownloadTask(task.taskId)),
              ),
              ListTile(
                leading: VenireAutoGlyphIcon.fromIconData(Icons.delete_forever_rounded, color: Theme.of(sheet).colorScheme.error),
                title: Text(labels.deleteWithFiles),
                onTap: () => run(() async {
                  final ok = await showDialog<bool>(
                    context: context,
                    builder: (d) => AlertDialog(
                      title: Text(labels.deleteConfirmTitle),
                      content: Text(
                        '${labels.deleteConfirmBody}\n${task.outputPath}',
                      ),
                      actions: [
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
                    ),
                  );
                  if (ok == true) {
                    await controller.deleteDownloadTaskWithFiles(task);
                  }
                }),
              ),
            ],
          ),
        ),
      );
    },
  );
}
