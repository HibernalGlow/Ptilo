import 'package:flutter/material.dart';
import 'package:venire_design_system/venire_design_system.dart';
import 'package:venire_widget_grid/venire_widget_grid.dart';

import 'package:ptilo_flutter/features/detail/ptilo_action_controls.dart';

/// 通用搜索小组件看板（基于 `venire_widget_grid::SuperGrid`，支持标题拖拽移动、
/// 实时落点预览、右下角手柄拉动缩放与一键恢复默认布局）。
class PtiloSearchSuperBoard extends StatefulWidget {
  const PtiloSearchSuperBoard({
    super.key,
    required this.isCompact,
    required this.isEditing,
    required this.onToggleEditing,
    required this.buildCard,
  });

  final bool isCompact;
  final bool isEditing;
  final VoidCallback onToggleEditing;
  final Widget Function(String widgetId) buildCard;

  @override
  State<PtiloSearchSuperBoard> createState() => _PtiloSearchSuperBoardState();
}

class _PtiloSearchSuperBoardState extends State<PtiloSearchSuperBoard> {
  static const List<String> _defaultOrder = [
    'search_bar',
    'search_preset_bar',
    'search_history_pinned',
    'search_favorite_tags',
    'search_trending_tags',
  ];

  /// 桌面 4 列非对称 Bento 拼合：
  /// - Row 0-1: `search_bar` (2×2) + `search_preset_bar` (2×1) + `search_history_pinned` (2×1)
  /// - Row 2-3: `search_favorite_tags` (1×2) + `search_trending_tags` (3×2)
  /// 避免宽屏整行拉伸与右侧大面积留白。
  static const Map<String, ({int cols, int rows})> _defaultSpans = {
    'search_bar': (cols: 2, rows: 2),
    'search_preset_bar': (cols: 2, rows: 1),
    'search_history_pinned': (cols: 2, rows: 1),
    'search_favorite_tags': (cols: 1, rows: 2),
    'search_trending_tags': (cols: 3, rows: 2),
  };

  late List<String> _order = List<String>.of(_defaultOrder);
  late Map<String, ({int cols, int rows})> _spans =
      Map<String, ({int cols, int rows})>.of(_defaultSpans);

  void _resetBoard() {
    setState(() {
      _order = List<String>.of(_defaultOrder);
      _spans = Map<String, ({int cols, int rows})>.of(_defaultSpans);
    });
  }

  GridItem _buildGridItem(String widgetId, int columns) {
    final raw = _spans[widgetId] ?? (cols: 2, rows: 1);
    final ({int cols, int rows}) span;
    if (widget.isCompact &&
        widgetId == 'search_favorite_tags' &&
        raw.cols == 1 &&
        raw.rows >= 2) {
      span = (cols: 2, rows: 1);
    } else {
      span = (cols: raw.cols.clamp(1, columns), rows: raw.rows);
    }
    return GridItem(
      key: ValueKey<String>(widgetId),
      crossAxisCellCount: span.cols,
      mainAxisCellCount: span.rows.toDouble(),
      logicalWidthSpan: span.cols.clamp(1, 4),
      child: widget.buildCard(widgetId),
    );
  }

  @override
  Widget build(BuildContext context) {
    final scheme = Theme.of(context).colorScheme;
    final columns = widget.isCompact ? 2 : 4;
    final board = Column(
      crossAxisAlignment: CrossAxisAlignment.stretch,
      children: [
        Row(
          children: [
            Container(
              width: 4,
              height: 16,
              decoration: BoxDecoration(
                color: scheme.primary,
                borderRadius: BorderRadius.circular(999),
              ),
            ),
            const SizedBox(width: 8),
            Text(
              '搜索小组件看板',
              style: Theme.of(context).textTheme.titleMedium
                  ?.copyWith(fontWeight: FontWeight.w800),
            ),
            const Spacer(),
            if (widget.isEditing) ...[
              OutlinedButton(
                onPressed: _resetBoard,
                style: OutlinedButton.styleFrom(
                  visualDensity: VisualDensity.compact,
                  shape: const StadiumBorder(),
                ),
                child: const Text('恢复默认'),
              ),
              const SizedBox(width: 8),
            ],
            M3EButton.tonal(
              key: const ValueKey('ptilo_search_board_edit_btn'),
              size: ptiloConnectedTabSize,
              decoration: ptiloConnectedTabDecoration(context),
              onPressed: widget.onToggleEditing,
              icon: Icon(
                widget.isEditing
                    ? Icons.check_rounded
                    : Icons.dashboard_customize_outlined,
                size: 18,
              ),
              label: Text(widget.isEditing ? '完成编辑' : '定制布局'),
            ),
          ],
        ),
        const SizedBox(height: 10),
        SuperGrid(
          key: const ValueKey('ptilo_search_super_grid'),
          editing: widget.isEditing,
          crossAxisCount: columns,
          mainAxisSpacing: 12,
          crossAxisSpacing: 12,
          mainAxisExtent: widget.isCompact ? 124 : 132,
          maxHeightSpan: (_) => 3,
          onChanged: (reordered) {
            setState(() {
              _order = [
                for (final item in reordered)
                  if (item.key is ValueKey<String>)
                    (item.key! as ValueKey<String>).value,
              ];
            });
          },
          onResizeCard: (key, w, h) {
            if (key is! ValueKey<String>) return;
            setState(() {
              _spans[key.value] = (cols: w.clamp(1, 4), rows: h.clamp(1, 3));
            });
          },
          onToggleEditing: widget.onToggleEditing,
          children: [
            for (final widgetId in _order) _buildGridItem(widgetId, columns),
          ],
        ),
      ],
    );
    if (widget.isCompact) return board;
    return Align(
      alignment: Alignment.topCenter,
      child: ConstrainedBox(
        constraints: const BoxConstraints(maxWidth: 1240),
        child: board,
      ),
    );
  }
}
