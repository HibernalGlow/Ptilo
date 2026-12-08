import 'package:flutter/material.dart';

import 'package:ptilo_flutter/i18n/strings.g.dart';

import 'package:ptilo_bridge/ptilo_bridge.dart';
import 'package:venire_bento_detail/venire_bento_detail.dart';
import 'package:venire_design_system/venire_design_system.dart';
import 'package:venire_quick_review/venire_quick_review.dart';
import 'package:venire_shell_ui/venire_shell_ui.dart';

import 'package:ptilo_flutter/features/discover/ptilo_feed_cards.dart';
import 'package:ptilo_flutter/features/discover/ptilo_masonry_grid.dart';
import 'package:ptilo_flutter/features/quick_review/ptilo_quick_review_stage.dart';
import 'package:ptilo_flutter/features/reader/ptilo_reader_collection.dart';
import 'package:ptilo_flutter/features/settings/ptilo_settings_store.dart';
import 'package:ptilo_flutter/core/ptilo_workspace_models.dart';

/// 1:1 对齐 Ptilo `QuickReviewPage.kt`：
/// - 顶栏采用 Expressive 品牌徽章 + 进度胶囊 + 回顾设置 + 气泡/原地切换，下滚自动收起、上滚随时自动显现；
/// - 同时支持瀑布流/信息流统一视图（`quick_review_feed`）与卡片栈模式（`PtiloSpringStackReviewStage`）；
/// - 底部悬浮胶囊复刻 `QuickReviewBottomBar`（上一批、下一批、本批全部标为已读、结束批次、收起/关闭）。
class PtiloQuickReviewPage extends StatefulWidget {
  const PtiloQuickReviewPage({
    super.key,
    required this.artworks,
    required this.controller,
    required this.currentIndex,
    required this.onAdvanceIndex,
    this.client,
    this.bookmarkCue,
    this.favoriteTags = const {},
    this.blockedTags = const {},
    this.bookmarkedIds = const {},
    this.keptIds = const {},
    this.hasAccount = true,
    this.isBubble = false,
    this.sourceLabel,
    this.onOpenDetail,
    this.onToggleBookmark,
    this.onToggleKeep,
    this.onOpenArtist,
    this.onMinimize,
    this.onClose,
    this.onTogglePresentation,
    this.topBarTrailingSlot,
    this.onHandoffWorks,
    this.bottomBarTrailingSlot,
    this.onStartBatch,
    this.onAdvanceBatch,
    this.onSavePreferences,
    this.onPreviousBatch,
    this.onCompleteBatch,
    this.onRestoreBatch,
    this.onRetryRestore,
    this.settingsStore,
    this.enableDragFollow,
    this.ready = true,
    this.active = true,
  });

  final List<PtiloArtworkItem> artworks;
  final QuickReviewController controller;
  final int currentIndex;
  final ValueChanged<int> onAdvanceIndex;
  final PtiloCoreClient? client;
  final BookmarkArtistCueStore? bookmarkCue;
  final Set<String> favoriteTags;
  final Set<String> blockedTags;
  final Set<String> bookmarkedIds;
  final Set<int> keptIds;
  final bool hasAccount;
  final bool isBubble;
  final String? sourceLabel;
  final ValueChanged<PtiloArtworkItem>? onOpenDetail;
  final ValueChanged<PtiloArtworkItem>? onToggleBookmark;
  final ValueChanged<PtiloArtworkItem>? onToggleKeep;
  final void Function(String artistId, String artistName)? onOpenArtist;
  final VoidCallback? onMinimize;
  final VoidCallback? onClose;
  final VoidCallback? onTogglePresentation;
  final Widget? topBarTrailingSlot;
  final ValueChanged<PtiloReaderWorks>? onHandoffWorks;
  final Widget? bottomBarTrailingSlot;

  /// 由宿主接到 Rust `quick_review.start`；为空时回退本地 `startBatch`。
  final Future<void> Function({bool refresh})? onStartBatch;

  /// 由宿主接到 Rust `quick_review.advance`；为空时回退本地 `nextBatch`。
  final Future<void> Function()? onAdvanceBatch;

  final Future<void> Function(QuickReviewPreferences)? onSavePreferences;
  final Future<void> Function()? onPreviousBatch;
  final Future<void> Function({required bool autoAdvance})? onCompleteBatch;
  final Future<void> Function()? onRestoreBatch;
  final Future<void> Function()? onRetryRestore;
  final PtiloSettingsStore? settingsStore;

