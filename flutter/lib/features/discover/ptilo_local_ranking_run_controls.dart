import 'package:flutter/material.dart';
import 'package:flutter/services.dart';
import 'package:venire_design_system/venire_design_system.dart';

import 'package:ptilo_flutter/features/dialogs/ptilo_expressive_datetime_range_dialog.dart';
import 'package:ptilo_flutter/features/discover/ptilo_local_ranking_config_sheet.dart';
import 'package:ptilo_flutter/workspace/ptilo_workspace_controller.dart';

/// 本地热度榜摘要与可视化采集控制面板（1:1 对齐并优化 CMP `PresetRankingSummary`）：
/// - 顶部标题 + 实时运行状态胶囊 + 作品总数/筛选计数
/// - 实时榜单统计条（已采集总数、中位收藏、总浏览、均收藏率、上次同步日期）
/// - 直接可视化的核心操作区：主按钮（首次补采/继续采集/立即更新）、进行中暂停/取消、
///   直接打开 Expressive 日期范围弹窗的「自定义补采」、直接打开「采集设置」、以及次级 `⋮` 导出与版本菜单
/// - 采集进度条、断点续采提示、异常提示条
class PtiloLocalRankingRunControls extends StatelessWidget {
  const PtiloLocalRankingRunControls({
    super.key,
    required this.controller,
    required this.preset,
    required this.total,
    this.rawCount,
    this.filteredCount,
  });

  final PtiloWorkspaceController controller;
  final PtiloSearchPreset preset;
  final int total;
  final int? rawCount;
  final int? filteredCount;

  static String _fmtDate(DateTime d) =>
      '${d.year}-${d.month.toString().padLeft(2, '0')}-${d.day.toString().padLeft(2, '0')}';

  static String _fmtCompact(int value) {
    if (value >= 1000000) return '${(value / 1000000).toStringAsFixed(1)}M';
    if (value >= 10000) return '${(value / 10000).toStringAsFixed(1)}w';
    if (value >= 1000) return '${(value / 1000).toStringAsFixed(1)}k';
    return '$value';
  }

  void _notice(BuildContext context, String text) => ScaffoldMessenger.maybeOf(
    context,
  )?.showSnackBar(SnackBar(content: Text(text)));

  Future<void> _openBackfill(BuildContext context) async {
    final result = await showPtiloExpressiveDateTimeRangeDialog(
      context,
      title: '自定义采集范围',
      subtitle: '选择投稿日期区间，或开启「不限时间」全量补采「${preset.name}」',
      includeTime: false,
      allowUnrestricted: true,
      initialUnrestricted: false,
      initialStart: DateTime.now().subtract(const Duration(days: 30)),
      initialEnd: DateTime.now(),
      confirmLabel: '开始补采',
    );
    if (result == null || !context.mounted) return;
    if (result.unrestricted) {
      await controller.backfillLocalRankingForPreset(
        preset.id,
        unrestricted: true,
      );
    } else {
      await controller.backfillLocalRankingForPreset(
        preset.id,
        fromDate: result.startIsoDate,
        toDate: result.endIsoDate,
      );
    }
  }

  Future<void> _openVersions(BuildContext context) async {
    final items = await controller.listLocalRankingRevisions(preset.id);
    if (!context.mounted) return;
    String day(Object? ms) => ms is num
        ? _fmtDate(DateTime.fromMillisecondsSinceEpoch(ms.toInt()))
        : '—';
    await showDialog<void>(
      context: context,
      builder: (c) => AlertDialog(
        title: Text('采集历史版本 · ${preset.name}'),
        content: items.isEmpty
            ? const Text('暂无历史版本')
            : SizedBox(
                width: 360,
                child: Column(
                  mainAxisSize: MainAxisSize.min,
                  children: [
                    for (final v in items)
                      ListTile(
                        dense: true,
                        leading: Icon(
                          v['archivedAt'] == null
                              ? Icons.check_circle_rounded
                              : Icons.history_rounded,
                          size: 18,
                        ),
                        title: Text(
                          v['archivedAt'] == null
                              ? '当前版本'
                              : '归档 · ${day(v['archivedAt'])}',
                        ),
                        subtitle: Text('创建于 ${day(v['createdAt'])}'),
                      ),
                  ],
                ),
              ),
        actions: [
          TextButton(
            onPressed: () => Navigator.pop(c),
            child: const Text('关闭'),
          ),
        ],
      ),
    );
  }

