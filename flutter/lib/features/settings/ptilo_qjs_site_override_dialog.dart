import 'package:file_selector/file_selector.dart';
import 'package:flutter/material.dart';
import 'package:ptilo_flutter/features/settings/ptilo_settings_sections.dart';
import 'package:ptilo_flutter/workspace/ptilo_qjs_site_override_service.dart';
import 'package:venire_design_system/venire_design_system.dart';
import 'package:venire_source_contracts/venire_source_contracts.dart';

/// 参照 Rossi `PluginSettingsPage` 的 QuickJS 站点脚本外部更新与覆盖弹窗：
/// - 查看当前生效版本（内置 / 外部覆盖）、插件 ID 与宿主状态；
/// - 支持从网络直链（含 GitHub 代理降级 + `.cjs.br` 解压）或本地文件（`.js` / `.cjs` / `.br`）热覆盖；
/// - 支持配置自定义更新地址（`updateUrl`）并按自身通道检查同步；
/// - 支持一键恢复编译时内置基线。
Future<void> showPtiloQjsSiteOverrideDialog(
  BuildContext context, {
  required String siteId,
  required String siteName,
  PtiloQjsSiteOverrideService? service,
  VenireQjsSitePluginRegistry? registry,
}) {
  final svc = service ?? PtiloQjsSiteOverrideService.instance;
  final reg = registry ?? VenireQjsSitePluginRegistry.instance;
  return showVenireOverlay<void>(
    context: context,
    builder: (dialogContext) => _PtiloQjsSiteOverrideDialog(
      siteId: siteId,
      siteName: siteName,
      service: svc,
      registry: reg,
    ),
  );
}

/// 通用导入弹窗：不限定站点 ID，按脚本 `getInfo().uuid` 自动匹配覆盖既有站点或新增外部 QJS 站点。
Future<void> showPtiloQjsSiteImportDialog(
  BuildContext context, {
  PtiloQjsSiteOverrideService? service,
}) {
  final svc = service ?? PtiloQjsSiteOverrideService.instance;
  return showVenireOverlay<void>(
    context: context,
    builder: (dialogContext) => _PtiloQjsSiteImportDialog(service: svc),
  );
}

class _PtiloQjsSiteOverrideDialog extends StatefulWidget {
  const _PtiloQjsSiteOverrideDialog({
    required this.siteId,
    required this.siteName,
    required this.service,
    required this.registry,
  });

  final String siteId;
  final String siteName;
  final PtiloQjsSiteOverrideService service;
  final VenireQjsSitePluginRegistry registry;

  @override
  State<_PtiloQjsSiteOverrideDialog> createState() =>
      _PtiloQjsSiteOverrideDialogState();
}

