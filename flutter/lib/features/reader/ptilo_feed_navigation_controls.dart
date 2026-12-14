import 'dart:async';

import 'package:flutter/material.dart';
import 'package:flutter/services.dart';
import 'package:venire_design_system/venire_design_system.dart';

import 'package:ptilo_flutter/features/discover/ptilo_horizontal_feed_pager.dart';
import 'package:ptilo_flutter/features/reader/ptilo_feed_progress_controller.dart';
import 'package:ptilo_flutter/features/settings/ptilo_settings_l10n.dart';
import 'package:ptilo_flutter/features/settings/ptilo_settings_store.dart';
import 'package:ptilo_flutter/shell/ptilo_top_bar.dart';
import 'package:ptilo_flutter/shell/ptilo_top_bar_config.dart';
import 'package:ptilo_flutter/workspace/ptilo_workspace_controller.dart';

/// 作品流进度恢复与跳页的统一协调器：
/// 将 [PtiloFeedProgressController]、[PtiloHorizontalFeedPagerController] 与 [ScrollController]
/// 绑定在一起，为回顾、动态浏览、推荐、榜单、搜索等页面提供零重复的顶栏动作、自动收起提示条与跳页弹窗。
class PtiloFeedNavigationCoordinator {
  PtiloFeedNavigationCoordinator({
    PtiloWorkspaceController? workspaceController,
    required String streamKey,
    List<String> fallbackStreamKeys = const [],
    PtiloSettingsStore? settingsStore,
    ScrollController? scrollController,
    List<PtiloArtworkItem> Function()? itemsProvider,
    Future<bool> Function()? onRequestMore,
    Future<bool> Function(PtiloFeedProgressCheckpoint checkpoint)?
    onCustomResume,
    Future<void> Function()? onCustomUndoToTop,
    ValueChanged<String>? onHighlightWorkId,
    double minSavePixels = 160.0,
    int minSaveIndex = 4,
  }) : _ownsScrollController = scrollController == null,
       scrollController = scrollController ?? ScrollController(),
       pagerController = PtiloHorizontalFeedPagerController() {
    progressController = PtiloFeedProgressController(
      workspaceController: workspaceController,
      streamKey: streamKey,
      fallbackStreamKeys: fallbackStreamKeys,
      settingsStore: settingsStore,
      scrollController: this.scrollController,
      itemsProvider: itemsProvider,
      onRequestMore: onRequestMore,
      onCustomResume: (cp) => _handleCustomResume(cp, onCustomResume),
      onCustomUndoToTop: () => _handleCustomUndoToTop(onCustomUndoToTop),
      onHighlightWorkId: onHighlightWorkId,
      minSavePixels: minSavePixels,
      minSaveIndex: minSaveIndex,
    );
    _customResumeDelegate = onCustomResume;
    _customUndoDelegate = onCustomUndoToTop;
    pagerController.onUserPageChanged = _onPagerUserPageChanged;
  }

  final bool _ownsScrollController;
  final ScrollController scrollController;
  final PtiloHorizontalFeedPagerController pagerController;
  late final PtiloFeedProgressController progressController;

  Future<bool> Function(PtiloFeedProgressCheckpoint checkpoint)?
  _customResumeDelegate;
  Future<void> Function()? _customUndoDelegate;
  bool _disposed = false;
  bool _wasTickerEnabled = false;

  void _onPagerUserPageChanged(int pageIndex, int approxStartIndex) {
    if (_disposed) return;
    final items = progressController.itemsProvider?.call();
    List<PtiloArtworkItem>? pageSlice;
    if (items != null &&
        items.isNotEmpty &&
        approxStartIndex >= 0 &&
        approxStartIndex < items.length) {
      pageSlice = items.sublist(approxStartIndex);
    }
    progressController.recordHorizontalPage(
      pageIndex,
      approxStartIndex: approxStartIndex,
      pageItems: pageSlice,
    );
  }

  Future<bool> _handleCustomResume(
    PtiloFeedProgressCheckpoint cp,
    Future<bool> Function(PtiloFeedProgressCheckpoint checkpoint)? external,
  ) async {
    final activeExternal = _customResumeDelegate ?? external;
    if (activeExternal != null) {
      final handled = await activeExternal(cp);
      if (handled) return true;
    }
    if (pagerController.hasAttachedPager) {
      final items = progressController.itemsProvider?.call() ?? const [];
      int? targetPage;
      if (cp.anchorWorkId.isNotEmpty && items.isNotEmpty) {
        final idx = items.indexWhere((a) => a.id == cp.anchorWorkId);
        if (idx >= 0) {
          targetPage = pagerController.pageForItemIndex(idx);
        }
      }
      targetPage ??= cp.pageIndex > 0
          ? cp.pageIndex
          : (cp.approxIndex > 0
                ? pagerController.pageForItemIndex(cp.approxIndex)
                : null);
      if (targetPage != null) {
        return pagerController.jumpToPage(targetPage);
      }
    }
    return false;
  }

  Future<void> _handleCustomUndoToTop(
    Future<void> Function()? external,
  ) async {
    final activeExternal = _customUndoDelegate ?? external;
    if (activeExternal != null) {
      await activeExternal();
    }
    if (pagerController.hasAttachedPager) {
      pagerController.jumpToPage(0);
    }
  }

