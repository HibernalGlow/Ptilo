import 'package:flutter/material.dart';
import 'package:ptilo_flutter/features/detail/ptilo_detail_toolbar_config.dart';
import 'package:ptilo_flutter/features/settings/ptilo_settings_l10n.dart';
import 'package:venire_design_system/venire_design_system.dart';

import 'ptilo_detail_tabs_l10n.dart';

/// 图片详情页 Bento 模块顺序编辑器（支持拖拽排序与上下微调按钮）。
class PtiloDetailModuleOrderEditor extends StatelessWidget {
  const PtiloDetailModuleOrderEditor({
    super.key,
    required this.order,
    required this.onChanged,
  });

  final List<String> order;
  final ValueChanged<List<String>> onChanged;

  IconData _iconForModule(String id) => switch (id) {
    PtiloDetailModuleIds.tabs => Icons.tab_rounded,
    PtiloDetailModuleIds.identity => Icons.person_rounded,
    PtiloDetailModuleIds.tags => Icons.sell_rounded,
    PtiloDetailModuleIds.comments => Icons.chat_bubble_outline_rounded,
    PtiloDetailModuleIds.artistMore => Icons.collections_rounded,
    PtiloDetailModuleIds.related => Icons.auto_awesome_mosaic_rounded,
    PtiloDetailModuleIds.stats => Icons.info_outline_rounded,
    _ => Icons.widgets_rounded,
  };

  List<String> get _defaults => order.contains(PtiloDetailModuleIds.tabs)
      ? PtiloDetailModuleIds.withTabs
      : PtiloDetailModuleIds.defaultOrder;

  bool get _isDefault {
    final def = _defaults;
    if (order.length != def.length) return false;
    for (var i = 0; i < def.length; i++) {
      if (order[i] != def[i]) return false;
    }
    return true;
  }

  void _move(int from, int to) {
    if (from < 0 || from >= order.length || to < 0 || to >= order.length) {
      return;
    }
    if (from == to) return;
    final next = List<String>.of(order);
    final item = next.removeAt(from);
    next.insert(to, item);
    onChanged(next);
  }

  @override
  Widget build(BuildContext context) {
    final scheme = Theme.of(context).colorScheme;
    final tt = Theme.of(context).textTheme;

    return Column(
      crossAxisAlignment: CrossAxisAlignment.stretch,
      children: [
        ReorderableListView.builder(
          key: const ValueKey('ptilo_detail_module_order_list'),
          shrinkWrap: true,
          physics: const NeverScrollableScrollPhysics(),
          buildDefaultDragHandles: false,
          itemCount: order.length,
          onReorder: (oldIndex, newIndex) {
            final target = newIndex > oldIndex ? newIndex - 1 : newIndex;
            _move(oldIndex, target);
          },
          itemBuilder: (context, index) {
            final id = order[index];
            final canUp = index > 0;
            final canDown = index < order.length - 1;
            return Padding(
              key: ValueKey('detail_module_order_item_$id'),
              padding: EdgeInsets.only(
                bottom: index == order.length - 1 ? 0 : 6,
              ),
              child: Material(
                color: scheme.surfaceContainerHigh,
                shape: RoundedSuperellipseBorder(
                  borderRadius: BorderRadius.circular(14),
                  side: BorderSide(
                    color: scheme.outlineVariant.withValues(alpha: 0.22),
                  ),
                ),
                clipBehavior: Clip.antiAlias,
                child: Padding(
                  padding: const EdgeInsets.symmetric(
                    horizontal: 10,
                    vertical: 7,
                  ),
                  child: Row(
                    children: [
                      ReorderableDragStartListener(
                        index: index,
                        child: Padding(
                          padding: const EdgeInsets.only(right: 6),
                          child: VenireAutoGlyphIcon.fromIconData(
                            Icons.drag_indicator_rounded,
                            size: 18,
                            color: scheme.onSurfaceVariant,
                          ),
                        ),
                      ),
                      Container(
                        width: 22,
                        height: 22,
                        alignment: Alignment.center,
                        decoration: BoxDecoration(
                          color: scheme.primaryContainer,
                          shape: BoxShape.circle,
                        ),
                        child: Text(
                          '${index + 1}',
                          style: tt.labelSmall?.copyWith(
                            color: scheme.onPrimaryContainer,
                            fontWeight: FontWeight.w800,
                          ),
                        ),
                      ),
                      const SizedBox(width: 8),
                      VenireAutoGlyphIcon.fromIconData(
                        _iconForModule(id),
                        size: 16,
                        color: scheme.primary,
                      ),
                      const SizedBox(width: 8),
                      Expanded(
                        child: Column(
                          crossAxisAlignment: CrossAxisAlignment.start,
                          mainAxisSize: MainAxisSize.min,
                          children: [
                            Text(
                              id == PtiloDetailModuleIds.tabs
                                  ? context.detailStrings.workTabs
                                  : PtiloDetailModuleIds.labelOf(id),
                              maxLines: 1,
                              overflow: TextOverflow.ellipsis,
                              style: tt.labelLarge?.copyWith(
                                fontWeight: FontWeight.w700,
                                color: scheme.onSurface,
                              ),
                            ),
                            Text(
                              id == PtiloDetailModuleIds.tabs
                                  ? context.detailStrings.workTabsHint
                                  : PtiloDetailModuleIds.subtitleOf(id),
                              maxLines: 1,
                              overflow: TextOverflow.ellipsis,
                              style: tt.bodySmall?.copyWith(
                                color: scheme.onSurfaceVariant,
                                fontSize: 11,
                              ),
                            ),
                          ],
                        ),
                      ),
                      IconButton(
                        key: ValueKey('detail_module_move_up_$id'),
                        tooltip: ptiloL10n(context, '上移', 'Move up'),
                        visualDensity: VisualDensity.compact,
                        constraints: const BoxConstraints.tightFor(
                          width: 30,
                          height: 30,
                        ),
                        padding: EdgeInsets.zero,
                        onPressed: canUp ? () => _move(index, index - 1) : null,
                        icon: VenireAutoGlyphIcon.fromIconData(
                          Icons.arrow_upward_rounded,
                          size: 16,
                        ),
                      ),
                      IconButton(
                        key: ValueKey('detail_module_move_down_$id'),
                        tooltip: ptiloL10n(context, '下移', 'Move down'),
                        visualDensity: VisualDensity.compact,
                        constraints: const BoxConstraints.tightFor(
                          width: 30,
                          height: 30,
                        ),
                        padding: EdgeInsets.zero,
                        onPressed: canDown
                            ? () => _move(index, index + 1)
                            : null,
                        icon: VenireAutoGlyphIcon.fromIconData(
                          Icons.arrow_downward_rounded,
                          size: 16,
                        ),
                      ),
                    ],
                  ),
                ),
              ),
            );
          },
        ),
        if (!_isDefault) ...[
          const SizedBox(height: 8),
          Align(
            alignment: Alignment.centerRight,
            child: TextButton.icon(
              key: const ValueKey('detail_module_reset_order'),
              style: TextButton.styleFrom(visualDensity: VisualDensity.compact),
              onPressed: () => onChanged(List<String>.of(_defaults)),
              icon: const GlyphIcon(AppGlyphs.reset, size: 14),
              label: Text(ptiloL10n(context, '恢复默认顺序', 'Reset Default Order')),
            ),
          ),
        ],
      ],
    );
  }
}
