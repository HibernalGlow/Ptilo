import 'package:flutter/material.dart';

import 'package:ptilo_flutter/workspace/ptilo_workspace_controller.dart';

/// 按预设的采集配置（对齐 CMP `PresetCollectionConfig`）。
/// 读写经 Rust `local_ranking.config.get/set`，存于预设 rawJson.collectionConfig；
/// 每次只提交变更字段，显示以 Rust 钳制后的返回值为准。
Future<void> showPtiloLocalRankingConfigSheet(
  BuildContext context, {
  required PtiloWorkspaceController controller,
  required PtiloSearchPreset preset,
}) async {
  await controller.loadLocalRankingConfig(preset.id);
  if (!context.mounted) return;
  await showModalBottomSheet<void>(
    context: context,
    showDragHandle: true,
    isScrollControlled: true,
    builder: (c) => ListenableBuilder(
      listenable: controller,
      builder: (c, _) => _ConfigBody(controller: controller, preset: preset),
    ),
  );
}

class _ConfigBody extends StatelessWidget {
  const _ConfigBody({required this.controller, required this.preset});

  final PtiloWorkspaceController controller;
  final PtiloSearchPreset preset;

  static const _switches = [
    ('automatic', '自动采集'),
    ('onOpen', '打开榜单时采集'),
    ('onStartup', '启动时采集'),
    ('onNetworkRestored', '网络恢复时采集'),
    ('captureSnapshots', '记录热度快照'),
    ('unrestrictedTimeRange', '不限时间范围'),
  ];

  static const _numbers = [
    ('incrementalMinutes', '增量间隔（分钟）'),
    ('refreshMinutes', '全量刷新间隔（分钟）'),
    ('maxPages', '单次最大页数'),
    ('maxDetailsPerRun', '单次最多更新详情'),
    ('newestMinutes', '最新作品窗口（分钟）'),
    ('recentMinutes', '近期作品窗口（分钟）'),
    ('olderMinutes', '较早作品窗口（分钟）'),
  ];

  void _save(String key, Object value) =>
      controller.saveLocalRankingConfig(preset.id, {key: value});

  @override
  Widget build(BuildContext context) {
    final cfg = controller.localRankingConfig;
    if (cfg == null) {
      return const SafeArea(
        child: Padding(
          padding: EdgeInsets.all(24),
          child: Text('采集配置不可用（需连接真后端）'),
        ),
      );
    }
    return SafeArea(
      child: ListView(
        key: const ValueKey('ptilo_local_ranking_config_sheet'),
        shrinkWrap: true,
        children: [
          ListTile(
            title: Text('采集设置 · ${preset.name}'),
            subtitle: const Text('仅作用于当前预设；设备条件沿用全局「采集条件」'),
          ),
          for (final (key, label) in _switches)
            SwitchListTile(
              key: ValueKey('ptilo_collection_cfg_$key'),
              title: Text(label),
              value: cfg[key] == true,
              onChanged: (v) => _save(key, v),
            ),
          for (final (key, label) in _numbers)
            ListTile(
              title: Text(label),
              trailing: SizedBox(
                width: 96,
                child: TextFormField(
                  key: ValueKey('ptilo_collection_cfg_${key}_${cfg[key]}'),
                  initialValue: '${cfg[key] ?? ''}',
                  keyboardType: TextInputType.number,
                  textAlign: TextAlign.end,
                  decoration: const InputDecoration(isDense: true),
                  onFieldSubmitted: (s) {
                    final n = int.tryParse(s.trim());
                    if (n != null) _save(key, n);
                  },
                ),
              ),
            ),
          const SizedBox(height: 12),
        ],
      ),
    );
  }
}
