import 'dart:math' as math;

import 'package:flutter/material.dart';

/// 设置实时预览同款虚线分隔器（对齐 `VenirePreviewDashedBorderPainter`：
/// 圆角端点 + 4.5dp 实段 / 3.5dp 间隔 / 1.4dp 描边）。
///
/// 用于标签分区在同行合并（纵向虚线）或同列堆叠（横向虚线）时的轻量视觉区分。
class PtiloDashedDivider extends StatelessWidget {
  const PtiloDashedDivider({
    super.key,
    required this.axis,
    this.color,
    this.strokeWidth = 1.4,
    this.dashLength = 4.5,
    this.dashGap = 3.5,
    this.extent,
    this.margin = EdgeInsets.zero,
  });

  final Axis axis;
  final Color? color;
  final double strokeWidth;
  final double dashLength;
  final double dashGap;
  final double? extent;
  final EdgeInsetsGeometry margin;

  @override
  Widget build(BuildContext context) {
    final scheme = Theme.of(context).colorScheme;
    final resolvedColor =
        color ?? scheme.outlineVariant.withValues(alpha: 0.78);
    final isHorizontal = axis == Axis.horizontal;
    return Padding(
      padding: margin,
      child: SizedBox(
        width: isHorizontal ? (extent ?? double.infinity) : strokeWidth,
        height: isHorizontal ? strokeWidth : (extent ?? double.infinity),
        child: CustomPaint(
          painter: _PtiloDashedLinePainter(
            axis: axis,
            color: resolvedColor,
            strokeWidth: strokeWidth,
            dashLength: dashLength,
            dashGap: dashGap,
          ),
        ),
      ),
    );
  }
}

class _PtiloDashedLinePainter extends CustomPainter {
  const _PtiloDashedLinePainter({
    required this.axis,
    required this.color,
    required this.strokeWidth,
    required this.dashLength,
    required this.dashGap,
  });

  final Axis axis;
  final Color color;
  final double strokeWidth;
  final double dashLength;
  final double dashGap;

  @override
  void paint(Canvas canvas, Size size) {
    final paint = Paint()
      ..style = PaintingStyle.stroke
      ..strokeWidth = strokeWidth
      ..strokeCap = StrokeCap.round
      ..color = color;
    final step = dashLength + dashGap;
    if (step <= 0) return;

    if (axis == Axis.horizontal) {
      final y = size.height * 0.5;
      for (double x = 0; x < size.width; x += step) {
        final end = math.min(x + dashLength, size.width);
        canvas.drawLine(Offset(x, y), Offset(end, y), paint);
      }
    } else {
      final x = size.width * 0.5;
      for (double y = 0; y < size.height; y += step) {
        final end = math.min(y + dashLength, size.height);
        canvas.drawLine(Offset(x, y), Offset(x, end), paint);
      }
    }
  }

  @override
  bool shouldRepaint(_PtiloDashedLinePainter old) =>
      old.axis != axis ||
      old.color != color ||
      old.strokeWidth != strokeWidth ||
      old.dashLength != dashLength ||
      old.dashGap != dashGap;
}

/// 单个标签分区的几何测量输入（纯数据结构，便于单测验证算法）。
@immutable
final class PtiloTagPackItemMetrics {
  const PtiloTagPackItemMetrics({
    required this.id,
    required this.headerWidth,
    required this.chipWidths,
    this.headerHeight = 23.0,
    this.chipHeight = 30.0,
    this.chipSpacing = 6.0,
    this.chipRunSpacing = 6.0,
  });

  final String id;
  final double headerWidth;
  final List<double> chipWidths;
  final double headerHeight;
  final double chipHeight;
  final double chipSpacing;
  final double chipRunSpacing;
}

/// 给定可用宽度时，一个分区内标签 Wrap 的模拟结果。
@immutable
final class PtiloTagWrapSimulation {
  const PtiloTagWrapSimulation({
    required this.lineCount,
    required this.widestLineWidth,
    required this.totalHeight,
  });

  final int lineCount;
  final double widestLineWidth;
  final double totalHeight;
}

