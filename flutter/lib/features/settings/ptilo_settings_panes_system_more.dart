part of 'ptilo_settings_panes_system.dart';

/// 1:1 复刻原版 `39_settings_favorites` (`PtiloCollectionManagementPane` 收藏探索器)
/// 与 `40_settings_mutes` (`MuteSettingsDetailPane` 屏蔽管理) + `43_settings_backup_restore` + `44_settings_plugins`。
class PtiloFavoritesExplorerPane extends StatefulWidget {
  const PtiloFavoritesExplorerPane({
    super.key,
    required this.controller,
    required this.settingsStore,
    this.onBack,
  });

  final PtiloWorkspaceController controller;
  final PtiloSettingsStore settingsStore;
  final VoidCallback? onBack;

  @override
  State<PtiloFavoritesExplorerPane> createState() =>
      _PtiloFavoritesExplorerPaneState();
}

class _PtiloFavoritesExplorerPaneState
    extends State<PtiloFavoritesExplorerPane> {
  int _topMode = 0; // 0: 收藏, 1: 屏蔽
  int _subTab = 0; // 0: 标签, 1: 画师, 2: 作品, 3: 筛选
  final TextEditingController _searchCtrl = TextEditingController();
  String _query = '';

  @override
  void dispose() {
    _searchCtrl.dispose();
    super.dispose();
  }

  @override
  Widget build(BuildContext context) {
    final scheme = Theme.of(context).colorScheme;
    final tt = Theme.of(context).textTheme;
    final tags = _topMode == 0
        ? widget.controller.favoriteTags
        : widget.controller.mutedTags;
    final filtered = _query.trim().isEmpty
        ? tags
        : tags
              .where(
                (e) => e.toLowerCase().contains(_query.trim().toLowerCase()),
              )
              .toList(growable: false);

    return VenireExpressiveThemeBridge(
      child: Material(
        color: ptiloSettingsPaneBackground(scheme),
        child: ListView(
          key: const ValueKey('settings_pane_favorites'),
          padding: const EdgeInsets.fromLTRB(22, 20, 22, 110),
          children: [
            if (widget.onBack != null) ...[
              Align(
                alignment: Alignment.centerLeft,
                child: IconButton.filledTonal(
                  onPressed: widget.onBack,
                  icon: const Icon(Icons.arrow_back_rounded, size: 18),
                  tooltip: t.ptilo.back,
                ),
              ),
              const SizedBox(height: 10),
            ],
            Text(
              ptiloL10n(context, '标签探索器', 'Tag Explorer'),
              style: tt.headlineMedium?.copyWith(fontWeight: FontWeight.w700),
            ),
            const SizedBox(height: 2),
            Text(
              ptiloL10n(
                context,
                '收藏标签的个人索引',
                'Personal index of favorite tags',
              ),
              style: tt.bodySmall?.copyWith(color: scheme.onSurfaceVariant),
            ),
            const SizedBox(height: 14),
            PtiloConnectedPillGroup<int>(
              keyPrefix: 'fav_top_mode',
              selectedValue: _topMode,
              onSelected: (v) => setState(() => _topMode = v),
              options: [
                (value: 0, label: t.ptilo.bookmark, icon: null),
                (
                  value: 1,
                  label: ptiloL10n(context, '屏蔽', 'Muted'),
                  icon: null,
                ),
              ],
            ),
            const SizedBox(height: 8),
            Row(
              children: [
                Expanded(
                  child: PtiloConnectedPillGroup<int>(
                    keyPrefix: 'fav_sub_tab',
                    selectedValue: _subTab,
                    onSelected: (v) => setState(() => _subTab = v),
                    options: [
                      (
                        value: 0,
                        label: ptiloSettingTranslations(context).ptilo.tags,
                        icon: null,
                      ),
                      (
                        value: 1,
                        label: ptiloL10n(context, '画师', 'Artists'),
                        icon: null,
                      ),
                      (
                        value: 2,
                        label: ptiloL10n(context, '作品', 'Works'),
                        icon: null,
                      ),
                    ],
                  ),
                ),
                const SizedBox(width: 4),
                TextButton(
                  key: const ValueKey('fav_sub_tab_3'),
                  onPressed: () => setState(() => _subTab = 3),
                  child: Text(ptiloL10n(context, '筛选', 'Filter')),
                ),
              ],
            ),
            const SizedBox(height: 4),
            Padding(
              padding: const EdgeInsets.only(left: 4),
              child: Text(
                ptiloL10n(context, '插画 · 公开', 'Illustrations · Public'),
                style: tt.labelSmall?.copyWith(color: scheme.onSurfaceVariant),
              ),
            ),
            const SizedBox(height: 8),
            Row(
              children: [
                Expanded(
                  child: SearchBar(
                    controller: _searchCtrl,
                    onChanged: (v) => setState(() => _query = v),
                    hintText: ptiloL10n(context, '搜索标签...', 'Search tags...'),
                    constraints: const BoxConstraints(
                      minHeight: 42,
                      maxHeight: 42,
                    ),
                    elevation: const WidgetStatePropertyAll(0),
                    backgroundColor: WidgetStatePropertyAll(
                      scheme.surfaceContainerHigh,
                    ),
                    leading: Icon(
                      Icons.search_rounded,
                      size: 18,
                      color: scheme.onSurfaceVariant,
                    ),
                  ),
                ),
                const SizedBox(width: 8),
                FilledButton.tonal(
                  onPressed: () => setState(() {}),
                  child: Text(ptiloL10n(context, '索引', 'Index')),
                ),
              ],
            ),
            const SizedBox(height: 10),
            Text(
              '${filtered.length} / ${tags.length} ${ptiloL10n(context, '个 · 原始标签与 Pixiv 收藏分类', 'items · tags & Pixiv bookmark categories')}',
              style: tt.labelSmall?.copyWith(
                color: scheme.onSurfaceVariant,
                fontWeight: FontWeight.w700,
              ),
            ),
            const SizedBox(height: 10),
            if (filtered.isEmpty)
              Padding(
                padding: const EdgeInsets.symmetric(vertical: 16),
                child: Text(
                  _topMode == 0
                      ? ptiloL10n(context, '还没有收藏标签', 'No favorite tags yet')
                      : t.ptilo.no_muted_tags_yet,
                  style: tt.bodyMedium?.copyWith(
                    color: scheme.onSurfaceVariant,
                  ),
                ),
              )
            else
              Wrap(
                spacing: 8,
                runSpacing: 8,
                children: [
                  for (final tag in filtered)
                    ActionChip(
                      label: Text(
                        tag.startsWith('#') ? tag : '#$tag',
                      ),
                      onPressed: () {},
                    ),
                ],
              ),
          ],
        ),
      ),
    );
  }
}

