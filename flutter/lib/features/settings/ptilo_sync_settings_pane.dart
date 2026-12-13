import 'dart:async';
import 'dart:io';

import 'package:ptilo_flutter/i18n/strings.g.dart';

import 'package:flutter/material.dart';
import 'package:venire_settings_kit/venire_settings_kit.dart';
import 'package:venire_design_system/venire_design_system.dart';
import 'package:venire_shell_ui/venire_shell_ui.dart';

import 'package:ptilo_flutter/features/library/ptilo_offline_and_cache_panel.dart';
import 'package:ptilo_flutter/features/settings/ptilo_settings_l10n.dart';
import 'package:ptilo_flutter/features/settings/ptilo_settings_outline_catalog.dart';
import 'package:ptilo_flutter/features/settings/ptilo_settings_sections.dart';
import 'package:ptilo_flutter/features/settings/ptilo_settings_store.dart';
import 'package:ptilo_flutter/features/settings/ptilo_sync_actions_helper.dart';
import 'package:ptilo_flutter/features/settings/ptilo_sync_backup_sections.dart';
import 'package:ptilo_flutter/workspace/ptilo_workspace_controller.dart';

part 'ptilo_sync_settings_actions.dart';
part 'ptilo_sync_path_dialog.dart';

/// 1:1 复刻原版 `PtiloSyncSettingsPane.kt`：
/// - 顶部分区快速跳转胶囊（`1/4 · 导出` / `2/4 · 导入` / `3/4 · 同步配置` / `4/4 · JSON 互导`）
/// - 导出：ZIP 完整打包导出（可选包含已下载作品/当前账号/小组件布局）+ 单独导出小组件布局 JSON
/// - 导入：ZIP 一键恢复 + 从本地 JSON 文件导入 + 单独恢复小组件布局
/// - 同步配置：WebDAV（坚果云 / Nextcloud / Alist）与 GitHub 私有仓库切换、加密凭据保存、连接测试、
///   新建私有仓库、立即双向三路合并同步、冲突合并策略、自动后台同步与周期间隔
/// - JSON 互导：与原版 Ptilo / Shaft `ptilo_settings_v2` 100% 兼容的 JSON 导入/导出/仅恢复小组件
class PtiloSyncSettingsPane extends StatefulWidget {
  const PtiloSyncSettingsPane({
    super.key,
    required this.controller,
    required this.settingsStore,
    this.onBack,
  });

  final PtiloWorkspaceController controller;
  final PtiloSettingsStore settingsStore;
  final VoidCallback? onBack;

  @override
  State<PtiloSyncSettingsPane> createState() => _PtiloSyncSettingsPaneState();
}

class _PtiloSyncSettingsPaneState extends State<PtiloSyncSettingsPane> {
  final _exportKey = GlobalKey();
  final _importKey = GlobalKey();
  final _syncKey = GlobalKey();
  final _jsonKey = GlobalKey();

  /// 同步服务提供方标签（enum/const 列表存 code，显示时查翻译）。
  static String _providerLabel(String code) => switch (code) {
    'NONE' => t.ptilo.not_enabled,
    'GITHUB' => t.ptilo.github_repository,
    _ => 'WebDAV',
  };

  /// 冲突合并策略标签。
  static String _conflictPolicyLabel(String code) => switch (code) {
    'MERGE_THREE_WAY' => t.ptilo.smart_three_way_merge,
    'PREFER_LOCAL' => t.ptilo.prefer_local,
    'PREFER_REMOTE' => t.ptilo.prefer_cloud,
    _ => code,
  };

  final _webDavUrlCtrl = TextEditingController();
  final _webDavPathCtrl = TextEditingController(text: '/Ptilo/ptilo-sync.json');
  final _webDavUserCtrl = TextEditingController();
  final _webDavPassCtrl = TextEditingController();

  final _githubRepoCtrl = TextEditingController();
  final _githubBranchCtrl = TextEditingController(text: 'main');
  final _githubPathCtrl = TextEditingController(text: 'ptilo-sync.json');
  final _githubTokenCtrl = TextEditingController();
  final _jsonBackupCtrl = TextEditingController();

