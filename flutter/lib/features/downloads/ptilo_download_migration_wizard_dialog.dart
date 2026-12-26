import 'package:flutter/material.dart';
import 'package:ptilo_bridge/ptilo_bridge.dart';
import 'package:ptilo_flutter/features/settings/ptilo_settings_l10n.dart';
import 'package:ptilo_flutter/features/settings/ptilo_settings_sections.dart';
import 'package:venire_design_system/venire_design_system.dart';

/// 打开「一键迁移旧下载目录向导」弹窗（支持 dry-run 预览、原子校验拷贝、索引重写与断点续传）。
Future<FreyaMigrationReport?> showPtiloDownloadMigrationWizardDialog(
  BuildContext context, {
  required PtiloCoreClient coreClient,
  required FreyaDownloadRootsSnapshot snapshot,
  VoidCallback? onCompleted,
}) {
  return showDialog<FreyaMigrationReport>(
    context: context,
    builder: (_) => _PtiloDownloadMigrationWizardDialog(
      coreClient: coreClient,
      snapshot: snapshot,
      onCompleted: onCompleted,
    ),
  );
}

class _PtiloDownloadMigrationWizardDialog extends StatefulWidget {
  const _PtiloDownloadMigrationWizardDialog({
    required this.coreClient,
    required this.snapshot,
    this.onCompleted,
  });

  final PtiloCoreClient coreClient;
  final FreyaDownloadRootsSnapshot snapshot;
  final VoidCallback? onCompleted;

  @override
  State<_PtiloDownloadMigrationWizardDialog> createState() =>
      _PtiloDownloadMigrationWizardDialogState();
}