/// 模拟分区在指定宽度 `availableWidth` 下的换行结果与实际占用宽高。
PtiloTagWrapSimulation simulatePtiloTagSectionWrap(
  PtiloTagPackItemMetrics item,
  double availableWidth,
) {
  final safeWidth = math.max(1.0, availableWidth);
  if (item.chipWidths.isEmpty) {
    return PtiloTagWrapSimulation(
      lineCount: 0,
      widestLineWidth: math.min(item.headerWidth, safeWidth),
      totalHeight: item.headerHeight,
    );
  }

  var lines = 1;
  var currentLineW = 0.0;
  var widestW = math.min(item.headerWidth, safeWidth);

  for (final rawW in item.chipWidths) {
    final w = math.min(math.max(1.0, rawW), safeWidth);
    if (currentLineW <= 0) {
      currentLineW = w;
    } else if (currentLineW + item.chipSpacing + w <= safeWidth + 0.5) {
      currentLineW += item.chipSpacing + w;
    } else {
      widestW = math.max(widestW, currentLineW);
      lines += 1;
      currentLineW = w;
    }
  }
  widestW = math.max(widestW, currentLineW);
  final chipsH =
      lines * item.chipHeight + math.max(0, lines - 1) * item.chipRunSpacing;
  return PtiloTagWrapSimulation(
    lineCount: lines,
    widestLineWidth: widestW,
    totalHeight: item.headerHeight + chipsH,
  );
}

/// 单个分区的一行自然理想宽度（全部标签尽量放一行时的宽度，上限为 `maxWidth`）。
double _naturalSingleLineWidth(PtiloTagPackItemMetrics item, double maxWidth) {
  if (item.chipWidths.isEmpty) {
    return math.min(item.headerWidth, maxWidth);
  }
  var sum = 0.0;
  for (var i = 0; i < item.chipWidths.length; i++) {
    if (i > 0) sum += item.chipSpacing;
    sum += item.chipWidths[i];
  }
  return math.min(math.max(item.headerWidth, sum), maxWidth);
}

/// 单个分区的最小舒适宽度（至少容纳标题与最宽单标签，避免文字被生硬截断）。
double _minComfortableWidth(PtiloTagPackItemMetrics item, double maxWidth) {
  var maxChip = 0.0;
  for (final w in item.chipWidths) {
    if (w > maxChip) maxChip = w;
  }
  return math.min(math.max(item.headerWidth, maxChip), maxWidth);
}

/// 单个分区的有效紧凑宽度：在全宽换行后，其最宽那一行的实际宽度。
///
/// 例如「角色 3」全宽排 2 行时，第 1 行 219dp、第 2 行 205dp，
/// 则有效宽度为 219dp（而不是占满整行 330dp），从而把右侧 111dp 空位让给「设计 1」。
double _effectiveWrappedWidth(PtiloTagPackItemMetrics item, double maxWidth) {
  final sim = simulatePtiloTagSectionWrap(item, maxWidth);
  final natural = _naturalSingleLineWidth(item, maxWidth);
  final minW = _minComfortableWidth(item, maxWidth);
  // 若单行能放完，优先自然宽；若多行，取全宽模拟时的最宽行（加微余量防止临界抖动）。
  final base = sim.lineCount <= 1 ? natural : sim.widestLineWidth + 2.0;
  return base.clamp(minW, maxWidth);
}

/// 自动填充结果中的一列（可包含 1 个或多个同列纵向堆叠的分区）。
@immutable
final class PtiloTagPackColumn {
  const PtiloTagPackColumn({
    required this.itemIndices,
    required this.width,
    required this.estimatedHeight,
  });

  final List<int> itemIndices;
  final double width;
  final double estimatedHeight;
}

/// 自动填充结果中的一行（包含 1 个或多个同行横向合并的列）。
@immutable
final class PtiloTagPackBand {
  const PtiloTagPackBand({required this.columns});

  final List<PtiloTagPackColumn> columns;

  bool get isMergedRow => columns.length > 1;
}

class _MutableColumn {
  _MutableColumn({
    required this.itemIndices,
    required this.allocatedWidth,
    required this.minWidth,
    required this.desiredWidth,
    required this.estimatedHeight,
  });

  final List<int> itemIndices;
  double allocatedWidth;
  double minWidth;
  double desiredWidth;
  double estimatedHeight;
}

