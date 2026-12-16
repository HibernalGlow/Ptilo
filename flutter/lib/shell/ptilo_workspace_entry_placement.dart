import 'package:ptilo_flutter/features/settings/ptilo_settings_store.dart';

/// 工作空间（站点）切换入口的摆位。
///
/// 入口有两个宿主：
/// - [header]：顶栏左侧标题标签（移动端左上角标签 / 桌面端顶栏标题与侧栏头部）；
/// - [dock]：底栏右侧（移动端悬浮球 / 桌面端右下角悬浮球）。
///
/// 默认只保留 [header]：左上角标签已经能打开切换器，底栏右侧入口默认关闭。
/// 桌面端与移动端分别读取各自的设置键，互不影响。
enum PtiloWorkspaceEntryPlacement {
  header('HEADER'),
  dock('DOCK'),
  both('BOTH'),
  hidden('HIDDEN');

  const PtiloWorkspaceEntryPlacement(this.storageValue);

  final String storageValue;

  /// 是否显示顶栏 / 侧栏标题入口。
  bool get showsHeader => this == header || this == both;

  /// 是否显示底栏右侧 / 右下角悬浮入口。
  bool get showsDock => this == dock || this == both;

  static PtiloWorkspaceEntryPlacement fromStorage(String? raw) {
    final normalized = (raw ?? '').trim().toUpperCase();
    return switch (normalized) {
      'HEADER' ||
      'TITLE' ||
      'TITLE_BAR' ||
      'SIDEBAR' => PtiloWorkspaceEntryPlacement.header,
      'DOCK' ||
      'BOTTOM_DOCK' ||
      'DOCK_RIGHT' => PtiloWorkspaceEntryPlacement.dock,
      'BOTH' || 'ALL' => PtiloWorkspaceEntryPlacement.both,
      'HIDDEN' || 'NONE' || 'OFF' => PtiloWorkspaceEntryPlacement.hidden,
      _ => PtiloWorkspaceEntryPlacement.header,
    };
  }
}

/// 移动端工作空间入口摆位设置键。
const String kPtiloWorkspaceEntryPlacementMobileKey =
    'navigation.workspaceEntryPlacementMobile';

/// 桌面端工作空间入口摆位设置键。
const String kPtiloWorkspaceEntryPlacementDesktopKey =
    'navigation.workspaceEntryPlacementDesktop';

/// 解析指定形态下的工作空间入口摆位（缺省回退 [PtiloWorkspaceEntryPlacement.header]）。
PtiloWorkspaceEntryPlacement resolvePtiloWorkspaceEntryPlacement(
  PtiloSettingsStore? settingsStore, {
  required bool mobile,
}) {
  final key = mobile
      ? kPtiloWorkspaceEntryPlacementMobileKey
      : kPtiloWorkspaceEntryPlacementDesktopKey;
  return PtiloWorkspaceEntryPlacement.fromStorage(
    settingsStore?.stringValue(key, ''),
  );
}

/// 后台保活站点上限设置键（超出后按 LRU + 内存水位自动墓碑回收）。
const String kPtiloMaxLiveSitesKey = 'navigation.maxLiveSites';
const int kPtiloMinLiveSites = 1;
const int kPtiloMaxLiveSites = 8;
const int kPtiloDefaultLiveSites = 4;

/// 解析后台保活站点上限（默认 4，范围 1..8）。
int resolvePtiloMaxLiveSites(PtiloSettingsStore? settingsStore) {
  final raw = settingsStore?.intValue(
    kPtiloMaxLiveSitesKey,
    kPtiloDefaultLiveSites,
  );
  return (raw ?? kPtiloDefaultLiveSites).clamp(
    kPtiloMinLiveSites,
    kPtiloMaxLiveSites,
  );
}
