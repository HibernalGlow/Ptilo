import 'package:flutter/widgets.dart';

/// 云同步按钮的四个可视状态。
enum PtiloSyncPhase { idle, syncing, success, failure }

/// 顶栏云同步指示器共享的状态快照。
@immutable
class PtiloSyncStatus {
  const PtiloSyncStatus({
    this.phase = PtiloSyncPhase.idle,
    this.pendingCount = 0,
    this.configured = false,
  });

  final PtiloSyncPhase phase;

  /// 相对上次同步基线尚未上传的记录数。
  final int pendingCount;

  /// 是否已配置 WebDAV / GitHub 云端同步。
  final bool configured;

  @override
  bool operator ==(Object other) =>
      other is PtiloSyncStatus &&
      other.phase == phase &&
      other.pendingCount == pendingCount &&
      other.configured == configured;

  @override
  int get hashCode => Object.hash(phase, pendingCount, configured);
}

/// 把控制器里的同步状态挂到页面树上，供顶栏同步图标原地读取，
/// 避免每个页面各自转发一份同步状态。
class PtiloSyncStatusScope extends InheritedWidget {
  const PtiloSyncStatusScope({
    super.key,
    required this.status,
    required super.child,
  });

  final PtiloSyncStatus status;

  static PtiloSyncStatus of(BuildContext context) =>
      context
          .dependOnInheritedWidgetOfExactType<PtiloSyncStatusScope>()
          ?.status ??
      const PtiloSyncStatus();

  @override
  bool updateShouldNotify(PtiloSyncStatusScope oldWidget) =>
      oldWidget.status != status;
}
