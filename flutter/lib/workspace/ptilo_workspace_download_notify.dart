part of 'ptilo_workspace_controller.dart';

/// 下载事件 → 系统通知（进度 / 完成 / 失败）与通知点击路由。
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
          await PtiloDownloadOpener.openDirectory(path);
        default:
          if (path.isNotEmpty) await PtiloDownloadOpener.openFile(path);
      }
    });
  }

  /// 用系统默认应用打开已下载文件；失败时提示原因。
  Future<bool> openDownloadedFile(String path) async {
    final outcome = await PtiloDownloadOpener.openFile(path);
    if (!outcome.ok) {
      _notifyDownloadStatus("无法打开", outcome.reason ?? "", tone: VenireTone.error);
    }
    return outcome.ok;
  }

  /// 由 `_notifyDownloadStatus` 调用：按语气映射为系统通知。
  void _pushSystemDownload(
    String title,
    String message,
    VenireTone tone, {
    String? taskId,
    String? path,
  }) {
    _ensureDownloadNotifyHandler();
    final key = 'ptilo.download:${taskId ?? message}';
    final payload = VenireSystemNotifier.encodePayload(
      _prefix,
      '${taskId ?? ''}|${path ?? ''}',
    );
    final notifier = VenireSystemNotifier.instance;
    switch (tone) {
      case VenireTone.success:
        unawaited(notifier.showResult(
          key: key,
          title: title,
          body: message,
          payload: payload,
          actions: const [
            VenireSystemNotificationAction(id: 'open', label: '打开'),
            VenireSystemNotificationAction(id: 'folder', label: '打开目录'),
          ],
        ));
      case VenireTone.error:
        unawaited(notifier.showResult(
          key: key,
          title: title,
          body: message,
          payload: payload,
          actions: const [
            VenireSystemNotificationAction(id: 'retry', label: '重试'),
          ],
        ));
      default:
        if (title == '开始下载') {
          unawaited(notifier.showProgress(
            key: key,
            title: message,
            body: title,
            payload: payload,
          ));
        }
    }
  }
}