  /// 卡片按压拖动跟随动效；为空时读 `cards.cardDragFollow`。
  final bool? enableDragFollow;
  final bool ready;
  final bool active;

  @override
  State<PtiloQuickReviewPage> createState() => _PtiloQuickReviewPageState();
}

class _PtiloQuickReviewPageState extends State<PtiloQuickReviewPage> {
  bool _headerVisible = true;
  String _feedLayoutMode = 'masonry';
  (int, String?, int)? _stackFocus;

  @override
  void initState() {
    super.initState();
    if (widget.onStartBatch != null) {
      _restoreBatchWhenVisible();
      return;
    }
    if (widget.controller.currentBatch == null && widget.artworks.isNotEmpty) {
      WidgetsBinding.instance.addPostFrameCallback((_) {
        if (!mounted ||
            widget.controller.currentBatch != null ||
            widget.artworks.isEmpty) {
          return;
        }
        widget.controller.startBatch(
          widget.artworks.map((a) => a.id).toList(growable: false),
        );
      });
    }
  }

  @override
  void didUpdateWidget(covariant PtiloQuickReviewPage oldWidget) {
    super.didUpdateWidget(oldWidget);
    if ((!oldWidget.ready && widget.ready) ||
        (!oldWidget.active && widget.active)) {
      _restoreBatchWhenVisible();
    }
  }

  void _restoreBatchWhenVisible() {
    if (!widget.ready || !widget.active || widget.onRestoreBatch == null) {
      return;
    }
    WidgetsBinding.instance.addPostFrameCallback((_) {
      if (mounted && widget.ready && widget.active) {
        widget.onRestoreBatch?.call();
      }
    });
  }

  bool get _cardDragFollow =>
      widget.enableDragFollow ??
      widget.settingsStore?.boolValue('cards.cardDragFollow', true) ??
      true;

  bool get _autoAdvance =>
      widget.settingsStore?.boolValue(
        ptiloCompleteBatchAdvancesKey,
        widget.controller.autoAdvance,
      ) ??
      widget.controller.autoAdvance;

  Future<bool> _setAutoAdvance(bool enabled) async {
    final store = widget.settingsStore;
    if (store == null) {
      widget.controller.setAutoAdvance(enabled);
      return true;
    }
    final saved = await store.setValues({
      ptiloCompleteBatchAdvancesKey: enabled,
    }, optimistic: false);
    if (!saved && mounted) _showActionError(store.lastError);
    return saved;
  }

  void _showActionError(String? message) {
    if (message == null) return;
    ScaffoldMessenger.maybeOf(context)
        ?.showSnackBar(SnackBar(content: Text(message)));
  }

  Future<void> _runAction(Future<void> Function() action) async {
    await action();
    if (mounted && widget.active) _showActionError(widget.controller.error);
  }

  void _previousBatch() {
    final previous = widget.onPreviousBatch;
    if (previous != null) {
      _runAction(previous);
    } else {
      widget.controller.previousBatch();
    }
  }

  List<String> get _candidateIds =>
      widget.artworks.map((a) => a.id).toList(growable: false);

  Future<void> _confirmEndBatch() async {
    final confirmed = await showVenireOverlay<bool>(
      context: context,
      builder: (dialogContext) => AlertDialog(
        title: Text(t.ptilo.end_the_current_batch),
        content: Text(
          t
              .ptilo
              .this_exits_the_current_batch_view_read_records_and_history_batches_are_kept,
        ),
        actions: [
          TextButton(
            onPressed: () => Navigator.of(dialogContext).pop(false),
            child: Text(t.ptilo.cancel),
          ),
          TextButton(
            onPressed: () => Navigator.of(dialogContext).pop(true),
            child: Text(t.ptilo.end_batch),
          ),
        ],
      ),
    );
    if (confirmed == true && mounted && !widget.controller.busy) {
      widget.controller.endBatch();
    }
  }

