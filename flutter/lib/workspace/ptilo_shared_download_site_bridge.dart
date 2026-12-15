import 'package:ptilo_flutter/workspace/ptilo_workspace_controller.dart';
import 'package:venire_shared_download/venire_shared_download.dart';

/// 将 Ptilo 下载队列注册到 [SharedDownloadSiteRegistry]，使 Rossi 侧下载面板
/// 也能以统一多站点下载中心视图实时查看并控制 Ptilo 与外部图站下载任务。
final class PtiloSharedDownloadSiteBridge implements SharedDownloadSiteProvider {
  PtiloSharedDownloadSiteBridge(this._controller);

  static const String kSiteId = 'ptilo';

  final PtiloWorkspaceController _controller;

  @override
  String get siteId => kSiteId;

  @override
  String get displayName => 'Ptilo';

  @override
  List<SharedDownloadSiteTask> get tasks {
    return [
      for (final task in _controller.downloadTasks)
        if (task.sourceId != 'rossi')
          SharedDownloadSiteTask(
            siteId: kSiteId,
            siteDisplayName: task.sourceDisplayName.isNotEmpty
                ? task.sourceDisplayName
                : 'Ptilo',
            taskId: 'ptilo:${task.taskId}',
            nativeTaskKey: task.taskId,
            nativeNumericId: task.workId > 0 ? task.workId : null,
            workId: task.nativeId.isNotEmpty ? task.nativeId : '${task.workId}',
            title: task.title.isNotEmpty ? task.title : '#${task.workId}',
            status: task.status,
            progress: task.progress,
            errorMessage: task.errorMessage,
            outputPath: task.outputPath,
            coverUrl: task.mediaUrl,
            sourcePlugin: task.sourceId,
          ),
    ];
  }

  @override
  Future<void> pauseTask(SharedDownloadSiteTask task) =>
      _controller.togglePauseDownload(task.nativeTaskKey);

  @override
  Future<void> resumeTask(SharedDownloadSiteTask task) =>
      _controller.togglePauseDownload(task.nativeTaskKey);

  @override
  Future<void> retryTask(SharedDownloadSiteTask task) =>
      _controller.retryDownloadTask(task.nativeTaskKey);

  @override
  Future<void> cancelTask(SharedDownloadSiteTask task) =>
      _controller.cancelDownload(task.nativeTaskKey);
}