  String _provider = 'NONE';
  String _conflictPolicy = 'MERGE_THREE_WAY';
  bool _autoEnabled = false;
  int _intervalMinutes = 60;
  bool _includeDownloads = false;
  bool _includeAccount = false;
  bool _includeWidgets = true;
  bool _syncIncludeSettings = true;
  bool _syncIncludeSearchPresets = true;
  bool _syncIncludeHistory = true;
  bool _syncIncludeWatchLater = true;
  bool _syncIncludeMutes = true;
  bool _syncIncludeCollections = true;
  bool _hasWebDavPass = false;
  bool _hasGithubToken = false;
  int _lastTimestamp = 0;
  String _lastSummary = '';

  /// 后端同步配置是否已成功加载。未加载前禁止任何整份回写，
  /// 防止页面硬编码默认值（如 MERGE_THREE_WAY）覆盖已保存的策略。
  bool _configLoaded = false;

  bool _busy = false;
  String? _statusMessage;
  bool _statusIsError = false;

  void _updateState(VoidCallback update) => setState(update);

  static const _providers = ['NONE', 'WEBDAV', 'GITHUB'];

  static const _conflictPolicies = [
    'MERGE_THREE_WAY',
    'PREFER_LOCAL',
    'PREFER_REMOTE',
  ];

  @override
  void initState() {
    super.initState();
    WidgetsBinding.instance.addPostFrameCallback((_) {
      if (mounted) _loadSyncStatus();
    });
  }

  @override
  void dispose() {
    _webDavUrlCtrl.dispose();
    _webDavPathCtrl.dispose();
    _webDavUserCtrl.dispose();
    _webDavPassCtrl.dispose();
    _githubRepoCtrl.dispose();
    _githubBranchCtrl.dispose();
    _githubPathCtrl.dispose();
    _githubTokenCtrl.dispose();
    _jsonBackupCtrl.dispose();
    super.dispose();
  }

  Future<void> _loadSyncStatus() async {
    try {
      final data = await widget.controller.client.getSyncStatus();
      if (!mounted) return;
      _applyStatusMap(data);
    } catch (e) {
      if (!mounted) return;
      setState(() {
        _statusMessage = e.toString();
        _statusIsError = true;
      });
    }
  }

  void _applyStatusMap(Map<String, Object?> data) {
    setState(() {
      _provider = (data['provider'] as String?) ?? _provider;
      _webDavUrlCtrl.text = (data['webDavUrl'] as String?) ?? '';
      final remotePath = (data['webDavRemotePath'] as String?) ?? '';
      _webDavPathCtrl.text = remotePath.isEmpty
          ? '/Ptilo/ptilo-sync.json'
          : remotePath;
      _webDavUserCtrl.text = (data['webDavUsername'] as String?) ?? '';
      _hasWebDavPass = (data['hasWebDavPassword'] as bool?) ?? false;

      _githubRepoCtrl.text = (data['githubRepo'] as String?) ?? '';
      final branch = (data['githubBranch'] as String?) ?? '';
      _githubBranchCtrl.text = branch.isEmpty ? 'main' : branch;
      final filePath = (data['githubFilePath'] as String?) ?? '';
      _githubPathCtrl.text = filePath.isEmpty ? 'ptilo-sync.json' : filePath;
      _hasGithubToken = (data['hasGithubToken'] as bool?) ?? false;

      _conflictPolicy = (data['conflictPolicy'] as String?) ?? _conflictPolicy;
      _autoEnabled = (data['autoEnabled'] as bool?) ?? _autoEnabled;
      _intervalMinutes =
          (data['intervalMinutes'] as num?)?.toInt().clamp(15, 360) ??
          _intervalMinutes;
      _includeDownloads =
          (data['includeDownloadsInZip'] as bool?) ?? _includeDownloads;
      _includeAccount = (data['includeAccount'] as bool?) ?? _includeAccount;
      _includeWidgets =
          (data['includeWidgetLayouts'] as bool?) ?? _includeWidgets;
      _syncIncludeSettings =
          (data['syncIncludeSettings'] as bool?) ?? _syncIncludeSettings;
      _syncIncludeSearchPresets =
          (data['syncIncludeSearchPresets'] as bool?) ??
          _syncIncludeSearchPresets;
      _syncIncludeHistory =
          (data['syncIncludeHistory'] as bool?) ?? _syncIncludeHistory;
      _syncIncludeWatchLater =
          (data['syncIncludeWatchLater'] as bool?) ?? _syncIncludeWatchLater;
      _syncIncludeMutes =
          (data['syncIncludeMutes'] as bool?) ?? _syncIncludeMutes;
      _syncIncludeCollections =
          (data['syncIncludeCollections'] as bool?) ?? _syncIncludeCollections;
      _lastTimestamp = (data['lastTimestamp'] as num?)?.toInt() ?? 0;
      _lastSummary = (data['lastSummary'] as String?) ?? '';
      _configLoaded = true;
    });
  }

