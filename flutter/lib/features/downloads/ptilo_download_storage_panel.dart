import 'package:file_selector/file_selector.dart';
import 'package:flutter/foundation.dart';
import 'package:flutter/material.dart';
import 'package:ptilo_bridge/ptilo_bridge.dart';
import 'package:ptilo_flutter/features/downloads/ptilo_download_migration_wizard_dialog.dart';
import 'package:ptilo_flutter/features/settings/ptilo_settings_l10n.dart';
import 'package:ptilo_flutter/features/settings/ptilo_settings_sections.dart';
import 'package:ptilo_flutter/features/settings/ptilo_settings_store.dart';
import 'package:venire_design_system/venire_design_system.dart';
import 'package:venire_settings_kit/venire_settings_kit.dart';

part 'ptilo_download_storage_tiles.dart';

/// Freya 可见下载域、多根目录注册表、一键迁移与 Android `.nomedia` 相册可见性管理面板。
class PtiloDownloadStoragePanel extends StatefulWidget {
  const PtiloDownloadStoragePanel({
    super.key,
    required this.coreClient,
    required this.settingsStore,
    this.platformStorageBridge = const FreyaPlatformStorageBridge(),
    this.onPickDesktopDirectory,
    this.onActiveRootPathChanged,
    this.isAndroidOverride,
  });

  final PtiloCoreClient coreClient;
  final PtiloSettingsStore settingsStore;
  final FreyaPlatformStorageBridge platformStorageBridge;
  final Future<String?> Function()? onPickDesktopDirectory;
  final ValueChanged<String>? onActiveRootPathChanged;
  final bool? isAndroidOverride;

  @override
  State<PtiloDownloadStoragePanel> createState() =>
      _PtiloDownloadStoragePanelState();
}

class _PtiloDownloadStoragePanelState extends State<PtiloDownloadStoragePanel> {
  FreyaDownloadRootsSnapshot? _snapshot;
  List<FreyaNomediaEntry> _nomediaEntries = const [];
  bool _loading = true;
  bool _mutating = false;
  String? _error;
  String? _statusNotice;

  bool get _isAndroid =>
      widget.isAndroidOverride ??
      (!kIsWeb && defaultTargetPlatform == TargetPlatform.android);

  @override
  void initState() {
    super.initState();
    _reload();
  }

  Future<void> _reload() async {
    setState(() {
      _loading = true;
      _error = null;
    });
    try {
      final results = await Future.wait([
        widget.coreClient.getDownloadRootsSnapshot(),
        widget.coreClient.listNomediaEntries(),
      ]);
      if (!mounted) return;
      setState(() {
        _snapshot = results[0] as FreyaDownloadRootsSnapshot;
        _nomediaEntries = results[1] as List<FreyaNomediaEntry>;
        _loading = false;
      });
    } catch (e) {
      if (!mounted) return;
      setState(() {
        _error = '$e';
        _loading = false;
      });
    }
  }

  Future<void> _runMutation(
    Future<void> Function() action, {
    String? successNotice,
  }) async {
    if (_mutating) return;
    setState(() {
      _mutating = true;
      _error = null;
      _statusNotice = null;
    });
    try {
      await action();
      if (!mounted) return;
      setState(() {
        _mutating = false;
        _statusNotice ??= successNotice;
      });
    } catch (e) {
      if (!mounted) return;
      setState(() {
        _mutating = false;
        _error = '$e';
      });
    }
  }

  Future<void> _setDeliveryMode(FreyaDownloadDeliveryMode mode) => _runMutation(
    () async {
      final updated = await widget.coreClient.setDownloadDeliveryMode(mode);
      if (!mounted) return;
      setState(() => _snapshot = updated);
    },
    successNotice: ptiloL10n(context, '已更新下载交付模式', 'Delivery mode updated'),
  );

  Future<void> _setAndroidUnified(bool unified) => _runMutation(
    () async {
      if (unified && _isAndroid) {
        await _prepareUnifiedDirectory();
        if (!mounted) return;
      }
      final updated = await widget.coreClient.setAndroidUnifiedDownloads(
        unified,
      );
      if (!mounted) return;
      setState(() => _snapshot = updated);
    },
    successNotice: ptiloL10n(
      context,
      '已更新 Android MediaStore 目录布局',
      'Android MediaStore layout updated',
    ),
  );

