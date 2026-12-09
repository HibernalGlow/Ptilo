import 'dart:convert';

import 'package:flutter/material.dart';
import 'package:ptilo_bridge/ptilo_bridge.dart';
import 'package:venire_gesture_commands/venire_gesture_commands.dart';

import 'package:ptilo_flutter/features/settings/ptilo_settings_store.dart';
import 'package:ptilo_flutter/workspace/ptilo_workspace_controller.dart';

/// Ptilo 可绑定手势命令（1:1 复刻 CMP `PtiloGestureAction` 8 项内置动作）。
enum PtiloGestureAction {
  bookmarkCurrent(
    actionId: 'ptilo.bookmark_current',
    label: '收藏当前作品',
    description: '切换当前选中或预览作品的收藏状态',
  ),
  scrollToTop(
    actionId: 'ptilo.scroll_to_top',
    label: '回到顶部',
    description: '平滑滚动当前前台列表回到顶部',
  ),
  watchLaterCurrent(
    actionId: 'ptilo.watch_later_current',
    label: '稍后再看',
    description: '将当前选中或预览作品加入/移出稍后再看',
  ),
  navigateBack(
    actionId: 'ptilo.navigate_back',
    label: '返回上一级',
    description: '关闭当前浮层、详情或返回上一个页面',
  ),
  keepCurrent(
    actionId: 'ptilo.keep_current',
    label: '留存当前作品',
    description: '切换当前选中或预览作品的本地留存（Keep）状态',
  ),
  refreshCurrent(
    actionId: 'ptilo.refresh_current',
    label: '刷新当前页面',
    description: '重新加载当前所在页面的作品列表',
  ),
  openSearch(
    actionId: 'ptilo.open_search',
    label: '打开搜索',
    description: '快速跳转到搜索页',
  ),
  openSettings(
    actionId: 'ptilo.open_settings',
    label: '打开设置',
    description: '快速跳转到 Ptilo 设置',
  );

  const PtiloGestureAction({
    required this.actionId,
    required this.label,
    required this.description,
  });

  final String actionId;
  final String label;
  final String description;

  VenireGestureActionDef toActionDef() => VenireGestureActionDef(
    actionId: actionId,
    label: label,
    description: description,
  );

  static PtiloGestureAction? fromActionId(String id) {
    for (final action in values) {
      if (action.actionId == id) return action;
    }
    return null;
  }
}

/// Ptilo 全部可绑定动作定义列表。
final List<VenireGestureActionDef> kPtiloGestureActionDefs = List.unmodifiable([
  for (final action in PtiloGestureAction.values) action.toActionDef(),
]);

/// 默认 8 项 Ptilo 手势绑定（1:1 复刻 CMP `defaultGestureEngineConfig()`）。
VenireGestureEngineConfig defaultPtiloGestureEngineConfig() =>
    VenireGestureEngineConfig(
      minScoreThreshold: 0.78,
      bindings: [
        VenireGestureCommandBinding(
          id: 'default_circle_bookmark',
          gestureId: VenireBuiltInGestureIds.circleCw,
          actionId: PtiloGestureAction.bookmarkCurrent.actionId,
          label: PtiloGestureAction.bookmarkCurrent.label,
        ),
        VenireGestureCommandBinding(
          id: 'default_chevron_right_top',
          gestureId: VenireBuiltInGestureIds.chevronRight,
          actionId: PtiloGestureAction.scrollToTop.actionId,
          label: PtiloGestureAction.scrollToTop.label,
        ),
        VenireGestureCommandBinding(
          id: 'default_v_watch_later',
          gestureId: VenireBuiltInGestureIds.vDown,
          actionId: PtiloGestureAction.watchLaterCurrent.actionId,
          label: PtiloGestureAction.watchLaterCurrent.label,
        ),
        VenireGestureCommandBinding(
          id: 'default_swipe_left_back',
          gestureId: VenireBuiltInGestureIds.swipeLeft,
          actionId: PtiloGestureAction.navigateBack.actionId,
          label: PtiloGestureAction.navigateBack.label,
        ),
        VenireGestureCommandBinding(
          id: 'default_circle_ccw_keep',
          gestureId: VenireBuiltInGestureIds.circleCcw,
          actionId: PtiloGestureAction.keepCurrent.actionId,
          label: PtiloGestureAction.keepCurrent.label,
        ),
        VenireGestureCommandBinding(
          id: 'default_check_refresh',
          gestureId: VenireBuiltInGestureIds.check,
          actionId: PtiloGestureAction.refreshCurrent.actionId,
          label: PtiloGestureAction.refreshCurrent.label,
        ),
        VenireGestureCommandBinding(
          id: 'default_l_search',
          gestureId: VenireBuiltInGestureIds.lDownRight,
          actionId: PtiloGestureAction.openSearch.actionId,
          label: PtiloGestureAction.openSearch.label,
        ),
        VenireGestureCommandBinding(
          id: 'default_z_settings',
          gestureId: VenireBuiltInGestureIds.zShape,
          actionId: PtiloGestureAction.openSettings.actionId,
          label: PtiloGestureAction.openSettings.label,
        ),
      ],
    );

