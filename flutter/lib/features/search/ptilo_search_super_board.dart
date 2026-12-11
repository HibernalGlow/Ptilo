import 'dart:math' as math;

import 'package:flutter/foundation.dart' show listEquals;
import 'package:flutter/material.dart' hide WidgetSpan;
import 'package:venire_design_system/venire_design_system.dart';
import 'package:venire_widget_board/venire_widget_board.dart';
import 'package:venire_widget_grid/venire_widget_grid.dart';

import 'package:ptilo_flutter/features/detail/ptilo_action_controls.dart';
import 'package:ptilo_flutter/features/settings/ptilo_settings_store.dart';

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

final class _SearchBoardSlot {
  const _SearchBoardSlot({
    required this.slotId,
    required this.members,
    this.groupId,
  });

  final String slotId;
  final List<VenireWidgetPlacement> members;
  final String? groupId;

  VenireWidgetPlacement get leader => members.first;
  bool get isStacked => members.length > 1;
}

/// 通用搜索小组件看板（对齐 CMP `PtiloSearchWidgetCatalog.kt` + `PtiloWidgetGrid.kt`）：
/// - 响应容器宽度自动在 2 / 3 / 4 列之间切换，默认柔性高度按内容自然撑开；
/// - 支持在检查器中自由设置列宽、行高或精确像素高度（`customHeightDp`）；
/// - 支持将多枚小组件堆叠到同一槽位，并通过左右滑动手势或底部导航条切换。
class PtiloSearchSuperBoard extends StatefulWidget {
  const PtiloSearchSuperBoard({
    super.key,
    required this.isCompact,
    required this.isEditing,
    required this.onToggleEditing,
    required this.buildCard,
    this.hiddenIds = const <String>{},
    this.settingsStore,
  });

  /// 布局真源；为空时仅在页面内存生效（测试/预览）。
  final PtiloSettingsStore? settingsStore;

  /// 暂不参与布局的小组件。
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

  late List<VenireWidgetPlacement> _placementsState = List.of(
    widget.settingsStore?.searchPlacements ?? kDefaultSearchWidgetPlacements,
  );

  List<VenireWidgetPlacement> get _placements => _placementsState;

  /// 任何布局变更（含自由高度 / 堆叠）都经此写回 store，杜绝页面内存假状态。
  set _placements(List<VenireWidgetPlacement> next) {
    _placementsState = next;
    widget.settingsStore?.updateSearchPlacements(next);
  }

  @override
  void initState() {
    super.initState();
    widget.settingsStore?.addListener(_onStoreChanged);
  }

  @override
  void didUpdateWidget(covariant PtiloSearchSuperBoard oldWidget) {
    super.didUpdateWidget(oldWidget);
    if (oldWidget.settingsStore != widget.settingsStore) {
      oldWidget.settingsStore?.removeListener(_onStoreChanged);
      widget.settingsStore?.addListener(_onStoreChanged);
      _onStoreChanged();
    }
  }

  @override
  void dispose() {
    widget.settingsStore?.removeListener(_onStoreChanged);
    super.dispose();
  }

  void _onStoreChanged() {
    final store = widget.settingsStore;
    if (store == null || !mounted) return;
    final next = store.searchPlacements;
    if (listEquals(next, _placementsState)) return;
    setState(() => _placementsState = List.of(next));
  }

  void _resetBoard() {
    setState(() => _placements = List.of(kDefaultSearchWidgetPlacements));
  }

  void _updatePlacement(VenireWidgetPlacement updated) {
    final gid = updated.groupId;
    setState(() {
      _placements = _placements
          .map((p) {
            if (p.id == updated.id) return updated;
            if (gid != null && gid.isNotEmpty && p.groupId == gid) {
              return p.copyWith(
                span: updated.span,
                customHeightDp: updated.customHeightDp,
                clearCustomHeight: updated.customHeightDp == null,
              );
            }
            return p;
          })
          .toList(growable: false);
    });
  }

  void _stackWidgets(String sourceId, String targetId) {
    if (sourceId == targetId) return;
    final target = _placements.where((p) => p.id == targetId).firstOrNull;
    if (target == null) return;
    final groupId = (target.groupId != null && target.groupId!.isNotEmpty)
        ? target.groupId!
        : 'stack_$targetId';
    setState(() {
      final next = _placements
          .map((p) {
            if (p.id == targetId) return p.copyWith(groupId: groupId);
            if (p.id == sourceId) {
              return p.copyWith(
                groupId: groupId,
                span: target.span,
                customHeightDp: target.customHeightDp,
                clearCustomHeight: target.customHeightDp == null,
              );
            }
            return p;
          })
          .toList(growable: false);
      _placements = _cleanupSingletonGroups(next);
    });
  }