  Future<void> _activateRoot(FreyaDownloadRootEntry root) => _runMutation(
    () async {
      final updated = await widget.coreClient.setActiveDownloadRoot(
        root.rootId,
      );
      if (root.kind == FreyaDownloadRootKind.fsPath &&
          root.location.isNotEmpty) {
        await widget.settingsStore.setValue('download.dir', root.location);
        widget.onActiveRootPathChanged?.call(root.location);
      }
      final nomedia = await widget.coreClient.listNomediaEntries();
      if (!mounted) return;
      setState(() {
        _snapshot = updated;
        _nomediaEntries = nomedia;
      });
    },
    successNotice: ptiloL10n(
      context,
      '已切换当前下载目录（历史目录作品仍可直接读取）',
      'Active download root switched (historical assets remain readable)',
    ),
  );

  Future<void> _pickAndRegisterDesktopRoot() async {
    final picker = widget.onPickDesktopDirectory ?? () => getDirectoryPath();
    final path = await picker();
    if (path == null || path.trim().isEmpty || !mounted) return;
    final cleanPath = path.trim();
    final baseName =
        cleanPath
            .split(RegExp(r'[\\/]'))
            .where((s) => s.isNotEmpty)
            .lastOrNull ??
        cleanPath;
    final rootId = 'custom_${DateTime.now().millisecondsSinceEpoch}';
    await _runMutation(
      () async {
        final updated = await widget.coreClient.registerDownloadRoot(
          rootId: rootId,
          label: baseName,
          kind: FreyaDownloadRootKind.fsPath,
          location: cleanPath,
          setActive: true,
        );
        await widget.settingsStore.setValue('download.dir', cleanPath);
        widget.onActiveRootPathChanged?.call(cleanPath);
        final nomedia = await widget.coreClient.listNomediaEntries();
        if (!mounted) return;
        setState(() {
          _snapshot = updated;
          _nomediaEntries = nomedia;
        });
      },
      successNotice: ptiloL10n(
        context,
        '已添加并切换到自定义下载目录',
        'Custom download root added & activated',
      ),
    );
  }

  Future<void> _pickAndRegisterSafRoot() async {
    if (_mutating) return;
    setState(() {
      _mutating = true;
      _error = null;
      _statusNotice = null;
    });
    FreyaSafTreeSelection? picked;
    try {
      picked = await widget.platformStorageBridge.pickSafTree();
    } catch (e) {
      if (mounted) {
        setState(() {
          _mutating = false;
          _error = 'SAF 授权失败：$e';
        });
      }
      return;
    }
    if (!mounted) return;
    final selection = picked;
    setState(() => _mutating = false);
    if (selection == null || !mounted) return;
    if (!selection.permissionOk) {
      setState(() => _error = '系统未返回可持久化的读写授权，请重新选择目录。');
      return;
    }
    final rootId = 'saf_${DateTime.now().millisecondsSinceEpoch}';
    await _runMutation(
      () async {
        final updated = await widget.coreClient.registerDownloadRoot(
          rootId: rootId,
          label: selection.displayName,
          kind: FreyaDownloadRootKind.androidSafTree,
          location: selection.treeUri,
          treeUri: selection.treeUri,
          setActive: true,
        );
        if (!mounted) return;
        setState(() => _snapshot = updated);
      },
      successNotice: ptiloL10n(
        context,
        '已持久化授权并切换到 SAF 目录',
        'SAF directory authorized & activated',
      ),
    );
  }

  Future<void> _createUnifiedDownloadDirectory() => _runMutation(() async {
    await _prepareUnifiedDirectory(showNotice: true);
  });

