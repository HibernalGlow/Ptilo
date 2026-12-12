part of 'ptilo_workspace_controller.dart';

/// 下载系统通知阶段，用于显式管理“进度条 → 终态结果 / 取消”的生命周期。
enum PtiloDownloadNotifyPhase {
  progress,
  completed,
  failed,
  cancelled,
}

/// 下载事件 → 系统通知（进度 / 完成 / 失败 / 取消）与通知点击路由。
extension PtiloWorkspaceDownloadSystemNotify on PtiloWorkspaceController {
  static const _prefix = 'ptilo.download';
  static bool _handlerRegistered = false;

  void _ensureDownloadNotifyHandler() {
    if (_handlerRegistered) return;
    _handlerRegistered = true;
    final notifier = VenireSystemNotifier.instance;
    unawaited(notifier.ensureInitialized(appName: 'Ptilo'));
    notifier.registerHandler(_prefix, (tap) async {
      final sep = tap.payload.indexOf('|');
      final taskId = sep < 0 ? tap.payload : tap.payload.substring(0, sep);
      final path = sep < 0 ? '' : tap.payload.substring(sep + 1);
      switch (tap.actionId) {
        case 'retry':
          await retryDownloadTask(taskId);
        case 'folder':
          await openDownloadDirectory(specificPath: path);
        default:
          if (path.isNotEmpty) {
            await openDownloadedFile(path);
          }
      }
    });
  }

  String _downloadProgressNotifyKey(String stableKey) =>
      'ptilo.download.progress:$stableKey';

  String _downloadResultNotifyKey(String stableKey) =>
      'ptilo.download.result:$stableKey';

  /// 立即清除对应任务的进行中系统通知（用于完成、失败、暂停、取消、删除）。
  void _cancelDownloadProgressNotify(String taskId) {
    final trimmed = taskId.trim();
    if (trimmed.isEmpty) return;
    _ensureDownloadNotifyHandler();
    unawaited(
      VenireSystemNotifier.instance.cancel(_downloadProgressNotifyKey(trimmed)),
    );
  }

  /// 用系统默认应用打开已下载文件；失败时提示原因。
  Future<bool> openDownloadedFile(String path) async {
    final outcome = await PtiloDownloadOpener.openFile(path);
    if (!outcome.ok) {
      _notifyDownloadStatus(
        '无法打开',
        outcome.reason ?? '',
        tone: VenireTone.error,
        emitSystemNotification: false,
      );
    }
    return outcome.ok;
  }

  /// 由 `_notifyDownloadStatus` 调用：使用稳定的 `taskId` 映射进度与终态通知，
  /// 并在进入完成 / 失败 / 取消阶段时先显式取消进行中通知，避免“一直在下载中”残留。
  void _pushSystemDownload(
    String title,
    String message,
    VenireTone tone, {
    String? taskId,
    String? path,
    PtiloDownloadNotifyPhase? phase,
  }) {
    _ensureDownloadNotifyHandler();
    final stableKey = (taskId != null && taskId.trim().isNotEmpty)
        ? taskId.trim()
        : message.trim();
    if (stableKey.isEmpty) return;

    final resolvedPhase = phase ??
        switch (tone) {
          VenireTone.success => PtiloDownloadNotifyPhase.completed,
          VenireTone.error => PtiloDownloadNotifyPhase.failed,
          _ => (title == '开始下载' || title == '重新下载')
              ? PtiloDownloadNotifyPhase.progress
              : null,
        };
    if (resolvedPhase == null) return;

    final progressKey = _downloadProgressNotifyKey(stableKey);
    final resultKey = _downloadResultNotifyKey(stableKey);
    final payload = VenireSystemNotifier.encodePayload(
      _prefix,
      '${taskId ?? ''}|${path ?? ''}',
    );
    final notifier = VenireSystemNotifier.instance;

    switch (resolvedPhase) {
      case PtiloDownloadNotifyPhase.progress:
        unawaited(
          notifier.showProgress(
            key: progressKey,
            title: message,
            body: title,
            payload: payload,
          ),
        );
      case PtiloDownloadNotifyPhase.completed:
        unawaited(() async {
          await notifier.cancel(progressKey);
          await notifier.showResult(
            key: resultKey,
            title: title,
            body: message,
            payload: payload,
            actions: const [
              VenireSystemNotificationAction(id: 'open', label: '打开'),
              VenireSystemNotificationAction(id: 'folder', label: '打开目录'),
            ],
          );
        }());
      case PtiloDownloadNotifyPhase.failed:
        unawaited(() async {
          await notifier.cancel(progressKey);
          await notifier.showResult(
            key: resultKey,
            title: title,
            body: message,
            payload: payload,
            actions: const [
              VenireSystemNotificationAction(id: 'retry', label: '重试'),
            ],
          );
        }());
      case PtiloDownloadNotifyPhase.cancelled:
        unawaited(notifier.cancel(progressKey));
    }
  }
}
