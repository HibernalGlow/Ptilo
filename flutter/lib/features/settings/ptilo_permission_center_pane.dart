import 'dart:async';
import 'dart:io';

import 'package:flutter/material.dart';
import 'package:flutter/services.dart';
import 'package:venire_design_system/venire_design_system.dart';

import 'ptilo_settings_control_stage.dart';

import 'package:venire_settings_kit/venire_settings_kit.dart';

import 'ptilo_settings_detail_scaffold.dart';

import 'package:ptilo_flutter/features/settings/ptilo_settings_l10n.dart';
import 'package:ptilo_flutter/features/settings/ptilo_settings_sections.dart';

const MethodChannel _ptiloFreyaPermissionChannel = MethodChannel(
  'com.hibernalglow.freya/store',
);

typedef PtiloPermissionStatusLoader = Future<Map<String, dynamic>?> Function();
typedef PtiloPermissionRequester = Future<bool> Function(String permission);

/// Ptilo 设置「权限中心」详情面板：
/// 展示 Android 核心系统权限实时状态，支持随时主动重新申请（例如覆盖安装后被跳过的
/// All Files Access / 所有文件访问权限），返回应用后自动刷新状态。
class PtiloPermissionCenterPane extends StatefulWidget {
  const PtiloPermissionCenterPane({
    super.key,
    this.onBack,
    this.isAndroidOverride,
    this.statusLoader,
    this.permissionRequester,
  });

  final VoidCallback? onBack;
  final bool? isAndroidOverride;
  final PtiloPermissionStatusLoader? statusLoader;
  final PtiloPermissionRequester? permissionRequester;

  @override
  State<PtiloPermissionCenterPane> createState() =>
      _PtiloPermissionCenterPaneState();
}

