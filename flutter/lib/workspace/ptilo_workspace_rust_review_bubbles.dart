part of 'ptilo_workspace_controller.dart';

/// 工作区气泡持久化（`bubbles.load/save`）。
extension PtiloWorkspaceRustReviewBubbles on PtiloWorkspaceController {
  /// 更新「启动时恢复工作区气泡」开关并同步至气泡控制器。
  void setRestoreBubblesOnStartup(bool enabled) {
    final changed = restoreBubblesOnStartup != enabled;
    restoreBubblesOnStartup = enabled;
    bubbles.setRestoreOnStartup(enabled);
    if (!enabled) {
      _bubbleSaveTimer?.cancel();
    } else if (changed &&
        client.isLiveKotlinDaemon &&
        _bubblePersistAccountId != null) {
      _scheduleBubbleSave();
    }
    if (changed && !_disposed) _notifyWorkspaceListeners();
  }

  /// 账号切换或冷启动后恢复气泡；若开关关闭则跳过恢复且不覆盖已有持久化快照。
  Future<void> syncBubblesForActiveAccount() async {
    if (!client.isLiveKotlinDaemon) return;
    final accountId = _activeReviewAccountId;
    final generation = ++_bubbleLoadGeneration;
    _bubblePersistAccountId = null;
    _bubbleSaveTimer?.cancel();
    try {
      var shouldRestore = restoreBubblesOnStartup;
      try {
        final rawSetting = await client.getSetting(
          'navigation.restoreBubblesOnStartup',
        );
        if (rawSetting != null && rawSetting.trim().isNotEmpty) {
          shouldRestore = rawSetting.trim().toLowerCase() != 'false';
          restoreBubblesOnStartup = shouldRestore;
          bubbles.setRestoreOnStartup(shouldRestore);
        }
      } catch (_) {}
      if (_disposed || generation != _bubbleLoadGeneration) return;
      if (!shouldRestore) {
        _bubblePersistAccountId = accountId;
        return;
      }
      final loaded = await client.loadBubblesStateRust(accountId: accountId);
      if (_disposed || generation != _bubbleLoadGeneration) return;
      final state = loaded['state'];
      _restoringBubbles = true;
      try {
        bubbles.restoreFromJson(
          state is Map<String, Object?> ? state : null,
          collapseWindowOnRestore: true,
        );
      } finally {
        _restoringBubbles = false;
      }
      _bubblePersistAccountId = accountId;
    } catch (e) {
      if (!_disposed) lastBackendError = '$e';
    }
  }

  /// 气泡变化后 600ms 防抖保存（仅在启用启动恢复持久化时写回）。
  void _scheduleBubbleSave() {
    final accountId = _bubblePersistAccountId;
    if (_disposed ||
        _restoringBubbles ||
        !restoreBubblesOnStartup ||
        accountId == null) {
      return;
    }
    _bubbleSaveTimer?.cancel();
    _bubbleSaveTimer = Timer(const Duration(milliseconds: 600), () async {
      if (_disposed ||
          !restoreBubblesOnStartup ||
          _bubblePersistAccountId != accountId) {
        return;
      }
      try {
        await client.saveBubblesStateRust(
          accountId: accountId,
          state: bubbles.toJson(),
        );
      } catch (e) {
        if (!_disposed) lastBackendError = '$e';
      }
    });
  }
}
