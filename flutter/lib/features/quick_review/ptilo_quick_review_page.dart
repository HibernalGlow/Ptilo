import 'dart:async';

import 'package:flutter/material.dart';
import 'package:pie_menu/pie_menu.dart';

import 'package:ptilo_flutter/i18n/strings.g.dart';

import 'package:ptilo_bridge/ptilo_bridge.dart';
import 'package:venire_bento_detail/venire_bento_detail.dart';
import 'package:venire_design_system/venire_design_system.dart';
import 'package:venire_quick_review/venire_quick_review.dart';
import 'package:venire_shell_ui/venire_shell_ui.dart';

import 'package:ptilo_flutter/features/dialogs/ptilo_feed_density_popover.dart';
import 'package:ptilo_flutter/features/discover/ptilo_feed_cards.dart';
import 'package:ptilo_flutter/features/discover/ptilo_masonry_grid.dart';
import 'package:ptilo_flutter/features/discover/ptilo_social_feed_layout.dart';
import 'package:ptilo_flutter/features/quick_review/ptilo_quick_review_control_dial.dart';
import 'ptilo_quick_review_presentation.dart';
import 'package:ptilo_flutter/features/reader/ptilo_reader_collection.dart';
import 'package:ptilo_flutter/features/settings/ptilo_settings_store.dart';
import 'package:ptilo_flutter/workspace/ptilo_workspace_controller.dart';

part 'ptilo_quick_review_chrome.dart';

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
    this.onOpenInBubble,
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
    this.workspaceController,
    this.onOpenDetailPage,
    this.onOpenBubbles,
    this.bubbleCount = 0,
    this.onOpenLayoutPopover,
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
  final void Function(PtiloArtworkItem artwork, {int page})? onOpenDetailPage;
  final ValueChanged<PtiloArtworkItem>? onToggleBookmark;
  final ValueChanged<PtiloArtworkItem>? onToggleKeep;
  final void Function(String artistId, String artistName)? onOpenArtist;

  /// 在气泡中打开作品；为空时卡片菜单不显示该项。
  final ValueChanged<PtiloArtworkItem>? onOpenInBubble;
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

  final Future<bool> Function(QuickReviewPreferences)? onSavePreferences;
  final Future<void> Function()? onPreviousBatch;
  final Future<void> Function({required bool autoAdvance})? onCompleteBatch;
  final Future<void> Function()? onRestoreBatch;
  final Future<void> Function()? onRetryRestore;
  final PtiloSettingsStore? settingsStore;
  final PtiloWorkspaceController? workspaceController;
  final VoidCallback? onOpenBubbles;
  final int bubbleCount;
  final void Function([Rect? Function()? anchorOf])? onOpenLayoutPopover;

  /// 卡片按压拖动跟随动效；为空时读 `cards.cardDragFollow`。
  final bool? enableDragFollow;
  final bool ready;
  final bool active;

  @override
  State<PtiloQuickReviewPage> createState() => _PtiloQuickReviewPageState();
}

class _PtiloQuickReviewPageState extends State<PtiloQuickReviewPage> {
  static const _autoEnterSettingKey = 'quickReview.autoEnterReview';
  final _controlStore = PtiloQuickReviewControlConfigStore.instance;
  final _layoutButtonKey = GlobalKey();
  bool _headerVisible = true;
  bool _userEndedBatch = false;
  int? _autoEnteredAccountId;
  (int, String?, int)? _stackFocus;

