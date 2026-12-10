import 'package:flutter/material.dart';
import 'package:venire_design_system/venire_design_system.dart';
import 'package:venire_notifications/venire_notifications.dart';

import 'package:ptilo_flutter/features/settings/ptilo_settings_store.dart';

/// Ptilo 注册的应用内后台提示事项表（基于 `venire_notifications` 公用包）。
abstract final class PtiloNotifyTopics {
  static const syncRemoteOverwrite = VenireNotifyTopic(
    id: 'sync.remoteOverwrite',
    throttle: Duration(minutes: 10),
    label: '云同步覆盖本地设置',
    hint: '后台双向同步用远端值替换本地配置时提醒',
    icon: Icons.sync_problem_rounded,
  );

  static const syncAutoResult = VenireNotifyTopic(
    id: 'sync.autoResult',
    throttle: Duration(minutes: 10),
    label: '自动云同步状态',
    hint: '后台定时同步成功或失败时的轻量提示',
    icon: Icons.cloud_done_outlined,
  );

  static const resumeProgress = VenireNotifyTopic(
    id: 'feed.resumeProgress',
    throttle: Duration(seconds: 30),
    label: '阅读进度恢复与跨设备接力',
    hint: '返回信息流或切换设备时提示一键恢复上次阅读位置',
    icon: Icons.history_rounded,
  );

  static const downloadComplete = VenireNotifyTopic(
    id: 'download.complete',
    throttle: Duration(seconds: 60),
    label: '下载完成',
    hint: '作品或图集在后台下载完成后弹出提示',
    icon: Icons.download_done_rounded,
  );

  static const downloadFailed = VenireNotifyTopic(
    id: 'download.failed',
    throttle: Duration(seconds: 60),
    label: '下载失败',
    hint: '后台下载任务中断或出错时弹出提示',
    icon: Icons.download_outlined,
  );

  static const localRankingResult = VenireNotifyTopic(
    id: 'ranking.localResult',
    throttle: Duration(seconds: 30),
    label: '本地热度榜采集进度',
    hint: '离线采集预设榜单完成、暂停或出错时的后台提示',
    icon: Icons.local_fire_department_outlined,
  );

  static const List<VenireNotifyTopic> allAmbient = [
    syncRemoteOverwrite,
    syncAutoResult,
    resumeProgress,
    downloadComplete,
    downloadFailed,
    localRankingResult,
  ];
}

/// 将 `PtiloSettingsStore` 桥接到共享 `VenireNotifyGateway` 与 `VenireNotificationCenter`。
abstract final class PtiloNotificationBridge {
  static String topicSettingKey(String topicId) =>
      topicId == PtiloNotifyTopics.resumeProgress.id
      ? 'navigation.inAppNotifyResumeProgress'
      : 'notifications.topic.$topicId';

  static VenireNotifySettings readNotifySettings(PtiloSettingsStore store) {
    final enabled = store.boolValue(
      'navigation.inAppNotificationsEnabled',
      true,
    );
    final sessionMuted = store.boolValue(
      'navigation.inAppNotificationSessionMuted',
      false,
    );
    final overrides = <String, bool>{};
    for (final topic in PtiloNotifyTopics.allAmbient) {
      final value = store.boolValue(
        topicSettingKey(topic.id),
        topic.defaultEnabled,
      );
      if (value != topic.defaultEnabled) {
        overrides[topic.id] = value;
      }
    }
    return VenireNotifySettings(
      enabled: enabled,
      sessionMuted: sessionMuted,
      topicOverrides: Map<String, bool>.unmodifiable(overrides),
    );
  }

  static void setTopicEnabled(
    PtiloSettingsStore store,
    VenireNotifyTopic topic,
    bool enabled,
  ) {
    store.setValue(topicSettingKey(topic.id), enabled);
  }

  static void resetTopicsToDefault(PtiloSettingsStore store) {
    store.setValue('navigation.inAppNotificationsEnabled', true);
    store.setValue('navigation.inAppNotificationSessionMuted', false);
    for (final topic in PtiloNotifyTopics.allAmbient) {
      store.setValue(topicSettingKey(topic.id), topic.defaultEnabled);
    }
  }