  (String, Color, Color) _statusBadge(ColorScheme scheme) {
    final run = controller.localRankingRun;
    final status = controller.localRankingRunStatus;
    final pages = (run?['pages'] as num?)?.toInt() ?? 0;
    if (controller.collectingLocalRanking || status == 'DISCOVERING') {
      return (
        pages > 0 ? '发现作品中 · $pages页' : '发现作品中',
        scheme.primaryContainer,
        scheme.onPrimaryContainer,
      );
    }
    return switch (status) {
      'UPDATING' => (
        '更新热度中',
        scheme.primaryContainer,
        scheme.onPrimaryContainer,
      ),
      'QUEUED' => (
        '等待采集中',
        scheme.secondaryContainer,
        scheme.onSecondaryContainer,
      ),
      'PAUSED' => (
        '已暂停',
        scheme.tertiaryContainer,
        scheme.onTertiaryContainer,
      ),
      'PARTIAL' => (
        '部分完成',
        scheme.tertiaryContainer,
        scheme.onTertiaryContainer,
      ),
      'FAILED' => ('上次失败', scheme.errorContainer, scheme.onErrorContainer),
      _ when total > 0 => (
        '已同步',
        scheme.secondaryContainer,
        scheme.onSecondaryContainer,
      ),
      _ => ('未采集', scheme.surfaceContainerHigh, scheme.onSurfaceVariant),
    };
  }

  String _statsLine() {
    final items = controller.localRankingItems;
    final run = controller.localRankingRun;
    final updatedMs = (run?['updatedAt'] as num?)?.toInt();
    String? updatedPart;
    if (updatedMs != null && updatedMs > 0) {
      final d = DateTime.fromMillisecondsSinceEpoch(updatedMs);
      updatedPart =
          '${d.month.toString().padLeft(2, '0')}/${d.day.toString().padLeft(2, '0')} 更新';
    }
    if (items.isEmpty) {
      return '离线采集并自动纳入云同步 · 支持自定义时间范围补采与多维排序';
    }
    final bms = [for (final a in items) a.bookmarkCount]..sort();
    final medianBm = bms[bms.length ~/ 2];
    var totalViews = 0;
    var rateSum = 0.0;
    var rateCount = 0;
    for (final a in items) {
      totalViews += a.totalViews;
      if (a.totalViews > 0) {
        rateSum += a.bookmarkCount / a.totalViews;
        rateCount++;
      }
    }
    final avgRatePct = rateCount > 0 ? (rateSum / rateCount) * 100.0 : 0.0;
    return [
      '已采集 $total 篇',
      '中位 ${_fmtCompact(medianBm)} 藏',
      '总览 ${_fmtCompact(totalViews)}',
      '均收藏率 ${avgRatePct.toStringAsFixed(1)}%',
      ?updatedPart,
    ].join(' · ');
  }