/// Ptilo 手势后端适配器：
/// - 识别、预览、模板与引擎配置同步 100% 走 `PtiloCoreClient` → Rust `ptilo-gesture`；
/// - 偏好 JSON 同步写入 `PtiloSettingsStore`（自动参与设置持久化与云同步）。
final class PtiloGestureBackend implements VenireGestureBackend {
  PtiloGestureBackend({
    required this.client,
    PtiloSettingsStore? settingsStore,
  }) : _settingsStore = settingsStore;

  static const String preferencesSettingKey = 'gesture.preferencesJson';

  final PtiloCoreClient client;
  PtiloSettingsStore? _settingsStore;

  void attachSettingsStore(PtiloSettingsStore store) {
    _settingsStore = store;
  }

  @override
  Future<List<VenireGestureTemplate>> listTemplates() async {
    final templates = await client.listGestureTemplates();
    return [
      for (final t in templates)
        VenireGestureTemplate(
          id: t.id,
          displayName: t.displayName,
          symbol: t.symbol,
          isBuiltIn: t.isBuiltIn,
        ),
    ];
  }

  @override
  Future<VenireGesturePreferences?> loadPreferences() async {
    final store = _settingsStore;
    if (store != null) {
      final raw = store.stringValue(preferencesSettingKey, '');
      if (raw.trim().isNotEmpty) {
        try {
          final decoded = jsonDecode(raw);
          if (decoded is Map) {
            final prefs = VenireGesturePreferences.fromJson(
              decoded.cast<String, Object?>(),
            );
            await _syncEngineConfigToRust(prefs.engineConfig);
            return prefs;
          }
        } catch (_) {}
      }
    }
    try {
      final remoteCfg = await client.getGestureConfig();
      if (remoteCfg.isNotEmpty) {
        final cfg = VenireGestureEngineConfig.fromJson(remoteCfg);
        if (cfg.bindings.isNotEmpty || cfg.customTemplates.isNotEmpty) {
          return VenireGesturePreferences(
            enabled: store?.boolValue('gesture.enabled', true) ?? true,
            showLiveHud: store?.boolValue('gesture.showLiveHud', true) ?? true,
            activationPreset: VenireGestureActivationPreset.fromWire(
              store?.stringValue('gesture.activationPreset', ''),
            ),
            engineConfig: cfg,
          );
        }
      }
    } catch (_) {}
    return null;
  }

  @override
  Future<void> savePreferences(VenireGesturePreferences preferences) async {
    await _syncEngineConfigToRust(preferences.engineConfig);
    final store = _settingsStore;
    if (store != null) {
      await store.setValue('gesture.enabled', preferences.enabled);
      await store.setValue('gesture.showLiveHud', preferences.showLiveHud);
      await store.setValue(
        'gesture.activationPreset',
        preferences.activationPreset.wireName,
      );
      await store.setValue(
        preferencesSettingKey,
        jsonEncode(preferences.toJson()),
      );
    }
  }

  Future<void> _syncEngineConfigToRust(VenireGestureEngineConfig config) async {
    try {
      await client.setGestureConfig(config.toJson());
    } catch (_) {}
  }

  @override
  Future<VenireGesturePreviewResult> preview(
    VenireGestureStroke stroke, {
    List<String> activeScopes = const [kVenireGestureScopeGlobal],
  }) async {
    final res = await client.previewGesturePoints(
      [for (final p in stroke.points) p.toJson()],
      activeScopes: activeScopes,
    );
    return VenireGesturePreviewResult.fromJson(res);
  }

  @override
  Future<VenireGestureDispatchResult> recognize(
    VenireGestureStroke stroke, {
    List<String> activeScopes = const [kVenireGestureScopeGlobal],
  }) async {
    final res = await client.recognizeGesturePoints(
      [for (final p in stroke.points) p.toJson()],
      activeScopes: activeScopes,
    );
    return VenireGestureDispatchResult.fromJson(res);
  }
}