  static VenireToastStyleConfig readToastStyleConfig(PtiloSettingsStore store) {
    final rawTopPos = store.stringValue(
      'navigation.topNotificationPosition',
      'TOP_BAR_OVERLAY',
    );
    final rawToastPos = store.stringValue('notifications.toast.position', '');
    final position = rawToastPos.isNotEmpty
        ? VenireToastPosition.fromStorage(rawToastPos)
        : VenireToastPosition.fromStorage(
            rawTopPos,
            fallback: VenireToastPosition.topRight,
          );
    final topInsetOffset =
        rawToastPos.isEmpty && rawTopPos.toUpperCase() == 'BELOW_TOP_BAR'
        ? 56.0
        : 0.0;
    final topDurationSec = store.intValue(
      'navigation.topNotificationDurationSeconds',
      0,
    );
    final explicitDurationMs = store.intValue(
      'notifications.toast.durationMs',
      -1,
    );
    final durationMs = explicitDurationMs >= 0
        ? explicitDurationMs
        : (topDurationSec > 0 ? topDurationSec * 1000 : 4000);

    return VenireToastStyleConfig(
      position: position,
      edgePadding: store.intValue('notifications.toast.edgePadding', 16),
      topInsetOffset: topInsetOffset,
      durationMs: durationMs,
      maxWidth: store.intValue('notifications.toast.maxWidth', 380),
      opacityPercent: store.intValue('notifications.toast.opacityPercent', 100),
      maxVisible: store.intValue('notifications.toast.maxVisible', 4),
      animationDurationMs: store.intValue(
        'notifications.toast.animationDurationMs',
        240,
      ),
      showProgressBar: store.boolValue(
        'notifications.toast.showProgressBar',
        true,
      ),
      showIcon: store.boolValue('notifications.toast.showIcon', true),
      showCloseButton: store.boolValue(
        'notifications.toast.showCloseButton',
        true,
      ),
    );
  }

  static void resetToastStyleToDefault(PtiloSettingsStore store) {
    store.setValue('notifications.toast.position', '');
    store.setValue('notifications.toast.edgePadding', 16);
    store.setValue('notifications.toast.durationMs', -1);
    store.setValue('notifications.toast.maxWidth', 380);
    store.setValue('notifications.toast.opacityPercent', 100);
    store.setValue('notifications.toast.maxVisible', 4);
    store.setValue('notifications.toast.animationDurationMs', 240);
    store.setValue('notifications.toast.showProgressBar', true);
    store.setValue('notifications.toast.showIcon', true);
    store.setValue('notifications.toast.showCloseButton', true);
  }

  /// 将 Ptilo 设置真源同步绑定到 [VenireNotifyGateway]。
  static void bindGateway(
    PtiloSettingsStore store, {
    VenireNotifyGateway? gateway,
  }) {
    final target = gateway ?? VenireNotifyGateway.instance;
    target.configure(
      allows: (topic) => readNotifySettings(store).allowsTopic(topic),
      isSessionMuted: () =>
          store.boolValue('navigation.inAppNotificationSessionMuted', false),
      styleResolver: () =>
          resolveVenireToastOverlaySpec(readToastStyleConfig(store)),
      onMuteForSession: () =>
          store.setValue('navigation.inAppNotificationSessionMuted', true),
    );
  }

  /// 将 Ptilo 设置真源同步到 [VenireNotificationCenter]。
  static void syncCenter(
    PtiloSettingsStore store,
    VenireNotificationCenter center,
  ) {
    final disabledChannels = <String>{
      if (!store.boolValue('navigation.inAppNotifyResumeProgress', true))
        VenireNotificationChannels.resumeProgress,
      if (!store.boolValue(
        topicSettingKey(PtiloNotifyTopics.syncAutoResult.id),
        true,
      ))
        VenireNotificationChannels.syncStatus,
    };
    center.updateConfig(
      enabled: store.boolValue('navigation.inAppNotificationsEnabled', true),
      sessionMuted: store.boolValue(
        'navigation.inAppNotificationSessionMuted',
        false,
      ),
      suppressDuplicateWhenClaimed: store.boolValue(
        'navigation.pulseHubSuppressDuplicatePopupWhenVisible',
        true,
      ),
      topPosition: VenireTopNotificationPosition.fromStorage(
        store.stringValue(
          'navigation.topNotificationPosition',
          'TOP_BAR_OVERLAY',
        ),
      ),
      durationSeconds: store.intValue(
        'navigation.topNotificationDurationSeconds',
        0,
      ),
      disabledChannels: disabledChannels,
    );
  }
}
