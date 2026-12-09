import 'package:flutter/material.dart';
import 'package:flutter/services.dart';
import 'package:venire_design_system/venire_design_system.dart';

import 'package:ptilo_flutter/features/discover/ptilo_local_ranking_config_sheet.dart';
import 'package:ptilo_flutter/workspace/ptilo_workspace_controller.dart';

/// 本地热度榜摘要操作条（对齐 CMP `PresetRankingSummary`）：
/// 主按钮（首次补采 / 继续采集 / 立即更新）+ 进行中的暂停 / 取消 + ⋮ 次级菜单。
class PtiloLocalRankingRunControls extends StatelessWidget {
  const PtiloLocalRankingRunControls({
    super.key,
    required this.controller,
    required this.preset,
    required this.total,
  });

  final PtiloWorkspaceController controller;
  final PtiloSearchPreset preset;
  final int total;

  String _fmt(DateTime d) =>
      '${d.year}-${d.month.toString().padLeft(2, '0')}-${d.day.toString().padLeft(2, '0')}';

  void _notice(BuildContext context, String text) =>
      ScaffoldMessenger.maybeOf(context)
          ?.showSnackBar(SnackBar(content: Text(text)));

  Future<void> _openBackfill(BuildContext context) async {
    final choice = await showModalBottomSheet<String>(
      context: context,
      showDragHandle: true,
      builder: (c) => SafeArea(
        child: Column(
          mainAxisSize: MainAxisSize.min,
          children: [
            ListTile(
              leading: const Icon(Icons.date_range_rounded),
              title: const Text('选择日期范围补采'),
              onTap: () => Navigator.pop(c, 'range'),
            ),
            ListTile(
              leading: const Icon(Icons.all_inclusive_rounded),
              title: const Text('不限时间补采'),
              onTap: () => Navigator.pop(c, 'all'),
            ),
          ],
        ),
      ),
    );
    if (choice == 'all') {
      await controller.backfillLocalRankingForPreset(
        preset.id,
        unrestricted: true,
      );
    } else if (choice == 'range' && context.mounted) {
      final now = DateTime.now();
      final range = await showDateRangePicker(
        context: context,
        firstDate: DateTime(2007, 9, 10),
        lastDate: now,
        initialDateRange: DateTimeRange(
          start: now.subtract(const Duration(days: 30)),
          end: now,
        ),
      );
      if (range == null) return;
      await controller.backfillLocalRankingForPreset(
        preset.id,
        fromDate: _fmt(range.start),
        toDate: _fmt(range.end),
      );
    }
  }

  Future<void> _openVersions(BuildContext context) async {
    final items = await controller.listLocalRankingRevisions(preset.id);
    if (!context.mounted) return;
    String day(Object? ms) =>
        ms is num ? _fmt(DateTime.fromMillisecondsSinceEpoch(ms.toInt())) : '—';
    await showDialog<void>(
      context: context,
      builder: (c) => AlertDialog(
        title: const Text('采集历史版本'),
        content: items.isEmpty
            ? const Text('暂无历史版本')
            : Column(
                mainAxisSize: MainAxisSize.min,
                children: [
                  for (final v in items)
                    ListTile(
                      dense: true,
                      title: Text(
                        v['archivedAt'] == null
                            ? '当前版本'
                            : '归档 · ${day(v['archivedAt'])}',
                      ),
                      subtitle: Text('创建于 ${day(v['createdAt'])}'),
                    ),
                ],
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

  @override
  Widget build(BuildContext context) {
    final busy = controller.collectingLocalRanking;
    final controllable = controller.localRankingRunControllable;
    final paused = controller.localRankingRunStatus == 'PAUSED';
    final label = busy ? '采集中' : controller.localRankingPrimaryLabel(preset);
    return Row(
      key: const ValueKey('ptilo_local_ranking_run_controls'),
      children: [
        FilledButton.tonalIcon(
          key: const ValueKey('ptilo_local_ranking_collect_btn'),
          onPressed: busy
              ? null
              : () => controller.collectLocalRankingForPreset(preset.id),
          icon: busy
              ? const SizedBox(
                  width: 16,
                  height: 16,
                  child: LoadingIndicatorM3E(),
                )
              : const Icon(Icons.download_for_offline_rounded, size: 16),
          label: Text(label),
        ),
        if (controllable && !paused)
          IconButton(
            tooltip: '暂停',
            onPressed: () =>
                controller.controlLocalRankingRun(preset.id, 'pause'),
            icon: const Icon(Icons.pause_rounded, size: 18),
          ),
        if (controllable)
          IconButton(
            tooltip: '取消',
            onPressed: () =>
                controller.controlLocalRankingRun(preset.id, 'cancel'),
            icon: const Icon(Icons.stop_rounded, size: 18),
          ),
        const Spacer(),
        VenireMoreMenuButton(
          tooltip: '更多采集操作',
          child: const Padding(
            padding: EdgeInsets.all(8),
            child: Icon(Icons.more_vert_rounded, size: 18),
          ),
          itemsBuilder: (menuContext) => [
            VenireMoreMenuItem(
              icon: Icons.date_range_rounded,
              label: '自定义采集范围（可不限时间）',
              onPressed: () => _openBackfill(context),
            ),
            if (controller.localRankingItems.isNotEmpty) ...[
              VenireMoreMenuItem(
                icon: Icons.table_chart_outlined,
                label: '复制排行榜 CSV',
                onPressed: () async {
                  await Clipboard.setData(
                    ClipboardData(text: controller.exportLocalRankingCsv()),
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
                    ClipboardData(text: controller.exportLocalRankingJson()),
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
              icon: Icons.tune_rounded,
              label: '采集设置',
              onPressed: () => showPtiloLocalRankingConfigSheet(
                context,
                controller: controller,
                preset: preset,
              ),
            ),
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
    );
  }
}
