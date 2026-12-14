import 'dart:async';

import 'package:flutter/material.dart';
import 'package:pie_menu/pie_menu.dart';

import 'package:ptilo_flutter/i18n/strings.g.dart';
import 'package:ptilo_flutter/shell/ptilo_workspace_switcher.dart';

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
import 'package:ptilo_flutter/features/reactions/ptilo_card_reaction_controls.dart';
import 'package:ptilo_flutter/features/reactions/ptilo_reaction_store.dart';

import 'ptilo_quick_review_presentation.dart';

import 'package:ptilo_flutter/features/reader/ptilo_feed_navigation_controls.dart';
import 'package:ptilo_flutter/features/reader/ptilo_feed_progress_controller.dart';
import 'package:ptilo_flutter/features/reader/ptilo_reader_collection.dart';
import 'package:ptilo_flutter/features/settings/ptilo_settings_store.dart';
import 'package:ptilo_flutter/shell/ptilo_top_bar.dart';
import 'package:ptilo_flutter/shell/ptilo_page_badge.dart';
import 'package:ptilo_flutter/shell/ptilo_top_bar_config.dart';
import 'package:ptilo_flutter/shell/ptilo_top_bar_host.dart';
import 'package:ptilo_flutter/workspace/ptilo_workspace_controller.dart';

part 'ptilo_quick_review_chrome.dart';
part 'ptilo_quick_review_page_actions.dart';
part 'ptilo_scoped_quick_review.dart';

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
    this.topBarSettingsStore,
    this.workspaceController,
    this.onOpenDetailPage,
    this.onOpenBubbles,
    this.bubbleCount = 0,
    this.onOpenLayoutPopover,
    this.enableDragFollow,
    this.ready = true,
    this.active = true,
    this.showBackButton = false,
    this.onBack,
    this.onSync,
    this.onOpenSettings,
    this.onOpenSearch,
    this.onSubmitSearch,
    this.topBarBubble,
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
  final PtiloSettingsStore? topBarSettingsStore;
  final PtiloWorkspaceController? workspaceController;
  final VoidCallback? onOpenBubbles;
  final int bubbleCount;
  final void Function([Rect? Function()? anchorOf])? onOpenLayoutPopover;

  /// 卡片按压拖动跟随动效；为空时读 `cards.cardDragFollow`。
  final bool? enableDragFollow;
  final bool ready;
  final bool active;
  final bool showBackButton;
  final VoidCallback? onBack;
  final VoidCallback? onSync;
  final VoidCallback? onOpenSettings;
  final VoidCallback? onOpenSearch;
  final ValueChanged<String>? onSubmitSearch;
  final Widget? topBarBubble;

  @override
  State<PtiloQuickReviewPage> createState() => _PtiloQuickReviewPageState();
}

class _PtiloQuickReviewPageState extends State<PtiloQuickReviewPage> {
  static const _autoEnterSettingKey = 'quickReview.autoEnterReview';
  final _controlStore = PtiloQuickReviewControlConfigStore.instance;
  final _layoutButtonKey = GlobalKey();
  final _reactionWheel = PtiloCardReactionWheelSession();
  late final PtiloFeedNavigationCoordinator _feedNav;
  bool _headerVisible = true;
  bool _userEndedBatch = false;
  int? _autoEnteredAccountId;
  (int, String?, int)? _stackFocus;
  List<PtiloArtworkItem> _latestBatchWorks = const [];
  String? _seededBatchKey;

  String _reviewStreamKey(String? batchId) =>
      (batchId != null && batchId.isNotEmpty)
          ? 'quick_review:$batchId'
          : 'quick_review:active';