  Future<void> _persistConfig({String? overrideProvider}) async {
    if (!_configLoaded) {
      // 尚未读到后端配置：重试一次加载，仍失败则拒绝写入，绝不用默认值覆盖。
      await _loadSyncStatus();
      if (!_configLoaded) {
        throw StateError('sync config not loaded; refusing to overwrite');
      }
    }
    final nextProvider = overrideProvider ?? _provider;
    final payload = <String, Object?>{
      'provider': nextProvider,
      'webDavUrl': _webDavUrlCtrl.text.trim(),
      'webDavRemotePath': _webDavPathCtrl.text.trim().isEmpty
          ? '/Ptilo/ptilo-sync.json'
          : _webDavPathCtrl.text.trim(),
      'webDavUsername': _webDavUserCtrl.text.trim(),
      if (_webDavPassCtrl.text.isNotEmpty)
        'webDavPassword': _webDavPassCtrl.text,
      'githubRepo': _githubRepoCtrl.text.trim(),
      'githubBranch': _githubBranchCtrl.text.trim().isEmpty
          ? 'main'
          : _githubBranchCtrl.text.trim(),
      'githubFilePath': _githubPathCtrl.text.trim().isEmpty
          ? 'ptilo-sync.json'
          : _githubPathCtrl.text.trim(),
      if (_githubTokenCtrl.text.trim().isNotEmpty)
        'githubToken': _githubTokenCtrl.text.trim(),
      'conflictPolicy': _conflictPolicy,
      'autoEnabled': _autoEnabled,
      'intervalMinutes': _intervalMinutes,
      'includeDownloadsInZip': _includeDownloads,
      'includeAccount': _includeAccount,
      'includeWidgetLayouts': _includeWidgets,
      'syncIncludeSettings': _syncIncludeSettings,
      'syncIncludeSearchPresets': _syncIncludeSearchPresets,
      'syncIncludeHistory': _syncIncludeHistory,
      'syncIncludeWatchLater': _syncIncludeWatchLater,
      'syncIncludeMutes': _syncIncludeMutes,
      'syncIncludeCollections': _syncIncludeCollections,
    };
    final saved = await widget.controller.client.saveSyncConfig(payload);
    if (!mounted) return;
    setState(() {
      _provider = (saved['provider'] as String?) ?? nextProvider;
      _hasWebDavPass = (saved['hasWebDavPassword'] as bool?) ?? _hasWebDavPass;
      _hasGithubToken = (saved['hasGithubToken'] as bool?) ?? _hasGithubToken;
    });
    unawaited(widget.controller.refreshCloudSyncSchedule());
  }

  /// 供界面回调使用：配置未加载等错误转为状态提示，不抛出未处理异常。
  Future<void> _persistFromUi({String? overrideProvider}) async {
    try {
      await _persistConfig(overrideProvider: overrideProvider);
    } catch (e) {
      if (!mounted) return;
      setState(() {
        _statusMessage = e.toString();
        _statusIsError = true;
      });
    }
  }

  String _defaultDownloadsDir() {
    final home =
        Platform.environment['HOME'] ?? Platform.environment['USERPROFILE'];
    if (home == null || home.isEmpty) return '/tmp';
    return '$home/Downloads';
  }

  Future<void> _showPathDialog({
    required String title,
    required String label,
    required String confirmLabel,
    required Future<void> Function(String path) onConfirm,
  }) async {
    final submitted = await showVenireOverlay<String>(
      context: context,
      builder: (ctx) => _PtiloSyncPathDialog(
        title: title,
        label: label,
        confirmLabel: confirmLabel,
        initialPath: _defaultDownloadsDir(),
      ),
    );
    if (submitted != null && submitted.isNotEmpty) {
      await onConfirm(submitted);
    }
  }

  String _formatTimestamp(int epochMs) {
    final dt = DateTime.fromMillisecondsSinceEpoch(epochMs).toLocal();
    String two(int n) => n.toString().padLeft(2, '0');
    return '${dt.year}-${two(dt.month)}-${two(dt.day)} ${two(dt.hour)}:${two(dt.minute)}:${two(dt.second)}';
  }