/// 详情页标签分类分区 2D 自动填充规划器：
/// 1. **同行横向合并**：利用紧凑分区与多行分区的有效最宽行（而非整行占位），
///    支持灵活向前扫描补位，将短分区填入左侧多行分区的右侧留白，或将多个短分区合并在同一行；
/// 2. **同列纵向堆叠**：当同行中某列高度明显低于最高列时，允许将后续合适的紧凑分区
///    堆叠进较矮列中（以横向虚线分隔），进一步压缩垂直高度；
/// 3. **余量再分配**：将行尾剩余宽度优先补给需要展开的列，其余按比例分配，确保不溢出且不局促。
List<PtiloTagPackBand> planPtiloTagCategoryLayout({
  required List<PtiloTagPackItemMetrics> items,
  required double maxWidth,
  double verticalDividerSlot = 17.0,
  double horizontalDividerHeight = 14.0,
  int maxColumnsPerBand = 4,
  int lookaheadWindow = 6,
}) {
  if (items.isEmpty) return const [];
  final safeMaxW = math.max(1.0, maxWidth);
  if (safeMaxW < 180.0 || items.length == 1) {
    return [
      for (var i = 0; i < items.length; i++)
        PtiloTagPackBand(
          columns: [
            PtiloTagPackColumn(
              itemIndices: [i],
              width: safeMaxW,
              estimatedHeight: simulatePtiloTagSectionWrap(
                items[i],
                safeMaxW,
              ).totalHeight,
            ),
          ],
        ),
    ];
  }

  final placed = List<bool>.filled(items.length, false);
  final bands = <PtiloTagPackBand>[];

  int nextUnplacedIndex() {
    for (var i = 0; i < items.length; i++) {
      if (!placed[i]) return i;
    }
    return -1;
  }

  while (true) {
    final anchorIdx = nextUnplacedIndex();
    if (anchorIdx < 0) break;
    placed[anchorIdx] = true;

    final anchor = items[anchorIdx];
    final anchorEffW = _effectiveWrappedWidth(anchor, safeMaxW);
    final anchorMinW = _minComfortableWidth(anchor, safeMaxW);
    final anchorNaturalW = _naturalSingleLineWidth(anchor, safeMaxW);
    final anchorSim = simulatePtiloTagSectionWrap(anchor, anchorEffW);

    final columns = <_MutableColumn>[
      _MutableColumn(
        itemIndices: [anchorIdx],
        allocatedWidth: anchorEffW,
        minWidth: anchorMinW,
        desiredWidth: anchorNaturalW,
        estimatedHeight: anchorSim.totalHeight,
      ),
    ];

    double usedWidth() {
      var w = 0.0;
      for (var i = 0; i < columns.length; i++) {
        if (i > 0) w += verticalDividerSlot;
        w += columns[i].allocatedWidth;
      }
      return w;
    }

    // 阶段 A：同行横向合并（支持有限窗口灵活补位，优先靠前且最贴合剩余宽度的分区）
    while (columns.length < maxColumnsPerBand) {
      final remainingW = safeMaxW - usedWidth() - verticalDividerSlot;
      if (remainingW < 56.0) break;

      int? bestIdx;
      double bestScore = double.negativeInfinity;
      double bestAllocW = 0.0;
      double bestMinW = 0.0;
      double bestDesiredW = 0.0;
      double bestHeight = 0.0;

      var scanned = 0;
      for (var candIdx = 0; candIdx < items.length; candIdx++) {
        if (placed[candIdx]) continue;
        scanned += 1;
        if (scanned > lookaheadWindow) break;

        final cand = items[candIdx];
        final candMinW = _minComfortableWidth(cand, safeMaxW);
        if (candMinW > remainingW + 0.5) continue;

        final candEffW = _effectiveWrappedWidth(cand, remainingW);
        final candFullSim = simulatePtiloTagSectionWrap(cand, safeMaxW);
        final candFitSim = simulatePtiloTagSectionWrap(cand, remainingW);

        // 避免把很长的分区硬挤成过多行而反而拉高整行。
        final tallestNow = columns.fold<double>(
          0.0,
          (prev, col) => math.max(prev, col.estimatedHeight),
        );
        final extraLines = candFitSim.lineCount - candFullSim.lineCount;
        if (extraLines >= 2 && candFitSim.totalHeight > tallestNow + 12.0) {
          continue;
        }

        final allocW = math.min(
          remainingW,
          math.max(candMinW, candEffW),
        );
        final allocSim = simulatePtiloTagSectionWrap(cand, allocW);

        // 评分：鼓励高空间利用率、相近高度，并对跳序轻微扣分以保持自然阅读顺序。
        final fillRatio = allocW / remainingW;
        final heightDelta = (allocSim.totalHeight - tallestNow).abs();
        final orderPenalty = (scanned - 1) * 0.12;
        final extraLinePenalty = math.max(0, extraLines) * 0.35;
        final score =
            fillRatio * 1.4 -
            (heightDelta / 120.0) * 0.45 -
            orderPenalty -
            extraLinePenalty;

        if (score > bestScore) {
          bestScore = score;
          bestIdx = candIdx;
          bestAllocW = allocW;
          bestMinW = candMinW;
          bestDesiredW = _naturalSingleLineWidth(cand, safeMaxW);
          bestHeight = allocSim.totalHeight;
        }
      }

      if (bestIdx == null) break;
      placed[bestIdx] = true;
      columns.add(
        _MutableColumn(
          itemIndices: [bestIdx],
          allocatedWidth: bestAllocW,
          minWidth: bestMinW,
          desiredWidth: bestDesiredW,
          estimatedHeight: bestHeight,
        ),
      );
    }

    // 阶段 B：同列纵向堆叠（当存在高度差时，把紧凑分区填入较矮列下方，以横向虚线分隔）
    if (columns.length >= 2) {
      var stackedSomething = true;
      while (stackedSomething) {
        stackedSomething = false;
        final tallestH = columns.fold<double>(
          0.0,
          (prev, c) => math.max(prev, c.estimatedHeight),
        );
        // 找最矮列
        _MutableColumn? shortest;
        for (final col in columns) {
          if (shortest == null ||
              col.estimatedHeight < shortest.estimatedHeight) {
            shortest = col;
          }
        }
        if (shortest == null) break;
        final verticalRoom = tallestH - shortest.estimatedHeight;
        if (verticalRoom < 28.0) break;

        final freeHorizontalSlack = math.max(0.0, safeMaxW - usedWidth());
        final maxColW = shortest.allocatedWidth + freeHorizontalSlack;

        int? bestCand;
        double bestCandScore = double.negativeInfinity;
        double bestNeedW = shortest.allocatedWidth;
        double bestNewHeight = shortest.estimatedHeight;

        var scanned = 0;
        for (var candIdx = 0; candIdx < items.length; candIdx++) {
          if (placed[candIdx]) continue;
          scanned += 1;
          if (scanned > lookaheadWindow) break;

          final cand = items[candIdx];
          final candMinW = _minComfortableWidth(cand, safeMaxW);
          if (candMinW > maxColW + 0.5) continue;

          final candEffW = _effectiveWrappedWidth(cand, maxColW);
          final targetW = math.max(shortest.allocatedWidth, candEffW);
          if (targetW > maxColW + 0.5) continue;

          final candSim = simulatePtiloTagSectionWrap(cand, targetW);
          final stackedH =
              shortest.estimatedHeight +
              horizontalDividerHeight +
              candSim.totalHeight;

          // 允许略微超过最高列半行，以换取整块高度明显节省。
          if (stackedH > tallestH + cand.chipHeight * 0.75) continue;

          final balanceDelta = (tallestH - stackedH).abs();
          final score =
              1.0 - (balanceDelta / 100.0) * 0.5 - (scanned - 1) * 0.1;
          if (score > bestCandScore) {
            bestCandScore = score;
            bestCand = candIdx;
            bestNeedW = targetW;
            bestNewHeight = stackedH;
          }
        }

        if (bestCand != null) {
          placed[bestCand] = true;
          shortest.itemIndices.add(bestCand);
          shortest.allocatedWidth = bestNeedW;
          shortest.minWidth = math.max(
            shortest.minWidth,
            _minComfortableWidth(items[bestCand], safeMaxW),
          );
          shortest.desiredWidth = math.max(
            shortest.desiredWidth,
            _naturalSingleLineWidth(items[bestCand], safeMaxW),
          );
          shortest.estimatedHeight = bestNewHeight;
          stackedSomething = true;
        }
      }
    }

    // 阶段 C：将本行剩余水平宽度优雅分配给各列（优先满足尚未展开到理想宽的列）
    if (columns.length == 1) {
      columns.first.allocatedWidth = safeMaxW;
      columns.first.estimatedHeight = simulatePtiloTagSectionWrap(
        items[columns.first.itemIndices.first],
        safeMaxW,
      ).totalHeight;
    } else {
      var slack = safeMaxW - usedWidth();
      if (slack > 0.5) {
        final needs = [
          for (final c in columns)
            math.max(0.0, c.desiredWidth - c.allocatedWidth),
        ];
        final totalNeed = needs.fold<double>(0.0, (a, b) => a + b);
        if (totalNeed > 0.5) {
          final give = math.min(slack, totalNeed);
          for (var i = 0; i < columns.length; i++) {
            columns[i].allocatedWidth += give * (needs[i] / totalNeed);
          }
          slack -= give;
        }
        if (slack > 0.5) {
          final baseSum = columns.fold<double>(
            0.0,
            (sum, c) => sum + c.allocatedWidth,
          );
          for (final c in columns) {
            c.allocatedWidth += slack * (c.allocatedWidth / math.max(1.0, baseSum));
          }
        }
      }
    }

    bands.add(
      PtiloTagPackBand(
        columns: [
          for (final c in columns)
            PtiloTagPackColumn(
              itemIndices: List<int>.unmodifiable(c.itemIndices),
              width: c.allocatedWidth,
              estimatedHeight: c.estimatedHeight,
            ),
        ],
      ),
    );
  }

  return bands;
}

