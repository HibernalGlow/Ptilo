import 'package:flutter/material.dart';
import 'package:venire_design_system/venire_design_system.dart';

import 'package:ptilo_flutter/workspace/ptilo_workspace_controller.dart';

/// 按预设的采集配置（MD3 Expressive + PrismUI `VenireAdaptiveSheet` 规范）：
/// - 读写经 Rust `local_ranking.config.get/set`，存于预设 `rawJson.collectionConfig`；
/// - 宽屏端使用 PrismUI `ModalSideSheetRoute` 右侧弹性抽屉，手机端使用 `SnapSheetRoute`；
/// - 摒弃旧式大容器 + `Divider` 分割线，全面采用 `VenireSheetSectionHeader` +
///   `VenireSettingsToggleList` / `M3EList` 分段圆角卡片 + `VenireTonalIconBadge` +
///   `M3EIconButton` 步进器。
Future<void> showPtiloLocalRankingConfigSheet(
  BuildContext context, {
  required PtiloWorkspaceController controller,
  required PtiloSearchPreset preset,
}) async {
  await controller.loadLocalRankingConfig(preset.id);
  if (!context.mounted) return;
  await VenireAdaptiveSheet.show<void>(
    context: context,
    title: '采集设置 · ${preset.name}',
    detents: const [0.76, 0.94],
    fitsContent: false,
    builder: (sheetContext, scrollController) => ListenableBuilder(
      listenable: controller,
      builder: (c, _) => _ConfigBody(
        controller: controller,
        preset: preset,
        scrollController: scrollController,
      ),
    ),
  );
}

class _ConfigBody extends StatelessWidget {
  const _ConfigBody({
    required this.controller,
    required this.preset,
    required this.scrollController,
  });

  final PtiloWorkspaceController controller;
  final PtiloSearchPreset preset;
  final ScrollController? scrollController;

  static const _triggerSwitches = <(String, String, String, IconData)>[
    ('automatic', '自动采集', '按设定周期在后台自动增量更新该预设', Icons.sync_rounded),
    ('onOpen', '打开榜单时采集', '切入本预设榜单时自动触发一次增量检测', Icons.trending_up_rounded),
    ('onStartup', '启动时采集', '应用启动并就绪后检查是否到期更新', Icons.bolt_rounded),
    ('onNetworkRestored', '网络恢复时采集', '离线切回在线后自动续采未完成任务', Icons.wifi_rounded),
  ];

  static const _scopeSwitches = <(String, String, String, IconData)>[
    ('captureSnapshots', '记录热度快照', '保留历次采集的热度变化，用于历史趋势对比', Icons.history_rounded),
    (
      'unrestrictedTimeRange',
      '不限时间范围',
      '开启后自动采集与补采不再限制投稿日期窗口，直到命中页数上限',
      Icons.all_inclusive_rounded,
    ),
  ];

  static const _numbers = <(String, String, String, int, int, int, IconData)>[
    (
      'incrementalMinutes',
      '增量间隔（分钟）',
      '15 ~ 10080',
      15,
      10080,
      30,
      Icons.schedule_rounded,
    ),
    (
      'refreshMinutes',
      '全量刷新间隔（分钟）',
      '15 ~ 43200',
      15,
      43200,
      120,
      Icons.refresh_rounded,
    ),
    ('maxPages', '单次最大页数', '1 ~ 200', 1, 200, 5, Icons.layers_rounded),
    (
      'maxDetailsPerRun',
      '单次最多更新详情',
      '1 ~ 220',
      1,
      220,
      20,
      Icons.download_rounded,
    ),
    (
      'newestMinutes',
      '最新作品窗口（分钟）',
      '1 ~ 43200',
      1,
      43200,
      60,
      Icons.auto_awesome_rounded,
    ),
    (
      'recentMinutes',
      '近期作品窗口（分钟）',
      '1 ~ 43200',
      1,
      43200,
      120,
      Icons.schedule_rounded,
    ),
    (
      'olderMinutes',
      '较早作品窗口（分钟）',
      '1 ~ 43200',
      1,
      43200,
      720,
      Icons.history_rounded,
    ),
  ];

  void _save(String key, Object value) =>
      controller.saveLocalRankingConfig(preset.id, {key: value});