class _PtiloQjsSiteOverrideDialogState
    extends State<_PtiloQjsSiteOverrideDialog> {
  late final TextEditingController _updateUrlCtrl;
  bool _busy = false;
  String? _statusMessage;
  bool _statusIsError = false;

  @override
  void initState() {
    super.initState();
    _updateUrlCtrl = TextEditingController(
      text: widget.service.customUpdateUrlFor(widget.siteId),
    );
  }

  @override
  void dispose() {
    _updateUrlCtrl.dispose();
    super.dispose();
  }

  Future<void> _runAction(Future<String> Function() action) async {
    if (_busy) return;
    setState(() {
      _busy = true;
      _statusMessage = null;
      _statusIsError = false;
    });
    try {
      final msg = await action();
      if (!mounted) return;
      setState(() {
        _statusMessage = msg;
        _statusIsError = false;
      });
      VenireToast.show(context, msg, tone: VenireTone.success);
    } catch (e) {
      final msg = PtiloQjsSiteOverrideService.normalizeErrorMessage(e);
      if (!mounted) return;
      setState(() {
        _statusMessage = msg;
        _statusIsError = true;
      });
      VenireToast.show(context, msg, tone: VenireTone.error);
    } finally {
      if (mounted) setState(() => _busy = false);
    }
  }

  Future<void> _overrideFromNetwork() async {
    final url = await _promptNetworkUrl(
      context,
      title: '从网络地址覆盖 ${widget.siteName}',
      initialUrl: _updateUrlCtrl.text.trim(),
    );
    if (url == null || url.trim().isEmpty || !mounted) return;
    await _runAction(() async {
      final record = await widget.service.installFromNetworkUrl(
        url,
        expectedSourceId: widget.siteId,
        saveAsCustomUpdateUrl: _updateUrlCtrl.text.trim().isEmpty,
      );
      if (_updateUrlCtrl.text.trim().isEmpty) {
        _updateUrlCtrl.text = url.trim();
      }
      return '已覆盖为外部版本 v${record.version}';
    });
  }

  Future<void> _overrideFromLocal() async {
    // 参照 Rossi `pickPluginScriptFile`：刻意不过滤后缀，避免系统过滤掉 `.cjs` / `.br`。
    final file = await openFile();
    if (file == null || !mounted) return;
    await _runAction(() async {
      final bytes = await file.readAsBytes();
      final record = await widget.service.installFromLocalBytes(
        bytes,
        fileName: file.name,
        expectedSourceId: widget.siteId,
      );
      return '已从本地文件覆盖为 v${record.version}';
    });
  }

  Future<void> _syncFromChannel({bool force = false}) async {
    await widget.service.setCustomUpdateUrl(
      widget.siteId,
      _updateUrlCtrl.text.trim(),
    );
    await _runAction(() async {
      final updated = await widget.service.syncFromUpdateChannel(
        widget.siteId,
        forceWhenSameVersion: force,
      );
      final active = widget.registry.bySourceId(widget.siteId);
      return updated
          ? '已同步至最新外部版本 v${active?.version ?? ''}'
          : '当前已是最新版本（v${active?.version ?? ''}）';
    });
  }

  Future<void> _revertBuiltIn() async {
    await _runAction(() async {
      final reverted = await widget.service.revertToBuiltIn(widget.siteId);
      final active = widget.registry.bySourceId(widget.siteId);
      return reverted
          ? '已恢复内置版本（v${active?.version ?? ''}）'
          : '当前未启用外部覆盖';
    });
  }

  @override
  Widget build(BuildContext context) {
    final scheme = Theme.of(context).colorScheme;
    final textTheme = Theme.of(context).textTheme;
    return ListenableBuilder(
      listenable: widget.service,
      builder: (context, _) {
        final active = widget.registry.bySourceId(widget.siteId);
        final builtIn = widget.registry.builtInBySourceId(widget.siteId);
        final overrideRecord = widget.service.overrideFor(widget.siteId);
        final isOverride = overrideRecord != null;
        final channel = widget.service.resolveUpdateChannel(widget.siteId);
        final hostAvailable = widget.registry.hasAvailableHost;

        return PtiloExpressiveDialogShell(
          key: ValueKey('ptilo_qjs_override_dialog_${widget.siteId}'),
          title: '${widget.siteName} · QuickJS 脚本管理',
          maxWidth: 520,
          footer: Row(
            mainAxisAlignment: MainAxisAlignment.end,
            children: [
              if (isOverride && builtIn != null)
                TextButton.icon(
                  key: const ValueKey('ptilo_qjs_revert_builtin_btn'),
                  onPressed: _busy ? null : _revertBuiltIn,
                  icon: const Icon(Icons.restore_rounded, size: 18),
                  label: const Text('恢复内置'),
                ),
              const Spacer(),
              TextButton(
                onPressed: _busy ? null : () => Navigator.of(context).pop(),
                child: const Text('关闭'),
              ),
            ],
          ),
          child: Column(
            mainAxisSize: MainAxisSize.min,
            crossAxisAlignment: CrossAxisAlignment.stretch,
            spacing: 12,
            children: [
              Container(
                padding: const EdgeInsets.all(12),
                decoration: BoxDecoration(
                  color: scheme.surfaceContainerHigh,
                  borderRadius: BorderRadius.circular(14),
                ),
                child: Column(
                  crossAxisAlignment: CrossAxisAlignment.start,
                  spacing: 6,
                  children: [
                    Row(
                      children: [
                        Expanded(
                          child: Text(
                            active?.pluginId ?? 'ptilo.site.${widget.siteId}',
                            style: textTheme.labelLarge?.copyWith(
                              fontWeight: FontWeight.w700,
                            ),
                          ),
                        ),
                        Chip(
                          visualDensity: VisualDensity.compact,
                          backgroundColor: isOverride
                              ? scheme.tertiaryContainer
                              : scheme.secondaryContainer,
                          label: Text(
                            isOverride
                                ? '外部覆盖 v${active?.version ?? ''}'
                                : '内置 v${active?.version ?? ''}',
                            style: textTheme.labelSmall?.copyWith(
                              fontWeight: FontWeight.w700,
                              color: isOverride
                                  ? scheme.onTertiaryContainer
                                  : scheme.onSecondaryContainer,
                            ),
                          ),
                        ),
                      ],
                    ),
                    if (builtIn != null && isOverride)
                      Text(
                        '内置基线：v${builtIn.version}',
                        style: textTheme.bodySmall?.copyWith(
                          color: scheme.onSurfaceVariant,
                        ),
                      ),
                    if (overrideRecord != null &&
                        overrideRecord.sourceLabel.isNotEmpty)
                      Text(
                        '覆盖来源：${overrideRecord.sourceLabel}',
                        maxLines: 2,
                        overflow: TextOverflow.ellipsis,
                        style: textTheme.bodySmall?.copyWith(
                          color: scheme.onSurfaceVariant,
                        ),
                      ),
                    if (channel.npmName.isNotEmpty)
                      Text(
                        'npm 通道：${channel.npmName}',
                        style: textTheme.bodySmall?.copyWith(
                          color: scheme.onSurfaceVariant,
                        ),
                      ),
                    if (!hostAvailable)
                      Text(
                        'QuickJS 运行时宿主未连接（打开 Rossi/Venire 完整运行时后可实时校验并热更新）',
                        style: textTheme.bodySmall?.copyWith(
                          color: scheme.error,
                        ),
                      ),
                  ],
                ),
              ),
              TextField(
                key: const ValueKey('ptilo_qjs_update_url_input'),
                controller: _updateUrlCtrl,
                enabled: !_busy,
                decoration: InputDecoration(
                  isDense: true,
                  labelText: '外部更新地址（GitHub Release API 或 .cjs / .cjs.br 直链）',
                  hintText: '输入 Release API 或脚本直链地址',
                  suffixIcon: IconButton(
                    tooltip: '保存更新地址',
                    icon: const Icon(Icons.save_outlined, size: 18),
                    onPressed: _busy
                        ? null
                        : () => _runAction(() async {
                            await widget.service.setCustomUpdateUrl(
                              widget.siteId,
                              _updateUrlCtrl.text.trim(),
                            );
                            return '已保存更新地址';
                          }),
                  ),
                ),
              ),
              Wrap(
                spacing: 8,
                runSpacing: 8,
                children: [
                  FilledButton.icon(
                    key: const ValueKey('ptilo_qjs_sync_channel_btn'),
                    onPressed: _busy ? null : () => _syncFromChannel(),
                    icon: const Icon(Icons.sync_rounded, size: 18),
                    label: const Text('检查并同步更新'),
                  ),
                  FilledButton.tonalIcon(
                    key: const ValueKey('ptilo_qjs_override_network_btn'),
                    onPressed: _busy ? null : _overrideFromNetwork,
                    icon: const Icon(Icons.cloud_download_outlined, size: 18),
                    label: const Text('网络地址覆盖'),
                  ),
                  OutlinedButton.icon(
                    key: const ValueKey('ptilo_qjs_override_local_btn'),
                    onPressed: _busy ? null : _overrideFromLocal,
                    icon: const Icon(Icons.folder_open_outlined, size: 18),
                    label: const Text('本地文件覆盖'),
                  ),
                ],
              ),
              if (_busy) const LinearProgressIndicator(minHeight: 3),
              if (_statusMessage != null)
                Text(
                  _statusMessage!,
                  style: textTheme.bodySmall?.copyWith(
                    color: _statusIsError ? scheme.error : scheme.primary,
                    fontWeight: FontWeight.w600,
                  ),
                ),
            ],
          ),
        );
      },
    );
  }
}