/// 渲染单个待排布的标签分区数据。
final class PtiloTagAutoPackSectionData {
  const PtiloTagAutoPackSectionData({
    required this.token,
    required this.headerLabel,
    required this.count,
    required this.chipDisplayLabels,
    required this.headerWidget,
    required this.chipWidgets,
    this.chipHasOriginBadge = const [],
  });

  final String token;
  final String headerLabel;
  final int count;
  final List<String> chipDisplayLabels;
  final Widget headerWidget;
  final List<Widget> chipWidgets;
  final List<bool> chipHasOriginBadge;
}

/// 详情页「作品标签」分类分区自动填充容器：
/// - 基于 `LayoutBuilder` 与 `TextPainter` 精确测算每个分区标题与标签胶囊宽度；
/// - 调用 `planPtiloTagCategoryLayout` 完成同行合并与同列堆叠；
/// - 合并在同一行的分区之间以纵向虚线区分，堆叠在同一列的分区之间以横向虚线区分（复用设置页同款虚线视觉规范）。
class PtiloDetailTagCategoryAutoPack extends StatelessWidget {
  const PtiloDetailTagCategoryAutoPack({
    super.key,
    required this.sections,
    this.selectable = false,
  });

  final List<PtiloTagAutoPackSectionData> sections;
  final bool selectable;