/// 1:1 复刻原版 `43_settings_backup_restore` (`BackupRestoreDetailPane.kt`)。
class PtiloBackupRestorePane extends StatefulWidget {
  const PtiloBackupRestorePane({
    super.key,
    required this.settingsStore,
    this.onBack,
  });

  final PtiloSettingsStore settingsStore;
  final VoidCallback? onBack;

  @override
  State<PtiloBackupRestorePane> createState() => _PtiloBackupRestorePaneState();
}

class _PtiloBackupRestorePaneState extends State<PtiloBackupRestorePane> {
  final TextEditingController _jsonCtrl = TextEditingController();
  String? _statusMsg;

  @override
  void dispose() {
    _jsonCtrl.dispose();
    super.dispose();
  }

  @override
  Widget build(BuildContext context) {
    final scheme = Theme.of(context).colorScheme;
    final tt = Theme.of(context).textTheme;
    return VenireExpressiveThemeBridge(
      child: Material(
        color: ptiloSettingsPaneBackground(scheme),
        child: ListView(
          key: const ValueKey('settings_pane_backup_restore'),
          padding: const EdgeInsets.fromLTRB(22, 20, 22, 110),
          children: [
            if (widget.onBack != null) ...[
              Align(
                alignment: Alignment.centerLeft,
                child: IconButton.filledTonal(
                  onPressed: widget.onBack,
                  icon: const Icon(Icons.arrow_back_rounded, size: 18),
                  tooltip: t.ptilo.back,
                ),
              ),
              const SizedBox(height: 10),
            ],
            Text(
              ptiloL10n(context, '备份与恢复', 'Backup & Restore'),
              style: tt.headlineMedium?.copyWith(fontWeight: FontWeight.w700),
            ),
            const SizedBox(height: 2),
            Text(
              ptiloL10n(
                context,
                '自动剥离凭据 · 支持本地文件与 Shaft 互导',
                'Auto-strips credentials · local JSON & Shaft interop',
              ),
              style: tt.bodySmall?.copyWith(color: scheme.onSurfaceVariant),
            ),
            const SizedBox(height: 16),
            PtiloSegmentedTile(
              index: 0,
              count: 2,
              onTap: () async {
                final json = await widget.settingsStore.exportFullJson();
                if (!mounted) return;
                setState(() {
                  _jsonCtrl.text = json;
                  _statusMsg = ptiloL10n(
                    context,
                    '已生成脱敏完整备份 JSON，可直接在下方复制或保存',
                    'Generated sanitized backup JSON below',
                  );
                });
              },
              child: Row(
                children: [
                  const Icon(Icons.backup_rounded, size: 22),
                  const SizedBox(width: 14),
                  Expanded(
                    child: Column(
                      crossAxisAlignment: CrossAxisAlignment.start,
                      children: [
                        Text(
                          ptiloL10n(
                            context,
                            '备份设置到本地文件',
                            'Backup Settings to Local File',
                          ),
                          style: tt.titleSmall?.copyWith(
                            fontWeight: FontWeight.w700,
                          ),
                        ),
                        Text(
                          ptiloL10n(
                            context,
                            '导出脱敏后的完整 Ptilo + Shaft JSON 配置文件',
                            'Export sanitized full Ptilo + Shaft JSON config',
                          ),
                          style: tt.bodySmall?.copyWith(
                            color: scheme.onSurfaceVariant,
                          ),
                        ),
                      ],
                    ),
                  ),
                ],
              ),
            ),
            PtiloSegmentedTile(
              index: 1,
              count: 2,
              onTap: () async {
                final raw = _jsonCtrl.text.trim();
                if (raw.isEmpty) {
                  setState(() {
                    _statusMsg = ptiloL10n(
                      context,
                      '请在下方输入框粘贴 Shaft / Ptilo JSON 后点击恢复',
                      'Paste Shaft / Ptilo JSON below first',
                    );
                  });
                  return;
                }
                final ok = await widget.settingsStore.importFullJson(raw);
                if (!mounted) return;
                setState(() {
                  _statusMsg = ok
                      ? ptiloL10n(
                          context,
                          '已从 JSON 恢复全部设置',
                          'Restored settings from JSON',
                        )
                      : ptiloL10n(
                          context,
                          '恢复失败：JSON 格式无效',
                          'Restore failed: invalid JSON',
                        );
                });
              },
              child: Row(
                children: [
                  const Icon(Icons.restore_rounded, size: 22),
                  const SizedBox(width: 14),
                  Expanded(
                    child: Column(
                      crossAxisAlignment: CrossAxisAlignment.start,
                      children: [
                        Text(
                          ptiloL10n(
                            context,
                            '从本地文件恢复设置',
                            'Restore Settings from Local File',
                          ),
                          style: tt.titleSmall?.copyWith(
                            fontWeight: FontWeight.w700,
                          ),
                        ),
                        Text(
                          ptiloL10n(
                            context,
                            '导入本地 JSON 备份或 Android Shaft 导出的配置文件',
                            'Import local JSON backup or Shaft exported config',
                          ),
                          style: tt.bodySmall?.copyWith(
                            color: scheme.onSurfaceVariant,
                          ),
                        ),
                      ],
                    ),
                  ),
                ],
              ),
            ),
            if (_statusMsg != null) ...[
              const SizedBox(height: 10),
              Container(
                padding: const EdgeInsets.all(12),
                decoration: BoxDecoration(
                  color: scheme.secondaryContainer,
                  borderRadius: BorderRadius.circular(14),
                ),
                child: Text(
                  _statusMsg!,
                  style: tt.bodySmall?.copyWith(
                    color: scheme.onSecondaryContainer,
                  ),
                ),
              ),
            ],
            const SizedBox(height: 16),
            PtiloSegmentedTile(
              index: 0,
              count: 2,
              child: Column(
                crossAxisAlignment: CrossAxisAlignment.start,
                children: [
                  Text(
                    ptiloL10n(
                      context,
                      'Shaft Settings JSON 剪贴板同步',
                      'Shaft Settings JSON Clipboard Sync',
                    ),
                    style: tt.titleSmall?.copyWith(fontWeight: FontWeight.w800),
                  ),
                  const SizedBox(height: 2),
                  Text(
                    ptiloL10n(
                      context,
                      '粘贴 Android Shaft 导出的 Settings JSON，或点击导出生成脱敏配置。',
                      'Paste Shaft Settings JSON or export sanitized config.',
                    ),
                    style: tt.bodySmall?.copyWith(
                      color: scheme.onSurfaceVariant,
                    ),
                  ),
                  const SizedBox(height: 10),
                  TextField(
                    key: const ValueKey('backup_restore_json_input'),
                    controller: _jsonCtrl,
                    maxLines: 6,
                    decoration: InputDecoration(
                      hintText: 'Shaft / Ptilo JSON',
                      border: OutlineInputBorder(
                        borderRadius: BorderRadius.circular(16),
                      ),
                    ),
                  ),
                ],
              ),
            ),
            PtiloSegmentedTile(
              index: 1,
              count: 2,
              child: Wrap(
                spacing: 10,
                runSpacing: 4,
                children: [
                  FilledButton(
                    key: const ValueKey('backup_restore_import_btn'),
                    onPressed: () async {
                      final raw = _jsonCtrl.text.trim();
                      if (raw.isEmpty) return;
                      final ok = await widget.settingsStore.importFullJson(raw);
                      if (!mounted) return;
                      setState(() {
                        _statusMsg = ok
                            ? ptiloL10n(
                                context,
                                '导入 JSON 成功',
                                'Imported JSON successfully',
                              )
                            : ptiloL10n(
                                context,
                                '导入失败：JSON 无效',
                                'Import failed: invalid JSON',
                              );
                      });
                    },
                    child: Text(ptiloL10n(context, '导入 JSON', 'Import JSON')),
                  ),
                  FilledButton.tonal(
                    key: const ValueKey('backup_restore_export_btn'),
                    onPressed: () async {
                      final json = await widget.settingsStore.exportFullJson();
                      if (!mounted) return;
                      setState(() => _jsonCtrl.text = json);
                    },
                    child: Text(
                      ptiloL10n(context, '导出当前 JSON', 'Export Current JSON'),
                    ),
                  ),
                ],
              ),
            ),
          ],
        ),
      ),
    );
  }
}