  /// 同步流键、列表项读取与回调绑定。
  void sync({
    required String streamKey,
    List<String> fallbackStreamKeys = const [],
    List<PtiloArtworkItem> Function()? itemsProvider,
    Future<bool> Function()? onRequestMore,
    Future<bool> Function(PtiloFeedProgressCheckpoint checkpoint)?
    onCustomResume,
    Future<void> Function()? onCustomUndoToTop,
    ValueChanged<String>? onHighlightWorkId,
  }) {
    if (_disposed) return;
    _customResumeDelegate = onCustomResume;
    _customUndoDelegate = onCustomUndoToTop;
    progressController.updateBindings(
      scrollController: scrollController,
      itemsProvider: itemsProvider,
      onRequestMore: onRequestMore,
      onCustomResume: (cp) => _handleCustomResume(cp, onCustomResume),
      onCustomUndoToTop: () => _handleCustomUndoToTop(onCustomUndoToTop),
      onHighlightWorkId: onHighlightWorkId,
      fallbackStreamKeys: fallbackStreamKeys,
    );
    if (progressController.streamKey != streamKey) {
      unawaited(
        progressController.updateStreamKey(
          streamKey,
          nextFallbackStreamKeys: fallbackStreamKeys,
        ),
      );
    }
  }

  /// 视图重新切回可见时重新唤醒顶部提示（仅当处于顶部且未在本会话被手动关闭时）。
  void onBecameActive() {
    if (!_disposed) {
      progressController.activateView();
    }
  }

  /// 在 `didChangeDependencies` 中调用，监听 `TickerMode`（保活页切回前台）并唤醒顶部提示。
  void syncTickerActive(BuildContext context) {
    final enabled = TickerMode.valuesOf(context).enabled;
    if (enabled && !_wasTickerEnabled) {
      onBecameActive();
    }
    _wasTickerEnabled = enabled;
  }

  /// 用 [PtiloFeedPagerScope] 包裹作品流，使嵌套的横向分页器自动联动跳页与进度保存。
  Widget wrapWithPagerScope(Widget child) =>
      PtiloFeedPagerScope(controller: pagerController, child: child);

  /// 在页头下方挂载带自动收起动效的进度恢复提示胶囊。
  Widget buildTopPromptBanner({
    EdgeInsetsGeometry padding = const EdgeInsets.only(top: 8),
  }) => PtiloFeedResumeTopBanner(
    controller: progressController,
    padding: padding,
  );

  /// 构造可注入 `PtiloTopBarPageHost.pageActionSpecs` 的「恢复进度」与「跳页」标准动作。
  List<PtiloHeaderActionSpec> buildHeaderActions(
    BuildContext context, {
    bool enabled = true,
    int? itemCount,
    Future<void> Function()? onLoadMore,
    int? stackCurrentIndex,
    int? stackTotalCount,
    ValueChanged<int>? onJumpStackIndex,
    VoidCallback? onPreviousBatch,
    VoidCallback? onNextBatch,
    PtiloHeaderItemPlacement defaultResumePlacement =
        PtiloHeaderItemPlacement.visible,
    PtiloHeaderItemPlacement defaultJumpPlacement =
        PtiloHeaderItemPlacement.visible,
  }) {
    pagerController.onOpenJumpDialog = () => showPtiloFeedJumpDialog(
      context,
      scrollController: scrollController,
      pagerController: pagerController,
      progressController: progressController,
      itemCount:
          itemCount ?? progressController.itemsProvider?.call().length ?? 0,
      onLoadMore: onLoadMore,
      stackCurrentIndex: stackCurrentIndex,
      stackTotalCount: stackTotalCount,
      onJumpStackIndex: onJumpStackIndex,
      onPreviousBatch: onPreviousBatch,
      onNextBatch: onNextBatch,
    );

    return [
      buildPtiloFeedResumeActionSpec(
        context,
        controller: progressController,
        enabled: enabled,
        defaultPlacement: defaultResumePlacement,
      ),
      buildPtiloFeedJumpActionSpec(
        context,
        scrollController: scrollController,
        pagerController: pagerController,
        progressController: progressController,
        enabled: enabled,
        itemCount:
            itemCount ?? progressController.itemsProvider?.call().length ?? 0,
        onLoadMore: onLoadMore,
        stackCurrentIndex: stackCurrentIndex,
        stackTotalCount: stackTotalCount,
        onJumpStackIndex: onJumpStackIndex,
        onPreviousBatch: onPreviousBatch,
        onNextBatch: onNextBatch,
        defaultPlacement: defaultJumpPlacement,
      ),
    ];
  }

  void dispose() {
    if (_disposed) return;
    _disposed = true;
    pagerController.onUserPageChanged = null;
    pagerController.onOpenJumpDialog = null;
    progressController.dispose();
    pagerController.dispose();
    if (_ownsScrollController) {
      scrollController.dispose();
    }
  }
}