  @override
  Widget build(BuildContext context) {
    final scheme = Theme.of(context).colorScheme;
    final declaredSections = ptiloSettingSubsectionsFor(
      context,
      PtiloSettingSection.backup,
    );

    return VenireExpressiveThemeBridge(
      child: PtiloSettingsDetailScrollScaffold(
        section: PtiloSettingSection.backup,
        scrollViewKey: const ValueKey('settings_pane_backup'),
        backgroundColor: ptiloSettingsPaneBackground(scheme),
        horizontalPadding: 20,
        topPadding: 20,
        stagePreview: VenirePreviewStage(
          title: t.ptilo.stage_peers,
          icon: Icons.sync_rounded,
          stage: Column(
            spacing: 8,
            children: [
              VenireSettingsFlow(
                direction: _provider == 'NONE'
                    ? Icons.link_off_rounded
                    : Icons.swap_horiz_rounded,
                steps: [
                  (
                    id: 'backup.export',
                    icon: Icons.devices_rounded,
                    label: t.ptilo.stage_device,
                  ),
                  (
                    id: 'backup.sync',
                    icon: _provider == 'NONE'
                        ? Icons.cloud_off_rounded
                        : Icons.cloud_sync_rounded,
                    label: _providerLabel(_provider),
                  ),
                ],
              ),
              Wrap(
                spacing: 6,
                runSpacing: 6,
                children: [
                  VenirePreviewTarget(
                    id: 'backup.import',
                    child: VenireStageStatusChip(
                      icon: Icons.unarchive_rounded,
                      label: t.ptilo.s_import,
                    ),
                  ),
                  VenirePreviewTarget(
                    id: 'backup.json',
                    child: const VenireStageStatusChip(
                      icon: Icons.data_object_rounded,
                      label: 'JSON',
                    ),
                  ),
                ],
              ),
              if (_lastTimestamp > 0) Text(_formatTimestamp(_lastTimestamp)),
            ],
          ),
        ),
        stageValues: {
          'backup.export': 'ZIP',
          'backup.sync': _autoEnabled
              ? t.ptilo.intervalminutes_min(ph1: _intervalMinutes)
              : t.ptilo.stage_manual,
          'backup.import': 'ZIP · JSON',
          'backup.json': 'ptilo_settings_v2',
        },
        stageActions: {
          'backup.sync': Wrap(
            spacing: 4,
            children: [
              for (final p in _providers)
                ChoiceChip(
                  selected: p == _provider,
                  label: Text(_providerLabel(p)),
                  onSelected: !_configLoaded || _busy
                      ? null
                      : (v) async {
                          if (!v) return;
                          setState(() => _provider = p);
                          await _persistFromUi(overrideProvider: p);
                        },
                ),
            ],
          ),
          'backup.export': FilledButton.tonalIcon(
            icon: const Icon(Icons.archive_outlined),
            label: Text(t.ptilo.s_export),
            onPressed: _busy ? null : _handleExportZip,
          ),
          'backup.import': FilledButton.tonalIcon(
            icon: const Icon(Icons.unarchive_outlined),
            label: Text(t.ptilo.s_import),
            onPressed: _busy ? null : _handleImportZipDialog,
          ),
        },
        anchorKeys: [_exportKey, _importKey, _syncKey, _jsonKey],
        declaredSections: declaredSections,
        header: PtiloSettingsPaneHeader(
          section: PtiloSettingSection.backup,
          onBack: widget.onBack,
        ),
        children: [
          KeyedSubtree(
            key: _exportKey,
            child: PtiloSyncExportSection(
              sectionKey: GlobalKey(),
              busy: _busy,
              includeDownloads: _includeDownloads,
              includeAccount: _includeAccount,
              includeWidgets: _includeWidgets,
              onIncludeDownloadsChanged: (v) async {
                setState(() => _includeDownloads = v);
                await _persistFromUi();
              },
              onIncludeAccountChanged: (v) async {
                setState(() => _includeAccount = v);
                await _persistFromUi();
              },
              onIncludeWidgetsChanged: (v) async {
                setState(() => _includeWidgets = v);
                await _persistFromUi();
              },
              onExportZip: _handleExportZip,
              onExportWidgetBoards: _handleExportWidgetBoards,
            ),
          ),
          const SizedBox(height: 18),
          KeyedSubtree(
            key: _importKey,
            child: PtiloSyncImportSection(
              sectionKey: GlobalKey(),
              busy: _busy,
              onImportZip: _handleImportZipDialog,
              onImportJsonFile: _handleImportJsonFileDialog,
              onImportWidgetBoards: _handleImportWidgetBoardsDialog,
            ),
          ),
          const SizedBox(height: 18),
          PtiloSyncSectionHeading(
            key: _syncKey,
            icon: Icons.public_rounded,
            title: t.ptilo.sync_config,
          ),
          PtiloReadingSyncCard(controller: widget.controller),
          PtiloSegmentedTile(
            index: 0,
            count: 4,
            child: Column(
              crossAxisAlignment: CrossAxisAlignment.start,
              children: [
                Row(
                  children: [
                    VenireAutoGlyphIcon.fromIconData(
                      _provider == 'GITHUB'
                          ? Icons.code_rounded
                          : Icons.cloud_sync_rounded,
                    ),
                    const SizedBox(width: 12),
                    Expanded(
                      child: Column(
                        crossAxisAlignment: CrossAxisAlignment.start,
                        children: [
                          Text(
                            t.ptilo.sync_service,
                            style: TextStyle(fontWeight: FontWeight.w700),
                          ),
                          Text(
                            t
                                .ptilo
                                .choose_webdav_or_your_own_github_repo_data_never_passes_through_a_third_party,
                            style: TextStyle(fontSize: 12),
                          ),
                        ],
                      ),
                    ),
                  ],
                ),
                const SizedBox(height: 10),
                ConnectedButtonGroup.singleSelect<String>(
                  size: ConnectedButtonSize.s,
                  selected: _provider,
                  options: [
                    for (final p in _providers)
                      ConnectedButtonOption(
                        value: p,
                        label: Text(
                          _providerLabel(p),
                          key: ValueKey('sync_provider_$p'),
                        ),
                      ),
                  ],
                  onChanged: (p) async {
                    setState(() => _provider = p);
                    await _persistFromUi(overrideProvider: p);
                  },
                ),
              ],
            ),
          ),
          PtiloSegmentedTile(
            index: 1,
            count: 4,
            child: Builder(
              builder: (context) {
                final sharedWebDav = _resolveSharedWebDavAccount(context);
                return Column(
                  crossAxisAlignment: CrossAxisAlignment.start,
                  children: [
                    // 经由 VenireShellScope + VenireWebDavAccountProvider 零耦合读取 Rossi 的 WebDAV 账户：
                    // 共用服务器地址、用户名与应用密码，但强制保留 Ptilo 自己的远端路径 `/Ptilo/ptilo-sync.json`，
                    // 防止覆盖 Rossi 自身的漫画同步目录。
                    if (sharedWebDav != null &&
                        (_provider == 'NONE' || _provider == 'WEBDAV')) ...[
                      Container(
                        key: const ValueKey('sync_reuse_rossi_webdav_banner'),
                        padding: const EdgeInsets.symmetric(
                          horizontal: 12,
                          vertical: 10,
                        ),
                        decoration: BoxDecoration(
                          color: scheme.secondaryContainer.withValues(
                            alpha: 0.55,
                          ),
                          borderRadius: BorderRadius.circular(14),
                        ),
                        child: Row(
                          children: [
                            GlyphIcon(
                              AppGlyphs.link,
                              size: 18,
                              color: scheme.onSecondaryContainer,
                            ),
                            const SizedBox(width: 10),
                            Expanded(
                              child: Column(
                                crossAxisAlignment: CrossAxisAlignment.start,
                                children: [
                                  Text(
                                    t.ptilo
                                        .detected_a_webdav_account_configured_for_sharedwebdav_sourcedisplayname(
                                          ph1: sharedWebDav.sourceDisplayName,
                                        ),
                                    style: Theme.of(context)
                                        .textTheme
                                        .labelLarge
                                        ?.copyWith(
                                          fontWeight: FontWeight.w700,
                                          color: scheme.onSecondaryContainer,
                                        ),
                                  ),
                                  Text(
                                    t.ptilo
                                        .sharedwebdav_host_shared_credentials_with_isolated_remote_path_ptilo_ptilo_sync_json(
                                          ph1: sharedWebDav.host,
                                        ),
                                    maxLines: 1,
                                    overflow: TextOverflow.ellipsis,
                                    style: Theme.of(context)
                                        .textTheme
                                        .labelSmall
                                        ?.copyWith(
                                          color: scheme.onSecondaryContainer
                                              .withValues(alpha: 0.85),
                                        ),
                                  ),
                                ],
                              ),
                            ),
                            const SizedBox(width: 8),
                            FilledButton.tonal(
                              key: const ValueKey(
                                'sync_reuse_rossi_webdav_btn',
                              ),
                              onPressed: _busy
                                  ? null
                                  : () =>
                                        _applySharedWebDavAccount(sharedWebDav),
                              child: Text(
                                t.ptilo
                                    .reuse_the_sharedwebdav_sourcedisplayname_account(
                                      ph1: sharedWebDav.sourceDisplayName,
                                    ),
                              ),
                            ),
                          ],
                        ),
                      ),
                      const SizedBox(height: 12),
                    ],
                    if (_provider == 'NONE')
                      Text(
                        t
                            .ptilo
                            .cloud_sync_is_not_enabled_choose_webdav_jianguoyun_nextcloud_alist_compatible_or_a_github_private_repo_above,
                        style: Theme.of(context).textTheme.bodySmall
                            ?.copyWith(color: scheme.onSurfaceVariant),
                      ),
                    if (_provider == 'WEBDAV') ...[
                      TextField(
                        key: const ValueKey('sync_webdav_url'),
                        controller: _webDavUrlCtrl,
                        onChanged: (_) => setState(() {}),
                        decoration: InputDecoration(
                          isDense: true,
                          labelText: t
                              .ptilo
                              .webdav_server_address_e_g_https_dav_jianguoyun_com_dav,
                        ),
                      ),
                      if (_webDavUrlCtrl.text.trim().startsWith('http://')) ...[
                        const SizedBox(height: 6),
                        Text(
                          t
                              .ptilo
                              .a_plaintext_http_address_was_detected_credentials_could_leak_https_is_strongly_recommended,
                          style: Theme.of(context).textTheme.labelSmall
                              ?.copyWith(color: scheme.error),
                        ),
                      ],
                      const SizedBox(height: 10),
                      TextField(
                        key: const ValueKey('sync_webdav_path'),
                        controller: _webDavPathCtrl,
                        decoration: InputDecoration(
                          isDense: true,
                          labelText: t.ptilo.remote_file_path,
                        ),
                      ),
                      const SizedBox(height: 10),
                      Row(
                        children: [
                          Expanded(
                            child: TextField(
                              key: const ValueKey('sync_webdav_user'),
                              controller: _webDavUserCtrl,
                              decoration: InputDecoration(
                                isDense: true,
                                labelText: t.ptilo.username,
                              ),
                            ),
                          ),
                          const SizedBox(width: 8),
                          Expanded(
                            child: TextField(
                              key: const ValueKey('sync_webdav_pass'),
                              controller: _webDavPassCtrl,
                              obscureText: true,
                              decoration: InputDecoration(
                                isDense: true,
                                labelText: _hasWebDavPass
                                    ? t
                                          .ptilo
                                          .password_app_password_saved_leave_blank_to_keep
                                    : t.ptilo.password_app_password,
                              ),
                            ),
                          ),
                        ],
                      ),
                      const SizedBox(height: 6),
                      Text(
                        t
                            .ptilo
                            .credentials_are_stored_only_in_local_restricted_storage_and_never_exported_with_config_jianguoyun_enables_manifest_fingerprint_protection_automatically,
                        style: Theme.of(context).textTheme.labelSmall
                            ?.copyWith(color: scheme.onSurfaceVariant),
                      ),
                    ],
                    if (_provider == 'GITHUB') ...[
                      TextField(
                        key: const ValueKey('sync_github_token'),
                        controller: _githubTokenCtrl,
                        obscureText: true,
                        onChanged: (_) => setState(() {}),
                        decoration: InputDecoration(
                          isDense: true,
                          labelText: _hasGithubToken
                              ? t
                                    .ptilo
                                    .github_personal_access_token_saved_leave_blank_to_keep
                              : t
                                    .ptilo
                                    .github_personal_access_token_repo_scope_required,
                        ),
                      ),
                      const SizedBox(height: 10),
                      Row(
                        children: [
                          Expanded(
                            flex: 14,
                            child: TextField(
                              key: const ValueKey('sync_github_repo'),
                              controller: _githubRepoCtrl,
                              decoration: InputDecoration(
                                isDense: true,
                                labelText: t.ptilo.repository_owner_repo,
                              ),
                            ),
                          ),
                          const SizedBox(width: 8),
                          Expanded(
                            flex: 6,
                            child: TextField(
                              key: const ValueKey('sync_github_branch'),
                              controller: _githubBranchCtrl,
                              decoration: InputDecoration(
                                isDense: true,
                                labelText: t.ptilo.branch,
                              ),
                            ),
                          ),
                        ],
                      ),
                      const SizedBox(height: 10),
                      TextField(
                        key: const ValueKey('sync_github_path'),
                        controller: _githubPathCtrl,
                        decoration: InputDecoration(
                          isDense: true,
                          labelText: t.ptilo.sync_file_path,
                        ),
                      ),
                      const SizedBox(height: 10),
                      FilledButton.tonal(
                        key: const ValueKey('sync_github_create_repo_btn'),
                        onPressed:
                            (_busy ||
                                (_githubTokenCtrl.text.trim().isEmpty &&
                                    !_hasGithubToken))
                            ? null
                            : _handleCreateGithubRepo,
                        child: Text(t.ptilo.create_default_private_repo),
                      ),
                    ],
                    if (_provider != 'NONE') ...[
                      const SizedBox(height: 12),
                      Wrap(
                        spacing: 8,
                        runSpacing: 8,
                        children: [
                          OutlinedButton(
                            key: const ValueKey('sync_test_connection_btn'),
                            onPressed: _busy ? null : _handleTestConnection,
                            child: Text(t.ptilo.save_test),
                          ),
                          FilledButton.icon(
                            key: const ValueKey('sync_now_btn'),
                            onPressed: _busy ? null : _handleSyncNow,
                            icon: const GlyphIcon(AppGlyphs.sync, size: 16),
                            label: Text(
                              _busy ? t.ptilo.syncing : t.ptilo.sync_now,
                            ),
                          ),
                        ],
                      ),
                    ],
                    if (_statusMessage case final String message) ...[
                      const SizedBox(height: 10),
                      // SelectableText is a read-only text field. Updating its
                      // value can crash the Flutter macOS accessibility bridge.
                      Semantics(
                        key: const ValueKey('sync_status_message'),
                        container: true,
                        liveRegion: true,
                        child: SelectionArea(
                          child: Text(
                            message,
                            style: Theme.of(context).textTheme.bodySmall
                                ?.copyWith(
                                  color: _statusIsError
                                      ? scheme.error
                                      : scheme.primary,
                                ),
                          ),
                        ),
                      ),
                    ],
                    if (_lastTimestamp > 0) ...[
                      const SizedBox(height: 6),
                      Text(
                        t.ptilo
                            .last_sync_formattimestamp_lasttimestamp_lastsummary(
                              ph1: _formatTimestamp(_lastTimestamp),
                              ph2: _lastSummary,
                            ),
                        style: Theme.of(context).textTheme.labelSmall
                            ?.copyWith(color: scheme.onSurfaceVariant),
                      ),
                    ],
                  ],
                );
              },
            ),
          ),
          PtiloSegmentedTile(
            index: 2,
            count: 5,
            child: Column(
              crossAxisAlignment: CrossAxisAlignment.start,
              children: [
                Text(
                  t.ptilo.conflict_merge_strategy,
                  style: TextStyle(fontWeight: FontWeight.w700),
                ),
                const SizedBox(height: 8),
                ConnectedButtonGroup.singleSelect<String>(
                  size: ConnectedButtonSize.s,
                  selected: _conflictPolicy,
                  options: [
                    for (final pol in _conflictPolicies)
                      ConnectedButtonOption(
                        value: pol,
                        label: Text(
                          _conflictPolicyLabel(pol),
                          key: ValueKey('sync_conflict_$pol'),
                        ),
                      ),
                  ],
                  onChanged: (pol) async {
                    setState(() => _conflictPolicy = pol);
                    await _persistFromUi();
                  },
                ),
              ],
            ),
          ),
          PtiloSegmentedTile(
            index: 3,
            count: 5,
            child: Column(
              children: [
                VenireSwitchListTile(
                  contentPadding: EdgeInsets.zero,
                  secondary: const GlyphIcon(AppGlyphs.clock),
                  title: Text(t.ptilo.enable_automatic_background_sync),
                  subtitle: Text(
                    t
                        .ptilo
                        .supports_scheduled_two_way_sync_debounced_auto_push_on_change,
                  ),
                  value: _autoEnabled,
                  onChanged: (v) async {
                    setState(() => _autoEnabled = v);
                    await _persistFromUi();
                  },
                ),
                Text(t.ptilo.periodic_sync_interval),
                VenireSettingsStepControl(
                  value: _intervalMinutes,
                  min: 15,
                  max: 360,
                  step: 15,
                  label: t.ptilo.intervalminutes_min(ph1: _intervalMinutes),
                  onChanged: !_autoEnabled
                      ? null
                      : (v) {
                          setState(() => _intervalMinutes = v);
                          _persistFromUi();
                        },
                ),
              ],
            ),
          ),
          PtiloSegmentedTile(
            index: 4,
            count: 5,
            child: Column(
              crossAxisAlignment: CrossAxisAlignment.start,
              children: [
                Text(
                  t.ptilo.stage_domains,
                  style: const TextStyle(fontWeight: FontWeight.w700),
                ),
                const SizedBox(height: 4),
                Wrap(
                  spacing: 6,
                  children: [
                    FilterChip(
                      key: const ValueKey('sync_include_settings_switch'),
                      label: Text(
                        ptiloL10n(context, '包含应用设置', 'Include Settings'),
                      ),
                      selected: _syncIncludeSettings,
                      onSelected: (v) async {
                        setState(() => _syncIncludeSettings = v);
                        await _persistFromUi();
                      },
                    ),
                    FilterChip(
                      key: const ValueKey('sync_include_search_presets_switch'),
                      label: Text(
                        ptiloL10n(
                          context,
                          '包含搜索预设与置顶词',
                          'Include Search Presets',
                        ),
                      ),
                      selected: _syncIncludeSearchPresets,
                      onSelected: (v) async {
                        setState(() => _syncIncludeSearchPresets = v);
                        await _persistFromUi();
                      },
                    ),
                    FilterChip(
                      key: const ValueKey('sync_include_history_switch'),
                      label: Text(
                        ptiloL10n(context, '包含浏览历史', 'Include Browse History'),
                      ),
                      selected: _syncIncludeHistory,
                      onSelected: (v) async {
                        setState(() => _syncIncludeHistory = v);
                        await _persistFromUi();
                      },
                    ),
                    FilterChip(
                      key: const ValueKey('sync_include_watch_later_switch'),
                      label: Text(
                        ptiloL10n(context, '包含稍后再看', 'Include Watch Later'),
                      ),
                      selected: _syncIncludeWatchLater,
                      onSelected: (v) async {
                        setState(() => _syncIncludeWatchLater = v);
                        await _persistFromUi();
                      },
                    ),
                    FilterChip(
                      key: const ValueKey('sync_include_mutes_switch'),
                      label: Text(
                        ptiloL10n(context, '包含屏蔽规则', 'Include Mute Rules'),
                      ),
                      selected: _syncIncludeMutes,
                      onSelected: (v) async {
                        setState(() => _syncIncludeMutes = v);
                        await _persistFromUi();
                      },
                    ),
                    FilterChip(
                      key: const ValueKey('sync_include_collections_switch'),
                      label: Text(
                        ptiloL10n(
                          context,
                          '包含标签池与本地收藏集',
                          'Include Collections & Pools',
                        ),
                      ),
                      selected: _syncIncludeCollections,
                      onSelected: (v) async {
                        setState(() => _syncIncludeCollections = v);
                        await _persistFromUi();
                      },
                    ),
                  ],
                ),
              ],
            ),
          ),
          const SizedBox(height: 18),

          KeyedSubtree(
            key: _jsonKey,
            child: PtiloSyncJsonSection(
              sectionKey: GlobalKey(),
              busy: _busy,
              controller: _jsonBackupCtrl,
              onChanged: (_) => setState(() {}),
              onImportJson: _handleImportJsonText,
              onExportJson: _handleExportJsonText,
              onCopied: () => setState(() {
                _statusMessage = t.ptilo.config_json_copied_to_clipboard;
                _statusIsError = false;
              }),
              onImportWidgetsOnly: _handleImportWidgetsOnlyFromJson,
            ),
          ),
        ],
      ),
    );
  }
}
