import 'package:flutter/material.dart';

import 'package:ptilo_flutter/i18n/strings.g.dart';

import 'package:flutter/physics.dart';
import 'package:ptilo_bridge/ptilo_bridge.dart';
import 'package:venire_design_system/venire_design_system.dart';
import 'package:venire_quick_review/venire_quick_review.dart';
import 'package:venire_undo/venire_undo.dart';

import 'package:ptilo_flutter/core/ptilo_async_image.dart';
import 'package:ptilo_flutter/core/ptilo_workspace_models.dart';

/// 由真实 `SpringSimulation` 物理弹簧承接手势初速度的快速回顾卡堆（接入真实图片 + 底部快捷操作胶囊）。
class PtiloSpringStackReviewStage extends StatefulWidget {
  const PtiloSpringStackReviewStage({
    super.key,
    required this.artworks,
    required this.currentIndex,
    required this.onAdvanceIndex,
    this.client,
    this.bookmarkedIds = const {},
    this.keptIds = const {},
    this.onOpenDetail,
    this.onToggleBookmark,
    this.onToggleKeep,
    this.onOpenArtist,
  });

  final List<PtiloArtworkItem> artworks;
  final int currentIndex;
  final ValueChanged<int> onAdvanceIndex;
  final PtiloCoreClient? client;
  final Set<String> bookmarkedIds;
  final Set<int> keptIds;
  final ValueChanged<PtiloArtworkItem>? onOpenDetail;
  final ValueChanged<PtiloArtworkItem>? onToggleBookmark;
  final ValueChanged<PtiloArtworkItem>? onToggleKeep;
  final void Function(String artistId, String artistName)? onOpenArtist;

  @override
  State<PtiloSpringStackReviewStage> createState() =>
      _PtiloSpringStackReviewStageState();
}