  @override
  Widget build(BuildContext context) {
    final scheme = Theme.of(context).colorScheme;
    final tt = Theme.of(context).textTheme;
    final busy = controller.collectingLocalRanking;
    final run = controller.localRankingRun;
    final status = controller.localRankingRunStatus;
    final controllable = controller.localRankingRunControllable;
    final paused = status == 'PAUSED';
    final isActive =
        busy ||
        status == 'DISCOVERING' ||
        status == 'UPDATING' ||
        status == 'QUEUED';
    final label = busy ? '采集中' : controller.localRankingPrimaryLabel(preset);
    final (badgeText, badgeBg, badgeFg) = _statusBadge(scheme);
    final pages = (run?['pages'] as num?)?.toInt() ?? 0;
    final newWorks = (run?['newWorks'] as num?)?.toInt() ?? 0;
    final updatedWorks = (run?['updatedWorks'] as num?)?.toInt() ?? 0;
    final reason = (run?['reason'] as String?)?.trim() ?? '';
    final effectiveRaw = rawCount ?? controller.localRankingItems.length;
    final effectiveFiltered = filteredCount ?? effectiveRaw;
    final countText = effectiveFiltered == effectiveRaw
        ? '$effectiveFiltered 项'
        : '$effectiveFiltered/$effectiveRaw 项';

    return Container(
      key: const ValueKey('ptilo_local_ranking_run_controls'),
      padding: const EdgeInsets.fromLTRB(16, 14, 14, 14),
      decoration: BoxDecoration(
        color: scheme.surfaceContainerLow,
        borderRadius: BorderRadius.circular(24),
        border: Border.all(
          color: scheme.outlineVariant.withValues(alpha: 0.35),
        ),
      ),
      child: Column(
        crossAxisAlignment: CrossAxisAlignment.stretch,
        children: [
          // 标题 + 状态胶囊 + 当前列表计数
          Row(
            children: [
              Container(
                width: 36,
                height: 36,
                decoration: BoxDecoration(
                  color: scheme.tertiaryContainer,
                  borderRadius: BorderRadius.circular(14),
                ),
                alignment: Alignment.center,
                child: Icon(
                  Icons.local_fire_department_rounded,
                  size: 20,
                  color: scheme.onTertiaryContainer,
                ),
              ),
              const SizedBox(width: 10),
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
                          '本地热度榜 · ${preset.name}',
                          maxLines: 1,
                          overflow: TextOverflow.ellipsis,
                          style: tt.titleMedium?.copyWith(
                            fontWeight: FontWeight.w800,
                          ),
                        ),
                        Container(
                          padding: const EdgeInsets.symmetric(
                            horizontal: 9,
                            vertical: 3,
                          ),
                          decoration: BoxDecoration(
                            color: badgeBg,
                            borderRadius: BorderRadius.circular(999),
                          ),
                          child: Text(
                            badgeText,
                            style: tt.labelSmall?.copyWith(
                              color: badgeFg,
                              fontWeight: FontWeight.w700,
                            ),
                          ),
                        ),
                      ],
                    ),
                    const SizedBox(height: 2),
                    Text(
                      _statsLine(),
                      maxLines: 2,
                      overflow: TextOverflow.ellipsis,
                      style: tt.bodySmall?.copyWith(
                        color: scheme.onSurfaceVariant,
                      ),
                    ),
                  ],
                ),
              ),
              const SizedBox(width: 8),
              Container(
                padding: const EdgeInsets.symmetric(
                  horizontal: 10,
                  vertical: 5,
                ),
                decoration: BoxDecoration(
                  color: scheme.surfaceContainerHigh,
                  borderRadius: BorderRadius.circular(999),
                ),
                child: Text(
                  countText,
                  style: tt.labelSmall?.copyWith(
                    fontWeight: FontWeight.w700,
                    color: scheme.onSurface,
                  ),
                ),
              ),
            ],
          ),
          const SizedBox(height: 12),
          // 直接可视化的核心采集操作区（不再全部藏进 ⋮ 弹出菜单）
          Wrap(
            spacing: 8,
            runSpacing: 8,
            crossAxisAlignment: WrapCrossAlignment.center,
            children: [
              FilledButton.icon(
                key: const ValueKey('ptilo_local_ranking_collect_btn'),
                onPressed: busy
                    ? null
                    : () => controller.collectLocalRankingForPreset(preset.id),
                icon: busy
                    ? const SizedBox(
                        width: 15,
                        height: 15,
                        child: LoadingIndicatorM3E(),
                      )
                    : Icon(
                        controllable
                            ? Icons.play_arrow_rounded
                            : Icons.download_for_offline_rounded,
                        size: 17,
                      ),
                label: Text(label),
              ),
              if (controllable && !paused)
                FilledButton.tonalIcon(
                  onPressed: () =>
                      controller.controlLocalRankingRun(preset.id, 'pause'),
                  icon: const Icon(Icons.pause_rounded, size: 17),
                  label: const Text('暂停'),
                ),
              if (controllable)
                OutlinedButton.icon(
                  onPressed: () =>
                      controller.controlLocalRankingRun(preset.id, 'cancel'),
                  icon: const Icon(Icons.stop_rounded, size: 17),
                  label: const Text('取消任务'),
                ),
              FilledButton.tonalIcon(
                key: const ValueKey('ptilo_local_ranking_backfill_btn'),
                onPressed: busy ? null : () => _openBackfill(context),
                icon: const Icon(Icons.date_range_rounded, size: 17),
                label: const Text('自定义补采'),
              ),
              FilledButton.tonalIcon(
                key: const ValueKey('ptilo_local_ranking_settings_btn'),
                onPressed: () => showPtiloLocalRankingConfigSheet(
                  context,
                  controller: controller,
                  preset: preset,
                ),
                icon: const Icon(Icons.tune_rounded, size: 17),
                label: const Text('采集设置'),
              ),
              VenireMoreMenuButton(
                tooltip: '更多采集操作',
                child: Container(
                  padding: const EdgeInsets.all(8),
                  decoration: BoxDecoration(
                    color: scheme.surfaceContainerHigh,
                    borderRadius: BorderRadius.circular(999),
                  ),
                  child: const Icon(Icons.more_horiz_rounded, size: 18),
                ),
                itemsBuilder: (menuContext) => [
                  if (controller.localRankingItems.isNotEmpty) ...[
                    VenireMoreMenuItem(
                      icon: Icons.table_chart_outlined,
                      label: '复制排行榜 CSV',
                      onPressed: () async {
                        await Clipboard.setData(
                          ClipboardData(
                            text: controller.exportLocalRankingCsv(),
                          ),
                        );
                        if (context.mounted) {
                          _notice(
                            context,
                            '已复制 ${controller.localRankingItems.length} 条排行数据为 CSV',
                          );
                        }
                      },
                    ),
                    VenireMoreMenuItem(
                      icon: Icons.data_object_rounded,
                      label: '复制排行榜 JSON',
                      onPressed: () async {
                        await Clipboard.setData(
                          ClipboardData(
                            text: controller.exportLocalRankingJson(),
                          ),
                        );
                        if (context.mounted) {
                          _notice(
                            context,
                            '已复制 ${controller.localRankingItems.length} 条排行数据为 JSON',
                          );
                        }
                      },
                    ),
                  ],
                  VenireMoreMenuItem(
                    icon: Icons.history_rounded,
                    label: '历史版本',
                    onPressed: () => _openVersions(context),
                  ),
                  if (total > 0)
                    VenireMoreMenuItem(
                      icon: Icons.delete_sweep_outlined,
                      label: '清空本预设本地榜',
                      onPressed: () =>
                          controller.clearLocalRankingForPreset(preset.id),
                    ),
                ],
              ),
            ],
          ),
          // 实时进度条
          if (isActive) ...[
            const SizedBox(height: 10),
            ClipRRect(
              borderRadius: BorderRadius.circular(999),
              child: const LinearProgressIndicator(minHeight: 5),
            ),
            if (pages > 0 || newWorks > 0 || updatedWorks > 0) ...[
              const SizedBox(height: 4),
              Text(
                '已扫描 $pages 页 · 新增 $newWorks 篇 · 更新 $updatedWorks 篇',
                style: tt.labelSmall?.copyWith(color: scheme.primary),
              ),
            ],
          ],
          // 断点 / 部分完成提示
          if ((paused || status == 'PARTIAL') && reason.isNotEmpty) ...[
            const SizedBox(height: 8),
            Container(
              padding: const EdgeInsets.symmetric(horizontal: 12, vertical: 8),
              decoration: BoxDecoration(
                color: scheme.tertiaryContainer.withValues(alpha: 0.45),
                borderRadius: BorderRadius.circular(14),
              ),
              child: Row(
                children: [
                  Icon(
                    Icons.info_outline_rounded,
                    size: 16,
                    color: scheme.onTertiaryContainer,
                  ),
                  const SizedBox(width: 8),
                  Expanded(
                    child: Text(
                      '断点已保留：$reason · 点击「继续采集」可续跑',
                      style: tt.bodySmall?.copyWith(
                        color: scheme.onTertiaryContainer,
                      ),
                    ),
                  ),
                ],
              ),
            ),
          ],
          // 错误提示
          if (controller.lastLocalRankingError != null) ...[
            const SizedBox(height: 8),
            Container(
              padding: const EdgeInsets.symmetric(horizontal: 12, vertical: 8),
              decoration: BoxDecoration(
                color: scheme.errorContainer.withValues(alpha: 0.72),
                borderRadius: BorderRadius.circular(14),
              ),
              child: Row(
                children: [
                  Icon(
                    Icons.error_outline_rounded,
                    size: 16,
                    color: scheme.onErrorContainer,
                  ),
                  const SizedBox(width: 8),
                  Expanded(
                    child: Text(
                      '采集/加载失败：${controller.lastLocalRankingError}',
                      style: tt.bodySmall?.copyWith(
                        color: scheme.onErrorContainer,
                      ),
                    ),
                  ),
                ],
              ),
            ),
          ],
        ],
      ),
    );
  }
}