/// 构造顶部功能区「恢复进度」按钮/更多菜单规格。
PtiloHeaderActionSpec buildPtiloFeedResumeActionSpec(
  BuildContext context, {
  required PtiloFeedProgressController controller,
  bool enabled = true,
  PtiloHeaderItemPlacement defaultPlacement = PtiloHeaderItemPlacement.visible,
}) {
  return PtiloHeaderActionSpec(
    id: PtiloTopBarActionIds.resumeProgress,
    key: const ValueKey('ptilo_top_bar_resume_progress_btn'),
    label: controller.hasCheckpoint
        ? ptiloL10n(
            context,
            '恢复进度 · ${_checkpointBrief(controller.checkpoint!)}',
            'Resume · ${_checkpointBriefEn(controller.checkpoint!)}',
          )
        : ptiloL10n(context, '恢复进度', 'Resume Progress'),
    tooltip: controller.hasCheckpoint
        ? controller.promptTooltip
        : ptiloL10n(context, '暂无可恢复的浏览进度', 'No saved progress yet'),
    selected:
        controller.phase == PtiloResumeProgressPhase.promptExpanded ||
        controller.phase == PtiloResumeProgressPhase.locating,
    enabled: enabled,
    defaultPlacement: defaultPlacement,
    icon: ListenableBuilder(
      listenable: controller,
      builder: (ctx, _) => _ResumeHeaderGlyph(
        hasCheckpoint: controller.hasCheckpoint,
        highlighted:
            controller.phase == PtiloResumeProgressPhase.promptExpanded,
        locating: controller.phase == PtiloResumeProgressPhase.locating,
      ),
    ),
    onPressed: !enabled
        ? null
        : () {
            if (controller.phase == PtiloResumeProgressPhase.locating) {
              controller.cancelLocating();
              return;
            }
            if (controller.hasCheckpoint) {
              unawaited(controller.resume());
              return;
            }
            VenireToast.show(
              context,
              ptiloL10n(
                context,
                '暂无可恢复的浏览进度',
                'No saved browsing progress yet',
              ),
            );
          },
  );
}

/// 构造顶部功能区「跳页 / 快速定位」按钮/更多菜单规格。
PtiloHeaderActionSpec buildPtiloFeedJumpActionSpec(
  BuildContext context, {
  ScrollController? scrollController,
  PtiloHorizontalFeedPagerController? pagerController,
  PtiloFeedProgressController? progressController,
  bool enabled = true,
  int itemCount = 0,
  Future<void> Function()? onLoadMore,
  int? stackCurrentIndex,
  int? stackTotalCount,
  ValueChanged<int>? onJumpStackIndex,
  VoidCallback? onPreviousBatch,
  VoidCallback? onNextBatch,
  PtiloHeaderItemPlacement defaultPlacement = PtiloHeaderItemPlacement.visible,
}) {
  final hasPager = pagerController != null && pagerController.hasAttachedPager;
  final label = hasPager
      ? ptiloL10n(
          context,
          '跳页 (${pagerController.currentPage + 1}/${pagerController.pageCount})',
          'Jump Page (${pagerController.currentPage + 1}/${pagerController.pageCount})',
        )
      : ptiloL10n(context, '跳页', 'Jump');
  return PtiloHeaderActionSpec(
    id: PtiloTopBarActionIds.jumpPage,
    key: const ValueKey('ptilo_top_bar_jump_page_btn'),
    label: label,
    tooltip: ptiloL10n(context, '跳页 / 快速定位', 'Jump to Page / Position'),
    enabled: enabled,
    defaultPlacement: defaultPlacement,
    icon: VenireAutoGlyphIcon.fromIconData(
      hasPager
          ? Icons.pageview_rounded
          : Icons.format_list_numbered_rounded,
      size: 18,
    ),
    onPressed: !enabled
        ? null
        : () => showPtiloFeedJumpDialog(
            context,
            scrollController: scrollController,
            pagerController: pagerController,
            progressController: progressController,
            itemCount: itemCount,
            onLoadMore: onLoadMore,
            stackCurrentIndex: stackCurrentIndex,
            stackTotalCount: stackTotalCount,
            onJumpStackIndex: onJumpStackIndex,
            onPreviousBatch: onPreviousBatch,
            onNextBatch: onNextBatch,
          ),
  );
}

String _checkpointBrief(PtiloFeedProgressCheckpoint cp) {
  if (cp.pageIndex > 0) return '第 ${cp.pageIndex + 1} 页';
  if (cp.approxIndex >= 2) return '第 ${cp.approxIndex + 1} 项';
  if (cp.title.isNotEmpty) {
    return cp.title.length > 6 ? '${cp.title.substring(0, 6)}…' : cp.title;
  }
  return '上次位置';
}

String _checkpointBriefEn(PtiloFeedProgressCheckpoint cp) {
  if (cp.pageIndex > 0) return 'P.${cp.pageIndex + 1}';
  if (cp.approxIndex >= 2) return '#${cp.approxIndex + 1}';
  return 'Saved';
}

class _ResumeHeaderGlyph extends StatefulWidget {
  const _ResumeHeaderGlyph({
    required this.hasCheckpoint,
    required this.highlighted,
    required this.locating,
  });

  final bool hasCheckpoint;
  final bool highlighted;
  final bool locating;

  @override
  State<_ResumeHeaderGlyph> createState() => _ResumeHeaderGlyphState();
}