  void _openOptions() {
    showQuickReviewOptionsPanel(
      context: context,
      preferences: widget.controller.preferences,
      hasAccount: widget.hasAccount,
      hasBatch: widget.controller.currentBatch != null,
      busy: widget.controller.busy,
      feedLayoutMode: _feedLayoutMode,
      onFeedLayoutChange: (mode) => setState(() => _feedLayoutMode = mode),
      useStackMode: widget.controller.useStackMode,
      onUseStackModeChange: widget.controller.setUseStackMode,
      autoAdvance: _autoAdvance,
      onAutoAdvanceChange: _setAutoAdvance,
      fixedSourceLabel: widget.sourceLabel,
      onSave: (prefs) {
        final save = widget.onSavePreferences;
        if (save != null) {
          _runAction(() => save(prefs));
        } else {
          widget.controller.savePreferences(prefs);
          if (widget.artworks.isNotEmpty)
            widget.controller.startBatch(_candidateIds);
        }
      },
      onReset: widget.controller.resetRead,
    );
  }

  @override
  Widget build(BuildContext context) {
    return ListenableBuilder(
      listenable: widget.controller,
      builder: (context, _) {
        final ctrl = widget.controller;
        final scheme = Theme.of(context).colorScheme;
        final width = VenireViewportScope.widthOf(context);
        final isPhone = width < 600;
        final horizontalPad = isPhone ? 12.0 : (width < 1024 ? 18.0 : 24.0);
        final batch = widget.ready ? ctrl.currentBatch : null;
        final activeBatch = (batch != null && batch.totalItemCount > 0)
            ? batch
            : null;
        final byId = {for (final a in widget.artworks) a.id: a};
        final batchWorks = activeBatch == null
            ? const <PtiloArtworkItem>[]
            : [
                for (final id in activeBatch.workIds)
                  if (byId[id] != null) byId[id]!,
              ];
        final useStackMode = ctrl.useStackMode && batchWorks.isNotEmpty;
        final batchKey = ValueKey((ctrl.accountId, activeBatch?.id));
        final focusedId = activeBatch?.workIds.elementAtOrNull(
          activeBatch.currentIndex,
        );
        final focusIndex = switch (_stackFocus) {
          (final account, final batchId, final index)
              when account == ctrl.accountId && batchId == activeBatch?.id =>
            index,
          _ => batchWorks.indexWhere((art) => art.id == focusedId),
        };
        final enabled = widget.ready && !ctrl.busy;
        final showBottomBar =
            activeBatch != null ||
            widget.onMinimize != null ||
            widget.onClose != null ||
            widget.bottomBarTrailingSlot != null;
        final dockSafeBottom = (isPhone && !widget.isBubble) ? 84.0 : 14.0;
        final bottomBarWidget = QuickReviewBottomBar(
          hasActiveBatch: activeBatch != null,
          enabled: enabled,
          canGoPreviousBatch: ctrl.canGoPreviousBatch,
          canGoNextSavedBatch: ctrl.canGoNextSavedBatch,
          onPreviousBatch: _previousBatch,
          onNextBatch: () {
            final advance = widget.onAdvanceBatch;
            if (advance != null) {
              _runAction(advance);
            } else {
              ctrl.nextBatch(_candidateIds);
            }
          },
          onCompleteBatch: () {
            final complete = widget.onCompleteBatch;
            if (complete != null) {
              _runAction(() async {
                await widget.settingsStore?.flushSettingsWrites();
                if (mounted && widget.active) {
                  await complete(autoAdvance: _autoAdvance);
                }
              });
            } else {
              ctrl.completeBatch(_candidateIds);
            }
          },
          onEndBatch: _confirmEndBatch,
          onMinimize: widget.onMinimize,
          onClose: widget.onClose,
          // 手机端气泡入口已放在顶栏时，底栏抑制重复气泡，避免同屏上下出现两颗相同芯片。
          trailingBubbleSlot:
              shouldShowQuickReviewBottomBarBubble(
                hasWorkspaces: widget.bottomBarTrailingSlot != null,
                isPhone: isPhone,
                mobileBubbleInTopBar: widget.topBarTrailingSlot != null,
              )
              ? widget.bottomBarTrailingSlot
              : null,
        );

        return Stack(
          children: [
            Padding(
              padding: EdgeInsets.symmetric(horizontal: horizontalPad),
              child: Column(
                children: [
                  AnimatedSize(
                    duration: VenireMotion.fastEffects,
                    curve: VenireMotion.standardSpatialCurve,
                    child: (_headerVisible || useStackMode)
                        ? _QuickReviewExpressiveHeader(
                            controller: ctrl,
                            activeBatch: activeBatch,
                            hasAccount: widget.hasAccount,
                            isPhone: isPhone,
                            enabled: enabled,
                            isBubble: widget.isBubble,
                            sourceLabel: widget.sourceLabel,
                            onOpenSettings: _openOptions,
                            onTogglePresentation: widget.onTogglePresentation,
                            topBarTrailingSlot: widget.topBarTrailingSlot,
                            onHandoff:
                                widget.onHandoffWorks == null ||
                                    !batchWorks.any(
                                      (w) =>
                                          w.mediaType != PtiloMediaLens.novel,
                                    )
                                ? null
                                : () => widget.onHandoffWorks!(
                                    PtiloReaderWorks(
                                      title: t.ptilo.reader_handoff_review,
                                      items: batchWorks,
                                    ),
                                  ),
                          )
                        : const SizedBox.shrink(),
                  ),
                  Expanded(
                    child: activeBatch == null
                        ? !widget.ready &&
                                  ctrl.error != null &&
                                  widget.onRetryRestore != null
                              ? Center(
                                  child: FilledButton(
                                    onPressed: () =>
                                        _runAction(widget.onRetryRestore!),
                                    child: Text(t.ptilo.retry),
                                  ),
                                )
                              : _QuickReviewStartCard(
                                  controller: ctrl,
                                  hasAccount: widget.hasAccount,
                                  sourceLabel: widget.sourceLabel,
                                  compact: isPhone,
                                  enabled: enabled,
                                  onStart: () {
                                    final rustStart = widget.onStartBatch;
                                    if (rustStart != null) {
                                      _runAction(
                                        () => rustStart(refresh: true),
                                      );
                                    } else {
                                      ctrl.startBatch(_candidateIds);
                                    }
                                  },
                                  onPreviousBatch: _previousBatch,
                                  onSettings: _openOptions,
                                )
                        : useStackMode
                        ? KeyedSubtree(
                            key: const ValueKey('quick_review_feed'),
                            child: PtiloSpringStackReviewStage(
                              key: batchKey,
                              artworks: batchWorks,
                              currentIndex: widget.onStartBatch == null
                                  ? widget.currentIndex
                                  : (focusIndex < 0 ? 0 : focusIndex),
                              onAdvanceIndex: (index) {
                                if (widget.onStartBatch == null) {
                                  widget.onAdvanceIndex(index);
                                  return;
                                }
                                setState(() {
                                  _stackFocus = (
                                    ctrl.accountId,
                                    activeBatch.id,
                                    index,
                                  );
                                });
                              },
                              client: widget.client,
                              bookmarkedIds: widget.bookmarkedIds,
                              keptIds: widget.keptIds,
                              onOpenDetail: (art) {
                                if (!widget.ready || ctrl.busy) return;
                                ctrl.markWorkStatus(
                                  art.id,
                                  QuickReviewReadState.read,
                                );
                                if (ctrl.preferences.openDetailOnImageTap) {
                                  widget.onOpenDetail?.call(art);
                                }
                              },
                              onToggleBookmark: widget.onToggleBookmark,
                              onToggleKeep: widget.onToggleKeep,
                              onOpenArtist: widget.onOpenArtist,
                            ),
                          )
                        : NotificationListener<ScrollUpdateNotification>(
                            key: batchKey,
                            onNotification: (notification) {
                              final delta = notification.scrollDelta ?? 0.0;
                              if (delta > 6 && _headerVisible) {
                                setState(() => _headerVisible = false);
                              } else if (delta < -6 && !_headerVisible) {
                                setState(() => _headerVisible = true);
                              }
                              // 滚动时无锁保存当前批次视口偏移，旁路 busy 与撤销栈且按 batchId 防串台。
                              ctrl.saveViewportForBatch(
                                targetBatchId: activeBatch.id,
                                scrollIndex: 0,
                                scrollOffset: notification.metrics.pixels
                                    .round(),
                              );
                              return false;
                            },
                            child: CustomScrollView(
                              key: const ValueKey('quick_review_feed'),
                              slivers: [
                                SliverPadding(
                                  padding: EdgeInsets.only(
                                    bottom: showBottomBar ? 96 : 24,
                                  ),
                                  sliver: PtiloSliverMasonryGrid<PtiloArtworkItem>(
                                    items: batchWorks,
                                    columnCount: isPhone
                                        ? 2
                                        : (width < 1024 ? 3 : 4),
                                    mainAxisSpacing: isPhone ? 8 : 12,
                                    crossAxisSpacing: isPhone ? 8 : 12,
                                    itemBuilder: (context, art, index) {
                                      final readState =
                                          ctrl.statuses[art.id] ??
                                          QuickReviewReadState.unread;
                                      return Stack(
                                        children: [
                                          PtiloOverlayArtworkCard(
                                            artwork: art,
                                            client: widget.client,
                                            sourcePrefix: 'quick_review',
                                            bookmarkCue:
                                                widget.bookmarkCue ??
                                                BookmarkArtistCueStore(),
                                            favoriteTags: widget.favoriteTags,
                                            blockedTags: widget.blockedTags,
                                            bookmarked: widget.bookmarkedIds
                                                .contains(art.id),
                                            isKept: widget.keptIds.contains(
                                              art.numericId,
                                            ),
                                            enableDragFollow: _cardDragFollow,
                                            aspectRatio:
                                                computePtiloAspectRatio(
                                                  width: art.width,
                                                  height: art.height,
                                                  mode: PtiloCardAspectMode
                                                      .masonry,
                                                ),
                                            onOpenDetail: () {
                                              if (!widget.ready || ctrl.busy)
                                                return;
                                              ctrl.markWorkStatus(
                                                art.id,
                                                QuickReviewReadState.read,
                                              );
                                              if (ctrl
                                                  .preferences
                                                  .openDetailOnImageTap) {
                                                widget.onOpenDetail?.call(art);
                                              }
                                            },
                                            onToggleBookmark: () => widget
                                                .onToggleBookmark
                                                ?.call(art),
                                            onOpenArtist: () =>
                                                widget.onOpenArtist?.call(
                                                  art.artistId,
                                                  art.artistName,
                                                ),
                                          ),
                                          if (readState !=
                                              QuickReviewReadState.unread)
                                            Positioned(
                                              top: 8,
                                              left: 8,
                                              child: Container(
                                                padding:
                                                    const EdgeInsets.symmetric(
                                                      horizontal: 6,
                                                      vertical: 2,
                                                    ),
                                                decoration: BoxDecoration(
                                                  color: scheme
                                                      .secondaryContainer
                                                      .withValues(alpha: 0.92),
                                                  borderRadius:
                                                      BorderRadius.circular(
                                                        999,
                                                      ),
                                                ),
                                                child: Text(
                                                  readState.label,
                                                  style: Theme.of(context)
                                                      .textTheme
                                                      .labelSmall
                                                      ?.copyWith(
                                                        color: scheme
                                                            .onSecondaryContainer,
                                                        fontWeight:
                                                            FontWeight.w700,
                                                      ),
                                                ),
                                              ),
                                            ),
                                        ],
                                      );
                                    },
                                  ),
                                ),
                              ],
                            ),
                          ),
                  ),
                  if (showBottomBar && useStackMode)
                    Padding(
                      padding: EdgeInsets.only(top: 4, bottom: dockSafeBottom),
                      child: bottomBarWidget,
                    ),
                ],
              ),
            ),
            if (showBottomBar && !useStackMode)
              Align(
                alignment: Alignment.bottomCenter,
                child: SafeArea(
                  child: Padding(
                    padding: EdgeInsets.only(bottom: dockSafeBottom),
                    child: bottomBarWidget,
                  ),
                ),
              ),
          ],
        );
      },
    );
  }
}