class _PtiloSpringStackReviewStageState
    extends State<PtiloSpringStackReviewStage>
    with SingleTickerProviderStateMixin {
  late final AnimationController _dragController;
  ReviewPhase _phase = ReviewPhase.collapsed;
  late final _cards = VenireEditHistory<int>(
    (index) => widget.onAdvanceIndex(index),
    capacity: 200,
  );

  bool get _canUndo => _cards.canUndo;

  @override
  void initState() {
    super.initState();
    _dragController = AnimationController.unbounded(vsync: this, value: 0.0);
  }

  @override
  void dispose() {
    _dragController.dispose();
    super.dispose();
  }

  void _advanceWithHistory(int fromIdx, int toIdx) {
    _cards.apply(fromIdx, toIdx);
  }

  void _undoLast() {
    if (!_canUndo) return;
    _cards.undo();
    setState(() => _phase = ReviewPhase.collapsed);
    _springTo(0.0);
  }

  void _springTo(double target, {double velocity = 0.0}) {
    final sim = SpringSimulation(
      VenireMotion.sheetSettle,
      _dragController.value,
      target,
      velocity,
    );
    _dragController.animateWith(sim);
  }

  @override
  Widget build(BuildContext context) {
    final scheme = Theme.of(context).colorScheme;
    if (widget.artworks.isEmpty) {
      return Center(
        child: Text(
          t.ptilo.no_artworks_to_review_refresh_the_recommendation_feed_first,
        ),
      );
    }
    final safeIdx = widget.currentIndex % widget.artworks.length;
    final currentArt = widget.artworks[safeIdx];
    final isBookmarked = widget.bookmarkedIds.contains(currentArt.id);
    final isKept = widget.keptIds.contains(currentArt.numericId);

    return LayoutBuilder(
      builder: (context, constraints) {
        final metrics = StackGeometry.computeMetrics(
          viewportHeightPx: constraints.maxHeight,
          cardHeightPx: (constraints.maxHeight * 0.62).clamp(260.0, 540.0),
        );
        final visibleCount = (widget.artworks.length - safeIdx).clamp(1, 4);
        final progressValue = ((_cards.length + 1) / widget.artworks.length)
            .clamp(0.0, 1.0);

        return Column(
          children: [
            Padding(
              padding: const EdgeInsets.fromLTRB(20, 14, 20, 4),
              child: Column(
                children: [
                  Row(
                    children: [
                      GlyphIcon(AppGlyphs.openBook, color: scheme.primary),
                      const SizedBox(width: 8),
                      // 标题必须能收缩：这行在 350px 窄视口里还有「已回顾」胶囊与
                      // 状态 Chip，固定宽度会溢出（RenderFlex overflowed by 16px）。
                      Expanded(
                        child: Text(
                          t.ptilo.quick_review_safeidx_1_widget_artworks_length(
                            ph1: safeIdx + 1,
                            ph2: widget.artworks.length,
                          ),
                          maxLines: 1,
                          overflow: TextOverflow.ellipsis,
                          style: Theme.of(context).textTheme.titleMedium
                              ?.copyWith(fontWeight: FontWeight.w700),
                        ),
                      ),
                      const SizedBox(width: 8),
                      Container(
                        padding: const EdgeInsets.symmetric(
                          horizontal: 8,
                          vertical: 2,
                        ),
                        decoration: BoxDecoration(
                          color: scheme.secondaryContainer,
                          borderRadius: BorderRadius.circular(999),
                        ),
                        child: Text(
                          t.ptilo.reviewed_historyindices_length(
                            ph1: _cards.length,
                          ),
                          style: Theme.of(context).textTheme.labelSmall
                              ?.copyWith(color: scheme.onSecondaryContainer),
                        ),
                      ),
                      const SizedBox(width: 8),
                      Container(
                        padding: const EdgeInsets.symmetric(
                          horizontal: 10,
                          vertical: 4,
                        ),
                        decoration: BoxDecoration(
                          color: scheme.surfaceContainerHigh,
                          borderRadius: BorderRadius.circular(999),
                        ),
                        child: Text(
                          switch (_phase) {
                            ReviewPhase.collapsed => t.ptilo.stack_state,
                            ReviewPhase.dragging => t.ptilo.dragging,
                            ReviewPhase.expanded => t.ptilo.expand_space,
                            ReviewPhase.settlingReturn => t.ptilo.rebounding,
                            _ => t.ptilo.switching,
                          },
                          style: Theme.of(context).textTheme.labelSmall
                              ?.copyWith(
                                color: scheme.onSurfaceVariant,
                                fontWeight: FontWeight.w700,
                              ),
                        ),
                      ),
                    ],
                  ),
                  const SizedBox(height: 6),
                  ClipRRect(
                    borderRadius: BorderRadius.circular(999),
                    child: M3EProgressIndicator.linear(value: progressValue),
                  ),
                ],
              ),
            ),
            Expanded(
              key: const ValueKey('ptilo_stack_review_engine'),
              child: _phase == ReviewPhase.expanded
                  ? _buildExpandedCardsSpace(
                      context,
                      scheme: scheme,
                      safeIdx: safeIdx,
                      viewportHeight: constraints.maxHeight,
                    )
                  : GestureDetector(
                      onVerticalDragUpdate: (details) {
                        _dragController.stop();
                        final next = StackGeometry.applyRubberBand(
                          rawDragPx: _dragController.value + details.delta.dy,
                          maxDragPx: metrics.maxDragPx,
                        );
                        _dragController.value = next;
                        if (_phase != ReviewPhase.dragging) {
                          setState(() => _phase = ReviewPhase.dragging);
                        }
                      },
                      onVerticalDragEnd: (details) {
                        final velocity = details.primaryVelocity ?? 0.0;
                        final target = StackGeometry.resolveSettleTarget(
                          distancePx: _dragController.value,
                          velocityY: velocity,
                          metrics: metrics,
                          hasNext: safeIdx < widget.artworks.length - 1,
                        );
                        if (target == SettleTarget.switchNext) {
                          _advanceWithHistory(
                            safeIdx,
                            (safeIdx + 1) % widget.artworks.length,
                          );
                          setState(() => _phase = ReviewPhase.collapsed);
                          _springTo(0.0, velocity: velocity * 0.15);
                        } else if (target == SettleTarget.expandStack) {
                          setState(() => _phase = ReviewPhase.expanded);
                          _springTo(
                            metrics.maxDragPx,
                            velocity: velocity * 0.15,
                          );
                        } else {
                          setState(() => _phase = ReviewPhase.collapsed);
                          _springTo(0.0, velocity: velocity * 0.15);
                        }
                      },
                      child: AnimatedBuilder(
                        animation: _dragController,
                        builder: (context, _) {
                          final dragPx = _dragController.value;
                          final progress = StackGeometry.computeDragProgress(
                            dragPx,
                            metrics.maxDragPx,
                          );
                          final hasNext = safeIdx < widget.artworks.length - 1;
                          final previewTarget =
                              StackGeometry.resolveSettleTarget(
                                distancePx: dragPx,
                                velocityY: 0.0,
                                metrics: metrics,
                                hasNext: hasNext,
                              );
                          return Stack(
                            alignment: Alignment.topCenter,
                            children: [
                              Center(
                                child: SizedBox(
                                  width: (constraints.maxWidth * 0.72).clamp(
                                    280.0,
                                    480.0,
                                  ),
                                  height: metrics.cardHeightPx + 64,
                                  child: Stack(
                                    alignment: Alignment.topCenter,
                                    children: [
                                      for (
                                        var rel = visibleCount - 1;
                                        rel >= 0;
                                        rel--
                                      )
                                        Builder(
                                          builder: (context) {
                                            final art =
                                                widget.artworks[safeIdx + rel];
                                            final geom =
                                                StackGeometry.computeCardGeometry(
                                                  relativeIndex: rel,
                                                  dragDistancePx: dragPx,
                                                  progress: progress,
                                                  metrics: metrics,
                                                  phase: _phase,
                                                );
                                            return Transform.translate(
                                              offset: Offset(0, geom.offsetY),
                                              child: Transform.scale(
                                                scale: geom.scale,
                                                child: Opacity(
                                                  opacity: geom.alpha.clamp(
                                                    0.0,
                                                    1.0,
                                                  ),
                                                  child: GestureDetector(
                                                    onTap: rel == 0
                                                        ? () => widget
                                                              .onOpenDetail
                                                              ?.call(art)
                                                        : null,
                                                    child: Container(
                                                      height:
                                                          metrics.cardHeightPx,
                                                      clipBehavior:
                                                          Clip.antiAlias,
                                                      decoration: BoxDecoration(
                                                        borderRadius:
                                                            BorderRadius.circular(
                                                              geom.cornerRadiusDp,
                                                            ),
                                                        boxShadow: [
                                                          BoxShadow(
                                                            color: Colors.black
                                                                .withValues(
                                                                  alpha: 0.28,
                                                                ),
                                                            blurRadius:
                                                                geom.elevationDp *
                                                                2,
                                                            offset:
                                                                const Offset(
                                                                  0,
                                                                  6,
                                                                ),
                                                          ),
                                                        ],
                                                      ),
                                                      child: Stack(
                                                        fit: StackFit.expand,
                                                        children: [
                                                          PtiloAsyncImage(
                                                            url: art
                                                                .cardThumbnailUrl,
                                                            client:
                                                                widget.client,
                                                            fit: BoxFit.cover,
                                                            headers:
                                                                art
                                                                    .mediaHeaders
                                                                    .isEmpty
                                                                ? null
                                                                : art.mediaHeaders,
                                                            fallbackTopColor:
                                                                art.topColor,
                                                            fallbackBottomColor:
                                                                art.bottomColor,
                                                          ),
                                                          const DecoratedBox(
                                                            decoration: BoxDecoration(
                                                              gradient: LinearGradient(
                                                                begin: Alignment
                                                                    .topCenter,
                                                                end: Alignment
                                                                    .bottomCenter,
                                                                stops: [
                                                                  0.5,
                                                                  1.0,
                                                                ],
                                                                colors: [
                                                                  Colors
                                                                      .transparent,
                                                                  Color(
                                                                    0xD90A0D09,
                                                                  ),
                                                                ],
                                                              ),
                                                            ),
                                                          ),
                                                          Positioned(
                                                            left: 16,
                                                            right: 16,
                                                            bottom: 16,
                                                            child: Column(
                                                              crossAxisAlignment:
                                                                  CrossAxisAlignment
                                                                      .start,
                                                              children: [
                                                                Text(
                                                                  art.title,
                                                                  maxLines: 2,
                                                                  overflow:
                                                                      TextOverflow
                                                                          .ellipsis,
                                                                  style:
                                                                      Theme.of(
                                                                        context,
                                                                      ).textTheme.titleLarge?.copyWith(
                                                                        color: Colors
                                                                            .white,
                                                                        fontWeight:
                                                                            FontWeight.w700,
                                                                      ),
                                                                ),
                                                                const SizedBox(
                                                                  height: 4,
                                                                ),
                                                                Text(
                                                                  '${art.artistName} · 下滑切换 / 深拉展开',
                                                                  style: const TextStyle(
                                                                    color: Colors
                                                                        .white70,
                                                                    fontSize:
                                                                        12,
                                                                  ),
                                                                ),
                                                              ],
                                                            ),
                                                          ),
                                                        ],
                                                      ),
                                                    ),
                                                  ),
                                                ),
                                              ),
                                            );
                                          },
                                        ),
                                    ],
                                  ),
                                ),
                              ),
                              if (_phase == ReviewPhase.dragging)
                                Positioned(
                                  top: 12,
                                  child: _DragThresholdIndicatorPill(
                                    progress: progress,
                                    target: previewTarget,
                                    hasNext: hasNext,
                                  ),
                                ),
                            ],
                          );
                        },
                      ),
                    ),
            ),
            Padding(
              padding: const EdgeInsets.only(bottom: 6),
              child: Material(
                color: scheme.surfaceContainerHigh,
                borderRadius: BorderRadius.circular(999),
                elevation: 0,
                shadowColor: Colors.transparent,
                child: Padding(
                  padding: const EdgeInsets.symmetric(
                    horizontal: 8,
                    vertical: 4,
                  ),
                  child: SingleChildScrollView(
                    scrollDirection: Axis.horizontal,
                    child: Row(
                      mainAxisSize: MainAxisSize.min,
                      children: [
                        IconButton(
                          key: const ValueKey('ptilo_quick_review_undo_btn'),
                          tooltip: t.ptilo.undo_last_card_switch,
                          constraints: const BoxConstraints.tightFor(
                            width: 36,
                            height: 36,
                          ),
                          padding: EdgeInsets.zero,
                          iconSize: 18,
                          onPressed: _canUndo ? _undoLast : null,
                          icon: const GlyphIcon(AppGlyphs.undo, size: 18),
                        ),
                        IconButton(
                          tooltip: isBookmarked
                              ? t.ptilo.remove_bookmark
                              : t.ptilo.bookmark,
                          constraints: const BoxConstraints.tightFor(
                            width: 36,
                            height: 36,
                          ),
                          padding: EdgeInsets.zero,
                          iconSize: 18,
                          onPressed: () =>
                              widget.onToggleBookmark?.call(currentArt),
                          icon: AnimatedGlyphIcon(
                            AppGlyphs.heart,
                            filled: isBookmarked,
                            size: 18,
                            color: isBookmarked ? scheme.error : null,
                          ),
                        ),
                        IconButton(
                          tooltip: isKept
                              ? t.ptilo.cancel_keep
                              : t.ptilo.local_keep_2,
                          constraints: const BoxConstraints.tightFor(
                            width: 36,
                            height: 36,
                          ),
                          padding: EdgeInsets.zero,
                          iconSize: 18,
                          onPressed: () =>
                              widget.onToggleKeep?.call(currentArt),
                          icon: AnimatedGlyphIcon(
                            AppGlyphs.bookmark,
                            filled: isKept,
                            size: 18,
                            color: isKept ? scheme.primary : null,
                          ),
                        ),
                        IconButton(
                          tooltip: t.ptilo.artist_workspace,
                          constraints: const BoxConstraints.tightFor(
                            width: 36,
                            height: 36,
                          ),
                          padding: EdgeInsets.zero,
                          iconSize: 18,
                          onPressed: () => widget.onOpenArtist?.call(
                            currentArt.artistId,
                            currentArt.artistName,
                          ),
                          icon: const GlyphIcon(AppGlyphs.account, size: 18),
                        ),
                        const SizedBox(width: 4),
                        FilledButton.tonal(
                          style: FilledButton.styleFrom(
                            visualDensity: VisualDensity.compact,
                            padding: const EdgeInsets.symmetric(
                              horizontal: 12,
                              vertical: 8,
                            ),
                          ),
                          onPressed: () =>
                              widget.onOpenDetail?.call(currentArt),
                          child: Text(t.ptilo.view_details),
                        ),
                        IconButton(
                          key: const ValueKey('ptilo_quick_review_next_btn'),
                          tooltip: t.ptilo.next,
                          constraints: const BoxConstraints.tightFor(
                            width: 36,
                            height: 36,
                          ),
                          padding: EdgeInsets.zero,
                          iconSize: 18,
                          onPressed: () => _advanceWithHistory(
                            safeIdx,
                            (safeIdx + 1) % widget.artworks.length,
                          ),
                          icon: const GlyphIcon(AppGlyphs.skipNext, size: 18),
                        ),
                      ],
                    ),
                  ),
                ),
              ),
            ),
          ],
        );
      },
    );
  }

  Widget _buildExpandedCardsSpace(
    BuildContext context, {
    required ColorScheme scheme,
    required int safeIdx,
    required double viewportHeight,
  }) {
    final remaining = widget.artworks.sublist(safeIdx);
    final expandedCardHeight = (viewportHeight * 0.34).clamp(156.0, 280.0);
    return Column(
      key: const ValueKey('ptilo_stack_expanded_space'),
      children: [
        Padding(
          padding: const EdgeInsets.fromLTRB(20, 4, 20, 10),
          child: Row(
            children: [
              Expanded(
                child: Column(
                  crossAxisAlignment: CrossAxisAlignment.start,
                  children: [
                    Text(
                      t.ptilo.multi_card_expand_view_remaining_length_left(
                        ph1: remaining.length,
                      ),
                      style: Theme.of(context).textTheme.labelLarge?.copyWith(
                        fontWeight: FontWeight.w700,
                        color: scheme.primary,
                      ),
                    ),
                    Text(
                      t.ptilo.click_any_card_to_focus_and_return_to_the_stack,
                      style: Theme.of(context).textTheme.labelSmall
                          ?.copyWith(color: scheme.onSurfaceVariant),
                    ),
                  ],
                ),
              ),
              FilledButton.tonal(
                key: const ValueKey('ptilo_stack_collapse_button'),
                onPressed: () {
                  setState(() => _phase = ReviewPhase.collapsed);
                  _springTo(0.0);
                },
                child: Text(t.ptilo.collapse_stack),
              ),
            ],
          ),
        ),
        Expanded(
          child: ListView.separated(
            padding: const EdgeInsets.fromLTRB(20, 4, 20, 16),
            itemCount: remaining.length,
            separatorBuilder: (_, _) => const SizedBox(height: 12),
            itemBuilder: (context, idx) {
              final art = remaining[idx];
              final isFocused = idx == 0;
              return InkWell(
                key: ValueKey('ptilo_stack_expanded_card_${art.id}'),
                borderRadius: BorderRadius.circular(24),
                onTap: () {
                  _advanceWithHistory(safeIdx, safeIdx + idx);
                  setState(() => _phase = ReviewPhase.collapsed);
                  _springTo(0.0);
                },
                child: Container(
                  height: expandedCardHeight,
                  clipBehavior: Clip.antiAlias,
                  decoration: BoxDecoration(
                    borderRadius: BorderRadius.circular(24),
                    border: Border.all(
                      color: isFocused
                          ? scheme.primary.withValues(alpha: 0.7)
                          : scheme.outlineVariant.withValues(alpha: 0.4),
                      width: isFocused ? 1.5 : 0.8,
                    ),
                  ),
                  child: Stack(
                    fit: StackFit.expand,
                    children: [
                      PtiloAsyncImage(
                        url: art.cardThumbnailUrl,
                        client: widget.client,
                        fit: BoxFit.cover,
                        headers: art.mediaHeaders.isEmpty
                            ? null
                            : art.mediaHeaders,
                        fallbackTopColor: art.topColor,
                        fallbackBottomColor: art.bottomColor,
                      ),
                      const DecoratedBox(
                        decoration: BoxDecoration(
                          gradient: LinearGradient(
                            begin: Alignment.topCenter,
                            end: Alignment.bottomCenter,
                            stops: [0.45, 1.0],
                            colors: [Colors.transparent, Color(0xD90A0D09)],
                          ),
                        ),
                      ),
                      Positioned(
                        left: 16,
                        right: 16,
                        bottom: 14,
                        child: Text(
                          '${art.title} · ${art.artistName}',
                          maxLines: 1,
                          overflow: TextOverflow.ellipsis,
                          style: const TextStyle(
                            color: Colors.white,
                            fontWeight: FontWeight.w700,
                          ),
                        ),
                      ),
                    ],
                  ),
                ),
              );
            },
          ),
        ),
      ],
    );
  }
}