class _ResumeHeaderGlyphState extends State<_ResumeHeaderGlyph>
    with SingleTickerProviderStateMixin {
  late final AnimationController _pulse;

  @override
  void initState() {
    super.initState();
    _pulse = AnimationController(
      vsync: this,
      duration: const Duration(milliseconds: 900),
    );
  }

  @override
  void didChangeDependencies() {
    super.didChangeDependencies();
    _syncTicker();
  }

  @override
  void didUpdateWidget(covariant _ResumeHeaderGlyph oldWidget) {
    super.didUpdateWidget(oldWidget);
    if (oldWidget.highlighted != widget.highlighted ||
        oldWidget.locating != widget.locating) {
      _syncTicker();
    }
  }

  void _syncTicker() {
    final reduced = VenireMotionScope.of(context).isReducedOrOff;
    if (!reduced && (widget.highlighted || widget.locating)) {
      if (!_pulse.isAnimating) {
        _pulse.repeat(reverse: true);
      }
    } else {
      _pulse.stop();
      _pulse.value = 0.0;
    }
  }

  @override
  void dispose() {
    _pulse.dispose();
    super.dispose();
  }

  @override
  Widget build(BuildContext context) {
    if (widget.locating) {
      return const SizedBox(
        width: 17,
        height: 17,
        child: FittedBox(child: M3EProgressIndicator.circular()),
      );
    }
    final scheme = Theme.of(context).colorScheme;
    final reduced = VenireMotionScope.of(context).isReducedOrOff;
    return Stack(
      clipBehavior: Clip.none,
      children: [
        AnimatedBuilder(
          animation: _pulse,
          builder: (ctx, child) {
            final scale =
                (!reduced && widget.highlighted)
                    ? (1.0 + 0.08 * Curves.easeInOut.transform(_pulse.value))
                    : 1.0;
            return Transform.scale(scale: scale, child: child);
          },
          child: const GlyphIcon(AppGlyphs.history, size: 18),
        ),
        if (widget.hasCheckpoint)
          Positioned(
            right: -2,
            top: -2,
            child: AnimatedBuilder(
              animation: _pulse,
              builder: (ctx, _) {
                final alpha = widget.highlighted && !reduced
                    ? (0.55 + 0.45 * _pulse.value)
                    : 0.9;
                return Container(
                  width: widget.highlighted ? 7 : 5,
                  height: widget.highlighted ? 7 : 5,
                  decoration: BoxDecoration(
                    color: scheme.primary.withValues(alpha: alpha),
                    shape: BoxShape.circle,
                  ),
                );
              },
            ),
          ),
      ],
    );
  }
}

/// 顶部自动收起的阅读进度提示条：
/// - 首次/重进页面存在进度且位于顶部附近时，带超椭圆形变和临界阻尼动效展开；
/// - 到达超时时间或用户开始下滑浏览时自动平滑收起，不遮挡内容；
/// - 收起后依然可通过顶部功能区按钮或「更多」菜单主动恢复。
class PtiloFeedResumeTopBanner extends StatelessWidget {
  const PtiloFeedResumeTopBanner({
    super.key,
    required this.controller,
    this.padding = const EdgeInsets.only(top: 8),
  });

  final PtiloFeedProgressController controller;
  final EdgeInsetsGeometry padding;

  @override
  Widget build(BuildContext context) {
    final reduced = VenireMotionScope.of(context).isReducedOrOff;
    return ListenableBuilder(
      listenable: controller,
      builder: (context, _) {
        final phase = controller.phase;
        final visible = switch (phase) {
          PtiloResumeProgressPhase.promptExpanded => controller.hasCheckpoint,
          PtiloResumeProgressPhase.locating => true,
          PtiloResumeProgressPhase.undoable => true,
          PtiloResumeProgressPhase.promptCollapsed ||
          PtiloResumeProgressPhase.hidden => false,
        };
        return AnimatedSize(
          duration: reduced ? Duration.zero : VenireMotion.navMorphTransition,
          curve: VenireMotion.standardSpatialCurve,
          alignment: Alignment.topCenter,
          child: AnimatedSwitcher(
            duration: reduced ? Duration.zero : VenireMotion.fastEffects,
            switchInCurve: VenireMotion.standardSpatialCurve,
            switchOutCurve: VenireMotion.standardSpatialCurve,
            transitionBuilder: (child, anim) => FadeTransition(
              opacity: anim,
              child: SlideTransition(
                position: Tween<Offset>(
                  begin: const Offset(0, -0.18),
                  end: Offset.zero,
                ).animate(anim),
                child: child,
              ),
            ),
            child: !visible
                ? const SizedBox.shrink(key: ValueKey('resume_banner_hidden'))
                : Padding(
                    key: ValueKey('resume_banner_${phase.name}'),
                    padding: padding,
                    child: _buildCard(context, phase),
                  ),
          ),
        );
      },
    );
  }

