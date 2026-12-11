import 'package:flutter/material.dart';
import 'package:venire_design_system/venire_design_system.dart';

import 'package:ptilo_flutter/workspace/ptilo_workspace_controller.dart';

/// 按预设的采集配置（1:1 对齐并优化 CMP `PresetRankingSettingsDialog`）：
/// 读写经 Rust `local_ranking.config.get/set`，存于预设 rawJson.collectionConfig；
/// 每次只提交变更字段，显示以 Rust 钳制后的返回值为准。
Future<void> showPtiloLocalRankingConfigSheet(
  BuildContext context, {
  required PtiloWorkspaceController controller,
  required PtiloSearchPreset preset,
}) async {
  await controller.loadLocalRankingConfig(preset.id);
  if (!context.mounted) return;
  final width = MediaQuery.sizeOf(context).width;
  if (width >= 600) {
    await showVenireOverlay<void>(
      context: context,
      builder: (c) => Dialog(
        backgroundColor: Theme.of(c).colorScheme.surfaceContainerLow,
        shape: RoundedRectangleBorder(borderRadius: BorderRadius.circular(28)),
        insetPadding: const EdgeInsets.symmetric(horizontal: 24, vertical: 24),
        child: ConstrainedBox(
          constraints: const BoxConstraints(maxWidth: 620, maxHeight: 740),
          child: ListenableBuilder(
            listenable: controller,
            builder: (c, _) => _ConfigBody(
              controller: controller,
              preset: preset,
              isDialog: true,
            ),
          ),
        ),
      ),
    );
    return;
  }
  await showModalBottomSheet<void>(
    context: context,
    showDragHandle: true,
    isScrollControlled: true,
    backgroundColor: Theme.of(context).colorScheme.surfaceContainerLow,
    shape: const RoundedRectangleBorder(
      borderRadius: BorderRadius.vertical(top: Radius.circular(28)),
    ),
    builder: (c) => ConstrainedBox(
      constraints: BoxConstraints(
        maxHeight: MediaQuery.sizeOf(c).height * 0.86,
      ),
      child: ListenableBuilder(
        listenable: controller,
        builder: (c, _) => _ConfigBody(
          controller: controller,
          preset: preset,
          isDialog: false,
        ),
      ),
    ),
  );
}

class _ConfigBody extends StatelessWidget {
  const _ConfigBody({
    required this.controller,
    required this.preset,
    required this.isDialog,
  });

  final PtiloWorkspaceController controller;
  final PtiloSearchPreset preset;
  final bool isDialog;

  static const _triggerSwitches = <(String, String, String)>[
    ('automatic', '自动采集', '按设定周期在后台自动增量更新该预设'),
    ('onOpen', '打开榜单时采集', '切入本预设榜单时自动触发一次增量检测'),
    ('onStartup', '启动时采集', '应用启动并就绪后检查是否到期更新'),
    ('onNetworkRestored', '网络恢复时采集', '离线切回在线后自动续采未完成任务'),
  ];

  static const _scopeSwitches = <(String, String, String)>[
    ('captureSnapshots', '记录热度快照', '保留历次采集的热度变化，用于历史趋势对比'),
    (
      'unrestrictedTimeRange',
      '不限时间范围',
      '开启后自动采集与补采不再限制投稿日期窗口，直到命中页数上限',
    ),
  ];

  static const _numbers = <(String, String, String, int, int, int)>[
    ('incrementalMinutes', '增量间隔（分钟）', '15 ~ 10080', 15, 10080, 30),
    ('refreshMinutes', '全量刷新间隔（分钟）', '15 ~ 43200', 15, 43200, 120),
    ('maxPages', '单次最大页数', '1 ~ 200', 1, 200, 5),
    ('maxDetailsPerRun', '单次最多更新详情', '1 ~ 220', 1, 220, 20),
    ('newestMinutes', '最新作品窗口（分钟）', '1 ~ 43200', 1, 43200, 60),
    ('recentMinutes', '近期作品窗口（分钟）', '1 ~ 43200', 1, 43200, 120),
    ('olderMinutes', '较早作品窗口（分钟）', '1 ~ 43200', 1, 43200, 720),
  ];

  void _save(String key, Object value) =>
      controller.saveLocalRankingConfig(preset.id, {key: value});