class _PtiloPermissionCenterPaneState extends State<PtiloPermissionCenterPane>
    with WidgetsBindingObserver {
  Map<String, dynamic>? _status;
  bool _loading = true;
  bool _awaitingReturn = false;
  String? _lastRequestedKey;

  bool get _isAndroid => widget.isAndroidOverride ?? Platform.isAndroid;

  @override
  void initState() {
    super.initState();
    WidgetsBinding.instance.addObserver(this);
    _refreshStatus(showFeedback: false);
  }

  @override
  void dispose() {
    WidgetsBinding.instance.removeObserver(this);
    super.dispose();
  }

  @override
  void didChangeAppLifecycleState(AppLifecycleState state) {
    if (state == AppLifecycleState.resumed && _awaitingReturn) {
      _awaitingReturn = false;
      _refreshStatus(showFeedback: true);
    }
  }

  Future<Map<String, dynamic>?> _fetchStatus() async {
    if (widget.statusLoader != null) {
      return widget.statusLoader!();
    }
    if (!_isAndroid) {
      final home =
          Platform.environment['HOME'] ?? Platform.environment['USERPROFILE'];
      final defaultRoot = home == null ? '~/.freya' : '$home/.freya';
      return <String, dynamic>{
        'platform': Platform.operatingSystem,
        'freyaRoot': defaultRoot,
        'allFilesAccess': true,
        'notifications': true,
        'storage': true,
        'batteryOptimization': true,
        'installPackages': true,
      };
    }
    try {
      final map = await _ptiloFreyaPermissionChannel
          .invokeMapMethod<String, dynamic>('getPermissionStatus')
          .timeout(const Duration(seconds: 3));
      if (map != null) return map;
    } on MissingPluginException {
      // 兼容旧宿主通道。
    } on PlatformException {
      // 回退至基础上下文查询。
    } on TimeoutException {
      // 回退至基础上下文查询。
    }
    try {
      final fallback = await _ptiloFreyaPermissionChannel
          .invokeMapMethod<String, dynamic>('getPlatformFreyaContext')
          .timeout(const Duration(seconds: 2));
      if (fallback != null) {
        final hasStorage = fallback['hasStoragePermission'] == true;
        return <String, dynamic>{
          'platform': 'android',
          'sdkInt': fallback['sdkInt'],
          'freyaRoot': fallback['freyaRoot'],
          'allFilesAccess': hasStorage,
          'storage': hasStorage,
        };
      }
    } catch (_) {}
    return null;
  }

  Future<void> _refreshStatus({required bool showFeedback}) async {
    if (mounted) {
      setState(() => _loading = true);
    }
    final previousAllFiles = _status?['allFilesAccess'] == true;
    final next = await _fetchStatus();
    if (!mounted) return;
    setState(() {
      _status = next;
      _loading = false;
    });
    if (!showFeedback) return;
    final nowAllFiles = next?['allFilesAccess'] == true;
    if (!previousAllFiles && nowAllFiles) {
      VenireToast.show(
        context,
        ptiloL10n(
          context,
          '已授予「所有文件访问权限」，共享存储状态已更新',
          'All Files Access granted and status refreshed',
        ),
        tone: VenireTone.success,
      );
    } else if (_lastRequestedKey == 'allFilesAccess' && !nowAllFiles) {
      VenireToast.show(
        context,
        ptiloL10n(
          context,
          '尚未授予「所有文件访问权限」，可随时再次点击申请',
          'All Files Access is still not granted. You can request it again anytime.',
        ),
        tone: VenireTone.warning,
      );
    }
  }

  Future<void> _requestPermission(String permission) async {
    _lastRequestedKey = permission;
    _awaitingReturn = true;
    bool launched = false;
    if (widget.permissionRequester != null) {
      launched = await widget.permissionRequester!(permission);
    } else if (_isAndroid) {
      try {
        launched =
            await _ptiloFreyaPermissionChannel
                .invokeMethod<bool>('requestPermission', <String, dynamic>{
                  'permission': permission,
                })
                .timeout(const Duration(seconds: 3)) ??
            false;
      } on MissingPluginException {
        if (permission == 'allFilesAccess') {
          launched =
              await _ptiloFreyaPermissionChannel
                  .invokeMethod<bool>('requestManageExternalStorage')
                  .timeout(const Duration(seconds: 3)) ??
              false;
        }
      } catch (_) {
        if (permission == 'allFilesAccess') {
          try {
            launched =
                await _ptiloFreyaPermissionChannel
                    .invokeMethod<bool>('requestManageExternalStorage')
                    .timeout(const Duration(seconds: 3)) ??
                false;
          } catch (_) {}
        }
      }
    }
    if (!mounted) return;
    if (!launched && _isAndroid) {
      _awaitingReturn = false;
      VenireToast.show(
        context,
        ptiloL10n(
          context,
          '无法自动打开系统权限页，请手动前往系统设置',
          'Could not open system permission settings automatically',
        ),
        tone: VenireTone.warning,
      );
    }
  }

  Widget _statusPill(BuildContext context, bool? granted) {
    final scheme = Theme.of(context).colorScheme;
    final tt = Theme.of(context).textTheme;
    final isGranted = granted == true;
    final isUnknown = granted == null;
    final bg = !_isAndroid || isGranted
        ? scheme.primaryContainer
        : isUnknown
        ? scheme.surfaceContainerHighest
        : scheme.errorContainer;
    final fg = !_isAndroid || isGranted
        ? scheme.onPrimaryContainer
        : isUnknown
        ? scheme.onSurfaceVariant
        : scheme.onErrorContainer;
    final label = !_isAndroid
        ? ptiloL10n(context, '无需申请', 'Not Required')
        : isGranted
        ? ptiloL10n(context, '已授予', 'Granted')
        : isUnknown
        ? ptiloL10n(context, '未知', 'Unknown')
        : ptiloL10n(context, '未授予', 'Not Granted');

    return Container(
      padding: const EdgeInsets.symmetric(horizontal: 10, vertical: 3),
      decoration: BoxDecoration(
        color: bg,
        borderRadius: BorderRadius.circular(999),
      ),
      child: Text(
        label,
        style: tt.labelSmall?.copyWith(color: fg, fontWeight: FontWeight.w800),
      ),
    );
  }

  Widget _buildPermissionTile(
    BuildContext context, {
    required int index,
    required int count,
    required String permissionKey,
    required IconData icon,
    required String title,
    required String subtitle,
    required bool? granted,
  }) {
    final scheme = Theme.of(context).colorScheme;
    final tt = Theme.of(context).textTheme;
    final isGranted = granted == true;
    return PtiloSegmentedTile(
      key: ValueKey('ptilo_permission_tile_$permissionKey'),
      index: index,
      count: count,
      child: Row(
        crossAxisAlignment: CrossAxisAlignment.center,
        children: [
          VenireAutoGlyphIcon.fromIconData(
            icon,
            size: 22,
            color: scheme.primary,
          ),
          const SizedBox(width: 14),
          Expanded(
            child: Column(
              crossAxisAlignment: CrossAxisAlignment.start,
              children: [
                Wrap(
                  spacing: 8,
                  runSpacing: 4,
                  crossAxisAlignment: WrapCrossAlignment.center,
                  children: [
                    Text(
                      title,
                      style: tt.titleSmall?.copyWith(
                        fontWeight: FontWeight.w700,
                      ),
                    ),
                    _statusPill(context, granted),
                  ],
                ),
                const SizedBox(height: 3),
                Text(
                  subtitle,
                  style: tt.bodySmall?.copyWith(color: scheme.onSurfaceVariant),
                ),
              ],
            ),
          ),
          if (_isAndroid) ...[
            const SizedBox(width: 12),
            isGranted
                ? FilledButton.tonal(
                    key: ValueKey('ptilo_permission_detail_btn_$permissionKey'),
                    onPressed: _loading
                        ? null
                        : () => _requestPermission(permissionKey),
                    child: Text(ptiloL10n(context, '管理', 'Manage')),
                  )
                : FilledButton(
                    key: ValueKey('ptilo_permission_detail_btn_$permissionKey'),
                    onPressed: _loading
                        ? null
                        : () => _requestPermission(permissionKey),
                    child: Text(ptiloL10n(context, '申请权限', 'Grant')),
                  ),
          ],
        ],
      ),
    );
  }

  @override
  Widget build(BuildContext context) {
    final scheme = Theme.of(context).colorScheme;
    final tt = Theme.of(context).textTheme;
    final status = _status;
    final freyaRoot =
        (status?['freyaRoot'] as String?) ?? '/storage/emulated/0/.freya';

    final allFiles = status?['allFilesAccess'] as bool?;
    final storage = status?['storage'] as bool?;
    final notifications = status?['notifications'] as bool?;
    final battery = status?['batteryOptimization'] as bool?;
    final installPackages = status?['installPackages'] as bool?;

    final coreItems = [
      allFiles,
      storage,
      notifications,
      battery,
      installPackages,
    ];
    final knownCount = coreItems.where((e) => e != null).length;
    final grantedCount = coreItems.where((e) => e == true).length;

    final s = ptiloSettingTranslations(context).ptilo;
    String countGranted(List<bool?> values) {
      if (!_isAndroid) return s.stage_unavailable;
      if (values.every((value) => value == null)) return s.stage_pending;
      return '${values.where((value) => value == true).length}/${values.length}';
    }

    Widget statusAction(String key, String label, IconData icon, bool? value) {
      final state = !_isAndroid
          ? s.stage_unavailable
          : switch (value) {
              true => s.stage_granted,
              false => s.stage_denied,
              null => s.stage_pending,
            };
      return ActionChip(
        key: ValueKey('ptilo_permission_btn_$key'),
        avatar: Icon(value == true ? Icons.check_circle_rounded : icon),
        tooltip: '$label · $state',
        label: Text(label),
        onPressed: _isAndroid && !_loading
            ? () => _requestPermission(key)
            : null,
      );
    }

    return VenireExpressiveThemeBridge(
      child: PtiloSettingsDetailScrollScaffold(
        section: PtiloSettingSection.permissions,
        backgroundColor: ptiloSettingsPaneBackground(scheme),
        scrollViewKey: const ValueKey('settings_pane_permissions'),
        header: PtiloSettingsPaneHeader(
          section: PtiloSettingSection.permissions,
          onBack: widget.onBack,
        ),
        children: [
          PtiloSettingsControlStage(
            name: 'permissions',
            expandInline: true,
            actions: {
              'permissions.storage': Wrap(
                spacing: 4,
                children: [
                  statusAction(
                    'allFilesAccess',
                    s.stage_files,
                    Icons.folder_open_rounded,
                    allFiles,
                  ),
                  statusAction(
                    'storage',
                    s.stage_media,
                    Icons.photo_library_rounded,
                    storage,
                  ),
                ],
              ),
              'permissions.background': Wrap(
                spacing: 4,
                children: [
                  statusAction(
                    'notifications',
                    s.stage_notify,
                    Icons.notifications_rounded,
                    notifications,
                  ),
                  statusAction(
                    'batteryOptimization',
                    s.stage_battery,
                    Icons.battery_saver_rounded,
                    battery,
                  ),
                  statusAction(
                    'installPackages',
                    s.stage_install,
                    Icons.install_mobile_rounded,
                    installPackages,
                  ),
                ],
              ),
            },
            preview: M3ECard(
              variant: M3ECardVariant.filled,
              color: ptiloSettingsCardBackground(scheme),
              borderRadius: BorderRadius.circular(24),
              elevation: 0,
              padding: const EdgeInsets.all(16),
              child: Material(
                type: MaterialType.transparency,
                child: Column(
                  crossAxisAlignment: CrossAxisAlignment.start,
                  children: [
                    Row(
                      children: [
                        Stack(
                          alignment: Alignment.center,
                          children: [
                            if (_isAndroid && knownCount > 0)
                              SizedBox.square(
                                dimension: 48,
                                child: CircularProgressIndicator(
                                  value: grantedCount / knownCount,
                                  backgroundColor:
                                      scheme.surfaceContainerHighest,
                                ),
                              ),
                            GlyphIcon(
                              AppGlyphs.shield,
                              fill: 1.0,
                              size: 22,
                              color: scheme.primary,
                            ),
                          ],
                        ),
                        const SizedBox(width: 10),
                        Expanded(
                          child: Text(
                            _isAndroid
                                ? ptiloL10n(
                                    context,
                                    'Android 权限状态总览（已授予 $grantedCount/${knownCount == 0 ? 5 : knownCount}）',
                                    'Android Permissions ($grantedCount/${knownCount == 0 ? 5 : knownCount} Granted)',
                                  )
                                : ptiloL10n(
                                    context,
                                    '当前平台无需额外申请 Android 运行时权限',
                                    'No Android runtime permissions required on this platform',
                                  ),
                            style: tt.titleSmall?.copyWith(
                              fontWeight: FontWeight.w800,
                            ),
                          ),
                        ),
                      ],
                    ),
                    const SizedBox(height: 10),
                    Row(
                      children: [
                        Expanded(
                          child: VenirePreviewTarget(
                            id: 'permissions.storage',
                            child: Container(
                              padding: const EdgeInsets.symmetric(
                                horizontal: 10,
                                vertical: 8,
                              ),
                              decoration: BoxDecoration(
                                color: scheme.surfaceContainerHighest
                                    .withValues(alpha: 0.6),
                                borderRadius: BorderRadius.circular(14),
                              ),
                              child: Row(
                                children: [
                                  Icon(
                                    Icons.folder_rounded,
                                    size: 16,
                                    color: scheme.primary,
                                  ),
                                  const SizedBox(width: 6),
                                  Expanded(
                                    child: Text(
                                      s.settings_storage,
                                      maxLines: 1,
                                      overflow: TextOverflow.ellipsis,
                                      style: tt.labelMedium?.copyWith(
                                        fontWeight: FontWeight.w700,
                                      ),
                                    ),
                                  ),
                                  Text(
                                    countGranted([allFiles, storage]),
                                    style: tt.labelSmall?.copyWith(
                                      fontWeight: FontWeight.w800,
                                      color: scheme.primary,
                                    ),
                                  ),
                                ],
                              ),
                            ),
                          ),
                        ),
                        const SizedBox(width: 8),
                        Expanded(
                          child: VenirePreviewTarget(
                            id: 'permissions.background',
                            child: Container(
                              padding: const EdgeInsets.symmetric(
                                horizontal: 10,
                                vertical: 8,
                              ),
                              decoration: BoxDecoration(
                                color: scheme.surfaceContainerHighest
                                    .withValues(alpha: 0.6),
                                borderRadius: BorderRadius.circular(14),
                              ),
                              child: Row(
                                children: [
                                  Icon(
                                    Icons.notifications_rounded,
                                    size: 16,
                                    color: scheme.secondary,
                                  ),
                                  const SizedBox(width: 6),
                                  Expanded(
                                    child: Text(
                                      s.settings_background,
                                      maxLines: 1,
                                      overflow: TextOverflow.ellipsis,
                                      style: tt.labelMedium?.copyWith(
                                        fontWeight: FontWeight.w700,
                                      ),
                                    ),
                                  ),
                                  Text(
                                    countGranted([
                                      notifications,
                                      battery,
                                      installPackages,
                                    ]),
                                    style: tt.labelSmall?.copyWith(
                                      fontWeight: FontWeight.w800,
                                      color: scheme.secondary,
                                    ),
                                  ),
                                ],
                              ),
                            ),
                          ),
                        ),
                      ],
                    ),
                    const SizedBox(height: 6),
                    Text(
                      ptiloL10n(
                        context,
                        '共享目录：$freyaRoot · 覆盖安装或跳过首启弹窗后，可在此随时主动重新申请。',
                        'Shared root: $freyaRoot · Re-request skipped or revoked permissions anytime.',
                      ),
                      style: tt.bodySmall?.copyWith(
                        color: scheme.onSurfaceVariant,
                      ),
                    ),
                    const SizedBox(height: 12),
                    Wrap(
                      spacing: 8,
                      runSpacing: 8,
                      children: [
                        FilledButton.tonalIcon(
                          key: const ValueKey('ptilo_permission_refresh_btn'),
                          onPressed: _loading
                              ? null
                              : () => _refreshStatus(showFeedback: true),
                          icon: const GlyphIcon(AppGlyphs.refresh, size: 16),
                          label: Text(ptiloL10n(context, '刷新状态', 'Refresh')),
                        ),
                        if (_isAndroid)
                          OutlinedButton.icon(
                            key: const ValueKey(
                              'ptilo_permission_app_settings_btn',
                            ),
                            onPressed: _loading
                                ? null
                                : () => _requestPermission('appSettings'),
                            icon: const GlyphIcon(
                              AppGlyphs.settings,
                              fill: 1.0,
                              size: 16,
                            ),
                            label: Text(
                              ptiloL10n(
                                context,
                                '打开系统应用设置',
                                'System App Settings',
                              ),
                            ),
                          ),
                      ],
                    ),
                  ],
                ),
              ),
            ),
            panels: [
              (
                id: 'permissions.storage',
                icon: Icons.folder_rounded,
                title: s.settings_storage,
                value: countGranted([allFiles, storage]),
                child: Column(
                  children: [
                    _buildPermissionTile(
                      context,
                      index: 0,
                      count: 2,
                      permissionKey: 'allFilesAccess',
                      icon: Icons.folder_special_rounded,
                      title: ptiloL10n(
                        context,
                        '所有文件访问权限 (All Files Access)',
                        'All Files Access',
                      ),
                      subtitle: ptiloL10n(
                        context,
                        '读写 $freyaRoot 共享目录、自定义下载路径，并与 Rossi / Venire 互通配置。',
                        'Read/write $freyaRoot shared root, custom downloads, and sync with Rossi / Venire.',
                      ),
                      granted: allFiles,
                    ),
                    _buildPermissionTile(
                      context,
                      index: 1,
                      count: 2,
                      permissionKey: 'storage',
                      icon: Icons.photo_library_rounded,
                      title: ptiloL10n(context, '媒体与存储权限', 'Media & Storage'),
                      subtitle: ptiloL10n(
                        context,
                        '保存插画、动图与导出本地作品文件。',
                        'Save illustrations, Ugoira animations, and local exports.',
                      ),
                      granted: storage,
                    ),
                  ],
                ),
              ),
              (
                id: 'permissions.background',
                icon: Icons.notifications_rounded,
                title: s.settings_background,
                value: countGranted([notifications, battery, installPackages]),
                child: Column(
                  children: [
                    _buildPermissionTile(
                      context,
                      index: 0,
                      count: 3,
                      permissionKey: 'notifications',
                      icon: Icons.notifications_active_rounded,
                      title: ptiloL10n(context, '通知权限', 'Notifications'),
                      subtitle: ptiloL10n(
                        context,
                        '用于下载队列进度与同步状态通知。',
                        'Download queue progress and sync status notifications.',
                      ),
                      granted: notifications,
                    ),
                    _buildPermissionTile(
                      context,
                      index: 1,
                      count: 3,
                      permissionKey: 'batteryOptimization',
                      icon: Icons.battery_charging_full_rounded,
                      title: ptiloL10n(
                        context,
                        '忽略电池优化',
                        'Ignore Battery Optimizations',
                      ),
                      subtitle: ptiloL10n(
                        context,
                        '减少后台下载与云同步在息屏时被系统终止。',
                        'Prevent background downloads and cloud sync from being killed.',
                      ),
                      granted: battery,
                    ),
                    _buildPermissionTile(
                      context,
                      index: 2,
                      count: 3,
                      permissionKey: 'installPackages',
                      icon: Icons.system_update_rounded,
                      title: ptiloL10n(
                        context,
                        '安装未知应用',
                        'Install Unknown Apps',
                      ),
                      subtitle: ptiloL10n(
                        context,
                        '允许应用内更新完成后直接拉起 APK 安装器。',
                        'Allow in-app update installer to launch APK installation.',
                      ),
                      granted: installPackages,
                    ),
                  ],
                ),
              ),
            ],
          ),
        ],
      ),
    );
  }
}