  @override
  Widget build(BuildContext context) {
    final scheme = Theme.of(context).colorScheme;
    final tt = Theme.of(context).textTheme;
    final energy = Theme.of(context).extension<VenireEnergyTheme>();
    final cfg = controller.localRankingConfig;
    if (cfg == null) {
      return Center(
        child: Padding(
          padding: const EdgeInsets.all(24),
          child: Text(
            '采集配置不可用（需连接真后端）',
            style: tt.bodyMedium?.copyWith(color: scheme.onSurfaceVariant),
          ),
        ),
      );
    }

    List<VenireSettingToggle> buildToggles(
      List<(String, String, String, IconData)> items,
    ) => [
      for (final (key, label, subtitle, icon) in items)
        VenireSettingToggle(
          key: ValueKey('ptilo_collection_cfg_$key'),
          title: label,
          description: subtitle,
          leading: VenireTonalIconBadge(
            active: cfg[key] == true,
            child: VenireAutoGlyphIcon.fromIconData(
              icon,
              size: 18,
              color: VenireTonalIconBadge.foregroundColorOf(
                context,
                active: cfg[key] == true,
              ),
            ),
          ),
          value: cfg[key] == true,
          onChanged: (v) => _save(key, v),
        ),
    ];

    return ListView(
      key: const ValueKey('ptilo_local_ranking_config_sheet'),
      controller: scrollController,
      padding: const EdgeInsets.fromLTRB(16, 4, 16, 24),
      children: [
        Container(
          padding: const EdgeInsets.symmetric(horizontal: 12, vertical: 9),
          decoration: BoxDecoration(
            color: energy != null
                ? scheme.surfaceContainer
                : scheme.surfaceContainerHigh.withValues(alpha: 0.65),
            borderRadius: BorderRadius.circular(14),
            border: energy != null
                ? Border.all(color: scheme.outlineVariant)
                : null,
          ),
          child: Row(
            children: [
              GlyphIcon(AppGlyphs.info, size: 16, color: scheme.primary),
              const SizedBox(width: 8),
              Expanded(
                child: Text(
                  '仅作用于当前预设；设备条件沿用全局「采集条件」，改动即时生效',
                  style: tt.bodySmall?.copyWith(color: scheme.onSurfaceVariant),
                ),
              ),
            ],
          ),
        ),
        const SizedBox(height: 18),
        const VenireSheetSectionHeader(title: '自动采集与触发'),
        const SizedBox(height: 8),
        VenireSettingsToggleList(toggles: buildToggles(_triggerSwitches)),
        const SizedBox(height: 18),
        const VenireSheetSectionHeader(title: '范围与热度快照'),
        const SizedBox(height: 8),
        VenireSettingsToggleList(toggles: buildToggles(_scopeSwitches)),
        const SizedBox(height: 18),
        const VenireSheetSectionHeader(title: '频率与上限参数'),
        const SizedBox(height: 8),
        M3EList(
          itemCount: _numbers.length,
          outerRadius: 16,
          innerRadius: 4,
          itemBuilder: (context, index) {
            final (key, label, hint, min, max, step, icon) = _numbers[index];
            final current = (cfg[key] as num?)?.toInt() ?? min;
            return M3EListItem(
              leading: VenireTonalIconBadge(
                child: VenireAutoGlyphIcon.fromIconData(
                  icon,
                  size: 18,
                  color: VenireTonalIconBadge.foregroundColorOf(context),
                ),
              ),
              headline: label,
              supportingText: '范围 $hint',
              trailing: Row(
                mainAxisSize: MainAxisSize.min,
                children: [
                  M3EIconButton(
                    variant: M3EIconButtonVariant.tonal,
                    size: M3EIconButtonSize.xs,
                    shape: M3EIconButtonShapeVariant.round,
                    onPressed: current > min
                        ? () => _save(key, (current - step).clamp(min, max))
                        : null,
                    icon: const GlyphIcon(AppGlyphs.remove, size: 15),
                  ),
                  const SizedBox(width: 2),
                  SizedBox(
                    width: 58,
                    child: TextFormField(
                      key: ValueKey('ptilo_collection_cfg_${key}_${cfg[key]}'),
                      initialValue: '${cfg[key] ?? ''}',
                      keyboardType: TextInputType.number,
                      textAlign: TextAlign.center,
                      style: tt.labelMedium?.copyWith(
                        fontWeight: FontWeight.w700,
                      ),
                      decoration: InputDecoration(
                        isDense: true,
                        filled: true,
                        fillColor: scheme.surfaceContainerLow,
                        border: OutlineInputBorder(
                          borderRadius: BorderRadius.circular(999),
                          borderSide: BorderSide.none,
                        ),
                        contentPadding: const EdgeInsets.symmetric(
                          horizontal: 4,
                          vertical: 7,
                        ),
                      ),
                      onFieldSubmitted: (s) {
                        final n = int.tryParse(s.trim());
                        if (n != null) _save(key, n.clamp(min, max));
                      },
                    ),
                  ),
                  const SizedBox(width: 2),
                  M3EIconButton(
                    variant: M3EIconButtonVariant.tonal,
                    size: M3EIconButtonSize.xs,
                    shape: M3EIconButtonShapeVariant.round,
                    onPressed: current < max
                        ? () => _save(key, (current + step).clamp(min, max))
                        : null,
                    icon: const GlyphIcon(AppGlyphs.add, size: 15),
                  ),
                ],
              ),
            );
          },
        ),
      ],
    );
  }
}