class _PtiloQjsSiteImportDialog extends StatefulWidget {
  const _PtiloQjsSiteImportDialog({required this.service});

  final PtiloQjsSiteOverrideService service;

  @override
  State<_PtiloQjsSiteImportDialog> createState() =>
      _PtiloQjsSiteImportDialogState();
}

class _PtiloQjsSiteImportDialogState extends State<_PtiloQjsSiteImportDialog> {
  final _urlCtrl = TextEditingController();
  bool _busy = false;
  String? _status;
  bool _isError = false;

  @override
  void dispose() {
    _urlCtrl.dispose();
    super.dispose();
  }

  Future<void> _run(Future<String> Function() action) async {
    if (_busy) return;
    setState(() {
      _busy = true;
      _status = null;
      _isError = false;
    });
    try {
      final msg = await action();
      if (!mounted) return;
      VenireToast.show(context, msg, tone: VenireTone.success);
      Navigator.of(context).pop();
    } catch (e) {
      final msg = PtiloQjsSiteOverrideService.normalizeErrorMessage(e);
      if (!mounted) return;
      setState(() {
        _status = msg;
        _isError = true;
      });
    } finally {
      if (mounted) setState(() => _busy = false);
    }
  }

  @override
  Widget build(BuildContext context) {
    final scheme = Theme.of(context).colorScheme;
    return PtiloExpressiveDialogShell(
      key: const ValueKey('ptilo_qjs_import_dialog'),
      title: '导入 / 覆盖 QuickJS 站点脚本',
      maxWidth: 480,
      footer: Row(
        mainAxisAlignment: MainAxisAlignment.end,
        children: [
          TextButton(
            onPressed: _busy ? null : () => Navigator.of(context).pop(),
            child: const Text('取消'),
          ),
        ],
      ),
      child: Column(
        mainAxisSize: MainAxisSize.min,
        crossAxisAlignment: CrossAxisAlignment.stretch,
        spacing: 12,
        children: [
          Text(
            '支持 .js / .cjs / .cjs.br 插件脚本。系统会自动调用 getInfo() 识别站点 ID，若与内置站点匹配则热覆盖该站点，否则注册为新外部站点。',
            style: Theme.of(context).textTheme.bodySmall?.copyWith(
              color: scheme.onSurfaceVariant,
            ),
          ),
          TextField(
            key: const ValueKey('ptilo_qjs_import_url_input'),
            controller: _urlCtrl,
            enabled: !_busy,
            decoration: const InputDecoration(
              isDense: true,
              labelText: '网络脚本地址',
              hintText: '输入 .js / .cjs / .cjs.br 脚本直链',
            ),
          ),
          Wrap(
            spacing: 8,
            runSpacing: 8,
            children: [
              FilledButton.tonalIcon(
                key: const ValueKey('ptilo_qjs_import_network_btn'),
                onPressed: _busy
                    ? null
                    : () => _run(() async {
                        final record = await widget.service
                            .installFromNetworkUrl(
                              _urlCtrl.text,
                              saveAsCustomUpdateUrl: true,
                            );
                        return '已加载 ${record.displayName} v${record.version}';
                      }),
                icon: const Icon(Icons.cloud_download_outlined, size: 18),
                label: const Text('从网络地址导入'),
              ),
              OutlinedButton.icon(
                key: const ValueKey('ptilo_qjs_import_local_btn'),
                onPressed: _busy
                    ? null
                    : () async {
                        final file = await openFile();
                        if (file == null || !mounted) return;
                        await _run(() async {
                          final bytes = await file.readAsBytes();
                          final record = await widget.service
                              .installFromLocalBytes(
                                bytes,
                                fileName: file.name,
                              );
                          return '已从本地导入 ${record.displayName} v${record.version}';
                        });
                      },
                icon: const Icon(Icons.folder_open_outlined, size: 18),
                label: const Text('选择本地文件'),
              ),
            ],
          ),
          if (_busy) const LinearProgressIndicator(minHeight: 3),
          if (_status != null)
            Text(
              _status!,
              style: Theme.of(context).textTheme.bodySmall?.copyWith(
                color: _isError ? scheme.error : scheme.primary,
              ),
            ),
        ],
      ),
    );
  }
}

