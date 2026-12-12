import 'package:flutter/material.dart';
import 'package:flutter/services.dart';
import 'package:ptilo_bridge/ptilo_bridge.dart';
import 'package:ptilo_flutter/core/ptilo_glyph_icons.dart';
import 'package:ptilo_flutter/i18n/strings.g.dart';
import 'package:ptilo_flutter/workspace/ptilo_workspace_controller.dart';
import 'package:venire_design_system/venire_design_system.dart';

/// 查找作品对应的当前下载任务（优先精确匹配 `sourceId:id`，再回退数值 `workId`）。
PtiloDownloadTaskSummary? findPtiloArtworkDownloadTask(
  PtiloWorkspaceController controller,
  PtiloArtworkItem artwork,
) {
  final canonicalKey = '${artwork.sourceId}:${artwork.id}';
  for (final task in controller.downloadTasks) {
    if (task.taskId == canonicalKey) return task;
  }
  if (artwork.numericId > 0) {
    for (final task in controller.downloadTasks) {
      if (task.workId == artwork.numericId &&
          (task.sourceId.isEmpty || task.sourceId == artwork.sourceId)) {
        return task;
      }
    }
  }
  return null;
}

bool isPtiloDownloadTaskActive(PtiloDownloadTaskSummary? task) =>
    task != null &&
    (task.status == 'downloading' ||
        task.status == 'queued' ||
        task.status == 'running');

/// 详情页下载按钮图标：根据任务状态平滑切换「待下载 / 旋转进度环 / 已完成对勾 / 失败重试」动效。
class PtiloDetailDownloadButtonIcon extends StatelessWidget {
  const PtiloDetailDownloadButtonIcon({
    super.key,
    required this.task,
    this.size = 18,
  });

  final PtiloDownloadTaskSummary? task;
  final double size;

  @override
  Widget build(BuildContext context) {
    final scheme = Theme.of(context).colorScheme;
    final active = isPtiloDownloadTaskActive(task);
    final completed = task?.status == 'completed';
    final failed = task?.status == 'failed' || task?.status == 'cancelled';
    final progress = task?.progress ?? 0.0;

    final Widget child;
    final ValueKey<String> key;
    if (active) {
      key = const ValueKey('dl_active');
      final determinate = progress > 0.12 && progress < 1.0;
      child = SizedBox(
        width: size,
        height: size,
        child: M3EProgressIndicator.circular(value: determinate ? progress.clamp(0.0, 1.0) : null, strokeWidth: 2.2, color: scheme.primary, trackColor: scheme.primary.withValues(alpha: 0.22)),
      );
    } else if (completed) {
      key = const ValueKey('dl_done');
      child = Icon(
        Icons.download_done_rounded,
        size: size,
        color: scheme.primary,
      );
    } else if (failed) {
      key = const ValueKey('dl_failed');
      child = Icon(
        Icons.error_outline_rounded,
        size: size,
        color: scheme.error,
      );
    } else {
      key = const ValueKey('dl_idle');
      child = PtiloGlyphIcon.fromIconData(
        Icons.download_rounded,
        size: size,
      );
    }

    return AnimatedSwitcher(
      duration: VenireMotion.fastEffects,
      switchInCurve: Curves.easeOutBack,
      switchOutCurve: Curves.easeIn,
      transitionBuilder: (w, anim) => ScaleTransition(
        scale: Tween<double>(begin: 0.78, end: 1.0).animate(anim),
        child: FadeTransition(opacity: anim, child: w),
      ),
      child: KeyedSubtree(key: key, child: child),
    );
  }
}

/// 根据下载任务状态返回按钮提示文案。
String ptiloDetailDownloadTooltip(
  BuildContext context,
  PtiloDownloadTaskSummary? task,
) {
  final l10n = context.t.ptilo;
  if (isPtiloDownloadTaskActive(task)) {
    final pct = ((task!.progress.clamp(0.0, 1.0)) * 100).round();
    return pct > 10 ? '正在下载 ($pct%)' : '正在下载…';
  }
  if (task?.status == 'completed') return '已下载（点击重新下载）';
  if (task?.status == 'failed' || task?.status == 'cancelled') {
    return '下载失败（点击重试）';
  }
  return l10n.download_original;
}

/// 触发下载并附带轻触觉反馈与应用内上下文通知。
void triggerPtiloDetailDownload(
  BuildContext context,
  PtiloWorkspaceController controller,
  PtiloArtworkItem artwork, {
  VoidCallback? fallbackOnDownload,
}) {
  HapticFeedback.lightImpact();
  final existing = findPtiloArtworkDownloadTask(controller, artwork);
  if (existing != null &&
      (existing.status == 'failed' || existing.status == 'cancelled')) {
    controller.retryDownloadTask(existing.taskId, context: context);
    return;
  }
  if (fallbackOnDownload != null) {
    fallbackOnDownload();
  } else {
    controller.enqueueDownload(artwork, context: context);
  }
}