/// 1:1 复刻原版 `44_settings_plugins` (`PtiloPluginSettingsPane.kt`)。
class PtiloPluginSettingsPane extends StatelessWidget {
  const PtiloPluginSettingsPane({
    super.key,
    required this.settingsStore,
    this.onBack,
  });

  final PtiloSettingsStore settingsStore;
  final VoidCallback? onBack;

  @override
  Widget build(BuildContext context) {
    final scheme = Theme.of(context).colorScheme;
    final tt = Theme.of(context).textTheme;
    final pluginsDir = settingsStore.stringValue(
      'plugins.rootDir',
      '~/.ptilo/plugins',
    );
    return VenireExpressiveThemeBridge(
      child: Material(
        color: ptiloSettingsPaneBackground(scheme),
        child: ListView(
          key: const ValueKey('settings_pane_plugins'),
          padding: const EdgeInsets.fromLTRB(22, 20, 22, 110),
          children: [
            if (onBack != null) ...[
              Align(
                alignment: Alignment.centerLeft,
                child: IconButton.filledTonal(
                  onPressed: onBack,
                  icon: const Icon(Icons.arrow_back_rounded, size: 18),
                  tooltip: t.ptilo.back,
                ),
              ),
              const SizedBox(height: 10),
            ],
            Text(
              ptiloL10n(context, '插件管理', 'Plugin Manager'),
              style: tt.headlineMedium?.copyWith(fontWeight: FontWeight.w700),
            ),
            const SizedBox(height: 2),
            Text(
              ptiloL10n(
                context,
                'Zipline 沙盒扩展 · 与 CLI / MCP 共用插件目录',
                'Zipline sandboxed extensions · shared with CLI / MCP',
              ),
              style: tt.bodySmall?.copyWith(color: scheme.onSurfaceVariant),
            ),
            const SizedBox(height: 16),
            M3ECard(
              variant: M3ECardVariant.filled,
              color: scheme.surfaceContainerHigh,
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
                        Expanded(
                          child: Column(
                            crossAxisAlignment: CrossAxisAlignment.start,
                            children: [
                              Text(
                                ptiloL10n(
                                  context,
                                  '已安装 0 个 · 已启用 0 个',
                                  '0 installed · 0 enabled',
                                ),
                                style: tt.titleSmall?.copyWith(
                                  fontWeight: FontWeight.w800,
                                ),
                              ),
                              Text(
                                '${ptiloL10n(context, '插件目录', 'Plugins dir')}: $pluginsDir',
                                maxLines: 1,
                                overflow: TextOverflow.ellipsis,
                                style: tt.bodySmall?.copyWith(
                                  color: scheme.onSurfaceVariant,
                                ),
                              ),
                            ],
                          ),
                        ),
                        IconButton.filledTonal(
                          onPressed: () => settingsStore.hydrate(),
                          icon: const Icon(Icons.refresh_rounded, size: 18),
                          tooltip: ptiloL10n(
                            context,
                            '刷新插件列表',
                            'Refresh plugins',
                          ),
                        ),
                      ],
                    ),
                    const SizedBox(height: 12),
                    Wrap(
                      spacing: 8,
                      runSpacing: 8,
                      children: [
                        FilledButton.icon(
                          onPressed: () {},
                          icon: const Icon(Icons.folder_rounded, size: 16),
                          label: Text(
                            ptiloL10n(
                              context,
                              '本地安装 .ptplugin',
                              'Install Local .ptplugin',
                            ),
                          ),
                        ),
                        FilledButton.tonalIcon(
                          onPressed: () {},
                          icon: const Icon(Icons.add_rounded, size: 16),
                          label: Text(
                            ptiloL10n(context, '从 URL 安装', 'Install from URL'),
                          ),
                        ),
                      ],
                    ),
                  ],
                ),
              ),
            ),
            const SizedBox(height: 14),
            Text(
              ptiloL10n(context, '已安装插件 (0)', 'Installed Plugins (0)'),
              style: tt.labelLarge?.copyWith(
                color: scheme.primary,
                fontWeight: FontWeight.w800,
              ),
            ),
            const SizedBox(height: 8),
            M3ECard(
              variant: M3ECardVariant.filled,
              color: ptiloSettingsCardBackground(scheme),
              borderRadius: BorderRadius.circular(20),
              elevation: 0,
              padding: const EdgeInsets.all(20),
              child: Material(
                type: MaterialType.transparency,
                child: Column(
                  children: [
                    Icon(
                      Icons.bolt_rounded,
                      size: 28,
                      color: scheme.onSurfaceVariant,
                    ),
                    const SizedBox(height: 8),
                    Text(
                      ptiloL10n(context, '尚未安装任何插件', 'No plugins installed'),
                      style: tt.titleSmall?.copyWith(
                        fontWeight: FontWeight.w700,
                      ),
                    ),
                    const SizedBox(height: 4),
                    Text(
                      ptiloL10n(
                        context,
                        '点击上方「本地安装 .ptplugin」或通过 CLI `ptilo plugin install` 安装后，桌面端与 CLI 将自动同步。',
                        'Install via button above or CLI `ptilo plugin install`.',
                      ),
                      textAlign: TextAlign.center,
                      style: tt.bodySmall?.copyWith(
                        color: scheme.onSurfaceVariant,
                      ),
                    ),
                  ],
                ),
              ),
            ),
            const SizedBox(height: 14),
            Text(
              ptiloL10n(context, '已激活扩展点能力', 'Active Extension Capabilities'),
              style: tt.labelLarge?.copyWith(
                color: scheme.primary,
                fontWeight: FontWeight.w800,
              ),
            ),
            const SizedBox(height: 4),
            Text(
              ptiloL10n(
                context,
                '命令 (0) · 搜索源 (0) · 过滤器 (0) · 排序器 (0) · 作品动作 (0) · MCP 工具 (0)',
                'Commands (0) · Providers (0) · Filters (0) · Sorters (0) · Actions (0) · MCP (0)',
              ),
              style: tt.bodySmall?.copyWith(color: scheme.onSurfaceVariant),
            ),
          ],
        ),
      ),
    );
  }
}
