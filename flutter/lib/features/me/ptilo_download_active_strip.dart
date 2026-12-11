import 'package:flutter/material.dart';
import 'package:ptilo_bridge/ptilo_bridge.dart';
import 'package:ptilo_flutter/i18n/strings.g.dart';
import 'package:ptilo_flutter/workspace/ptilo_workspace_controller.dart';

import 'package:venire_design_system/venire_design_system.dart';
/// 下载小组件内的“当前任务条”：展示最值得关注的一条任务（进行中 > 失败 > 最近完成）。
class PtiloDownloadActiveStrip extends StatelessWidget {
  const PtiloDownloadActiveStrip({
    super.key,
    required this.tasks,
    required this.onOpen,
    required this.onRetry,
    required this.labels,
  });

  final List<PtiloDownloadTaskSummary> tasks;
  final ValueChanged<PtiloDownloadTaskSummary> onOpen;
  final ValueChanged<PtiloDownloadTaskSummary> onRetry;
  final PtiloDownloadStripLabels labels;

  /// 绑定工作区控制器：打开走 openDownloadDirectory，重试走 retryDownloadTask，文案取 slang。
  factory PtiloDownloadActiveStrip.of(
    PtiloWorkspaceController controller,
    List<PtiloDownloadTaskSummary> tasks,
  ) => PtiloDownloadActiveStrip(
    tasks: tasks,
    onOpen: (task) =>
        controller.openDownloadDirectory(specificPath: task.outputPath),
    onRetry: (task) => controller.retryDownloadTask(task.taskId),
    labels: PtiloDownloadStripLabels(
      downloading: t.ptilo.download_strip_downloading,
      paused: t.ptilo.download_strip_paused,
      completed: t.ptilo.download_strip_completed,
      failed: t.ptilo.failed,
      retry: t.ptilo.retry,
      open: t.ptilo.download_strip_open,
    ),
  );

  static bool _isActive(String s) =>
      s == 'downloading' || s == 'queued' || s == 'running' || s == 'paused';

  static PtiloDownloadTaskSummary? pickFocus(
    List<PtiloDownloadTaskSummary> tasks,
  ) {
    int latest(PtiloDownloadTaskSummary a, PtiloDownloadTaskSummary b) =>
        b.updatedAt.compareTo(a.updatedAt);
    for (final match in [
      (PtiloDownloadTaskSummary t) => _isActive(t.status),
      (PtiloDownloadTaskSummary t) => t.status == 'failed',
      (PtiloDownloadTaskSummary t) => t.status == 'completed',
    ]) {
      final hits = tasks.where(match).toList()..sort(latest);
      if (hits.isNotEmpty) return hits.first;
    }
    return null;
  }

  static String _size(int bytes) {
    if (bytes <= 0) return '--';
    if (bytes >= 1 << 20) return '${(bytes / (1 << 20)).toStringAsFixed(1)} MB';
    return '${(bytes / 1024).round()} KB';
  }

  @override
  Widget build(BuildContext context) {
    final task = pickFocus(tasks);
    if (task == null) return const SizedBox.shrink();
    final scheme = Theme.of(context).colorScheme;
    final text = Theme.of(context).textTheme;
    final failed = task.status == 'failed';
    final done = task.status == 'completed';
    final bytes = task.totalBytes > 0
        ? '${_size(task.downloadedBytes)} / ${_size(task.totalBytes)}'
        : '${(task.progress * 100).round()}%';
    final subtitle = failed
        ? (task.errorMessage?.trim().isNotEmpty == true
              ? task.errorMessage!.trim()
              : labels.failed)
        : done
        ? labels.completed
        : '${task.status == 'paused' ? labels.paused : labels.downloading} · $bytes';
    return Semantics(
      button: true,
      label: '${task.title} $subtitle',
      child: ListTile(
        key: const ValueKey('ptilo_download_active_strip'),
        dense: true,
        contentPadding: EdgeInsets.zero,
        onTap: done ? () => onOpen(task) : null,
        leading: VenireAutoGlyphIcon.fromIconData(failed
              ? Icons.error_outline_rounded
              : done
              ? Icons.download_done_rounded
              : Icons.downloading_rounded, color: failed ? scheme.error : scheme.primary),
        title: Text(
          task.title.isEmpty ? task.taskId : task.title,
          maxLines: 1,
          overflow: TextOverflow.ellipsis,
          style: text.labelLarge,
        ),
        subtitle: Column(
          crossAxisAlignment: CrossAxisAlignment.start,
          mainAxisSize: MainAxisSize.min,
          children: [
            Text(
              subtitle,
              maxLines: 1,
              overflow: TextOverflow.ellipsis,
              style: text.labelSmall?.copyWith(
                color: failed ? scheme.error : scheme.onSurfaceVariant,
              ),
            ),
            if (!failed && !done) ...[
              const SizedBox(height: 4),
              LinearProgressIndicator(
                value: task.status == 'queued' ? null : task.progress,
              ),
            ],
          ],
        ),
        trailing: failed
            ? IconButton.filledTonal(
                tooltip: labels.retry,
                onPressed: () => onRetry(task),
                icon: const GlyphIcon(AppGlyphs.refresh),
              )
            : done
            ? IconButton.filledTonal(
                tooltip: labels.open,
                onPressed: () => onOpen(task),
                icon: const GlyphIcon(AppGlyphs.openExternal),
              )
            : null,
      ),
    );
  }
}

/// 文案由调用方从 slang 翻译表注入，组件内不硬编码。
@immutable
class PtiloDownloadStripLabels {
  const PtiloDownloadStripLabels({
    required this.downloading,
    required this.paused,
    required this.completed,
    required this.failed,
    required this.retry,
    required this.open,
  });

  final String downloading;
  final String paused;
  final String completed;
  final String failed;
  final String retry;
  final String open;
}