/// 详情页内联下载进度条：
/// 当作品正在下载、刚完成或失败时平滑展开，展示线性进度条、百分比与快捷操作（定位文件 / 重试）。
class PtiloDetailDownloadProgressBanner extends StatelessWidget {
  const PtiloDetailDownloadProgressBanner({
    super.key,
    required this.controller,
    required this.artwork,
  });

  final PtiloWorkspaceController controller;
  final PtiloArtworkItem artwork;

  @override
  Widget build(BuildContext context) {
    return ListenableBuilder(
      listenable: controller,
      builder: (context, _) {
        final task = findPtiloArtworkDownloadTask(controller, artwork);
        return AnimatedSize(
          duration: const Duration(milliseconds: 220),
          curve: Curves.easeOutCubic,
          alignment: Alignment.topCenter,
          child: task == null
              ? const SizedBox.shrink()
              : Padding(
                  padding: const EdgeInsets.only(top: 10),
                  child: _ProgressCard(controller: controller, task: task),
                ),
        );
      },
    );
  }
}

class _ProgressCard extends StatelessWidget {
  const _ProgressCard({required this.controller, required this.task});

  final PtiloWorkspaceController controller;
  final PtiloDownloadTaskSummary task;

  @override
  Widget build(BuildContext context) {
    final scheme = Theme.of(context).colorScheme;
    final textTheme = Theme.of(context).textTheme;
    final active = isPtiloDownloadTaskActive(task);
    final completed = task.status == 'completed';
    final failed = task.status == 'failed' || task.status == 'cancelled';
    final progress = task.progress.clamp(0.0, 1.0);
    final determinate = active && progress > 0.12 && progress < 1.0;
    final pct = (progress * 100).round();

    final Color bg = failed
        ? scheme.errorContainer.withValues(alpha: 0.72)
        : completed
        ? scheme.secondaryContainer.withValues(alpha: 0.68)
        : scheme.primaryContainer.withValues(alpha: 0.62);
    final Color fg = failed
        ? scheme.onErrorContainer
        : completed
        ? scheme.onSecondaryContainer
        : scheme.onPrimaryContainer;

    final String statusLabel = active
        ? (determinate ? '正在下载原图 · $pct%' : '正在下载原图…')
        : completed
        ? '原图已下载完成'
        : '下载失败${task.errorMessage != null && task.errorMessage!.trim().isNotEmpty ? ' · ${task.errorMessage!.trim()}' : ''}';

    return AnimatedContainer(
      duration: VenireMotion.fastEffects,
      padding: const EdgeInsets.fromLTRB(12, 8, 10, 9),
      decoration: BoxDecoration(
        color: bg,
        borderRadius: BorderRadius.circular(14),
      ),
      child: Column(
        mainAxisSize: MainAxisSize.min,
        crossAxisAlignment: CrossAxisAlignment.stretch,
        children: [
          Row(
            children: [
              PtiloDetailDownloadButtonIcon(task: task, size: 16),
              const SizedBox(width: 8),
              Expanded(
                child: Text(
                  statusLabel,
                  maxLines: 1,
                  overflow: TextOverflow.ellipsis,
                  style: textTheme.labelMedium?.copyWith(
                    color: fg,
                    fontWeight: FontWeight.w700,
                  ),
                ),
              ),
              if (completed && task.outputPath.isNotEmpty)
                TextButton(
                  style: TextButton.styleFrom(
                    foregroundColor: fg,
                    visualDensity: VisualDensity.compact,
                    padding: const EdgeInsets.symmetric(horizontal: 8),
                    minimumSize: const Size(0, 26),
                  ),
                  onPressed: () => controller.openDownloadDirectory(
                    specificPath: task.outputPath,
                  ),
                  child: const Text('定位文件'),
                )
              else if (failed)
                TextButton(
                  style: TextButton.styleFrom(
                    foregroundColor: fg,
                    visualDensity: VisualDensity.compact,
                    padding: const EdgeInsets.symmetric(horizontal: 8),
                    minimumSize: const Size(0, 26),
                  ),
                  onPressed: () => controller.retryDownloadTask(
                    task.taskId,
                    context: context,
                  ),
                  child: const Text('重试'),
                ),
            ],
          ),
          if (active) ...[
            const SizedBox(height: 6),
            ClipRRect(
              borderRadius: BorderRadius.circular(999),
              child: M3EProgressIndicator.linear(strokeWidth: 4, value: determinate ? progress : null, color: scheme.primary, trackColor: fg.withValues(alpha: 0.16)),
            ),
          ],
        ],
      ),
    );
  }
}
