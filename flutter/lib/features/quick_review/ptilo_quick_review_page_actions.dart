part of 'ptilo_quick_review_page.dart';

/// 回顾页的批次动作：上一批/下一批/完成/结束、轮盘分发与选项弹窗。
extension _PtiloQuickReviewPageActions on _PtiloQuickReviewPageState {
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

  List<String> get _candidateIds =>
      widget.artworks.map((a) => a.id).toList(growable: false);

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
}