  static const double _chipSpacing = 6.0;
  static const double _chipRunSpacing = 6.0;
  static const double _verticalDividerSlot = 17.0;
  static const double _horizontalDividerHeight = 14.0;

  double _measureTextWidth(
    String text,
    TextStyle? style,
    TextScaler textScaler,
    TextDirection direction,
  ) {
    final painter = TextPainter(
      text: TextSpan(text: text, style: style),
      maxLines: 1,
      textDirection: direction,
      textScaler: textScaler,
    )..layout();
    return painter.width;
  }

  List<PtiloTagPackItemMetrics> _measureSections(BuildContext context) {
    final tt = Theme.of(context).textTheme;
    final headerStyle = tt.labelSmall?.copyWith(fontWeight: FontWeight.w700);
    final countStyle = tt.labelSmall;
    final chipStyle = tt.labelSmall?.copyWith(fontWeight: FontWeight.w600);
    final textScaler = MediaQuery.textScalerOf(context);
    final direction = Directionality.of(context);
    final chipH = selectable ? 40.0 : 30.0;

    return [
      for (final section in sections)
        PtiloTagPackItemMetrics(
          id: section.token.isEmpty ? 'uncategorized' : section.token,
          headerWidth:
              13.0 + // category icon
              4.0 +
              _measureTextWidth(
                section.headerLabel,
                headerStyle,
                textScaler,
                direction,
              ) +
              4.0 +
              _measureTextWidth(
                '${section.count}',
                countStyle,
                textScaler,
                direction,
              ) +
              4.0,
          chipWidths: [
            for (var i = 0; i < section.chipDisplayLabels.length; i++)
              22.0 + // horizontal padding (11 * 2)
                  14.0 + // '#' or heart/block icon + 3dp gap
                  _measureTextWidth(
                    section.chipDisplayLabels[i],
                    chipStyle,
                    textScaler,
                    direction,
                  ) +
                  ((i < section.chipHasOriginBadge.length &&
                          section.chipHasOriginBadge[i])
                      ? 18.0
                      : 0.0) +
                  (selectable ? 18.0 : 0.0) +
                  2.0,
          ],
          chipHeight: chipH,
          chipSpacing: _chipSpacing,
          chipRunSpacing: _chipRunSpacing,
        ),
    ];
  }