  Future<bool> _prepareUnifiedDirectory({bool showNotice = false}) async {
    final strings = ptiloSettingTranslations(context).ptilo;
    final target =
        _snapshot?.androidMediaStoreTargets['document'] ??
        'Download/Freya/ptilo';
    final directory = await widget.platformStorageBridge
        .prepareMediaStoreDirectory(target);
    if (!mounted) return false;
    if (directory == null || directory.relativePath != target) {
      throw StateError(strings.download_folder_unavailable);
    }
    final path = directory.writablePath;
    if (path == null) {
      setState(
        () => _statusNotice = strings.download_migration_needs_access(
          path: target,
        ),
      );
      return false;
    }

    final roots = await widget.coreClient.getDownloadRootsSnapshot();
    if (!mounted) return false;
    final existing = roots.roots
        .where(
          (root) =>
              root.kind == FreyaDownloadRootKind.fsPath &&
              root.location == path,
        )
        .firstOrNull;
    // Reuse the previous ID so repeated checks keep historical references intact.
    final updated = existing != null && existing.permissionOk
        ? roots
        : await widget.coreClient.registerDownloadRoot(
            rootId: existing?.rootId ?? 'android_public_ptilo',
            label: existing?.label ?? target,
            location: path,
            setActive: false,
          );
    if (!mounted) return false;
    setState(() {
      _snapshot = updated;
      if (showNotice) {
        _statusNotice = strings.download_folder_ready(path: target);
      }
    });
    final entries = await widget.coreClient.listNomediaEntries();
    if (!mounted) return false;
    setState(() => _nomediaEntries = entries);
    return true;
  }

  Future<void> _verifySafHealth(FreyaDownloadRootEntry root) => _runMutation(
    () async {
      final ok = await widget.platformStorageBridge.checkSafPermission(
        root.location,
      );
      final updated = await widget.coreClient.updateDownloadRootHealth(
        rootId: root.rootId,
        permissionOk: ok,
      );
      if (!mounted) return;
      setState(() => _snapshot = updated);
    },
    successNotice: ptiloL10n(
      context,
      '已完成 SAF 持久化权限健康检查',
      'SAF permission health checked',
    ),
  );

  Future<void> _toggleNomedia(FreyaNomediaEntry entry, bool hidden) =>
      _runMutation(() async {
        final result = await widget.coreClient.setDirectoryNomedia(
          path: entry.path,
          hidden: hidden,
        );
        var rescanned = false;
        if (result.needsMediaRescan) {
          final count = await widget.platformStorageBridge.rescanMediaPaths([
            result.path,
          ]);
          rescanned = count > 0;
        }
        final refreshed = await widget.coreClient.listNomediaEntries();
        if (!mounted) return;
        setState(() {
          _nomediaEntries = refreshed;
          _statusNotice = result.needsMediaRescan
              ? (rescanned
                    ? ptiloL10n(
                        context,
                        '已更新 .nomedia 并触发系统媒体库重扫',
                        '.nomedia updated & MediaScanner triggered',
                      )
                    : ptiloL10n(
                        context,
                        '已更新 .nomedia（Android 端下次扫描或重扫生效）',
                        '.nomedia updated (takes effect on media rescan)',
                      ))
              : ptiloL10n(context, '目录可见性未变化', 'Visibility unchanged');
        });
      });

  Future<void> _openMigrationWizard() async {
    if (_snapshot == null || _mutating) return;
    if (_isAndroid &&
        !_snapshot!.roots.any(
          (root) =>
              root.kind == FreyaDownloadRootKind.fsPath && root.permissionOk,
        )) {
      var ready = false;
      await _runMutation(() async {
        ready = await _prepareUnifiedDirectory();
      });
      if (!mounted) return;
      if (!ready) {
        // On a phone the status banner may be above the visible part of the panel.
        final message = _error ?? _statusNotice;
        if (message != null) {
          ScaffoldMessenger.maybeOf(context)
              ?.showSnackBar(SnackBar(content: Text(message)));
        }
        return;
      }
    }
    final snap = _snapshot;
    if (snap == null) return;
    await showPtiloDownloadMigrationWizardDialog(
      context,
      coreClient: widget.coreClient,
      snapshot: snap,
      onCompleted: _reload,
    );
  }

  String _kindBadge(BuildContext context, FreyaDownloadRootKind kind) =>
      switch (kind) {
        FreyaDownloadRootKind.fsPath => ptiloL10n(context, '本地目录', 'FS Path'),
        FreyaDownloadRootKind.androidMediaStore => 'MediaStore',
        FreyaDownloadRootKind.androidSafTree => 'SAF',
      };