  @override
  void initState() {
    super.initState();
    unawaited(
      _controlStore.ensureHydrated().then((_) {
        if (!mounted) return;
        final mirrored = _controlStore.savedAutoAdvance;
        if (mirrored != null && widget.controller.autoAdvance != mirrored) {
          final store = widget.settingsStore;
          if (store == null || !store.hasKey(ptiloCompleteBatchAdvancesKey)) {
            widget.controller.setAutoAdvance(mirrored);
          }
        }
      }),
    );
    if (widget.onStartBatch != null || widget.onRestoreBatch != null) {
      _restoreBatchWhenVisible();
      return;
    }
    if (widget.controller.currentBatch == null && widget.artworks.isNotEmpty) {
      WidgetsBinding.instance.addPostFrameCallback((_) async {
        await _controlStore.ensureHydrated();
        if (!mounted ||
            !_autoEnterReview ||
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
    if (!oldWidget.active && widget.active) {
      _userEndedBatch = false;
      _autoEnteredAccountId = null;
    }
    if ((!oldWidget.ready && widget.ready) ||
        (!oldWidget.active && widget.active)) {
      _restoreBatchWhenVisible();
    }
  }

  void _restoreBatchWhenVisible() {
    if (!widget.ready ||
        !widget.active ||
        (widget.onRestoreBatch == null && widget.onStartBatch == null)) {
      return;
    }
    WidgetsBinding.instance.addPostFrameCallback((_) async {
      if (!mounted || !widget.ready || !widget.active) return;
      await widget.onRestoreBatch?.call();
      await _controlStore.ensureHydrated();
      if (!mounted || !widget.ready || !widget.active) return;
      final ctrl = widget.controller;
      if (ctrl.currentBatch != null ||
          !_autoEnterReview ||
          _userEndedBatch ||
          ctrl.busy ||
          ctrl.error != null ||
          _autoEnteredAccountId == ctrl.accountId) {
        return;
      }
      _autoEnteredAccountId = ctrl.accountId;
      final rustStart = widget.onStartBatch;
      if (rustStart != null) {
        await _runAction(() => rustStart(refresh: false));
      } else if (widget.artworks.isNotEmpty) {
        ctrl.startBatch(_candidateIds);
      }
    });
  }

  bool get _cardDragFollow =>
      widget.enableDragFollow ??
      widget.settingsStore?.boolValue('cards.cardDragFollow', true) ??
      true;

  String get _presentation => ptiloQuickReviewPresentation(
    widget.settingsStore,
    widget.controller,
  );

  Future<bool> _setPresentation(String mode) async {
    final store = widget.settingsStore;
    final saved = await savePtiloQuickReviewPresentation(
      store, widget.controller, mode,
    );
    if (!saved && mounted) _showActionError(store?.lastError);
    return saved;
  }

  void _cycleFeedLayoutMode() {
    final next = switch (_presentation) {
      'masonry' => 'grid',
      'grid' => 'social',
      _ => 'masonry',
    };
    unawaited(_setPresentation(next));
  }

  Rect? _anchorForLayoutButton() {
    final box = _layoutButtonKey.currentContext?.findRenderObject();
    if (box is! RenderBox || !box.hasSize) return null;
    return box.localToGlobal(Offset.zero) & box.size;
  }

  void _openLayoutDensityPopover() {
    final handler = widget.onOpenLayoutPopover;
    if (handler != null) {
      handler(_anchorForLayoutButton);
      return;
    }
    final wc = widget.workspaceController;
    final store = widget.settingsStore;
    if (wc != null && store != null) {
      showPtiloFeedDensityPopover(
        context: context,
        anchorOf: _anchorForLayoutButton,
        controller: wc,
        store: store,
      );
      return;
    }
    _openOptions();
  }

  bool get _autoAdvance {
    final store = widget.settingsStore;
    if (store != null && store.hasKey(ptiloCompleteBatchAdvancesKey)) {
      return store.boolValue(
        ptiloCompleteBatchAdvancesKey,
        _controlStore.savedAutoAdvance ?? widget.controller.autoAdvance,
      );
    }
    return _controlStore.savedAutoAdvance ?? widget.controller.autoAdvance;
  }

  Future<bool> _setAutoAdvance(bool enabled) async {
    final store = widget.settingsStore;
    if (store == null) {
      widget.controller.setAutoAdvance(enabled);
      _controlStore.saveAutoAdvance(enabled);
      return true;
    }
    final saved = await store.setValues({
      ptiloCompleteBatchAdvancesKey: enabled,
    }, optimistic: false);
    if (!saved && mounted) _showActionError(store.lastError);
    return saved;
  }

  bool get _autoEnterReview {
    final store = widget.settingsStore;
    if (store != null && store.hasKey(_autoEnterSettingKey)) {
      return store.boolValue(
        _autoEnterSettingKey,
        _controlStore.savedAutoEnterReview ?? true,
      );
    }
    return _controlStore.savedAutoEnterReview ?? true;
  }

  Future<bool> _setAutoEnterReview(bool enabled) async {
    final store = widget.settingsStore;
    if (store == null) {
      _controlStore.saveAutoEnterReview(enabled);
      return true;
    }
    final saved = await store.setValues({
      _autoEnterSettingKey: enabled,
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
      _userEndedBatch = true;
      widget.controller.endBatch();
    }
  }

  void _nextBatch() {
    final advance = widget.onAdvanceBatch;
    if (advance != null) {
      _runAction(advance);
    } else {
      widget.controller.nextBatch(_candidateIds);
    }
  }

  void _completeBatch() {
    final complete = widget.onCompleteBatch;
    if (complete != null) {
      _runAction(() async {
        await widget.settingsStore?.flushSettingsWrites();
        if (mounted && widget.active) {
          await complete(autoAdvance: _autoAdvance);
        }
      });
    } else {
      widget.controller.completeBatch(_candidateIds);
    }
  }

  void _dispatchDialAction(QuickReviewDialAction action) {
    switch (action) {
      case QuickReviewDialAction.completeBatch:
        _completeBatch();
      case QuickReviewDialAction.nextBatch:
        _nextBatch();
      case QuickReviewDialAction.previousBatch:
        _previousBatch();
      case QuickReviewDialAction.openBubbles:
        widget.onOpenBubbles?.call();
      case QuickReviewDialAction.endBatch:
        unawaited(_confirmEndBatch());
      case QuickReviewDialAction.toggleLayout:
        _cycleFeedLayoutMode();
      case QuickReviewDialAction.openSettings:
        _openOptions();
      case QuickReviewDialAction.none:
        break;
    }
  }

  void _openOptions() {
    final review = widget.controller;
    final original = review.preferences;
    final accountId = review.accountId;
    final saveFailure = t.ptilo.failed;
    showPtiloQuickReviewOptionsSheet(
      context: context,
      preferences: original,
      hasAccount: widget.hasAccount,
      hasBatch: review.currentBatch != null,
      busy: !widget.ready || review.busy,
      presentation: _presentation,
      onPresentationChange: _setPresentation,
      autoAdvance: _autoAdvance,
      onAutoAdvanceChange: _setAutoAdvance,
      autoEnterReview: _autoEnterReview,
      onAutoEnterReviewChange: _setAutoEnterReview,
      controlStore: _controlStore,
      fixedSourceLabel: widget.sourceLabel,
      saveError: () => review.error ?? saveFailure,
      gridLabel: t.ptilo.grid,
      onSave: (prefs) async {
        if (!mounted || !widget.ready || review.accountId != accountId) return false;
        final save = widget.onSavePreferences;
        if (save != null) {
          final workspace = widget.workspaceController;
          final before = original.toJson();
          final patch = {
            for (final entry in prefs.toJson().entries)
              if (before[entry.key] != entry.value) entry.key: entry.value,
          };
          final saved = workspace != null
              ? await workspace.saveQuickReviewPreferencePatch(patch, refill: true)
              : await save(prefs);
          if (saved && mounted && widget.active) _showActionError(review.error);
          return saved;
        }
        review.savePreferences(prefs);
        if (widget.artworks.isNotEmpty) review.startBatch(_candidateIds);
        return true;
      },
      onReset: review.resetRead,
    );
  }

  @override
  Widget build(BuildContext context) {
    final listenables = <Listenable>[
      widget.controller,
      _controlStore,
      if (widget.settingsStore != null) widget.settingsStore!,
      if (widget.workspaceController != null) widget.workspaceController!,
    ];
    return ListenableBuilder(
      listenable: Listenable.merge(listenables),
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
        final useStackMode = _presentation == 'stack' && batchWorks.isNotEmpty;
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
        final controlConfig = _controlStore.config;
        Widget buildBottomBarWidget(BuildContext _, {required bool compactCorner}) {
          return QuickReviewBottomBar(
            hasActiveBatch: activeBatch != null,
            enabled: enabled,
            canGoPreviousBatch: ctrl.canGoPreviousBatch,
            canGoNextSavedBatch: ctrl.canGoNextSavedBatch,
            onPreviousBatch: _previousBatch,
            onNextBatch: _nextBatch,
            onCompleteBatch: _completeBatch,
            onEndBatch: _confirmEndBatch,
            onMinimize: widget.onMinimize,
            onClose: widget.onClose,
            trailingBubbleSlot:
                shouldShowQuickReviewBottomBarBubble(
                  hasWorkspaces: widget.bottomBarTrailingSlot != null,
                  isPhone: isPhone,
                  mobileBubbleInTopBar: widget.topBarTrailingSlot != null,
                )
                ? widget.bottomBarTrailingSlot
                : null,
          );
        }

        final bottomBarWidget = buildBottomBarWidget(
          context,
          compactCorner: false,
        );
        final feedLayoutMode = _presentation;
        final wc = widget.workspaceController;
        final multiCarousel = wc?.masonryMultiImageCarousel ?? true;
        final cardInfoStyle = wc?.cardInfoStyle ?? PtiloCardInfoStyle.overlay;
        final cardAspectMode = wc?.cardAspectMode ?? PtiloCardAspectMode.masonry;

        Widget buildReviewArtworkCard(
          PtiloArtworkItem art, {
          required bool isSocial,
        }) {
          final readState =
              ctrl.statuses[art.id] ?? QuickReviewReadState.unread;
          final effectiveAspectMode = isSocial
              ? PtiloCardAspectMode.masonry
              : (feedLayoutMode == 'grid' &&
                        cardAspectMode == PtiloCardAspectMode.masonry
                    ? PtiloCardAspectMode.square
                    : cardAspectMode);
          void openWork({int page = 0}) {
            if (!widget.ready || ctrl.busy) return;
            ctrl.markWorkStatus(art.id, QuickReviewReadState.read);
            if (ctrl.preferences.openDetailOnImageTap) {
              if (widget.onOpenDetailPage != null) {
                widget.onOpenDetailPage!(art, page: page);
              } else {
                widget.onOpenDetail?.call(art);
              }
            }
          }

          return Stack(
            children: [
              PtiloOverlayArtworkCard(
                artwork: art,
                onOpenInBubble: widget.onOpenInBubble == null
                    ? null
                    : () => widget.onOpenInBubble!(art),
                client: widget.client,
                sourcePrefix: 'quick_review',
                bookmarkCue: widget.bookmarkCue ?? BookmarkArtistCueStore(),
                favoriteTags: widget.favoriteTags,
                blockedTags: widget.blockedTags,
                bookmarked: widget.bookmarkedIds.contains(art.id),
                isKept: widget.keptIds.contains(art.numericId),
                enableDragFollow: _cardDragFollow,
                enableMultiCarousel: multiCarousel,
                infoStyle: cardInfoStyle,
                aspectRatio: computePtiloAspectRatio(
                  width: art.width,
                  height: art.height,
                  mode: effectiveAspectMode,
                ),
                onOpenDetail: () => openWork(),
                onOpenPage: (page) => openWork(page: page),
                onToggleBookmark: () => widget.onToggleBookmark?.call(art),
                onToggleKeep: widget.onToggleKeep == null
                    ? null
                    : () => widget.onToggleKeep!(art),
                onQuickDownload: wc == null
                    ? null
                    : () => wc.enqueueDownload(art),
                onToggleFavoriteTag: wc?.toggleFavoriteTag,
                onToggleMuteTag: wc == null
                    ? null
                    : (tag) => wc.mutedTags.contains(tag)
                          ? wc.removeMuteTag(tag)
                          : wc.addMuteTag(tag),
                onOpenArtist: () =>
                    widget.onOpenArtist?.call(art.artistId, art.artistName),
              ),
              if (readState != QuickReviewReadState.unread)
                Positioned(
                  top: 8,
                  left: 8,
                  child: Container(
                    padding: const EdgeInsets.symmetric(
                      horizontal: 6,
                      vertical: 2,
                    ),
                    decoration: BoxDecoration(
                      color: scheme.secondaryContainer.withValues(alpha: 0.92),
                      borderRadius: BorderRadius.circular(999),
                    ),
                    child: Text(
                      readState.label,
                      style: Theme.of(context).textTheme.labelSmall?.copyWith(
                        color: scheme.onSecondaryContainer,
                        fontWeight: FontWeight.w700,
                      ),
                    ),
                  ),
                ),
            ],
          );
        }

        return PieCanvas(
          child: Stack(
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
                            feedLayoutMode: feedLayoutMode,
                            layoutButtonKey: _layoutButtonKey,
                            onCycleFeedLayout: _cycleFeedLayoutMode,
                            onLongPressFeedLayout: _openLayoutDensityPopover,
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
                                    bottom: showBottomBar ? 112 : 24,
                                  ),
                                  sliver: SliverLayoutBuilder(
                                    builder: (context, constraints) {
                                      final contentWidth =
                                          constraints.crossAxisExtent;
                                      final spacing = resolvePtiloGridSpacing(
                                        context,
                                        fallback: isPhone ? 8 : 12,
                                      );
                                      if (feedLayoutMode == 'social') {
                                        void openReviewWork(
                                          PtiloArtworkItem art, {
                                          int page = 0,
                                        }) {
                                          if (!widget.ready || ctrl.busy) {
                                            return;
                                          }
                                          ctrl.markWorkStatus(
                                            art.id,
                                            QuickReviewReadState.read,
                                          );
                                          if (ctrl
                                              .preferences
                                              .openDetailOnImageTap) {
                                            if (widget.onOpenDetailPage !=
                                                null) {
                                              widget.onOpenDetailPage!(
                                                art,
                                                page: page,
                                              );
                                            } else {
                                              widget.onOpenDetail?.call(art);
                                            }
                                          }
                                        }

                                        final fallbackCue =
                                            widget.bookmarkCue ??
                                            BookmarkArtistCueStore();
                                        return buildPtiloStandardSocialFeedSliver(
                                          context,
                                          items: batchWorks,
                                          width: contentWidth,
                                          spacing: spacing,
                                          client: widget.client,
                                          sourcePrefix: 'quick_review',
                                          bookmarkCue: fallbackCue,
                                          isBookmarked: (art) => widget
                                              .bookmarkedIds
                                              .contains(art.id),
                                          isKept: (art) => widget.keptIds
                                              .contains(art.numericId),
                                          favoriteTags: widget.favoriteTags,
                                          blockedTags: widget.blockedTags,
                                          statusBadgeOf: (art) {
                                            final readState =
                                                ctrl.statuses[art.id] ??
                                                QuickReviewReadState.unread;
                                            return readState ==
                                                    QuickReviewReadState.unread
                                                ? null
                                                : readState.label;
                                          },
                                          onOpenDetail: (art) =>
                                              openReviewWork(art),
                                          onOpenPage: (art, page) =>
                                              openReviewWork(art, page: page),
                                          onToggleBookmark: (art) => widget
                                              .onToggleBookmark
                                              ?.call(art),
                                          onToggleKeep: widget.onToggleKeep,
                                          onOpenArtist: (artistId, artistName) =>
                                              widget.onOpenArtist?.call(
                                                artistId,
                                                artistName,
                                              ),
                                          onQuickDownload: wc?.enqueueDownload,
                                          onToggleFavoriteTag:
                                              wc?.toggleFavoriteTag,
                                          onToggleMuteTag: wc == null
                                              ? null
                                              : (tag) =>
                                                    wc.mutedTags.contains(tag)
                                                    ? wc.removeMuteTag(tag)
                                                    : wc.addMuteTag(tag),
                                          onOpenInBubble: widget.onOpenInBubble,
                                        );
                                      }
                                      final cols = resolvePtiloWaterfallColumns(
                                        context,
                                        width: contentWidth,
                                        layoutMode: feedLayoutMode == 'grid'
                                            ? PtiloFeedLayoutMode.grid
                                            : PtiloFeedLayoutMode.masonry,
                                        densityOffset: wc?.densityOffset ?? 0,
                                      );
                                      return PtiloSliverMasonryGrid<
                                        PtiloArtworkItem
                                      >(
                                        items: batchWorks,
                                        columnCount: cols,
                                        mainAxisSpacing: spacing,
                                        crossAxisSpacing: spacing,
                                        itemBuilder: (context, art, index) =>
                                            buildReviewArtworkCard(
                                              art,
                                              isSocial: false,
                                            ),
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
              PtiloQuickReviewControlDial(
                config: controlConfig,
                isPhone: isPhone,
                enabled: enabled,
                hasActiveBatch: activeBatch != null,
                canGoPreviousBatch: ctrl.canGoPreviousBatch,
                canGoNextSavedBatch: ctrl.canGoNextSavedBatch,
                bubbleCount: widget.bubbleCount,
                bottomInset: dockSafeBottom,
                onDispatchAction: _dispatchDialAction,
                bottomBarBuilder: buildBottomBarWidget,
              ),
          ],
        ),
        );
      },
    );
  }
}