class _QuickReviewExpressiveHeader extends StatelessWidget {
  const _QuickReviewExpressiveHeader({
    required this.controller,
    required this.activeBatch,
    required this.hasAccount,
    required this.isPhone,
    required this.enabled,
    required this.isBubble,
    required this.sourceLabel,
    required this.onOpenSettings,
    required this.onTogglePresentation,
    required this.topBarTrailingSlot,
    required this.onHandoff,
  });

  final QuickReviewController controller;
  final QuickReviewBatchSnapshot? activeBatch;
  final bool hasAccount;
  final bool isPhone;
  final bool enabled;
  final bool isBubble;
  final String? sourceLabel;
  final VoidCallback onOpenSettings;
  final VoidCallback? onTogglePresentation;
  final Widget? topBarTrailingSlot;
  final VoidCallback? onHandoff;

  // QuickReviewPage.kt specifies a 48 dp face, not just a 48 dp target.
  static final _actionStyle = IconButton.styleFrom(
    fixedSize: const Size.square(48),
    padding: EdgeInsets.zero,
    shape: RoundedRectangleBorder(borderRadius: BorderRadius.circular(13)),
    visualDensity: VisualDensity.standard,
    tapTargetSize: MaterialTapTargetSize.padded,
  );

  @override
  Widget build(BuildContext context) {
    final scheme = Theme.of(context).colorScheme;
    final textTheme = Theme.of(context).textTheme;
    final totalCount = activeBatch?.totalItemCount ?? 0;
    final progress = totalCount > 0
        ? (controller.reviewedCount / totalCount).clamp(0.0, 1.0)
        : 0.0;
    final batchTag =
        (activeBatch != null &&
            controller.batchHistoryCount > 1 &&
            controller.batchIndex > 0)
        ? t.ptilo.batch_controller_batchindex_controller_batchhistorycount(
            ph1: controller.batchIndex,
            ph2: controller.batchHistoryCount,
          )
        : null;
    final subtitle =
        sourceLabel ??
        (activeBatch != null
            ? [
                if (batchTag != null) batchTag,
                if (activeBatch!.source != null) activeBatch!.source!.label,
              ].join(' · ')
            : '${controller.preferences.media.label} · ${(hasAccount ? controller.preferences.source : QuickReviewSource.history).label}');

    return Padding(
      key: const ValueKey('quick_review_header'),
      padding: const EdgeInsets.only(top: 6, bottom: 8),
      child: Column(
        mainAxisSize: MainAxisSize.min,
        children: [
          Row(
            children: [
              Container(
                width: isPhone ? 36 : 38,
                height: isPhone ? 36 : 38,
                decoration: BoxDecoration(
                  color: scheme.primaryContainer,
                  borderRadius: BorderRadius.circular(12),
                ),
                alignment: Alignment.center,
                child: Icon(
                  Icons.play_arrow_rounded,
                  size: 18,
                  color: scheme.onPrimaryContainer,
                ),
              ),
              const SizedBox(width: 10),
              Expanded(
                child: Column(
                  crossAxisAlignment: CrossAxisAlignment.start,
                  mainAxisSize: MainAxisSize.min,
                  children: [
                    Row(
                      children: [
                        Flexible(
                          child: Semantics(
                            header: true,
                            child: Text(
                              t.ptilo.quick_review,
                              maxLines: 1,
                              overflow: TextOverflow.ellipsis,
                              style:
                                  (isPhone
                                          ? textTheme.titleMedium
                                          : textTheme.titleLarge)
                                      ?.copyWith(fontWeight: FontWeight.w900),
                            ),
                          ),
                        ),
                        if (activeBatch != null) ...[
                          const SizedBox(width: 6),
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
                              '${controller.reviewedCount}/$totalCount',
                              style: textTheme.labelSmall?.copyWith(
                                fontWeight: FontWeight.w600,
                                color: scheme.onSecondaryContainer,
                              ),
                            ),
                          ),
                        ],
                      ],
                    ),
                    Text(
                      subtitle.isEmpty
                          ? (activeBatch?.media.label ?? '')
                          : subtitle,
                      maxLines: 1,
                      overflow: TextOverflow.ellipsis,
                      style: textTheme.labelSmall?.copyWith(
                        color: scheme.onSurfaceVariant,
                        fontWeight: FontWeight.w600,
                      ),
                    ),
                  ],
                ),
              ),
              if (controller.busy)
                const Padding(
                  padding: EdgeInsets.only(right: 8),
                  child: SizedBox(
                    width: 18,
                    height: 18,
                    child: FittedBox(child: M3EProgressIndicator.circular()),
                  ),
                ),
              if (onHandoff != null)
                IconButton.filledTonal(
                  key: const ValueKey('quick_review_handoff_rossi'),
                  style: _actionStyle,
                  tooltip: t.ptilo.reader_handoff_review,
                  onPressed: onHandoff,
                  icon: const Icon(
                    Icons.collections_bookmark_outlined,
                    size: 18,
                  ),
                ),
              IconButton.filledTonal(
                key: const ValueKey('quick_review_settings'),
                style: _actionStyle,
                tooltip: t.ptilo.review_settings,
                onPressed: enabled ? onOpenSettings : null,
                icon: const Icon(Icons.settings_rounded, size: 18),
              ),
              if (onTogglePresentation != null) ...[
                const SizedBox(width: 8),
                IconButton.filledTonal(
                  key: const ValueKey('quick_review_presentation_toggle'),
                  style: _actionStyle,
                  tooltip: isBubble
                      ? t.ptilo.open_review_in_place
                      : t.ptilo.open_review_in_bubble,
                  onPressed: onTogglePresentation,
                  icon: Icon(
                    isBubble
                        ? Icons.open_in_full_rounded
                        : Icons.picture_in_picture_alt_rounded,
                    size: 20,
                  ),
                ),
              ],
              if (topBarTrailingSlot != null) ...[
                const SizedBox(width: 6),
                topBarTrailingSlot!,
              ],
            ],
          ),
          if (activeBatch != null) ...[
            const SizedBox(height: 6),
            ClipRRect(
              borderRadius: BorderRadius.circular(999),
              child: M3EProgressIndicator.linear(value: progress),
            ),
          ],
        ],
      ),
    );
  }
}

