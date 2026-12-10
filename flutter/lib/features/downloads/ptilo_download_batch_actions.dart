import 'dart:io';

import 'package:ptilo_bridge/ptilo_bridge.dart';

import 'package:ptilo_flutter/workspace/ptilo_workspace_controller.dart';

/// 下载任务状态分组（与下载中心筛选档位一一对应）。
enum PtiloDownloadStatusGroup {
  all,
  downloading,
  waiting,
  paused,
  failed,
  completed,
}

extension PtiloDownloadStatusGroupX on PtiloDownloadTaskSummary {
  PtiloDownloadStatusGroup get statusGroup => switch (status) {
    'downloading' || 'running' => PtiloDownloadStatusGroup.downloading,
    'queued' => PtiloDownloadStatusGroup.waiting,
    'paused' => PtiloDownloadStatusGroup.paused,
    'failed' || 'cancelled' => PtiloDownloadStatusGroup.failed,
    'completed' => PtiloDownloadStatusGroup.completed,
    _ => PtiloDownloadStatusGroup.downloading,
  };

  bool get isActive =>
      statusGroup == PtiloDownloadStatusGroup.downloading ||
      statusGroup == PtiloDownloadStatusGroup.waiting;
}

/// 批量操作：全部复用控制器已有的单任务接口，不另写一套调度。
extension PtiloDownloadBatchActions on PtiloWorkspaceController {
  Future<void> pauseAllDownloads() async {
    for (final t in [...downloadTasks.where((t) => t.isActive)]) {
      await togglePauseDownload(t.taskId);
    }
  }

  Future<void> resumeAllDownloads() async {
    for (final t in [
      ...downloadTasks.where(
        (t) => t.statusGroup == PtiloDownloadStatusGroup.paused,
      ),
    ]) {
      await togglePauseDownload(t.taskId);
    }
  }

  Future<void> cancelAllDownloads() async {
    for (final t in [
      ...downloadTasks.where(
        (t) => t.isActive || t.statusGroup == PtiloDownloadStatusGroup.paused,
      ),
    ]) {
      await cancelDownload(t.taskId);
    }
  }

  /// 删除记录并删除本地产物（文件或目录）；返回是否删到了文件。
  Future<bool> deleteDownloadTaskWithFiles(
    PtiloDownloadTaskSummary task,
  ) async {
    var removed = false;
    final path = task.outputPath.trim();
    if (path.isNotEmpty) {
      try {
        final file = File(path);
        if (await file.exists()) {
          await file.delete();
          removed = true;
        } else {
          final dir = Directory(path);
          if (await dir.exists()) {
            await dir.delete(recursive: true);
            removed = true;
          }
        }
      } catch (_) {}
    }
    await deleteDownloadTask(task.taskId);
    return removed;
  }
}

/// 统计本地产物总占用（字节），文件不存在时退回记录里的 totalBytes。
Future<int> ptiloDownloadStorageBytes(
  List<PtiloDownloadTaskSummary> tasks,
) async {
  var sum = 0;
  for (final t in tasks) {
    final path = t.outputPath.trim();
    try {
      final f = File(path);
      if (path.isNotEmpty && await f.exists()) {
        sum += await f.length();
        continue;
      }
      final d = Directory(path);
      if (path.isNotEmpty && await d.exists()) {
        await for (final e in d.list(recursive: true, followLinks: false)) {
          if (e is File) sum += await e.length();
        }
        continue;
      }
    } catch (_) {}
    if (t.statusGroup == PtiloDownloadStatusGroup.completed) {
      sum += t.totalBytes;
    }
  }
  return sum;
}

String ptiloFormatBytes(int bytes) {
  if (bytes <= 0) return '0 B';
  const units = ['B', 'KB', 'MB', 'GB', 'TB'];
  var v = bytes.toDouble();
  var i = 0;
  while (v >= 1024 && i < units.length - 1) {
    v /= 1024;
    i++;
  }
  return '${v.toStringAsFixed(i == 0 ? 0 : 1)} ${units[i]}';
}
