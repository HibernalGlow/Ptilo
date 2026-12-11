import 'package:flutter/material.dart';

import 'package:ptilo_flutter/features/search/ptilo_local_ranking_preset_selector.dart';
import 'package:ptilo_flutter/features/search/ptilo_search_preset_edit_dialog.dart';
import 'package:ptilo_flutter/workspace/ptilo_workspace_controller.dart';

import 'package:venire_design_system/venire_design_system.dart';
/// 选中预设后的紧凑切换条（对齐 CMP `LocalRankingPresetStrip`）：
/// 胶囊显示预设名 / 篇数 / +未读 / 序号，点击弹出预设列表切换；
/// 右侧：回到完整列表、用当前搜索更新、编辑预设。
class PtiloLocalRankingPresetStrip extends StatelessWidget {
  const PtiloLocalRankingPresetStrip({
    super.key,
    required this.controller,
    required this.selected,
    required this.onBackToList,
  });

  final PtiloWorkspaceController controller;
  final PtiloSearchPreset selected;
  final VoidCallback onBackToList;

  Future<void> _openPicker(BuildContext context) {
    return showModalBottomSheet<void>(
      context: context,
      isScrollControlled: true,
      showDragHandle: true,
      builder: (sheetContext) => SafeArea(
        child: SingleChildScrollView(
          padding: const EdgeInsets.fromLTRB(16, 0, 16, 16),
          child: PtiloLocalRankingPresetSelector(
            controller: controller,
            heroPreset: selected,
            onSelected: (_) => Navigator.of(sheetContext).pop(),
          ),
        ),
      ),
    );
  }

  @override
  Widget build(BuildContext context) {
    final scheme = Theme.of(context).colorScheme;
    final text = Theme.of(context).textTheme;
    final presets = controller.searchPresets;
    final index = presets.indexWhere((p) => p.id == selected.id);
    final count = controller.localRankingTotalCount > 0
        ? controller.localRankingTotalCount
        : (selected.collectedCount ?? 0);
    final meta = [
      '$count篇',
      if (selected.unreadNewCount > 0) '+${selected.unreadNewCount}',
      if (presets.length > 1) '${index + 1}/${presets.length}',
    ].join(' · ');
    return Row(
      key: const ValueKey('local_ranking_preset_strip'),
      children: [
        Expanded(
          child: FilledButton.tonal(
            key: const ValueKey('local_ranking_preset_strip_switch'),
            onPressed: () => _openPicker(context),
            style: FilledButton.styleFrom(
              minimumSize: const Size.fromHeight(42),
              padding: const EdgeInsets.symmetric(horizontal: 12),
              alignment: Alignment.centerLeft,
            ),
            child: Row(
              children: [
                GlyphIcon(AppGlyphs.bookmark, fill: 1.0, size: 16, color: scheme.primary),
                const SizedBox(width: 8),
                Expanded(
                  child: Text(
                    selected.name,
                    maxLines: 1,
                    overflow: TextOverflow.ellipsis,
                    style: text.labelLarge?.copyWith(
                      fontWeight: FontWeight.w600,
                    ),
                  ),
                ),
                Text(meta, style: text.labelSmall),
                const SizedBox(width: 4),
                Semantics(
                  label: '切换本地热度预设',
                  child: const GlyphIcon(AppGlyphs.chevronDown, size: 18),
                ),
              ],
            ),
          ),
        ),
        const SizedBox(width: 6),
        IconButton.filledTonal(
          tooltip: '返回预设列表',
          onPressed: onBackToList,
          icon: const GlyphIcon(AppGlyphs.dashboard, fill: 1.0, size: 18),
        ),
        if (controller.searchQuery.trim().isNotEmpty)
          IconButton.filledTonal(
            tooltip: '用当前搜索条件更新',
            onPressed: () => controller.saveSearchPreset(
              name: selected.name,
              query: controller.searchQuery,
              autoCheck: selected.autoCheckEnabled,
              updatePresetId: selected.id,
            ),
            icon: const GlyphIcon(AppGlyphs.sync, size: 18),
          ),
        IconButton.filledTonal(
          tooltip: '编辑预设',
          onPressed: () =>
              showPtiloSearchPresetEditDialog(context, controller, selected),
          icon: const GlyphIcon(AppGlyphs.edit, size: 18),
        ),
      ],
    );
  }
}