class _PtiloDownloadMigrationWizardDialogState
    extends State<_PtiloDownloadMigrationWizardDialog> {
  late String _targetRootId;
  bool _deleteSourceAfterVerify = false;
  bool _loadingPlan = false;
  bool _executing = false;
  String? _error;
  FreyaMigrationPlan? _plan;
  FreyaMigrationReport? _report;

  List<FreyaDownloadRootEntry> get _eligibleTargets => widget.snapshot.roots
      .where((r) => r.kind == FreyaDownloadRootKind.fsPath && r.permissionOk)
      .toList(growable: false);

  @override
  void initState() {
    super.initState();
    final active = widget.snapshot.activeRoot;
    if (active != null && _eligibleTargets.contains(active)) {
      _targetRootId = active.rootId;
    } else if (_eligibleTargets.isNotEmpty) {
      _targetRootId = _eligibleTargets.first.rootId;
    } else {
      _targetRootId = '';
    }
    if (_targetRootId.isNotEmpty) {
      _loadPlan();
    }
  }

  Future<void> _loadPlan() async {
    if (_targetRootId.isEmpty) return;
    setState(() {
      _loadingPlan = true;
      _plan = null;
      _error = null;
      _report = null;
    });
    try {
      final plan = await widget.coreClient.planDownloadMigration(
        targetRootId: _targetRootId,
        deleteSourceAfterVerify: _deleteSourceAfterVerify,
      );
      if (!mounted) return;
      setState(() {
        _plan = plan;
        _loadingPlan = false;
      });
    } catch (e) {
      if (!mounted) return;
      setState(() {
        _error = '$e';
        _loadingPlan = false;
      });
    }
  }

  Future<void> _executeMigration() async {
    if (_targetRootId.isEmpty || _executing) return;
    setState(() {
      _executing = true;
      _error = null;
    });
    try {
      final report = await widget.coreClient.executeDownloadMigration(
        targetRootId: _targetRootId,
        deleteSourceAfterVerify: _deleteSourceAfterVerify,
      );
      if (!mounted) return;
      setState(() {
        _report = report;
        _executing = false;
      });
      widget.onCompleted?.call();
    } catch (e) {
      if (!mounted) return;
      setState(() {
        _error = '$e';
        _executing = false;
      });
    }
  }

  static String _formatBytes(int bytes) {
    if (bytes < 1024) return '$bytes B';
    if (bytes < 1024 * 1024) return '${(bytes / 1024).toStringAsFixed(1)} KB';
    if (bytes < 1024 * 1024 * 1024) {
      return '${(bytes / (1024 * 1024)).toStringAsFixed(1)} MB';
    }
    return '${(bytes / (1024 * 1024 * 1024)).toStringAsFixed(2)} GB';
  }

  @override
  Widget build(BuildContext context) {
    final scheme = Theme.of(context).colorScheme;
    final tt = Theme.of(context).textTheme;
    final targets = _eligibleTargets;

    return PtiloExpressiveDialogShell(
      title: ptiloL10n(context, '一键迁移下载目录', 'One-Click Download Migration'),
      subtitle: ptiloL10n(
        context,
        '原子拷贝 + 大小校验 + 索引重写，中断后可断点续传',
        'Atomic copy, size verification & index rewrite with resumable checkpoints',
      ),
      leading: CircleAvatar(
        backgroundColor: scheme.primaryContainer,
        foregroundColor: scheme.onPrimaryContainer,
        child: const Icon(Icons.drive_file_move_rounded, size: 20),
      ),
      showFooterDivider: true,
      footer: Row(
        mainAxisAlignment: MainAxisAlignment.end,
        children: [
          TextButton(
            onPressed: _executing
                ? null
                : () => Navigator.of(context).pop(_report),
            child: Text(
              _report != null
                  ? ptiloL10n(context, '完成', 'Done')
                  : ptiloL10n(context, '取消', 'Cancel'),
            ),
          ),
          const SizedBox(width: 8),
          if (_report == null || !_report!.completed)
            FilledButton.icon(
              key: const ValueKey('download_migration_execute_btn'),
              onPressed:
                  (_executing || _loadingPlan || (_plan?.fileCount ?? 0) == 0)
                  ? null
                  : _executeMigration,
              icon: _executing
                  ? const SizedBox(
                      width: 14,
                      height: 14,
                      child: CircularProgressIndicator(strokeWidth: 2),
                    )
                  : const Icon(Icons.play_arrow_rounded, size: 18),
              label: Text(
                _report != null && !_report!.completed
                    ? ptiloL10n(context, '继续迁移（断点续传）', 'Resume Migration')
                    : ptiloL10n(context, '开始迁移', 'Start Migration'),
              ),
            ),
        ],
      ),
      child: Column(
        crossAxisAlignment: CrossAxisAlignment.start,
        mainAxisSize: MainAxisSize.min,
        children: [
          if (targets.isEmpty)
            Text(
              ptiloL10n(
                context,
                '请先注册至少一个文件系统下载根目录后再执行迁移。',
                'Register at least one filesystem download root before migrating.',
              ),
              style: tt.bodyMedium?.copyWith(color: scheme.error),
            )
          else ...[
            Text(
              ptiloL10n(context, '目标下载根目录', 'Target Download Root'),
              style: tt.labelLarge?.copyWith(fontWeight: FontWeight.w800),
            ),
            const SizedBox(height: 6),
            Wrap(
              spacing: 6,
              runSpacing: 6,
              children: [
                for (final root in targets)
                  ChoiceChip(
                    key: ValueKey('migration_target_${root.rootId}'),
                    selected: _targetRootId == root.rootId,
                    label: Text(root.label),
                    onSelected: _executing || _loadingPlan
                        ? null
                        : (selected) {
                            if (!selected) return;
                            setState(() => _targetRootId = root.rootId);
                            _loadPlan();
                          },
                  ),
              ],
            ),
            const SizedBox(height: 10),
            Wrap(
              spacing: 8,
              runSpacing: 6,
              children: [
                FilterChip(
                  key: const ValueKey('migration_delete_source_chip'),
                  selected: _deleteSourceAfterVerify,
                  label: Text(
                    ptiloL10n(
                      context,
                      '校验通过后清理旧目录源文件',
                      'Clean source files after verification',
                    ),
                  ),
                  onSelected: _executing || _loadingPlan
                      ? null
                      : (v) {
                          setState(() => _deleteSourceAfterVerify = v);
                          _loadPlan();
                        },
                ),
                OutlinedButton.icon(
                  key: const ValueKey('migration_refresh_plan_btn'),
                  onPressed: (_executing || _loadingPlan) ? null : _loadPlan,
                  icon: const Icon(Icons.refresh_rounded, size: 16),
                  label: Text(ptiloL10n(context, '重新扫描', 'Rescan')),
                ),
              ],
            ),
            const SizedBox(height: 12),
            if (_loadingPlan)
              const Padding(
                padding: EdgeInsets.symmetric(vertical: 16),
                child: Center(child: CircularProgressIndicator()),
              )
            else if (_error != null)
              Container(
                width: double.infinity,
                padding: const EdgeInsets.all(10),
                decoration: BoxDecoration(
                  color: scheme.errorContainer,
                  borderRadius: BorderRadius.circular(12),
                ),
                child: Text(
                  _error!,
                  style: tt.bodySmall?.copyWith(color: scheme.onErrorContainer),
                ),
              )
            else if (_plan != null) ...[
              Container(
                key: const ValueKey('download_migration_plan_summary'),
                width: double.infinity,
                padding: const EdgeInsets.all(12),
                decoration: BoxDecoration(
                  color: scheme.surfaceContainerHigh,
                  borderRadius: BorderRadius.circular(14),
                ),
                child: Column(
                  crossAxisAlignment: CrossAxisAlignment.start,
                  children: [
                    Text(
                      ptiloL10n(context, '预检预览 (Dry-Run)', 'Dry-Run Preview'),
                      style: tt.labelLarge?.copyWith(
                        fontWeight: FontWeight.w800,
                      ),
                    ),
                    const SizedBox(height: 6),
                    if (_plan!.fileCount == 0)
                      Text(
                        ptiloSettingTranslations(context)
                            .ptilo
                            .download_migration_no_files,
                      ),
                    Text(
                      '${_plan!.sourceDir}  →  ${_plan!.targetDir}',
                      style: tt.bodySmall?.copyWith(
                        color: scheme.onSurfaceVariant,
                      ),
                    ),
                    const SizedBox(height: 8),
                    Wrap(
                      spacing: 6,
                      runSpacing: 6,
                      children: [
                        VenireStageStatusChip(
                          label: ptiloL10n(
                            context,
                            '待迁移 ${_plan!.fileCount} 个文件',
                            '${_plan!.fileCount} files',
                          ),
                          icon: Icons.insert_drive_file_outlined,
                          emphasized: true,
                        ),
                        VenireStageStatusChip(
                          label: _formatBytes(_plan!.totalBytes),
                          icon: Icons.storage_rounded,
                        ),
                        if (_plan!.skippedMissingCount > 0)
                          VenireStageStatusChip(
                            label: ptiloL10n(
                              context,
                              '缺失跳过 ${_plan!.skippedMissingCount}',
                              'Missing ${_plan!.skippedMissingCount}',
                            ),
                          ),
                        if (_plan!.conflictCount > 0)
                          VenireStageStatusChip(
                            label: ptiloL10n(
                              context,
                              '目标同名 ${_plan!.conflictCount}',
                              'Conflicts ${_plan!.conflictCount}',
                            ),
                          ),
                      ],
                    ),
                  ],
                ),
              ),
            ],
            if (_report != null) ...[
              const SizedBox(height: 10),
              Container(
                key: const ValueKey('download_migration_report_summary'),
                width: double.infinity,
                padding: const EdgeInsets.all(12),
                decoration: BoxDecoration(
                  color: _report!.completed
                      ? scheme.primaryContainer.withValues(alpha: 0.55)
                      : scheme.tertiaryContainer.withValues(alpha: 0.55),
                  borderRadius: BorderRadius.circular(14),
                ),
                child: Column(
                  crossAxisAlignment: CrossAxisAlignment.start,
                  children: [
                    Text(
                      _report!.completed
                          ? ptiloL10n(context, '迁移已完成', 'Migration Completed')
                          : ptiloL10n(
                              context,
                              '迁移部分完成（可断点续传）',
                              'Partially Completed (Resumable)',
                            ),
                      style: tt.labelLarge?.copyWith(
                        fontWeight: FontWeight.w800,
                      ),
                    ),
                    const SizedBox(height: 6),
                    Wrap(
                      spacing: 6,
                      runSpacing: 6,
                      children: [
                        VenireStageStatusChip(
                          label: ptiloL10n(
                            context,
                            '已迁移 ${_report!.migratedCount}/${_report!.planFileCount}',
                            'Migrated ${_report!.migratedCount}/${_report!.planFileCount}',
                          ),
                          emphasized: true,
                        ),
                        VenireStageStatusChip(
                          label: _formatBytes(_report!.bytesCopied),
                        ),
                        if (_report!.resumedSkippedCount > 0)
                          VenireStageStatusChip(
                            label: ptiloL10n(
                              context,
                              '断点跳过 ${_report!.resumedSkippedCount}',
                              'Resumed ${_report!.resumedSkippedCount}',
                            ),
                          ),
                        if (_report!.deletedSourceCount > 0)
                          VenireStageStatusChip(
                            label: ptiloL10n(
                              context,
                              '已清理源文件 ${_report!.deletedSourceCount}',
                              'Cleaned ${_report!.deletedSourceCount}',
                            ),
                          ),
                        if (_report!.failedCount > 0)
                          VenireStageStatusChip(
                            label: ptiloL10n(
                              context,
                              '失败 ${_report!.failedCount}',
                              'Failed ${_report!.failedCount}',
                            ),
                          ),
                      ],
                    ),
                  ],
                ),
              ),
            ],
          ],
        ],
      ),
    );
  }
}