  @override
  Widget build(BuildContext context) {
    final scheme = Theme.of(context).colorScheme;
    final tt = Theme.of(context).textTheme;
    final cfg = controller.localRankingConfig;
    if (cfg == null) {
      return SafeArea(
        child: Padding(
          padding: const EdgeInsets.all(24),
          child: Text(
            '采集配置不可用（需连接真后端）',
            style: tt.bodyMedium?.copyWith(color: scheme.onSurfaceVariant),
          ),
        ),
      );
    }

    Widget groupCard(String title, List<Widget> children) => Container(
      margin: const EdgeInsets.only(bottom: 12),
      padding: const EdgeInsets.fromLTRB(14, 12, 14, 10),
      decoration: BoxDecoration(
        color: scheme.surfaceContainer,
        borderRadius: BorderRadius.circular(20),
      ),
      child: Column(
        crossAxisAlignment: CrossAxisAlignment.start,
        children: [
          Text(
            title,
            style: tt.labelLarge?.copyWith(
              fontWeight: FontWeight.w800,
              color: scheme.primary,
            ),
          ),
          const SizedBox(height: 6),
          ...children,
        ],
      ),
    );

    Widget switchRow(String key, String label, String subtitle) => Padding(
      padding: const EdgeInsets.symmetric(vertical: 4),
      child: Row(
        children: [
          Expanded(
            child: Column(
              crossAxisAlignment: CrossAxisAlignment.start,
              children: [
                Text(
                  label,
                  style: tt.titleSmall?.copyWith(fontWeight: FontWeight.w700),
                ),
                Text(
                  subtitle,
                  style: tt.bodySmall?.copyWith(color: scheme.onSurfaceVariant),
                ),
              ],
            ),
          ),
          const SizedBox(width: 10),
          Switch(
            key: ValueKey('ptilo_collection_cfg_$key'),
            value: cfg[key] == true,
            onChanged: (v) => _save(key, v),
          ),
        ],
      ),
    );

    Widget numberRow(
      String key,
      String label,
      String hint,
      int min,
      int max,
      int step,
    ) {
      final current = (cfg[key] as num?)?.toInt() ?? min;
      return Padding(
        padding: const EdgeInsets.symmetric(vertical: 5),
        child: Row(
          children: [
            Expanded(
              child: Column(
                crossAxisAlignment: CrossAxisAlignment.start,
                children: [
                  Text(
                    label,
                    style: tt.titleSmall?.copyWith(fontWeight: FontWeight.w600),
                  ),
                  Text(
                    '有效范围：$hint',
                    style: tt.labelSmall?.copyWith(
                      color: scheme.onSurfaceVariant,
                    ),
                  ),
                ],
              ),
            ),
            IconButton.filledTonal(
              visualDensity: VisualDensity.compact,
              onPressed: current > min
                  ? () => _save(key, (current - step).clamp(min, max))
                  : null,
              icon: const GlyphIcon(AppGlyphs.remove, size: 16),
            ),
            const SizedBox(width: 4),
            SizedBox(
              width: 78,
              child: TextFormField(
                key: ValueKey('ptilo_collection_cfg_${key}_${cfg[key]}'),
                initialValue: '${cfg[key] ?? ''}',
                keyboardType: TextInputType.number,
                textAlign: TextAlign.center,
                decoration: InputDecoration(
                  isDense: true,
                  contentPadding: const EdgeInsets.symmetric(
                    horizontal: 8,
                    vertical: 8,
                  ),
                  border: OutlineInputBorder(
                    borderRadius: BorderRadius.circular(12),
                  ),
                ),
                onFieldSubmitted: (s) {
                  final n = int.tryParse(s.trim());
                  if (n != null) _save(key, n.clamp(min, max));
                },
              ),
            ),
            const SizedBox(width: 4),
            IconButton.filledTonal(
              visualDensity: VisualDensity.compact,
              onPressed: current < max
                  ? () => _save(key, (current + step).clamp(min, max))
                  : null,
              icon: const GlyphIcon(AppGlyphs.add, size: 16),
            ),
          ],
        ),
      );
    }

    return VenireExpressiveThemeBridge(
      child: SafeArea(
        child: Padding(
          padding: const EdgeInsets.fromLTRB(20, 16, 20, 14),
          child: Column(
            mainAxisSize: MainAxisSize.min,
            crossAxisAlignment: CrossAxisAlignment.stretch,
            children: [
              Row(
                children: [
                  Expanded(
                    child: Column(
                      crossAxisAlignment: CrossAxisAlignment.start,
                      children: [
                        Text(
                          '采集设置 · ${preset.name}',
                          style: tt.titleLarge?.copyWith(
                            fontWeight: FontWeight.w800,
                          ),
                        ),
                        const SizedBox(height: 2),
                        Text(
                          '仅作用于当前预设；设备条件沿用全局「采集条件」，改动即时生效',
                          style: tt.bodySmall?.copyWith(
                            color: scheme.onSurfaceVariant,
                          ),
                        ),
                      ],
                    ),
                  ),
                  if (isDialog)
                    IconButton.filledTonal(
                      onPressed: () => Navigator.of(context).pop(),
                      icon: const GlyphIcon(AppGlyphs.close, size: 18),
                    ),
                ],
              ),
              const SizedBox(height: 12),
              Flexible(
                child: ListView(
                  key: const ValueKey('ptilo_local_ranking_config_sheet'),
                  shrinkWrap: true,
                  children: [
                    groupCard('自动采集与触发', [
                      for (var i = 0; i < _triggerSwitches.length; i++) ...[
                        if (i > 0)
                          Divider(
                            height: 10,
                            color: scheme.outlineVariant.withValues(
                              alpha: 0.35,
                            ),
                          ),
                        switchRow(
                          _triggerSwitches[i].$1,
                          _triggerSwitches[i].$2,
                          _triggerSwitches[i].$3,
                        ),
                      ],
                    ]),
                    groupCard('范围与热度快照', [
                      for (var i = 0; i < _scopeSwitches.length; i++) ...[
                        if (i > 0)
                          Divider(
                            height: 10,
                            color: scheme.outlineVariant.withValues(
                              alpha: 0.35,
                            ),
                          ),
                        switchRow(
                          _scopeSwitches[i].$1,
                          _scopeSwitches[i].$2,
                          _scopeSwitches[i].$3,
                        ),
                      ],
                    ]),
                    groupCard('频率与上限参数', [
                      for (var i = 0; i < _numbers.length; i++) ...[
                        if (i > 0)
                          Divider(
                            height: 8,
                            color: scheme.outlineVariant.withValues(
                              alpha: 0.3,
                            ),
                          ),
                        numberRow(
                          _numbers[i].$1,
                          _numbers[i].$2,
                          _numbers[i].$3,
                          _numbers[i].$4,
                          _numbers[i].$5,
                          _numbers[i].$6,
                        ),
                      ],
                    ]),
                  ],
                ),
              ),
              if (isDialog) ...[
                const SizedBox(height: 8),
                Align(
                  alignment: Alignment.centerRight,
                  child: FilledButton(
                    onPressed: () => Navigator.of(context).pop(),
                    child: const Text('完成'),
                  ),
                ),
              ],
            ],
          ),
        ),
      ),
    );
  }
}
