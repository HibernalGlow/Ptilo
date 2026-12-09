import 'package:flutter/material.dart' hide WidgetSpan;
import 'package:venire_design_system/venire_design_system.dart';
import 'package:venire_widget_board/venire_widget_board.dart';
import 'package:venire_widget_grid/venire_widget_grid.dart';

import 'package:ptilo_flutter/features/detail/ptilo_action_controls.dart';

/// 搜索看板向内部小组件外壳透传 ADR-0027 外观、顶栏模式、异形与 Layer 3 检查器控制条的轻量作用域。
class PtiloSearchWidgetVisualScope extends InheritedWidget {
  const PtiloSearchWidgetVisualScope({
    super.key,
    required this.placement,
    this.editControls,
    required super.child,
  });

  final VenireWidgetPlacement placement;
  final Widget? editControls;

  static PtiloSearchWidgetVisualScope? maybeOf(BuildContext context) => context
      .dependOnInheritedWidgetOfExactType<PtiloSearchWidgetVisualScope>();

  @override
  bool updateShouldNotify(PtiloSearchWidgetVisualScope oldWidget) =>
      placement != oldWidget.placement ||
      editControls != oldWidget.editControls;
}

/// 通用搜索小组件看板（基于 `venire_widget_grid::SuperGrid`，支持 ADR-0027
/// Content-first Spatial Widgets、拖拽移动、右下角缩放与 Layer 3 外观检查器）。
class PtiloSearchSuperBoard extends StatefulWidget {
  const PtiloSearchSuperBoard({
    super.key,
    required this.isCompact,
    required this.isEditing,
    required this.onToggleEditing,
    required this.buildCard,
    this.hiddenIds = const <String>{},
  });

  /// 暂不参与布局的小组件（如搜索框收起时的 `search_bar`）。
  final Set<String> hiddenIds;

  final bool isCompact;
  final bool isEditing;
  final VoidCallback onToggleEditing;
  final Widget Function(String widgetId) buildCard;

  @override
  State<PtiloSearchSuperBoard> createState() => _PtiloSearchSuperBoardState();
}

class _PtiloSearchSuperBoardState extends State<PtiloSearchSuperBoard> {
  static const Map<String, String> _widgetTitles = {
    'search_bar': '搜索与筛选',
    'search_preset_bar': '搜索预设',
    'search_history_pinned': '搜索历史与置顶',
    'search_favorite_tags': '收藏标签',
    'search_trending_tags': '热门标签趋势',
  };

  static const List<WidgetSpan> _searchCycleSpans = [
    WidgetSpan.compact1x1,
    WidgetSpan.wide2x1,
    WidgetSpan(cols: 1, rows: 2),
    WidgetSpan.medium2x2,
    WidgetSpan(cols: 3, rows: 2),
    WidgetSpan.full4x1,
    WidgetSpan.expanded4x2,
  ];

  /// 桌面 4 列非对称 Bento + ADR-0027 Ambient/Borderless 拼合：
  /// - Row 0-1: `search_bar` (2×2, tinted + ambient) + `search_preset_bar` (2×1, minimal) + `search_history_pinned` (2×1, minimal)
  /// - Row 2-3: `search_favorite_tags` (1×2, borderless + minimal) + `search_trending_tags` (3×2, borderless + minimal)
  static const List<VenireWidgetPlacement> _defaultPlacements = [
    VenireWidgetPlacement(
      id: 'search_bar',
      span: WidgetSpan.medium2x2,
      surfaceStyle: WidgetSurfaceStyle.tinted,
      chromeMode: WidgetChromeMode.ambient,
    ),
    VenireWidgetPlacement(
      id: 'search_preset_bar',
      span: WidgetSpan.wide2x1,
      surfaceStyle: WidgetSurfaceStyle.transparent,
      chromeMode: WidgetChromeMode.ambient,
    ),
    VenireWidgetPlacement(
      id: 'search_history_pinned',
      span: WidgetSpan.wide2x1,
      surfaceStyle: WidgetSurfaceStyle.tinted,
      chromeMode: WidgetChromeMode.minimal,
    ),
    VenireWidgetPlacement(
      id: 'search_favorite_tags',
      span: WidgetSpan(cols: 1, rows: 2),
      surfaceStyle: WidgetSurfaceStyle.borderless,
      chromeMode: WidgetChromeMode.minimal,
    ),
    VenireWidgetPlacement(
      id: 'search_trending_tags',
      span: WidgetSpan(cols: 3, rows: 2),
      surfaceStyle: WidgetSurfaceStyle.borderless,
      chromeMode: WidgetChromeMode.minimal,
    ),
  ];