  String _nomediaRoleLabel(BuildContext context, String role) => switch (role) {
    'app_data' => ptiloL10n(context, '应用内部数据 (app_data)', 'App Internal Data'),
    'downloads' => ptiloL10n(context, '可见下载目录 (downloads)', 'Visible Downloads'),
    'models' => ptiloL10n(context, '端侧模型目录 (models)', 'On-Device Models'),
    'cache' => ptiloL10n(context, '临时缓存目录 (cache)', 'Cache Directory'),
    _ => role,
  };

  String _mediaTargetLabel(BuildContext context, String key) => switch (key) {
    'image' => ptiloL10n(context, '图片', 'Images'),
    'video' => ptiloL10n(context, '视频', 'Videos'),
    'document' => ptiloL10n(context, '文档/其他', 'Docs'),
    _ => key,
  };

  @override
  Widget build(BuildContext context) {
    final scheme = Theme.of(context).colorScheme;
    final tt = Theme.of(context).textTheme;
    final snap = _snapshot;

    return LayoutBuilder(
      builder: (context, constraints) {
        final isNarrow = constraints.maxWidth < 460;
        return VenireSurfaceCard(
          key: const ValueKey('ptilo_download_storage_panel'),
          variant: VenireSurfaceVariant.elevated,
          borderRadius: BorderRadius.circular(22),
          padding: EdgeInsets.all(isNarrow ? 12 : 16),
          child: Column(
            crossAxisAlignment: CrossAxisAlignment.start,
            children: [
              Row(
                crossAxisAlignment: CrossAxisAlignment.start,
                children: [
                  CircleAvatar(
                    radius: isNarrow ? 16 : 18,
                    backgroundColor: scheme.primaryContainer,
                    foregroundColor: scheme.onPrimaryContainer,
                    child: Icon(
                      Icons.folder_special_rounded,
                      size: isNarrow ? 18 : 20,
                    ),
                  ),
                  const SizedBox(width: 10),
                  Expanded(
                    child: Column(
                      crossAxisAlignment: CrossAxisAlignment.start,
                      children: [
                        Text(
                          ptiloL10n(
                            context,
                            '可见下载域、多目录切换与相册可见性',
                            'Visible Downloads, Roots & Gallery Visibility',
                          ),
                          style: tt.titleMedium?.copyWith(
                            fontWeight: FontWeight.w800,
                          ),
                        ),
                        const SizedBox(height: 2),
                        Text(
                          ptiloL10n(
                            context,
                            '内部数据 (.freya/) 自动隐藏；可见下载支持多目录历史回溯与安全迁移',
                            'Internal data (.freya/) stays hidden; visible downloads support multi-root history & safe migration',
                          ),
                          style: tt.bodySmall?.copyWith(
                            color: scheme.onSurfaceVariant,
                            height: 1.35,
                          ),
                        ),
                      ],
                    ),
                  ),
                  IconButton(
                    key: const ValueKey('download_storage_refresh_btn'),
                    tooltip: ptiloL10n(context, '刷新状态', 'Refresh'),
                    visualDensity: VisualDensity.compact,
                    onPressed: _loading || _mutating ? null : _reload,
                    icon: const Icon(Icons.refresh_rounded, size: 18),
                  ),
                ],
              ),
              if (_statusNotice != null) ...[
                const SizedBox(height: 8),
                Container(
                  key: const ValueKey('download_storage_status_notice'),
                  width: double.infinity,
                  padding: const EdgeInsets.symmetric(
                    horizontal: 10,
                    vertical: 7,
                  ),
                  decoration: BoxDecoration(
                    color: scheme.secondaryContainer.withValues(alpha: 0.65),
                    borderRadius: BorderRadius.circular(10),
                  ),
                  child: Text(
                    _statusNotice!,
                    style: tt.labelMedium?.copyWith(
                      color: scheme.onSecondaryContainer,
                      fontWeight: FontWeight.w600,
                    ),
                  ),
                ),
              ],
              if (_error != null) ...[
                const SizedBox(height: 8),
                Container(
                  width: double.infinity,
                  padding: const EdgeInsets.symmetric(
                    horizontal: 10,
                    vertical: 7,
                  ),
                  decoration: BoxDecoration(
                    color: scheme.errorContainer,
                    borderRadius: BorderRadius.circular(10),
                  ),
                  child: Text(
                    _error!,
                    style: tt.bodySmall?.copyWith(
                      color: scheme.onErrorContainer,
                    ),
                  ),
                ),
              ],
              const SizedBox(height: 12),
              if (_loading && snap == null)
                const Padding(
                  padding: EdgeInsets.symmetric(vertical: 16),
                  child: Center(child: CircularProgressIndicator()),
                )
              else if (snap != null) ...[
                // ── 1. 交付模式 ──
                Text(
                  ptiloL10n(context, '下载交付模式', 'Download Delivery Mode'),
                  style: tt.labelLarge?.copyWith(fontWeight: FontWeight.w800),
                ),
                const SizedBox(height: 4),
                Text(
                  ptiloL10n(
                    context,
                    '仅支持直落或单向发布，不做双向同步，系统相册删图不会删除应用内元数据记录。',
                    'Direct visible or one-way publish only—no two-way sync and gallery deletes never erase app metadata.',
                  ),
                  style: tt.bodySmall?.copyWith(
                    color: scheme.onSurfaceVariant,
                    height: 1.35,
                  ),
                ),
                const SizedBox(height: 8),
                if (isNarrow) ...[
                  _buildSelectableOptionTile(
                    key: ValueKey(
                      'dl_delivery_mode_${FreyaDownloadDeliveryMode.directVisible}',
                    ),
                    scheme: scheme,
                    tt: tt,
                    selected:
                        snap.deliveryMode ==
                        FreyaDownloadDeliveryMode.directVisible,
                    icon: Icons.photo_library_outlined,
                    title: ptiloL10n(context, '直落可见目录', 'Direct Visible'),
                    subtitle: ptiloL10n(
                      context,
                      '文件直接保存到系统可见下载目录，文件管理器与相册立即可见',
                      'Saves directly into visible system folders for file managers & gallery',
                    ),
                    onTap: _mutating
                        ? null
                        : () => _setDeliveryMode(
                            FreyaDownloadDeliveryMode.directVisible,
                          ),
                  ),
                  const SizedBox(height: 6),
                  _buildSelectableOptionTile(
                    key: ValueKey(
                      'dl_delivery_mode_${FreyaDownloadDeliveryMode.privateWithOneWayPublish}',
                    ),
                    scheme: scheme,
                    tt: tt,
                    selected:
                        snap.deliveryMode ==
                        FreyaDownloadDeliveryMode.privateWithOneWayPublish,
                    icon: Icons.publish_rounded,
                    title: ptiloL10n(
                      context,
                      '私有保存 + 单向发布',
                      'Private + Publish',
                    ),
                    subtitle: ptiloL10n(
                      context,
                      '先写入应用私有空间，按需单向发布到可见目录，隔离外部误删',
                      'Stores inside private app storage first and publishes one-way on demand',
                    ),
                    onTap: _mutating
                        ? null
                        : () => _setDeliveryMode(
                            FreyaDownloadDeliveryMode.privateWithOneWayPublish,
                          ),
                  ),
                ] else
                  PtiloConnectedPillGroup<FreyaDownloadDeliveryMode>(
                    keyPrefix: 'dl_delivery_mode',
                    selectedValue: snap.deliveryMode,
                    onSelected: _setDeliveryMode,
                    options: [
                      (
                        value: FreyaDownloadDeliveryMode.directVisible,
                        label: ptiloL10n(context, '直落可见目录', 'Direct Visible'),
                        icon: Icons.photo_library_outlined,
                      ),
                      (
                        value:
                            FreyaDownloadDeliveryMode.privateWithOneWayPublish,
                        label: ptiloL10n(
                          context,
                          '私有保存 + 单向发布',
                          'Private + Publish',
                        ),
                        icon: Icons.publish_rounded,
                      ),
                    ],
                  ),
                const SizedBox(height: 14),

                // ── 2. Android MediaStore 分桶 vs 统一目录 ──
                if (_isAndroid || snap.androidMediaStoreTargets.isNotEmpty) ...[
                  Text(
                    ptiloL10n(
                      context,
                      'Android MediaStore 落盘布局',
                      'Android MediaStore Layout',
                    ),
                    style: tt.labelLarge?.copyWith(fontWeight: FontWeight.w800),
                  ),
                  const SizedBox(height: 6),
                  if (isNarrow) ...[
                    _buildSelectableOptionTile(
                      key: const ValueKey('dl_android_unified_false'),
                      scheme: scheme,
                      tt: tt,
                      selected: !snap.androidUnifiedDownloads,
                      icon: Icons.workspaces_outline,
                      title: ptiloL10n(
                        context,
                        '按类型分桶保存',
                        'Bucketed by Media Type',
                      ),
                      subtitle: ptiloL10n(
                        context,
                        '图片进 Pictures、视频进 Movies、文档进 Download，贴合系统相册分类',
                        'Routes images to Pictures, videos to Movies, and docs to Download',
                      ),
                      onTap: _mutating ? null : () => _setAndroidUnified(false),
                    ),
                    const SizedBox(height: 6),
                    _buildSelectableOptionTile(
                      key: const ValueKey('dl_android_unified_true'),
                      scheme: scheme,
                      tt: tt,
                      selected: snap.androidUnifiedDownloads,
                      icon: Icons.folder_copy_outlined,
                      title: ptiloL10n(
                        context,
                        '统一落盘 (Download/Freya)',
                        'Unified (Download/Freya)',
                      ),
                      subtitle: ptiloL10n(
                        context,
                        '全部作品集中保存到 Download/Freya/ptilo，方便文件管理器统一查找与备份',
                        'Saves all files together under Download/Freya/ptilo for easy browsing',
                      ),
                      onTap: _mutating ? null : () => _setAndroidUnified(true),
                    ),
                  ] else
                    PtiloConnectedPillGroup<bool>(
                      keyPrefix: 'dl_android_unified',
                      selectedValue: snap.androidUnifiedDownloads,
                      onSelected: _setAndroidUnified,
                      options: [
                        (
                          value: false,
                          label: ptiloL10n(
                            context,
                            '按类型分桶 (Pictures/Movies/Download)',
                            'Bucketed (Pictures/Movies/Download)',
                          ),
                          icon: null,
                        ),
                        (
                          value: true,
                          label: ptiloL10n(
                            context,
                            '统一落盘 (Download/Freya)',
                            'Unified (Download/Freya)',
                          ),
                          icon: null,
                        ),
                      ],
                    ),
                  const SizedBox(height: 8),
                  SizedBox(
                    width: isNarrow ? double.infinity : null,
                    child: FilledButton.tonalIcon(
                      key: const ValueKey(
                        'download_create_unified_directory_btn',
                      ),
                      onPressed: _mutating
                          ? null
                          : _createUnifiedDownloadDirectory,
                      icon: _mutating
                          ? const SizedBox.square(
                              dimension: 16,
                              child: CircularProgressIndicator(strokeWidth: 2),
                            )
                          : const Icon(
                              Icons.create_new_folder_outlined,
                              size: 18,
                            ),
                      label: Text(_mutating ? '正在创建并检查…' : '自动创建并检查统一下载目录'),
                    ),
                  ),
                  if (snap.androidMediaStoreTargets.isNotEmpty) ...[
                    const SizedBox(height: 8),
                    if (isNarrow)
                      Container(
                        width: double.infinity,
                        padding: const EdgeInsets.symmetric(
                          horizontal: 10,
                          vertical: 8,
                        ),
                        decoration: BoxDecoration(
                          color: scheme.surfaceContainerLow,
                          borderRadius: BorderRadius.circular(12),
                        ),
                        child: Column(
                          crossAxisAlignment: CrossAxisAlignment.start,
                          spacing: 4,
                          children: [
                            Text(
                              ptiloL10n(
                                context,
                                '当前 MediaStore 落盘目标',
                                'Current MediaStore Targets',
                              ),
                              style: tt.labelSmall?.copyWith(
                                color: scheme.onSurfaceVariant,
                                fontWeight: FontWeight.w700,
                              ),
                            ),
                            for (final entry
                                in snap.androidMediaStoreTargets.entries)
                              Row(
                                crossAxisAlignment: CrossAxisAlignment.start,
                                children: [
                                  SizedBox(
                                    width: 60,
                                    child: Text(
                                      _mediaTargetLabel(context, entry.key),
                                      style: tt.labelSmall?.copyWith(
                                        color: scheme.primary,
                                        fontWeight: FontWeight.w700,
                                      ),
                                    ),
                                  ),
                                  Expanded(
                                    child: Text(
                                      entry.value,
                                      style: tt.bodySmall?.copyWith(
                                        color: scheme.onSurface,
                                      ),
                                    ),
                                  ),
                                ],
                              ),
                          ],
                        ),
                      )
                    else
                      Wrap(
                        spacing: 6,
                        runSpacing: 6,
                        children: [
                          for (final entry
                              in snap.androidMediaStoreTargets.entries)
                            VenireStageStatusChip(
                              label: '${entry.key}: ${entry.value}',
                            ),
                        ],
                      ),
                  ],
                  const SizedBox(height: 14),
                ],

                // ── 3. 已注册下载根目录 & 切换 / 新增 / 迁移 ──
                Text(
                  ptiloL10n(
                    context,
                    '已注册下载根目录（历史资产跨目录可读）',
                    'Registered Download Roots (History Preserved)',
                  ),
                  style: tt.labelLarge?.copyWith(fontWeight: FontWeight.w800),
                ),
                const SizedBox(height: 6),
                for (final root in snap.roots)
                  _buildRootItem(context, scheme, tt, root, isNarrow),
                const SizedBox(height: 4),
                Wrap(
                  spacing: 8,
                  runSpacing: 8,
                  children: [
                    if (!_isAndroid)
                      SizedBox(
                        width: isNarrow ? double.infinity : null,
                        child: FilledButton.tonalIcon(
                          key: const ValueKey('download_pick_desktop_root_btn'),
                          onPressed: _mutating
                              ? null
                              : _pickAndRegisterDesktopRoot,
                          icon: const Icon(
                            Icons.create_new_folder_rounded,
                            size: 16,
                          ),
                          label: Text(
                            ptiloL10n(
                              context,
                              '选择自定义目录',
                              'Pick Custom Folder',
                            ),
                          ),
                        ),
                      ),
                    if (_isAndroid)
                      SizedBox(
                        width: isNarrow ? double.infinity : null,
                        child: FilledButton.tonalIcon(
                          key: const ValueKey('download_pick_saf_root_btn'),
                          onPressed: _mutating ? null : _pickAndRegisterSafRoot,
                          icon: const Icon(Icons.folder_open_rounded, size: 16),
                          label: Text(
                            ptiloL10n(
                              context,
                              '授权自定义 SAF 目录',
                              'Pick SAF Folder',
                            ),
                          ),
                        ),
                      ),
                    SizedBox(
                      width: isNarrow ? double.infinity : null,
                      child: OutlinedButton.icon(
                        key: const ValueKey(
                          'download_open_migration_wizard_btn',
                        ),
                        onPressed: _mutating ? null : _openMigrationWizard,
                        icon: const Icon(
                          Icons.drive_file_move_rounded,
                          size: 16,
                        ),
                        label: Text(
                          ptiloL10n(
                            context,
                            '一键迁移旧下载目录',
                            'Migrate Legacy Downloads',
                          ),
                        ),
                      ),
                    ),
                  ],
                ),
                const SizedBox(height: 16),

                // ── 4. Android 相册可见性与 .nomedia 管理 ──
                Text(
                  ptiloL10n(
                    context,
                    '相册可见性与 .nomedia 巡检',
                    'Gallery Visibility & .nomedia Manager',
                  ),
                  style: tt.labelLarge?.copyWith(fontWeight: FontWeight.w800),
                ),
                const SizedBox(height: 4),
                Text(
                  ptiloL10n(
                    context,
                    '内部数据/模型/词典/缓存目录永久锁定隐藏；下载根目录可自由切换是否在系统相册显示。',
                    'Internal data/models/dictionaries/cache are permanently hidden; toggle download roots freely.',
                  ),
                  style: tt.bodySmall?.copyWith(
                    color: scheme.onSurfaceVariant,
                    height: 1.35,
                  ),
                ),
                const SizedBox(height: 8),
                for (final entry in _nomediaEntries)
                  _buildNomediaItem(context, scheme, tt, entry, isNarrow),
              ],
            ],
          ),
        );
      },
    );
  }
}