  Widget _buildSectionBlock(PtiloTagAutoPackSectionData section) {
    final keyId = section.token.isEmpty ? 'uncategorized' : section.token;
    return KeyedSubtree(
      key: ValueKey('ptilo_detail_tags_group_$keyId'),
      child: Column(
        crossAxisAlignment: CrossAxisAlignment.start,
        mainAxisSize: MainAxisSize.min,
        children: [
          section.headerWidget,
          const SizedBox(height: 5),
          Wrap(
            spacing: _chipSpacing,
            runSpacing: _chipRunSpacing,
            children: section.chipWidgets,
          ),
        ],
      ),
    );
  }

  Widget _buildColumnContent(PtiloTagPackColumn col, int bandIndex, int colIndex) {
    if (col.itemIndices.length == 1) {
      return _buildSectionBlock(sections[col.itemIndices.first]);
    }
    return Column(
      crossAxisAlignment: CrossAxisAlignment.start,
      mainAxisSize: MainAxisSize.min,
      children: [
        for (var i = 0; i < col.itemIndices.length; i++) ...[
          if (i > 0)
            PtiloDashedDivider(
              key: ValueKey(
                'ptilo_detail_tags_h_dash_${bandIndex}_${colIndex}_$i',
              ),
              axis: Axis.horizontal,
              margin: const EdgeInsets.symmetric(vertical: 6),
            ),
          _buildSectionBlock(sections[col.itemIndices[i]]),
        ],
      ],
    );
  }

  @override
  Widget build(BuildContext context) {
    if (sections.isEmpty) return const SizedBox.shrink();
    return LayoutBuilder(
      builder: (context, constraints) {
        final maxWidth = constraints.maxWidth.isFinite
            ? constraints.maxWidth
            : 360.0;
        final metrics = _measureSections(context);
        final bands = planPtiloTagCategoryLayout(
          items: metrics,
          maxWidth: maxWidth,
          verticalDividerSlot: _verticalDividerSlot,
          horizontalDividerHeight: _horizontalDividerHeight,
        );

        return Column(
          crossAxisAlignment: CrossAxisAlignment.start,
          mainAxisSize: MainAxisSize.min,
          children: [
            for (var bandIdx = 0; bandIdx < bands.length; bandIdx++) ...[
              if (bandIdx > 0) const SizedBox(height: 10),
              if (bands[bandIdx].columns.length == 1)
                _buildColumnContent(bands[bandIdx].columns.first, bandIdx, 0)
              else
                IntrinsicHeight(
                  child: Row(
                    crossAxisAlignment: CrossAxisAlignment.stretch,
                    children: [
                      for (
                        var colIdx = 0;
                        colIdx < bands[bandIdx].columns.length;
                        colIdx++
                      ) ...[
                        if (colIdx > 0)
                          PtiloDashedDivider(
                            key: ValueKey(
                              'ptilo_detail_tags_v_dash_${bandIdx}_$colIdx',
                            ),
                            axis: Axis.vertical,
                            margin: const EdgeInsets.symmetric(
                              horizontal: 7.5,
                              vertical: 2,
                            ),
                          ),
                        SizedBox(
                          width: bands[bandIdx].columns[colIdx].width,
                          child: _buildColumnContent(
                            bands[bandIdx].columns[colIdx],
                            bandIdx,
                            colIdx,
                          ),
                        ),
                      ],
                    ],
                  ),
                ),
            ],
          ],
        );
      },
    );
  }
}