class _QuickReviewStartCard extends StatelessWidget {
  const _QuickReviewStartCard({
    required this.controller,
    required this.hasAccount,
    required this.sourceLabel,
    required this.compact,
    required this.enabled,
    required this.onStart,
    required this.onPreviousBatch,
    required this.onSettings,
  });

  final QuickReviewController controller;
  final bool hasAccount;
  final String? sourceLabel;
  final bool compact;
  final bool enabled;
  final VoidCallback onStart;
  final VoidCallback onPreviousBatch;
  final VoidCallback onSettings;

  @override
  Widget build(BuildContext context) {
    final scheme = Theme.of(context).colorScheme;
    final textTheme = Theme.of(context).textTheme;
    final source = hasAccount
        ? controller.preferences.source
        : QuickReviewSource.history;
    final limitLabel = controller.preferences.batchSize > 0
        ? t.ptilo.up_to_controller_preferences_batchsize(
            ph1: controller.preferences.batchSize,
          )
        : t.ptilo.unlimited;

    return SingleChildScrollView(
      padding: const EdgeInsets.only(bottom: 96),
      child: SizedBox(
        width: double.infinity,
        child: Material(
          color: scheme.surfaceContainerLow,
          borderRadius: BorderRadius.circular(VenireShapes.extraLarge),
          child: Padding(
            padding: EdgeInsets.all(compact ? 20 : 28),
            child: Column(
              crossAxisAlignment: CrossAxisAlignment.start,
              children: [
                Text(
                  t.ptilo.start_a_quick_review_batch,
                  style: textTheme.headlineSmall,
                ),
                const SizedBox(height: 12),
                Text(
                  '${controller.preferences.media.label} · ${sourceLabel ?? source.label} · $limitLabel',
                  style: textTheme.bodyLarge,
                ),
                const SizedBox(height: 8),
                Text(
                  sourceLabel == null
                      ? t
                            .ptilo
                            .tap_review_settings_to_adjust_content_type_source_and_artworks_per_batch
                      : t
                            .ptilo
                            .this_review_follows_the_current_browse_source_adjust_batch_size_and_read_filter_in_review_settings,
                  style: textTheme.bodyMedium?.copyWith(
                    color: scheme.onSurfaceVariant,
                  ),
                ),
                const SizedBox(height: 16),
                if (enabled)
                  Wrap(
                    spacing: 10,
                    runSpacing: 8,
                    children: [
                      FilledButton(
                        onPressed: onStart,
                        child: Text(
                          controller.error == null
                              ? t.ptilo.start_review
                              : t.ptilo.retry,
                        ),
                      ),
                      FilledButton.tonalIcon(
                        onPressed: onSettings,
                        icon: const Icon(Icons.settings_rounded, size: 16),
                        label: Text(t.ptilo.review_settings),
                      ),
                      if (controller.canGoPreviousBatch)
                        OutlinedButton(
                          onPressed: onPreviousBatch,
                          child: Text(t.ptilo.back_to_previous_batch),
                        ),
                    ],
                  ),
              ],
            ),
          ),
        ),
      ),
    );
  }
}