/// Ptilo 薄适配层：把通用 [VenireGestureCommandHost] 接到 Ptilo 的收藏、稍后再看、
/// 留存、回顶、返回、刷新、搜索与设置动作（1:1 复刻 CMP `PtiloGestureCommandLayer`）。
class PtiloGestureCommandLayer extends StatelessWidget {
  const PtiloGestureCommandLayer({
    super.key,
    required this.store,
    required this.controller,
    required this.child,
    this.activeArtwork,
    this.isReaderOpen = false,
    this.onScrollToTop,
    required this.onNavigateBack,
    required this.onRefreshCurrent,
    required this.onOpenSearch,
    required this.onOpenSettings,
    this.onShowMessage,
  });

  final VenireGestureCommandStore store;
  final PtiloWorkspaceController controller;
  final Widget child;
  final PtiloArtworkItem? activeArtwork;
  final bool isReaderOpen;
  final VoidCallback? onScrollToTop;
  final VoidCallback onNavigateBack;
  final VoidCallback onRefreshCurrent;
  final VoidCallback onOpenSearch;
  final VoidCallback onOpenSettings;
  final ValueChanged<String>? onShowMessage;

  void _notify(BuildContext context, String message) {
    if (onShowMessage != null) {
      onShowMessage!(message);
      return;
    }
    final messenger = ScaffoldMessenger.maybeOf(context);
    messenger?.hideCurrentSnackBar();
    messenger?.showSnackBar(
      SnackBar(
        content: Text(message),
        duration: const Duration(milliseconds: 1600),
      ),
    );
  }

  Future<bool> _dispatch(
    BuildContext context,
    String actionId,
    VenireGestureCommandBinding binding,
  ) async {
    final action = PtiloGestureAction.fromActionId(actionId);
    if (action == null) return false;
    switch (action) {
      case PtiloGestureAction.bookmarkCurrent:
        final target = activeArtwork;
        if (target != null) {
          final wasBookmarked = controller.bookmarkedIds.contains(target.id);
          await controller.toggleBookmark(target);
          if (context.mounted) {
            _notify(context, wasBookmarked ? '已取消收藏' : '已收藏当前作品');
          }
        } else {
          _notify(context, '请先选中或打开作品后再画圈收藏');
        }
        return true;
      case PtiloGestureAction.scrollToTop:
        onScrollToTop?.call();
        return true;
      case PtiloGestureAction.watchLaterCurrent:
        final target = activeArtwork;
        if (target != null) {
          final wasSaved = controller.watchLaterItems.any(
            (e) => e.workId == target.numericId,
          );
          await controller.toggleWatchLater(target);
          if (context.mounted) {
            _notify(context, wasSaved ? '已移出稍后再看' : '已加入稍后再看');
          }
        } else {
          _notify(context, '请先选中或打开作品后再加入稍后再看');
        }
        return true;
      case PtiloGestureAction.navigateBack:
        onNavigateBack();
        return true;
      case PtiloGestureAction.keepCurrent:
        final target = activeArtwork;
        if (target != null) {
          final wasKept =
              controller.keptIds.contains(target.numericId) ||
              controller.keptKeys.contains('${target.sourceId}:${target.id}');
          await controller.toggleKeep(target);
          if (context.mounted) {
            _notify(context, wasKept ? '已移出留存' : '已加入留存');
          }
        } else {
          _notify(context, '请先选中或打开作品后再留存');
        }
        return true;
      case PtiloGestureAction.refreshCurrent:
        onRefreshCurrent();
        return true;
      case PtiloGestureAction.openSearch:
        onOpenSearch();
        return true;
      case PtiloGestureAction.openSettings:
        onOpenSettings();
        return true;
    }
  }

  @override
  Widget build(BuildContext context) {
    final activeScopes = <String>[
      if (isReaderOpen) 'reader',
      if (activeArtwork != null) 'detail',
      kVenireGestureScopeGlobal,
    ];
    return ListenableBuilder(
      listenable: store,
      child: child,
      builder: (context, staticChild) {
        final scheme = Theme.of(context).colorScheme;
        return VenireGestureCommandHost(
          store: store,
          activeScopes: activeScopes,
          style: VenireGestureOverlayStyle(
            strokeColor: scheme.primary,
            glowColor: scheme.primary.withValues(alpha: 0.28),
            showLiveHud: store.showLiveHud,
          ),
          onDispatchAction: (actionId, binding) =>
              _dispatch(context, actionId, binding),
          child: staticChild!,
        );
      },
    );
  }
}