  Widget _buildCard(BuildContext context, PtiloResumeProgressPhase phase) {
    final scheme = Theme.of(context).colorScheme;
    final tt = Theme.of(context).textTheme;
    final cp = controller.checkpoint;

    final Widget leading;
    final String title;
    final String? subtitle;
    final Widget primaryAction;
    final VoidCallback? onClose;

    switch (phase) {
      case PtiloResumeProgressPhase.locating:
        leading = const SizedBox(
          width: 24,
          height: 24,
          child: FittedBox(child: M3EProgressIndicator.circular()),
        );
        title = ptiloL10n(
          context,
          '正在定位第 ${controller.locatingPage}/${PtiloFeedProgressController.maxLocatePages} 页…',
          'Locating page ${controller.locatingPage}/${PtiloFeedProgressController.maxLocatePages}…',
        );
        subtitle = null;
        primaryAction = TextButton(
          key: const ValueKey('ptilo_resume_banner_stop_btn'),
          onPressed: controller.cancelLocating,
          child: Text(ptiloL10n(context, '停止', 'Stop')),
        );
        onClose = null;
      case PtiloResumeProgressPhase.undoable:
        leading = M3EShapeContainer(
          kind: M3EShapeKind.clover4Leaf,
          width: 28,
          height: 28,
          color: scheme.primaryContainer,
          child: GlyphIcon(
            AppGlyphs.history,
            size: 15,
            color: scheme.onPrimaryContainer,
          ),
        );
        title = ptiloL10n(context, '已恢复到上次位置', 'Resumed last position');
        subtitle = null;
        primaryAction = FilledButton.tonal(
          key: const ValueKey('ptilo_resume_banner_undo_btn'),
          onPressed: () => unawaited(controller.undoToTop()),
          style: FilledButton.styleFrom(
            visualDensity: VisualDensity.compact,
            shape: const StadiumBorder(),
          ),
          child: Text(ptiloL10n(context, '回顶部', 'Back to Top')),
        );
        onClose = controller.dismissForSession;
      case PtiloResumeProgressPhase.promptExpanded:
      case PtiloResumeProgressPhase.promptCollapsed:
      case PtiloResumeProgressPhase.hidden:
        leading = M3EShapeContainer(
          kind: M3EShapeKind.cookie9Sided,
          width: 28,
          height: 28,
          color: scheme.primaryContainer,
          child: GlyphIcon(
            AppGlyphs.history,
            size: 15,
            color: scheme.onPrimaryContainer,
          ),
        );
        title = controller.promptShortLabel;
        subtitle = cp == null
            ? null
            : ptiloL10n(
                context,
                '点击恢复上次浏览；提示自动收起后也可从顶栏或「更多」恢复',
                'Tap to resume; still available in top bar or More menu after hiding',
              );
        primaryAction = FilledButton.tonal(
          key: const ValueKey('ptilo_resume_banner_action_btn'),
          onPressed: () => unawaited(controller.resume()),
          style: FilledButton.styleFrom(
            visualDensity: VisualDensity.compact,
            shape: const StadiumBorder(),
          ),
          child: Text(ptiloL10n(context, '恢复', 'Resume')),
        );
        onClose = controller.dismissForSession;
    }

    return Material(
      key: ValueKey('ptilo_feed_resume_banner_${controller.streamKey}'),
      color: scheme.secondaryContainer.withValues(alpha: 0.88),
      shape: RoundedSuperellipseBorder(
        borderRadius: BorderRadius.circular(VenireShapes.extraLarge),
        side: BorderSide(
          color: scheme.primary.withValues(alpha: 0.22),
        ),
      ),
      elevation: 0,
      child: Padding(
        padding: const EdgeInsets.symmetric(horizontal: 12, vertical: 8),
        child: Row(
          children: [
            leading,
            const SizedBox(width: 10),
            Expanded(
              child: Column(
                crossAxisAlignment: CrossAxisAlignment.start,
                mainAxisSize: MainAxisSize.min,
                children: [
                  Text(
                    title,
                    maxLines: 1,
                    overflow: TextOverflow.ellipsis,
                    style: tt.labelLarge?.copyWith(
                      color: scheme.onSecondaryContainer,
                      fontWeight: FontWeight.w800,
                    ),
                  ),
                  if (subtitle != null)
                    Text(
                      subtitle,
                      maxLines: 1,
                      overflow: TextOverflow.ellipsis,
                      style: tt.labelSmall?.copyWith(
                        color: scheme.onSecondaryContainer.withValues(
                          alpha: 0.78,
                        ),
                      ),
                    ),
                ],
              ),
            ),
            const SizedBox(width: 8),
            primaryAction,
            if (onClose != null)
              IconButton(
                key: const ValueKey('ptilo_resume_banner_dismiss_btn'),
                tooltip: ptiloL10n(context, '收起提示', 'Dismiss'),
                visualDensity: VisualDensity.compact,
                onPressed: onClose,
                icon: GlyphIcon(
                  AppGlyphs.close,
                  size: 16,
                  color: scheme.onSecondaryContainer,
                ),
              ),
          ],
        ),
      ),
    );
  }
}