  void _unstackWidget(String id) {
    setState(() {
      final next = _placements
          .map((p) => p.id == id ? p.copyWith(clearGroupId: true) : p)
          .toList(growable: false);
      _placements = _cleanupSingletonGroups(next);
    });
  }

  List<VenireWidgetPlacement> _cleanupSingletonGroups(
    List<VenireWidgetPlacement> list,
  ) {
    final counts = <String, int>{};
    for (final p in list) {
      final gid = p.groupId;
      if (gid != null && gid.isNotEmpty) {
        counts[gid] = (counts[gid] ?? 0) + 1;
      }
    }
    return [
      for (final p in list)
        if (p.groupId != null && (counts[p.groupId!] ?? 0) <= 1)
          p.copyWith(clearGroupId: true)
        else
          p,
    ];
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
            return p.copyWith(span: nextSpan, clearCustomHeight: true);
          })
          .toList(growable: false);
    });
  }

  List<_SearchBoardSlot> _buildSlots(List<VenireWidgetPlacement> visible) {
    final groupBuckets = <String, List<VenireWidgetPlacement>>{};
    for (final p in visible) {
      final gid = p.groupId;
      if (gid != null && gid.isNotEmpty) {
        groupBuckets.putIfAbsent(gid, () => <VenireWidgetPlacement>[]).add(p);
      }
    }
    final consumedGroups = <String>{};
    final slots = <_SearchBoardSlot>[];
    for (final p in visible) {
      final gid = p.groupId;
      if (gid != null && gid.isNotEmpty) {
        final members = groupBuckets[gid]!;
        if (members.length > 1) {
          if (consumedGroups.add(gid)) {
            slots.add(
              _SearchBoardSlot(
                slotId: members.first.id,
                members: List<VenireWidgetPlacement>.unmodifiable(members),
                groupId: gid,
              ),
            );
          }
          continue;
        }
      }
      slots.add(_SearchBoardSlot(slotId: p.id, members: [p]));
    }
    return slots;
  }

  WidgetSpan _effectiveSpan(VenireWidgetPlacement placement, int columns) {
    final raw = placement.span;
    if (columns <= 2) {
      return WidgetSpan(cols: raw.cols >= 2 ? columns : 1, rows: raw.rows);
    }
    return WidgetSpan(cols: raw.cols.clamp(1, columns), rows: raw.rows);
  }

  Widget _buildSingleMemberCard(
    BuildContext context,
    VenireWidgetPlacement placement,
    WidgetSpan effectiveSpan,
    int columns,
    List<VenireStackCandidate> stackCandidates,
  ) {
    void openInspector() => showVenireWidgetInspector(
      context,
      title: _widgetTitles[placement.id] ?? placement.id,
      placement: placement,
      availableSpans: availableSpansForColumns(
        supportedSpans: _searchCycleSpans,
        columns: columns,
      ),
      maxColumns: columns,
      maxRows: 6,
      currentResolvedHeightDp: placement.customHeightDp,
      stackCandidates: stackCandidates,
      onStackWith: (targetId) => _stackWidgets(placement.id, targetId),
      onUnstack: () => _unstackWidget(placement.id),
      onChanged: _updatePlacement,
    );

    final editControls = widget.isEditing
        ? VenireWidgetEditControls(
            colSpan: effectiveSpan.cols,
            rowSpan: effectiveSpan.rows,
            customHeightDp: placement.customHeightDp,
            onInspect: openInspector,
            onMoveUp: () => _moveWidget(placement.id, -1),
            onMoveDown: () => _moveWidget(placement.id, 1),
            onCycleSpan: () => _cycleSpan(placement.id),
          )
        : null;

    Widget card = KeyedSubtree(
      key: ValueKey<String>(placement.id),
      child: VenireWidgetInspectScope(
        onInspect: openInspector,
        child: PtiloSearchWidgetVisualScope(
          placement: placement,
          editControls: editControls,
          child: widget.buildCard(placement.id),
        ),
      ),
    );
    if (placement.customHeightDp != null) {
      card = SizedBox(height: placement.customHeightDp, child: card);
    }
    return card;
  }

  Widget _buildSlotWidget(
    BuildContext context,
    _SearchBoardSlot slot,
    WidgetSpan effectiveSpan,
    int columns,
    List<VenireStackCandidate> stackCandidates,
  ) {
    if (!slot.isStacked) {
      return _buildSingleMemberCard(
        context,
        slot.leader,
        effectiveSpan,
        columns,
        stackCandidates,
      );
    }
    final customHeight = slot.leader.customHeightDp;
    final stack = VenireWidgetStack(
      stackId: slot.groupId ?? slot.slotId,
      isEditing: widget.isEditing,
      expandContent: customHeight != null,
      entries: [
        for (final member in slot.members)
          VenireWidgetStackEntry(
            id: member.id,
            title: _widgetTitles[member.id] ?? member.id,
            child: _buildSingleMemberCard(
              context,
              member.copyWith(clearCustomHeight: true),
              effectiveSpan,
              columns,
              stackCandidates,
            ),
          ),
      ],
    );
    if (customHeight != null) {
      return SizedBox(height: customHeight + 36.0, child: stack);
    }
    return stack;
  }

  List<Widget> _buildFlexibleBands(
    BuildContext context,
    List<_SearchBoardSlot> slots,
    List<VenireStackCandidate> stackCandidates,
    int columns,
    double spacing,
  ) {
    final packed = packWidgetSlots(
      items: [
        for (final s in slots)
          (id: s.slotId, span: _effectiveSpan(s.leader, columns)),
      ],
      columns: columns,
    );
    if (packed.rects.isEmpty) return const <Widget>[];

    final slotById = {for (final s in slots) s.slotId: s};

    final sorted = List<WidgetSlotRect>.of(packed.rects)
      ..sort((a, b) {
        final rowCmp = a.row.compareTo(b.row);
        return rowCmp != 0 ? rowCmp : a.col.compareTo(b.col);
      });

    final bands = <List<WidgetSlotRect>>[];
    var currentBand = <WidgetSlotRect>[];
    var bandEndRow = 0;

    for (final rect in sorted) {
      if (currentBand.isEmpty) {
        currentBand.add(rect);
        bandEndRow = rect.row + rect.rowSpan;
      } else if (rect.row < bandEndRow) {
        currentBand.add(rect);
        bandEndRow = math.max(bandEndRow, rect.row + rect.rowSpan);
      } else {
        bands.add(currentBand);
        currentBand = <WidgetSlotRect>[rect];
        bandEndRow = rect.row + rect.rowSpan;
      }
    }
    if (currentBand.isNotEmpty) {
      bands.add(currentBand);
    }

    return [
      for (var bIdx = 0; bIdx < bands.length; bIdx++) ...[
        if (bIdx > 0) SizedBox(height: spacing),
        _buildBandWidget(
          context,
          bands[bIdx],
          slotById,
          stackCandidates,
          columns,
          spacing,
        ),
      ],
    ];
  }

  Widget _buildBandWidget(
    BuildContext context,
    List<WidgetSlotRect> bandRects,
    Map<String, _SearchBoardSlot> slotById,
    List<VenireStackCandidate> stackCandidates,
    int columns,
    double spacing,
  ) {
    final firstRow = bandRects.map((r) => r.row).reduce(math.min);
    final allStartAtSameRow = bandRects.every((r) => r.row == firstRow);

    if (allStartAtSameRow) {
      final rowItems = List<WidgetSlotRect>.of(bandRects)
        ..sort((a, b) => a.col.compareTo(b.col));
      final children = <Widget>[];
      var cursorCol = 0;
      for (final rect in rowItems) {
        if (rect.col > cursorCol) {
          if (children.isNotEmpty) children.add(SizedBox(width: spacing));
          children.add(Spacer(flex: rect.col - cursorCol));
        }
        if (children.isNotEmpty) children.add(SizedBox(width: spacing));
        final slot = slotById[rect.id]!;
        children.add(
          Expanded(
            flex: rect.colSpan,
            child: _buildSlotWidget(
              context,
              slot,
              WidgetSpan(cols: rect.colSpan, rows: rect.rowSpan),
              columns,
              stackCandidates,
            ),
          ),
        );
        cursorCol = rect.col + rect.colSpan;
      }
      if (cursorCol < columns) {
        children.add(SizedBox(width: spacing));
        children.add(Spacer(flex: columns - cursorCol));
      }
      return Row(
        crossAxisAlignment: CrossAxisAlignment.start,
        children: children,
      );
    }

    final colGroups = <List<WidgetSlotRect>>[];
    var cursor = 0;
    while (cursor < columns) {
      final touching = bandRects
          .where((r) => r.col <= cursor && r.col + r.colSpan > cursor)
          .toList();
      if (touching.isEmpty) {
        cursor++;
        continue;
      }
      var groupEnd = touching.map((r) => r.col + r.colSpan).reduce(math.max);
      var expanded = true;
      while (expanded) {
        expanded = false;
        for (final r in bandRects) {
          if (r.col < groupEnd && r.col + r.colSpan > groupEnd) {
            groupEnd = r.col + r.colSpan;
            expanded = true;
          }
        }
      }
      final groupItems = bandRects
          .where((r) => r.col >= cursor && r.col + r.colSpan <= groupEnd)
          .toList();
      colGroups.add(groupItems);
      cursor = groupEnd;
    }

    return Row(
      crossAxisAlignment: CrossAxisAlignment.start,
      children: [
        for (var gIdx = 0; gIdx < colGroups.length; gIdx++) ...[
          if (gIdx > 0) SizedBox(width: spacing),
          Builder(
            builder: (context) {
              final group = colGroups[gIdx];
              final minCol = group.map((r) => r.col).reduce(math.min);
              final maxCol = group
                  .map((r) => r.col + r.colSpan)
                  .reduce(math.max);
              final groupCols = math.max(1, maxCol - minCol);
              final normalized = [
                for (final r in group)
                  WidgetSlotRect(
                    id: r.id,
                    index: r.index,
                    col: r.col - minCol,
                    row: r.row,
                    colSpan: r.colSpan,
                    rowSpan: r.rowSpan,
                  ),
              ];
              if (group.length == 1) {
                final rect = group.first;
                final slot = slotById[rect.id]!;
                return Expanded(
                  flex: groupCols,
                  child: _buildSlotWidget(
                    context,
                    slot,
                    WidgetSpan(cols: rect.colSpan, rows: rect.rowSpan),
                    columns,
                    stackCandidates,
                  ),
                );
              }
              final subBands = _buildSubBands(
                context,
                normalized,
                slotById,
                stackCandidates,
                columns,
                spacing,
              );
              return Expanded(
                flex: groupCols,
                child: Column(
                  crossAxisAlignment: CrossAxisAlignment.stretch,
                  children: subBands,
                ),
              );
            },
          ),
        ],
      ],
    );
  }

  List<Widget> _buildSubBands(
    BuildContext context,
    List<WidgetSlotRect> rects,
    Map<String, _SearchBoardSlot> slotById,
    List<VenireStackCandidate> stackCandidates,
    int totalColumns,
    double spacing,
  ) {
    final sorted = List<WidgetSlotRect>.of(rects)
      ..sort((a, b) {
        final rowCmp = a.row.compareTo(b.row);
        return rowCmp != 0 ? rowCmp : a.col.compareTo(b.col);
      });
    final byRow = <int, List<WidgetSlotRect>>{};
    for (final r in sorted) {
      byRow.putIfAbsent(r.row, () => []).add(r);
    }
    final rowKeys = byRow.keys.toList()..sort();
    return [
      for (var i = 0; i < rowKeys.length; i++) ...[
        if (i > 0) SizedBox(height: spacing),
        Row(
          crossAxisAlignment: CrossAxisAlignment.start,
          children: [
            for (var j = 0; j < byRow[rowKeys[i]]!.length; j++) ...[
              if (j > 0) SizedBox(width: spacing),
              Expanded(
                flex: byRow[rowKeys[i]]![j].colSpan,
                child: _buildSlotWidget(
                  context,
                  slotById[byRow[rowKeys[i]]![j].id]!,
                  WidgetSpan(
                    cols: byRow[rowKeys[i]]![j].colSpan,
                    rows: byRow[rowKeys[i]]![j].rowSpan,
                  ),
                  totalColumns,
                  stackCandidates,
                ),
              ),
            ],
          ],
        ),
      ],
    ];
  }

  @override
  Widget build(BuildContext context) {
    final scheme = Theme.of(context).colorScheme;
    final visiblePlacements = [
      for (final placement in _placements)
        if (!widget.hiddenIds.contains(placement.id)) placement,
    ];
    final slots = _buildSlots(visiblePlacements);
    final stackCandidates = <VenireStackCandidate>[
      for (final p in visiblePlacements)
        (id: p.id, title: _widgetTitles[p.id] ?? p.id, groupId: p.groupId),
    ];

    final board = LayoutBuilder(
      builder: (context, constraints) {
        final metrics = resolveResponsiveBoardMetrics(
          availableWidth: constraints.maxWidth,
          preferredColumns: widget.isCompact ? 2 : 4,
          spacing: widget.isCompact ? 10.0 : 12.0,
        );
        return Column(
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
            Column(
              key: const ValueKey('ptilo_search_super_grid'),
              crossAxisAlignment: CrossAxisAlignment.stretch,
              children: _buildFlexibleBands(
                context,
                slots,
                stackCandidates,
                metrics.columns,
                metrics.spacing,
              ),
            ),
          ],
        );
      },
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
