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
    });
    try {
      await action();
      if (!mounted) return;
      setState(() {
        _mutating = false;
        if (successNotice != null) _statusNotice = successNotice;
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
    final baseName = cleanPath.split(RegExp(r'[\\/]')).where((s) => s.isNotEmpty).lastOrNull ?? cleanPath;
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
    final picked = await widget.platformStorageBridge.pickSafTree();
    if (picked == null || !mounted) return;
    final rootId = 'saf_${DateTime.now().millisecondsSinceEpoch}';
    await _runMutation(
      () async {
        final updated = await widget.coreClient.registerDownloadRoot(
          rootId: rootId,
          label: picked.displayName,
          kind: FreyaDownloadRootKind.androidSafTree,
          location: picked.treeUri,
          treeUri: picked.treeUri,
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

  @override
  Widget build(BuildContext context) {
    final scheme = Theme.of(context).colorScheme;
    final tt = Theme.of(context).textTheme;
    final snap = _snapshot;

    return VenireSurfaceCard(
      key: const ValueKey('ptilo_download_storage_panel'),
      variant: VenireSurfaceVariant.elevated,
      borderRadius: BorderRadius.circular(22),
      child: Column(
        crossAxisAlignment: CrossAxisAlignment.start,
        children: [
          Row(
            children: [
              CircleAvatar(
                radius: 18,
                backgroundColor: scheme.primaryContainer,
                foregroundColor: scheme.onPrimaryContainer,
                child: const Icon(Icons.folder_special_rounded, size: 20),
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
                    Text(
                      ptiloL10n(
                        context,
                        '内部数据 (.freya/) 自动隐藏；可见下载支持多目录历史回溯与安全迁移',
                        'Internal data (.freya/) stays hidden; visible downloads support multi-root history & safe migration',
                      ),
                      style: tt.bodySmall?.copyWith(
                        color: scheme.onSurfaceVariant,
                      ),
                    ),
                  ],
                ),
              ),
              IconButton(
                key: const ValueKey('download_storage_refresh_btn'),
                tooltip: ptiloL10n(context, '刷新状态', 'Refresh'),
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
              padding: const EdgeInsets.symmetric(horizontal: 10, vertical: 7),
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
              padding: const EdgeInsets.symmetric(horizontal: 10, vertical: 7),
              decoration: BoxDecoration(
                color: scheme.errorContainer,
                borderRadius: BorderRadius.circular(10),
              ),
              child: Text(
                _error!,
                style: tt.bodySmall?.copyWith(color: scheme.onErrorContainer),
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
              style: tt.bodySmall?.copyWith(color: scheme.onSurfaceVariant),
            ),
            const SizedBox(height: 8),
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
                  value: FreyaDownloadDeliveryMode.privateWithOneWayPublish,
                  label: ptiloL10n(context, '私有保存 + 单向发布', 'Private + Publish'),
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
              if (snap.androidMediaStoreTargets.isNotEmpty) ...[
                const SizedBox(height: 6),
                Wrap(
                  spacing: 6,
                  runSpacing: 6,
                  children: [
                    for (final entry in snap.androidMediaStoreTargets.entries)
                      VenireStageStatusChip(
                        label: '${entry.key}: ${entry.value}',
                      ),
                  ],
                ),
              ],
              const SizedBox(height: 14),
            ],

            // ── 3. 已注册下载根目录 & 切换 / 新增 / 迁移 ──
            Row(
              children: [
                Expanded(
                  child: Text(
                    ptiloL10n(
                      context,
                      '已注册下载根目录（历史资产跨目录可读）',
                      'Registered Download Roots (History Preserved)',
                    ),
                    style: tt.labelLarge?.copyWith(fontWeight: FontWeight.w800),
                  ),
                ),
              ],
            ),
            const SizedBox(height: 6),
            for (final root in snap.roots)
              Padding(
                padding: const EdgeInsets.only(bottom: 6),
                child: Container(
                  key: ValueKey('download_root_item_${root.rootId}'),
                  padding: const EdgeInsets.all(10),
                  decoration: BoxDecoration(
                    color: root.isActive
                        ? scheme.primaryContainer.withValues(alpha: 0.42)
                        : scheme.surfaceContainerHigh,
                    borderRadius: BorderRadius.circular(14),
                  ),
                  child: Row(
                    children: [
                      Expanded(
                        child: Column(
                          crossAxisAlignment: CrossAxisAlignment.start,
                          children: [
                            Wrap(
                              spacing: 6,
                              runSpacing: 4,
                              crossAxisAlignment: WrapCrossAlignment.center,
                              children: [
                                Text(
                                  root.label,
                                  style: tt.labelLarge?.copyWith(
                                    fontWeight: FontWeight.w800,
                                  ),
                                ),
                                VenireStageStatusChip(
                                  label: _kindBadge(context, root.kind),
                                  emphasized: root.isActive,
                                ),
                                if (root.isActive)
                                  VenireStageStatusChip(
                                    label: ptiloL10n(context, '当前使用', 'Active'),
                                    emphasized: true,
                                  ),
                                if (!root.permissionOk)
                                  VenireStageStatusChip(
                                    label: ptiloL10n(
                                      context,
                                      '权限失效',
                                      'Permission Lost',
                                    ),
                                  ),
                              ],
                            ),
                            const SizedBox(height: 3),
                            Text(
                              root.location,
                              style: tt.bodySmall?.copyWith(
                                color: scheme.onSurfaceVariant,
                              ),
                              maxLines: 2,
                              overflow: TextOverflow.ellipsis,
                            ),
                          ],
                        ),
                      ),
                      const SizedBox(width: 8),
                      if (root.kind == FreyaDownloadRootKind.androidSafTree)
                        IconButton(
                          key: ValueKey('verify_saf_${root.rootId}'),
                          tooltip: ptiloL10n(
                            context,
                            '检查 SAF 授权',
                            'Check SAF Permission',
                          ),
                          onPressed: _mutating
                              ? null
                              : () => _verifySafHealth(root),
                          icon: const Icon(
                            Icons.verified_user_outlined,
                            size: 18,
                          ),
                        ),
                      if (!root.isActive)
                        FilledButton.tonal(
                          key: ValueKey('activate_root_${root.rootId}'),
                          style: FilledButton.styleFrom(
                            visualDensity: VisualDensity.compact,
                            tapTargetSize: MaterialTapTargetSize.shrinkWrap,
                          ),
                          onPressed: _mutating
                              ? null
                              : () => _activateRoot(root),
                          child: Text(ptiloL10n(context, '设为当前', 'Use')),
                        ),
                    ],
                  ),
                ),
              ),
            const SizedBox(height: 4),
            Wrap(
              spacing: 8,
              runSpacing: 8,
              children: [
                if (!_isAndroid)
                  FilledButton.tonalIcon(
                    key: const ValueKey('download_pick_desktop_root_btn'),
                    onPressed: _mutating ? null : _pickAndRegisterDesktopRoot,
                    icon: const Icon(Icons.create_new_folder_rounded, size: 16),
                    label: Text(
                      ptiloL10n(context, '选择自定义目录', 'Pick Custom Folder'),
                    ),
                  ),
                if (_isAndroid)
                  FilledButton.tonalIcon(
                    key: const ValueKey('download_pick_saf_root_btn'),
                    onPressed: _mutating ? null : _pickAndRegisterSafRoot,
                    icon: const Icon(Icons.folder_open_rounded, size: 16),
                    label: Text(
                      ptiloL10n(context, '授权自定义 SAF 目录', 'Pick SAF Folder'),
                    ),
                  ),
                OutlinedButton.icon(
                  key: const ValueKey('download_open_migration_wizard_btn'),
                  onPressed: _mutating ? null : _openMigrationWizard,
                  icon: const Icon(Icons.drive_file_move_rounded, size: 16),
                  label: Text(
                    ptiloL10n(context, '一键迁移旧下载目录', 'Migrate Legacy Downloads'),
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
              style: tt.bodySmall?.copyWith(color: scheme.onSurfaceVariant),
            ),
            const SizedBox(height: 8),
            for (final entry in _nomediaEntries)
              Padding(
                padding: const EdgeInsets.only(bottom: 6),
                child: Container(
                  key: ValueKey('nomedia_entry_${entry.role}_${entry.path}'),
                  padding: const EdgeInsets.symmetric(
                    horizontal: 10,
                    vertical: 8,
                  ),
                  decoration: BoxDecoration(
                    color: scheme.surfaceContainerHigh,
                    borderRadius: BorderRadius.circular(12),
                  ),
                  child: Row(
                    children: [
                      Icon(
                        entry.locked
                            ? Icons.lock_rounded
                            : (entry.hasNomedia
                                  ? Icons.visibility_off_rounded
                                  : Icons.photo_library_rounded),
                        size: 18,
                        color: entry.locked
                            ? scheme.onSurfaceVariant
                            : scheme.primary,
                      ),
                      const SizedBox(width: 10),
                      Expanded(
                        child: Column(
                          crossAxisAlignment: CrossAxisAlignment.start,
                          children: [
                            Text(
                              entry.role,
                              style: tt.labelMedium?.copyWith(
                                fontWeight: FontWeight.w700,
                              ),
                            ),
                            Text(
                              entry.path,
                              style: tt.bodySmall?.copyWith(
                                color: scheme.onSurfaceVariant,
                              ),
                              maxLines: 1,
                              overflow: TextOverflow.ellipsis,
                            ),
                          ],
                        ),
                      ),
                      const SizedBox(width: 8),
                      if (entry.locked)
                        VenireStageStatusChip(
                          label: ptiloL10n(context, '已锁定隐藏', 'Locked Hidden'),
                        )
                      else
                        FilterChip(
                          key: ValueKey('nomedia_toggle_${entry.path}'),
                          selected: entry.hasNomedia,
                          label: Text(
                            entry.hasNomedia
                                ? ptiloL10n(context, '已从相册隐藏', 'Hidden')
                                : ptiloL10n(context, '相册可见', 'Visible'),
                          ),
                          onSelected: _mutating
                              ? null
                              : (hidden) => _toggleNomedia(entry, hidden),
                        ),
                    ],
                  ),
                ),
              ),
          ],
        ],
      ),
    );
  }
}
