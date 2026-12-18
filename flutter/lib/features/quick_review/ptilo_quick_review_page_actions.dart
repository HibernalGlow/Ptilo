part of 'ptilo_quick_review_page.dart';

/// 回顾页的批次动作：上一批/下一批/完成/结束、轮盘分发与选项弹窗。
extension _PtiloQuickReviewPageActions on _PtiloQuickReviewPageState {
  static const _autoEnterSettingKey = 'quickReview.autoEnterReview';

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

  List<PtiloHeaderActionSpec> _reviewActions(
    BuildContext context,
    bool enabled,
    String feedLayoutMode,
    VoidCallback? onHandoff,
    List<PtiloHeaderActionSpec> navActions,
  ) {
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
    return <PtiloHeaderActionSpec>[
      PtiloHeaderActionSpec(
        id: 'reviewUndo',
        key: const ValueKey('quick_review_undo'),
        label: venireUndoLabels(context).review,
        icon: const GlyphIcon(AppGlyphs.undo),
        enabled: _undo.canUndo,
        onPressed: _undo.canUndo ? _undo.undo : null,
      ),
      PtiloHeaderActionSpec(
        id: 'reviewSettings',
        key: const ValueKey('quick_review_settings'),
        label: t.ptilo.review_settings,
        icon: const Padding(
          padding: EdgeInsets.all(1),
          child: GlyphIcon(AppGlyphs.settings, size: 18, fill: 1.0),
        ),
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
            size: 20,
          ),
          onPressed: widget.onTogglePresentation,
        ),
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
      ...navActions,
    ];
  }

  void _showActionError(String? message) {
    if (message == null) return;
    VenireToast.show(context, message, tone: VenireTone.error);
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

  String _reviewKey(PtiloArtworkItem art) =>
      widget.workspaceController?.quickReviewKeyFor(art) ?? art.id;

  List<String> get _candidateIds =>
      widget.artworks.map(_reviewKey).toList(growable: false);

  Future<void> _confirmEndBatch() async {
    final confirmed = await showVenireOverlay<bool>(
      context: context,
      builder: (dialogContext) => VenireDialogShell(
        icon: Icons.stop_circle_outlined,
        title: t.ptilo.end_the_current_batch,
        actions: [
          TextButton(
            onPressed: () => Navigator.of(dialogContext).pop(false),
            child: Text(t.ptilo.cancel),
          ),
          FilledButton.tonal(
            onPressed: () => Navigator.of(dialogContext).pop(true),
            child: Text(t.ptilo.end_batch),
          ),
        ],
        child: Text(
          t
              .ptilo
              .this_exits_the_current_batch_view_read_records_and_history_batches_are_kept,
        ),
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

  Future<void> _undoReview() async {
    final ctrl = widget.controller;
    final account = ctrl.accountId;
    final previous = ctrl.currentBatch?.id;
    final undo = widget.onUndo;
    if (undo != null) {
      await _runAction(undo);
    } else {
      ctrl.undoLast();
    }
    if (!mounted ||
        !widget.active ||
        widget.controller != ctrl ||
        ctrl.accountId != account) {
      return;
    }
    final restored = ctrl.currentBatch;
    if (restored == null || previous == restored.id) return;
    _stackFocus = null;
    if (_presentation == 'stack') {
      if (widget.onStartBatch == null) {
        widget.onAdvanceIndex(restored.currentIndex);
      }
      return;
    }
    WidgetsBinding.instance.addPostFrameCallback((_) {
      if (!mounted ||
          !widget.active ||
          widget.controller != ctrl ||
          ctrl.accountId != account ||
          ctrl.currentBatch?.id != restored.id) {
        return;
      }
      final scroll = _feedNav.scrollController;
      if (!scroll.hasClients) return;
      _restoringUndo = true;
      try {
        scroll.jumpTo(
          restored.scrollOffset.toDouble().clamp(
            0,
            scroll.position.maxScrollExtent,
          ),
        );
      } finally {
        _restoringUndo = false;
      }
    });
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
      case QuickReviewDialAction.openEmojiReaction:
        _openReactionWheelForActiveWork();
      case QuickReviewDialAction.none:
        break;
    }
  }

  void _openReactionWheelForActiveWork() {
    final store = PtiloReactionScope.maybeOf(context);
    if (store == null) return;
    final ctrl = widget.controller;
    final activeBatch = ctrl.currentBatch;
    PtiloArtworkItem? target;
    if (_latestBatchWorks.isNotEmpty) {
      final rawIdx = switch (_stackFocus) {
        (final account, final batchId, final index)
            when account == ctrl.accountId && batchId == activeBatch?.id =>
          index,
        _ => activeBatch?.currentIndex ?? 0,
      };
      final safeIdx = rawIdx.clamp(0, _latestBatchWorks.length - 1);
      target = _latestBatchWorks[safeIdx];
    } else if (widget.artworks.isNotEmpty) {
      final safeIdx = widget.currentIndex.clamp(0, widget.artworks.length - 1);
      target = widget.artworks[safeIdx];
    }
    if (target == null) return;
    final renderObject = context.findRenderObject();
    final center = renderObject is RenderBox && renderObject.hasSize
        ? renderObject.localToGlobal(renderObject.size.center(Offset.zero))
        : MediaQuery.sizeOf(context).center(Offset.zero);
    _reactionWheel.openSticky(
      context,
      globalPosition: center,
      store: store,
      subject: PtiloReactionSubject.artwork,
      subjectKey: PtiloReactionStore.artworkSubjectKey(target),
      artwork: target,
    );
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
        if (!mounted || !widget.ready || review.accountId != accountId) {
          return false;
        }
        final save = widget.onSavePreferences;
        if (save != null) {
          final workspace = widget.workspaceController;
          final before = original.toJson();
          final patch = {
            for (final entry in prefs.toJson().entries)
              if (before[entry.key] != entry.value) entry.key: entry.value,
          };
          final saved = workspace != null
              ? await workspace.saveQuickReviewPreferencePatch(
                  patch,
                  refill: true,
                )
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
}