Future<String?> _promptNetworkUrl(
  BuildContext context, {
  required String title,
  String initialUrl = '',
}) async {
  final ctrl = TextEditingController(text: initialUrl);
  try {
    return await showVenireOverlay<String>(
      context: context,
      builder: (dialogContext) => PtiloExpressiveDialogShell(
        key: const ValueKey('ptilo_qjs_network_url_prompt'),
        title: title,
        maxWidth: 460,
        footer: Row(
          mainAxisAlignment: MainAxisAlignment.end,
          spacing: 8,
          children: [
            TextButton(
              onPressed: () => Navigator.of(dialogContext).pop(),
              child: const Text('取消'),
            ),
            FilledButton(
              onPressed: () =>
                  Navigator.of(dialogContext).pop(ctrl.text.trim()),
              child: const Text('开始覆盖'),
            ),
          ],
        ),
        child: TextField(
          controller: ctrl,
          autofocus: true,
          decoration: const InputDecoration(
            isDense: true,
            labelText: '插件脚本地址（支持 .js / .cjs / .cjs.br）',
            hintText: '输入插件脚本的网络地址',
          ),
          onSubmitted: (v) => Navigator.of(dialogContext).pop(v.trim()),
        ),
      ),
    );
  } finally {
    ctrl.dispose();
  }
}