/// 自适应跳页 / 快速定位弹窗：
/// - 横向分页模式：按页码 `1..N` 跳转，附带首页/上页/中间页/下页/末页快捷按钮；
/// - 回顾卡片栈模式：按作品序号 `1..M` 跳转，并支持切批；
/// - 纵向瀑布流/信息流：按第 `N` 项或滚动百分比定位，并支持回顶部/到底部/加载更多/恢复进度。
Future<void> showPtiloFeedJumpDialog(
  BuildContext context, {
  ScrollController? scrollController,
  PtiloHorizontalFeedPagerController? pagerController,
  PtiloFeedProgressController? progressController,
  int itemCount = 0,
  Future<void> Function()? onLoadMore,
  int? stackCurrentIndex,
  int? stackTotalCount,
  ValueChanged<int>? onJumpStackIndex,
  VoidCallback? onPreviousBatch,
  VoidCallback? onNextBatch,
}) {
  return showVenireOverlay<void>(
    context: context,
    builder: (dialogContext) => _PtiloFeedJumpDialog(
      scrollController: scrollController,
      pagerController: pagerController,
      progressController: progressController,
      itemCount: itemCount,
      onLoadMore: onLoadMore,
      stackCurrentIndex: stackCurrentIndex,
      stackTotalCount: stackTotalCount,
      onJumpStackIndex: onJumpStackIndex,
      onPreviousBatch: onPreviousBatch,
      onNextBatch: onNextBatch,
    ),
  );
}

class _PtiloFeedJumpDialog extends StatefulWidget {
  const _PtiloFeedJumpDialog({
    this.scrollController,
    this.pagerController,
    this.progressController,
    required this.itemCount,
    this.onLoadMore,
    this.stackCurrentIndex,
    this.stackTotalCount,
    this.onJumpStackIndex,
    this.onPreviousBatch,
    this.onNextBatch,
  });

  final ScrollController? scrollController;
  final PtiloHorizontalFeedPagerController? pagerController;
  final PtiloFeedProgressController? progressController;
  final int itemCount;
  final Future<void> Function()? onLoadMore;
  final int? stackCurrentIndex;
  final int? stackTotalCount;
  final ValueChanged<int>? onJumpStackIndex;
  final VoidCallback? onPreviousBatch;
  final VoidCallback? onNextBatch;

  @override
  State<_PtiloFeedJumpDialog> createState() => _PtiloFeedJumpDialogState();
}

class _PtiloFeedJumpDialogState extends State<_PtiloFeedJumpDialog> {
  final TextEditingController _input = TextEditingController();
  String? _errorText;

  bool get _isHorizontalPager =>
      widget.pagerController != null &&
      widget.pagerController!.hasAttachedPager;

  bool get _isStackMode =>
      !_isHorizontalPager &&
      widget.onJumpStackIndex != null &&
      (widget.stackTotalCount ?? 0) > 0;

  @override
  void initState() {
    super.initState();
    if (_isHorizontalPager) {
      _input.text = '${widget.pagerController!.currentPage + 1}';
    } else if (_isStackMode) {
      _input.text = '${(widget.stackCurrentIndex ?? 0) + 1}';
    }
    _input.selection = TextSelection(
      baseOffset: 0,
      extentOffset: _input.text.length,
    );
  }

  @override
  void dispose() {
    _input.dispose();
    super.dispose();
  }

  Future<void> _jumpVerticalRatio(double ratio) async {
    final sc = widget.scrollController;
    if (sc == null || !sc.hasClients || !sc.position.hasContentDimensions) {
      return;
    }
    final clamped = ratio.clamp(0.0, 1.0);
    final target = (sc.position.maxScrollExtent * clamped).clamp(
      0.0,
      sc.position.maxScrollExtent,
    );
    Navigator.of(context).pop();
    await sc.animateTo(
      target,
      duration: VenireMotion.sidebarTransition,
      curve: VenireMotion.standardSpatialCurve,
    );
  }

  void _submitInput() {
    final raw = int.tryParse(_input.text.trim());
    if (_isHorizontalPager) {
      final total = widget.pagerController!.pageCount;
      if (raw == null || raw < 1 || raw > total) {
        setState(() {
          _errorText = ptiloL10n(
            context,
            '请输入 1 到 $total 之间的页码',
            'Enter a page number between 1 and $total',
          );
        });
        return;
      }
      Navigator.of(context).pop();
      final targetPage = raw - 1;
      widget.pagerController!.jumpToPage(targetPage);
      widget.progressController?.recordHorizontalPage(
        targetPage,
        approxStartIndex: widget.pagerController!.approxStartForPage(targetPage),
      );
      return;
    }

    if (_isStackMode) {
      final total = widget.stackTotalCount!;
      if (raw == null || raw < 1 || raw > total) {
        setState(() {
          _errorText = ptiloL10n(
            context,
            '请输入 1 到 $total 之间的序号',
            'Enter an index between 1 and $total',
          );
        });
        return;
      }
      Navigator.of(context).pop();
      widget.onJumpStackIndex!(raw - 1);
      return;
    }

    if (widget.itemCount > 0) {
      final total = widget.itemCount;
      if (raw == null || raw < 1 || raw > total) {
        setState(() {
          _errorText = ptiloL10n(
            context,
            '请输入 1 到 $total 之间的作品序号',
            'Enter an item number between 1 and $total',
          );
        });
        return;
      }
      final ratio = total <= 1 ? 0.0 : (raw - 1) / (total - 1);
      unawaited(_jumpVerticalRatio(ratio));
      return;
    }

    if (raw == null || raw < 0 || raw > 100) {
      setState(() {
        _errorText = ptiloL10n(
          context,
          '请输入 0 到 100 之间的百分比',
          'Enter a percentage between 0 and 100',
        );
      });
      return;
    }
    unawaited(_jumpVerticalRatio(raw / 100.0));
  }