  late List<VenireWidgetPlacement> _placements = List.of(_defaultPlacements);

  void _resetBoard() {
    setState(() => _placements = List.of(_defaultPlacements));
  }

  void _updatePlacement(VenireWidgetPlacement updated) {
    setState(() {
      _placements = _placements
          .map((p) => p.id == updated.id ? updated : p)
          .toList(growable: false);
    });
  }

  void _moveWidget(String id, int delta) {
    final next = List<VenireWidgetPlacement>.of(_placements);
    final idx = next.indexWhere((e) => e.id == id);
    if (idx == -1) return;
    final target = (idx + delta).clamp(0, next.length - 1);
    if (target == idx) return;
    final item = next.removeAt(idx);
    next.insert(target, item);
    setState(() => _placements = next);
  }

  void _cycleSpan(String id) {
    setState(() {
      _placements = _placements
          .map((p) {
            if (p.id != id) return p;
            final idx = _searchCycleSpans.indexOf(p.span);
            final nextSpan =
                _searchCycleSpans[(idx + 1) % _searchCycleSpans.length];
            return p.copyWith(span: nextSpan);
          })
          .toList(growable: false);
    });
  }

  GridItem _buildGridItem(
    BuildContext context,
    VenireWidgetPlacement placement,
    int columns,
  ) {
    final raw = placement.span;
    final WidgetSpan effectiveSpan;
    if (widget.isCompact &&
        placement.id == 'search_favorite_tags' &&
        raw.cols == 1 &&
        raw.rows >= 2) {
      effectiveSpan = WidgetSpan.wide2x1;
    } else {
      effectiveSpan = WidgetSpan(
        cols: raw.cols.clamp(1, columns),
        rows: raw.rows,
      );
    }

    void openInspector() => showVenireWidgetInspector(
      context,
      title: _widgetTitles[placement.id] ?? placement.id,
      placement: placement,
      availableSpans: availableSpansForColumns(
        supportedSpans: _searchCycleSpans,
        columns: columns,
      ),
      onChanged: _updatePlacement,
    );

    final editControls = widget.isEditing
        ? VenireWidgetEditControls(
            colSpan: effectiveSpan.cols,
            rowSpan: effectiveSpan.rows,
            onInspect: openInspector,
            onMoveUp: () => _moveWidget(placement.id, -1),
            onMoveDown: () => _moveWidget(placement.id, 1),
            onCycleSpan: () => _cycleSpan(placement.id),
          )
        : null;

    return GridItem(
      key: ValueKey<String>(placement.id),
      crossAxisCellCount: effectiveSpan.cols,
      mainAxisCellCount: effectiveSpan.rows.toDouble(),
      logicalWidthSpan: effectiveSpan.cols.clamp(1, 4),
      child: VenireWidgetInspectScope(
        onInspect: openInspector,
        child: PtiloSearchWidgetVisualScope(
          placement: placement,
          editControls: editControls,
          child: widget.buildCard(placement.id),
        ),
      ),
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
            final byId = {for (final p in _placements) p.id: p};
            final next = <VenireWidgetPlacement>[
              for (final item in reordered)
                if (item.key is ValueKey<String> &&
                    byId.containsKey((item.key! as ValueKey<String>).value))
                  byId[(item.key! as ValueKey<String>).value]!,
            ];
            final hidden = [
              for (final p in _placements)
                if (widget.hiddenIds.contains(p.id)) p,
            ];
            if (next.length + hidden.length == _placements.length) {
              setState(() => _placements = [...next, ...hidden]);
            }
          },
          onResizeCard: (key, w, h) {
            if (key is! ValueKey<String>) return;
            final id = key.value;
            setState(() {
              _placements = _placements
                  .map(
                    (p) => p.id == id
                        ? p.copyWith(
                            span: WidgetSpan(
                              cols: w.clamp(1, 4),
                              rows: h.clamp(1, 3),
                            ),
                          )
                        : p,
                  )
                  .toList(growable: false);
            });
          },
          onToggleEditing: widget.onToggleEditing,
          children: [
            for (final placement in _placements)
              if (!widget.hiddenIds.contains(placement.id))
                _buildGridItem(context, placement, columns),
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