  @override
  void initState() {
    super.initState();
    _feedNav = PtiloFeedNavigationCoordinator(
      workspaceController: widget.workspaceController,
      streamKey: _reviewStreamKey(widget.controller.currentBatch?.id),
      settingsStore: widget.settingsStore ?? widget.topBarSettingsStore,
      itemsProvider: () => _latestBatchWorks,
    );
    unawaited(
      _controlStore.ensureHydrated().then((_) {
        if (!mounted) return;
        final mirrored = _controlStore.savedAutoAdvance;
        if (mirrored != null && widget.controller.autoAdvance != mirrored) {
          // 本地镜像只在没有后端设置存储时生效；否则后端未加载完时
          // 旧镜像会被写进回顾快照，反复把开关打回关闭。
          if (widget.settingsStore == null) {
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
      _feedNav.onBecameActive();
    }
    if ((!oldWidget.ready && widget.ready) ||
        (!oldWidget.active && widget.active)) {
      _restoreBatchWhenVisible();
    }
  }

  @override
  void dispose() {
    _reactionWheel.dispose();
    _feedNav.dispose();
    super.dispose();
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

  String get _presentation =>
      ptiloQuickReviewPresentation(widget.settingsStore, widget.controller);

  Future<bool> _setPresentation(String mode) async {
    final store = widget.settingsStore;
    final saved = await savePtiloQuickReviewPresentation(
      store,
      widget.controller,
      mode,
    );
    if (!saved && mounted) _showActionError(store?.lastError);
    return saved;
  }

  void _cycleFeedLayoutMode() {
    final next = switch (_presentation) {
      'masonry' => 'social',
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

  @override
  Widget build(BuildContext context) {
    final topBarStore = widget.topBarSettingsStore ?? widget.settingsStore;
    final listenables = <Listenable>[
      widget.controller,
      _controlStore,
      if (widget.settingsStore != null) widget.settingsStore!,
      if (topBarStore != null && !identical(topBarStore, widget.settingsStore))
        topBarStore,
      if (widget.workspaceController != null) widget.workspaceController!,
    ];
    return ListenableBuilder(
      listenable: Listenable.merge(listenables),
      builder: (context, _) {
        final ctrl = widget.controller;
        final scheme = Theme.of(context).colorScheme;
        final width = VenireViewportScope.widthOf(context);
        final isPhone = VenireViewportScope.isCompactOf(context);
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
        _latestBatchWorks = batchWorks;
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
        final safeStackIndex = focusIndex < 0 ? 0 : focusIndex;
        void jumpStackTo(int index) {
          if (batchWorks.isEmpty || activeBatch == null) return;
          final clamped = index.clamp(0, batchWorks.length - 1);
          if (widget.onStartBatch == null) {
            widget.onAdvanceIndex(clamped);
          } else {
            setState(() {
              _stackFocus = (ctrl.accountId, activeBatch.id, clamped);
            });
          }
          final art = batchWorks[clamped];
          ctrl.saveViewportForBatch(
            targetBatchId: activeBatch.id,
            scrollIndex: clamped,
            scrollOffset: 0,
          );
          _feedNav.progressController.recordExplicitCheckpoint(
            anchorWorkId: art.id,
            approxIndex: clamped,
            title: art.title,
          );
        }

        final streamKey = _reviewStreamKey(activeBatch?.id);
        _feedNav.sync(
          streamKey: streamKey,
          itemsProvider: () => _latestBatchWorks,
          onCustomResume: useStackMode
              ? (cp) async {
                  if (_latestBatchWorks.isEmpty) return false;
                  var target = cp.approxIndex;
                  if (cp.anchorWorkId.isNotEmpty) {
                    final idx = _latestBatchWorks.indexWhere(
                      (a) => a.id == cp.anchorWorkId,
                    );
                    if (idx >= 0) target = idx;
                  }
                  jumpStackTo(target);
                  return true;
                }
              : null,
          onCustomUndoToTop: useStackMode
              ? () async {
                  jumpStackTo(0);
                }
              : null,
        );
        final seedId = activeBatch == null
            ? null
            : '${ctrl.accountId}:${activeBatch.id}';
        if (activeBatch != null &&
            seedId != _seededBatchKey &&
            (activeBatch.scrollOffset >= 140 || activeBatch.scrollIndex > 0)) {
          _seededBatchKey = seedId;
          final approx = activeBatch.scrollIndex.clamp(
            0,
            batchWorks.isEmpty ? 0 : batchWorks.length - 1,
          );
          final anchorArt =
              batchWorks.isNotEmpty ? batchWorks[approx] : null;
          WidgetsBinding.instance.addPostFrameCallback((_) {
            if (!mounted) return;
            _feedNav.progressController.seedFallbackCheckpoint(
              PtiloFeedProgressCheckpoint(
                streamKey: streamKey,
                anchorWorkId: anchorArt?.id ?? '',
                approxIndex: approx,
                scrollPixels: activeBatch.scrollOffset.toDouble(),
                title: anchorArt?.title ?? '',
                updatedAt: DateTime.now().millisecondsSinceEpoch,
              ),
            );
          });
        } else if (activeBatch == null) {
          _seededBatchKey = null;
        }
        final enabled = widget.ready && !ctrl.busy;
        final showBottomBar =
            activeBatch != null ||
            widget.onMinimize != null ||
            widget.onClose != null ||
            widget.bottomBarTrailingSlot != null;
        final dockSafeBottom = (isPhone && !widget.isBubble) ? 84.0 : 14.0;
        final controlConfig = _controlStore.config;
        Widget buildBottomBarWidget(
          BuildContext _, {
          required bool compactCorner,
        }) {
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
        final cardAspectMode =
            wc?.cardAspectMode ?? PtiloCardAspectMode.masonry;

        void openReviewWork(PtiloArtworkItem art, {int? page}) {
          if (!widget.ready || ctrl.busy) return;
          if (!ctrl.preferences.openDetailOnImageTap) {
            ctrl.markWorkStatus(
              (widget.workspaceController?.quickReviewKeyFor(art) ?? art.id),
              QuickReviewReadState.read,
            );
            return;
          }
          final targetPage =
              page ??
              ctrl.firstUnseenPage(
                (widget.workspaceController?.quickReviewKeyFor(art) ?? art.id),
                art.pageCount,
                isBookmarked: widget.bookmarkedIds.contains(art.id),
              ) ??
              0;
          ctrl.recordSeenPage(
            (widget.workspaceController?.quickReviewKeyFor(art) ?? art.id),
            targetPage,
            pageCount: art.pageCount,
          );
          if (widget.onOpenDetailPage != null) {
            widget.onOpenDetailPage!(art, page: targetPage);
          } else {
            widget.onOpenDetail?.call(art);
          }
        }

        Widget buildReviewArtworkCard(
          PtiloArtworkItem art, {
          required bool isSocial,
          double? aspectOverride,
        }) {
          final badgeLabel = ctrl.readBadgeLabel(
            (widget.workspaceController?.quickReviewKeyFor(art) ?? art.id),
            pageCount: art.pageCount,
            isBookmarked: widget.bookmarkedIds.contains(art.id),
          );
          final effectiveAspectMode = isSocial
              ? PtiloCardAspectMode.masonry
              : feedLayoutMode == 'grid'
              ? PtiloCardAspectMode.square
              : cardAspectMode;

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
                enableHoverMagnifier: false,
                enableMultiCarousel: multiCarousel,
                infoStyle: cardInfoStyle,
                aspectRatio:
                    aspectOverride ??
                    computePtiloAspectRatioOrNull(
                      width: art.width,
                      height: art.height,
                      mode: effectiveAspectMode,
                    ),
                onOpenDetail: () => openReviewWork(art),
                onOpenPage: (page) => openReviewWork(art, page: page),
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
              if (badgeLabel != null)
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
                      badgeLabel,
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

        final onHandoff =
            widget.onHandoffWorks == null ||
                !batchWorks.any((w) => w.mediaType != PtiloMediaLens.novel)
            ? null
            : () => widget.onHandoffWorks!(
                PtiloReaderWorks(
                  title: t.ptilo.reader_handoff_review,
                  items: batchWorks,
                ),
              );
        final layoutIcon = switch (feedLayoutMode) {
          'grid' => Icons.grid_view_rounded,
          'social' => Icons.view_agenda_outlined,
          _ => Icons.dashboard_rounded,
        };
        final layoutTooltip = switch (feedLayoutMode) {
          'grid' => '网格视图（单击切换 / 长按密度）',
          'social' => '信息流视图（单击切换 / 长按密度）',
          _ => '瀑布流视图（单击切换 / 长按密度）',
        };
        final hasBrandHost =
            widget.onSync != null ||
            widget.onOpenSettings != null ||
            widget.topBarBubble != null;
        final headerConfig = topBarStore != null
            ? loadPtiloTopBarCustomization(topBarStore)
                  .resolveForPage(PtiloTopBarPageIds.quickReview)
            : null;
        final topBarSpecs = PtiloTopBarContextRegistry.buildGlobalActions(
          pageId: PtiloTopBarPageIds.quickReview,
          onSync: widget.onSync,
          onOpenSettings: widget.onOpenSettings,
          onOpenSearch: widget.onOpenSearch,
        );
        final navActions = _feedNav.buildHeaderActions(
          context,
          enabled: enabled,
          itemCount: batchWorks.length,
          stackCurrentIndex: useStackMode ? safeStackIndex : null,
          stackTotalCount: useStackMode ? batchWorks.length : null,
          onJumpStackIndex: useStackMode ? jumpStackTo : null,
          onPreviousBatch: ctrl.canGoPreviousBatch ? _previousBatch : null,
          onNextBatch: ctrl.canGoNextSavedBatch ? _nextBatch : null,
          defaultResumePlacement: PtiloHeaderItemPlacement.overflow,
          defaultJumpPlacement: PtiloHeaderItemPlacement.overflow,
        );
        final reviewActionSpecs = <PtiloHeaderActionSpec>[
          PtiloHeaderActionSpec(
            id: 'layout',
            key: _layoutButtonKey,
            label: layoutTooltip,
            icon: VenireAutoGlyphIcon.fromIconData(layoutIcon),
            onPressed: _cycleFeedLayoutMode,
            onLongPressAnchored: (_) => _openLayoutDensityPopover(),
          ),
          if (onHandoff != null)
            PtiloHeaderActionSpec(
              id: 'handoff',
              key: const ValueKey('quick_review_handoff_rossi'),
              label: t.ptilo.reader_handoff_review,
              icon: const GlyphIcon(AppGlyphs.book),
              onPressed: onHandoff,
            ),
          PtiloHeaderActionSpec(
            id: 'reviewSettings',
            key: const ValueKey('quick_review_settings'),
            label: t.ptilo.review_settings,
            icon: const GlyphIcon(AppGlyphs.settings, fill: 1.0),
            enabled: enabled,
            onPressed: enabled ? _openOptions : null,
          ),
          if (widget.onTogglePresentation != null)
            PtiloHeaderActionSpec(
              id: 'presentation',
              key: const ValueKey('quick_review_presentation_toggle'),
              label: widget.isBubble
                  ? t.ptilo.open_review_in_place
                  : t.ptilo.open_review_in_bubble,
              icon: VenireAutoGlyphIcon.fromIconData(
                widget.isBubble
                    ? Icons.open_in_full_rounded
                    : Icons.picture_in_picture_alt_rounded,
              ),
              onPressed: widget.onTogglePresentation,
            ),
          ...navActions,
        ];
        final fallbackOverflowActions = headerConfig == null
            ? navActions
            : const <PtiloHeaderActionSpec>[];
        final openQuickReviewCustomizer = topBarStore == null
            ? null
            : () => PtiloTopBarContextRegistry.openCustomizer<void>(
                context,
                settingsStore: topBarStore,
                pageId: PtiloTopBarPageIds.quickReview,
                pageTitle: t.ptilo.quick_review,
                topBarSpecs: topBarSpecs,
                pageActionSpecs: reviewActionSpecs,
                showBrandBarPreview:
                    isPhone && !widget.isBubble && hasBrandHost,
                supportsMergeRows: false,
                brandTitle: t.ptilo.quick_review,
                sectionHeaderTitle: t.ptilo.quick_review,
              );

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
                          ? Column(
                              mainAxisSize: MainAxisSize.min,
                              children: [
                                if (isPhone &&
                                    !widget.isBubble &&
                                    hasBrandHost &&
                                    topBarStore != null) ...[
                                  const SizedBox(height: 8),
                                  PtiloTopBarPageHost<void>(
                                    pageId: PtiloTopBarPageIds.quickReview,
                                    settingsStore: topBarStore,
                                    pageTitle: t.ptilo.quick_review,
                                    brandTitle: t.ptilo.quick_review,
                                    sectionHeaderTitle: t.ptilo.quick_review,
                                    showBrandBar: true,
                                    showControlRow: false,
                                    showBackButton: widget.showBackButton,
                                    onBack: widget.onBack,
                                    supportsMergeRows: false,
                                    topBarBubble: widget.topBarBubble,
                                    onSync: widget.onSync,
                                    onOpenSettings: widget.onOpenSettings,
                                    onOpenSearch: widget.onOpenSearch,
                                    onSubmitSearch: widget.onSubmitSearch,
                                    pageActionSpecs: reviewActionSpecs,
                                  ),
                                ],
                                _QuickReviewExpressiveHeader(
                                  controller: ctrl,
                                  activeBatch: activeBatch,
                                  hasAccount: widget.hasAccount,
                                  isPhone: isPhone,
                                  enabled: enabled,
                                  isBubble: widget.isBubble,
                                  showBackButton:
                                      widget.showBackButton &&
                                      !(isPhone &&
                                          !widget.isBubble &&
                                          hasBrandHost &&
                                          topBarStore != null),
                                  onBack: widget.onBack,
                                  sourceLabel: widget.sourceLabel,
                                  feedLayoutMode: feedLayoutMode,
                                  layoutButtonKey: _layoutButtonKey,
                                  onCycleFeedLayout: _cycleFeedLayoutMode,
                                  onLongPressFeedLayout:
                                      _openLayoutDensityPopover,
                                  onOpenSettings: _openOptions,
                                  onTogglePresentation:
                                      widget.onTogglePresentation,
                                  topBarTrailingSlot: widget.topBarTrailingSlot,
                                  onHandoff: onHandoff,
                                  headerConfig: headerConfig,
                                  actionSpecs: headerConfig != null
                                      ? reviewActionSpecs
                                      : const [],
                                  fallbackOverflowActions:
                                      fallbackOverflowActions,
                                  onOpenCustomize: openQuickReviewCustomizer,
                                ),
                              ],
                            )
                          : const SizedBox.shrink(),
                    ),
                    if (activeBatch != null)
                      _feedNav.buildTopPromptBanner(
                        padding: const EdgeInsets.only(bottom: 8),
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
                                      _userEndedBatch = false;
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
                                  jumpStackTo(index);
                                },
                                client: widget.client,
                                bookmarkedIds: widget.bookmarkedIds,
                                keptIds: widget.keptIds,
                                onOpenDetail: (art) => openReviewWork(art),
                                onToggleBookmark: widget.onToggleBookmark,
                                onToggleKeep: widget.onToggleKeep,
                                onOpenArtist: widget.onOpenArtist,
                              ),
                            )
                          : NotificationListener<ScrollUpdateNotification>(
                              key: batchKey,
                              onNotification: (notification) {
                                if (notification.depth != 0) return false;
                                final delta = notification.scrollDelta ?? 0.0;
                                if (delta > 6 && _headerVisible) {
                                  setState(() => _headerVisible = false);
                                } else if (delta < -6 && !_headerVisible) {
                                  setState(() => _headerVisible = true);
                                }
                                // 滚动时无锁保存当前批次视口偏移，旁路 busy 与撤销栈且按 batchId 防串台。
                                if (!_feedNav.progressController.isRestoringScroll) {
                                  final maxExtent =
                                      notification.metrics.maxScrollExtent;
                                  final approxIdx = (batchWorks.isNotEmpty &&
                                          maxExtent > 0)
                                      ? ((notification.metrics.pixels /
                                                      maxExtent)
                                                  .clamp(0.0, 1.0) *
                                              (batchWorks.length - 1))
                                          .round()
                                      : 0;
                                  ctrl.saveViewportForBatch(
                                    targetBatchId: activeBatch.id,
                                    scrollIndex: approxIdx,
                                    scrollOffset: notification.metrics.pixels
                                        .round(),
                                  );
                                }
                                return false;
                              },
                              child: _feedNav.wrapWithPagerScope(
                                CustomScrollView(
                                  controller: _feedNav.scrollController,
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
                                            statusBadgeOf: (art) =>
                                                ctrl.readBadgeLabel(
                                                  (widget.workspaceController
                                                          ?.quickReviewKeyFor(
                                                            art,
                                                          ) ??
                                                      art.id),
                                                  pageCount: art.pageCount,
                                                  isBookmarked: widget
                                                      .bookmarkedIds
                                                      .contains(art.id),
                                                ),
                                            onOpenDetail: (art) =>
                                                openReviewWork(art),
                                            onOpenPage: (art, page) =>
                                                openReviewWork(art, page: page),
                                            onToggleBookmark: (art) => widget
                                                .onToggleBookmark
                                                ?.call(art),
                                            onToggleKeep: widget.onToggleKeep,
                                            onOpenArtist:
                                                (artistId, artistName) =>
                                                    widget.onOpenArtist?.call(
                                                      artistId,
                                                      artistName,
                                                    ),
                                            onQuickDownload:
                                                wc?.enqueueDownload,
                                            onToggleFavoriteTag:
                                                wc?.toggleFavoriteTag,
                                            onToggleMuteTag: wc == null
                                                ? null
                                                : (tag) =>
                                                      wc.mutedTags.contains(tag)
                                                      ? wc.removeMuteTag(tag)
                                                      : wc.addMuteTag(tag),
                                            onOpenInBubble:
                                                widget.onOpenInBubble,
                                          );
                                        }
                                        if (feedLayoutMode == 'grid') {
                                          final cols =
                                              resolvePtiloWaterfallColumns(
                                                context,
                                                width: contentWidth,
                                                layoutMode:
                                                    PtiloFeedLayoutMode.grid,
                                                densityOffset:
                                                    wc?.densityOffset ?? 0,
                                              );
                                          final cellWidth =
                                              (contentWidth -
                                                  (cols - 1) * spacing) /
                                              cols;
                                          final cellHeight = cellWidth < 144
                                              ? 144.0
                                              : cellWidth;
                                          final gridAspectRatio =
                                              cellWidth / cellHeight;
                                          return SliverGrid.builder(
                                            gridDelegate:
                                                SliverGridDelegateWithFixedCrossAxisCount(
                                                  crossAxisCount: cols,
                                                  mainAxisSpacing: spacing,
                                                  crossAxisSpacing: spacing,
                                                  childAspectRatio:
                                                      gridAspectRatio,
                                                ),
                                            itemCount: batchWorks.length,
                                            itemBuilder: (context, index) =>
                                                buildReviewArtworkCard(
                                                  batchWorks[index],
                                                  isSocial: false,
                                                  aspectOverride:
                                                      gridAspectRatio,
                                                ),
                                          );
                                        }
                                        final cols =
                                            resolvePtiloWaterfallColumns(
                                              context,
                                              width: contentWidth,
                                              layoutMode:
                                                  PtiloFeedLayoutMode.masonry,
                                              densityOffset:
                                                  wc?.densityOffset ?? 0,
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
                    ),
                    if (showBottomBar && useStackMode)
                      Padding(
                        padding: EdgeInsets.only(
                          top: 4,
                          bottom: dockSafeBottom,
                        ),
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