  @override
  Widget build(BuildContext context) {
    final pager = widget.pagerController;
    final sc = widget.scrollController;
    final hasScroll =
        sc != null && sc.hasClients && sc.position.hasContentDimensions;
    final scrollRatio = hasScroll && sc.position.maxScrollExtent > 0
        ? (sc.position.pixels / sc.position.maxScrollExtent).clamp(0.0, 1.0)
        : 0.0;
    final approxItem = widget.itemCount > 0
        ? (scrollRatio * (widget.itemCount - 1)).round().clamp(
            0,
            widget.itemCount - 1,
          )
        : 0;

    final String title;
    final String subtitle;
    final String fieldLabel;
    final String fieldHint;

    if (_isHorizontalPager) {
      final cur = pager!.currentPage + 1;
      final total = pager.pageCount;
      title = ptiloL10n(context, '跳页', 'Jump to Page');
      subtitle = pager.itemCount > 0
          ? ptiloL10n(
              context,
              '当前第 $cur / $total 页 · 共 ${pager.itemCount} 项',
              'Page $cur / $total · ${pager.itemCount} items',
            )
          : ptiloL10n(context, '当前第 $cur / $total 页', 'Page $cur / $total');
      fieldLabel = ptiloL10n(context, '目标页码 (1 - $total)', 'Page (1 - $total)');
      fieldHint = '1 - $total';
    } else if (_isStackMode) {
      final cur = (widget.stackCurrentIndex ?? 0) + 1;
      final total = widget.stackTotalCount!;
      title = ptiloL10n(context, '跳到指定作品', 'Jump to Item');
      subtitle = ptiloL10n(
        context,
        '卡片栈当前第 $cur / $total 项',
        'Card $cur / $total',
      );
      fieldLabel = ptiloL10n(context, '目标序号 (1 - $total)', 'Item (1 - $total)');
      fieldHint = '1 - $total';
    } else if (widget.itemCount > 0) {
      final pct = (scrollRatio * 100).round();
      title = ptiloL10n(context, '跳页 / 快速定位', 'Jump Position');
      subtitle = ptiloL10n(
        context,
        '当前约第 ${approxItem + 1} / ${widget.itemCount} 项（$pct%）',
        'Around #${approxItem + 1} / ${widget.itemCount} ($pct%)',
      );
      fieldLabel = ptiloL10n(
        context,
        '跳到第几项 (1 - ${widget.itemCount})',
        'Item index (1 - ${widget.itemCount})',
      );
      fieldHint = '1 - ${widget.itemCount}';
    } else {
      final pct = (scrollRatio * 100).round();
      title = ptiloL10n(context, '快速定位', 'Jump Position');
      subtitle = ptiloL10n(context, '当前位置 $pct%', 'Current $pct%');
      fieldLabel = ptiloL10n(context, '目标位置百分比 (0 - 100)', 'Percent (0 - 100)');
      fieldHint = '0 - 100';
    }

    final progress = widget.progressController;

    return VenireDialogShell(
      icon: _isHorizontalPager
          ? Icons.pageview_rounded
          : Icons.format_list_numbered_rounded,
      title: title,
      subtitle: subtitle,
      actions: [
        TextButton(
          onPressed: () => Navigator.of(context).pop(),
          child: Text(ptiloL10n(context, '取消', 'Cancel')),
        ),
        FilledButton(
          key: const ValueKey('ptilo_jump_dialog_confirm_btn'),
          onPressed:
              (!_isHorizontalPager && !_isStackMode && !hasScroll)
                  ? null
                  : _submitInput,
          child: Text(ptiloL10n(context, '跳转', 'Jump')),
        ),
      ],
      child: Column(
        crossAxisAlignment: CrossAxisAlignment.stretch,
        mainAxisSize: MainAxisSize.min,
        children: [
          TextField(
            key: const ValueKey('ptilo_jump_dialog_input'),
            controller: _input,
            autofocus: true,
            keyboardType: TextInputType.number,
            inputFormatters: [FilteringTextInputFormatter.digitsOnly],
            textInputAction: TextInputAction.go,
            onSubmitted: (_) => _submitInput(),
            onChanged: (_) {
              if (_errorText != null) setState(() => _errorText = null);
            },
            decoration: InputDecoration(
              labelText: fieldLabel,
              hintText: fieldHint,
              errorText: _errorText,
              border: const OutlineInputBorder(),
            ),
          ),
          const SizedBox(height: 12),
          if (_isHorizontalPager)
            Wrap(
              spacing: 8,
              runSpacing: 8,
              children: [
                ActionChip(
                  label: Text(ptiloL10n(context, '第 1 页', 'First')),
                  onPressed: () {
                    Navigator.of(context).pop();
                    pager!.jumpToPage(0);
                  },
                ),
                if (pager!.currentPage > 0)
                  ActionChip(
                    label: Text(ptiloL10n(context, '上一页', 'Prev')),
                    onPressed: () {
                      final target = pager.currentPage - 1;
                      Navigator.of(context).pop();
                      pager.jumpToPage(target);
                      progress?.recordHorizontalPage(
                        target,
                        approxStartIndex: pager.approxStartForPage(target),
                      );
                    },
                  ),
                if (pager.pageCount >= 3)
                  ActionChip(
                    label: Text(
                      ptiloL10n(
                        context,
                        '第 ${(pager.pageCount + 1) ~/ 2} 页',
                        'Page ${(pager.pageCount + 1) ~/ 2}',
                      ),
                    ),
                    onPressed: () {
                      final target = ((pager.pageCount + 1) ~/ 2) - 1;
                      Navigator.of(context).pop();
                      pager.jumpToPage(target);
                      progress?.recordHorizontalPage(
                        target,
                        approxStartIndex: pager.approxStartForPage(target),
                      );
                    },
                  ),
                if (pager.currentPage < pager.pageCount - 1)
                  ActionChip(
                    label: Text(ptiloL10n(context, '下一页', 'Next')),
                    onPressed: () {
                      final target = pager.currentPage + 1;
                      Navigator.of(context).pop();
                      pager.jumpToPage(target);
                      progress?.recordHorizontalPage(
                        target,
                        approxStartIndex: pager.approxStartForPage(target),
                      );
                    },
                  ),
                ActionChip(
                  label: Text(
                    ptiloL10n(
                      context,
                      '末页 (${pager.pageCount})',
                      'Last (${pager.pageCount})',
                    ),
                  ),
                  onPressed: () {
                    final target = pager.pageCount - 1;
                    Navigator.of(context).pop();
                    pager.jumpToPage(target);
                    progress?.recordHorizontalPage(
                      target,
                      approxStartIndex: pager.approxStartForPage(target),
                    );
                  },
                ),
              ],
            )
          else if (_isStackMode)
            Wrap(
              spacing: 8,
              runSpacing: 8,
              children: [
                ActionChip(
                  label: Text(ptiloL10n(context, '第 1 项', 'First')),
                  onPressed: () {
                    Navigator.of(context).pop();
                    widget.onJumpStackIndex!(0);
                  },
                ),
                ActionChip(
                  label: const Text('50%'),
                  onPressed: () {
                    final target = (widget.stackTotalCount! / 2).floor().clamp(
                      0,
                      widget.stackTotalCount! - 1,
                    );
                    Navigator.of(context).pop();
                    widget.onJumpStackIndex!(target);
                  },
                ),
                ActionChip(
                  label: Text(
                    ptiloL10n(
                      context,
                      '末项 (${widget.stackTotalCount})',
                      'Last (${widget.stackTotalCount})',
                    ),
                  ),
                  onPressed: () {
                    Navigator.of(context).pop();
                    widget.onJumpStackIndex!(widget.stackTotalCount! - 1);
                  },
                ),
                if (widget.onPreviousBatch != null)
                  ActionChip(
                    label: Text(ptiloL10n(context, '上一批', 'Prev Batch')),
                    onPressed: () {
                      Navigator.of(context).pop();
                      widget.onPreviousBatch!();
                    },
                  ),
                if (widget.onNextBatch != null)
                  ActionChip(
                    label: Text(ptiloL10n(context, '下一批', 'Next Batch')),
                    onPressed: () {
                      Navigator.of(context).pop();
                      widget.onNextBatch!();
                    },
                  ),
              ],
            )
          else
            Wrap(
              spacing: 8,
              runSpacing: 8,
              children: [
                ActionChip(
                  label: Text(ptiloL10n(context, '回到顶部', 'Top')),
                  onPressed: hasScroll
                      ? () => unawaited(_jumpVerticalRatio(0.0))
                      : null,
                ),
                for (final pct in const [25, 50, 75])
                  ActionChip(
                    label: Text('$pct%'),
                    onPressed: hasScroll
                        ? () => unawaited(_jumpVerticalRatio(pct / 100.0))
                        : null,
                  ),
                ActionChip(
                  label: Text(ptiloL10n(context, '到底部', 'Bottom')),
                  onPressed: hasScroll
                      ? () => unawaited(_jumpVerticalRatio(1.0))
                      : null,
                ),
                if (widget.onLoadMore != null)
                  ActionChip(
                    label: Text(ptiloL10n(context, '加载更多', 'Load More')),
                    onPressed: () {
                      Navigator.of(context).pop();
                      unawaited(widget.onLoadMore!());
                    },
                  ),
              ],
            ),
          if (progress != null && progress.hasCheckpoint) ...[
            const SizedBox(height: 12),
            FilledButton.tonalIcon(
              key: const ValueKey('ptilo_jump_dialog_resume_btn'),
              onPressed: () {
                Navigator.of(context).pop();
                unawaited(progress.resume());
              },
              icon: const GlyphIcon(AppGlyphs.history, size: 17),
              label: Text(
                ptiloL10n(
                  context,
                  '恢复到上次进度（${_checkpointBrief(progress.checkpoint!)}）',
                  'Resume saved (${_checkpointBriefEn(progress.checkpoint!)})',
                ),
              ),
            ),
          ],
        ],
      ),
    );
  }
}