class _DragThresholdIndicatorPill extends StatelessWidget {
  const _DragThresholdIndicatorPill({
    required this.progress,
    required this.target,
    required this.hasNext,
  });

  final double progress;
  final SettleTarget target;
  final bool hasNext;

  @override
  Widget build(BuildContext context) {
    final scheme = Theme.of(context).colorScheme;
    final pct = (progress * 100).round();
    final label = !hasNext
        ? t.ptilo.last_card_release_to_rebound
        : target == SettleTarget.expandStack
        ? t.ptilo.release_to_expand_multi_card_pct(ph1: pct)
        : target == SettleTarget.switchNext
        ? t.ptilo.release_to_switch_to_the_next_keep_pulling_to_expand
        : t.ptilo.pull_down_to_switch_card_pct(ph1: pct);
    final bg = !hasNext
        ? scheme.surfaceContainerHighest
        : target == SettleTarget.expandStack
        ? scheme.tertiaryContainer
        : target == SettleTarget.switchNext
        ? scheme.primaryContainer
        : scheme.surfaceContainerHighest;
    final fg = !hasNext
        ? scheme.onSurfaceVariant
        : target == SettleTarget.expandStack
        ? scheme.onTertiaryContainer
        : target == SettleTarget.switchNext
        ? scheme.onPrimaryContainer
        : scheme.onSurface;

    return Material(
      color: bg.withValues(alpha: 0.95),
      borderRadius: BorderRadius.circular(999),
      elevation: 0,
      shadowColor: Colors.transparent,
      child: Padding(
        padding: const EdgeInsets.symmetric(horizontal: 12, vertical: 6),
        child: Row(
          mainAxisSize: MainAxisSize.min,
          children: [
            SizedBox(
              width: 42,
              height: 5,
              child: ClipRRect(
                borderRadius: BorderRadius.circular(999),
                child: M3EProgressIndicator.linear(
                  value: progress.clamp(0.06, 1.0),
                ),
              ),
            ),
            const SizedBox(width: 8),
            Text(
              label,
              style: Theme.of(context).textTheme.labelSmall
                  ?.copyWith(color: fg, fontWeight: FontWeight.w700),
            ),
          ],
        ),
      ),
    );
  }
}
