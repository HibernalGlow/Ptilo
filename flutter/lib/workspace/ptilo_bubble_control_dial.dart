import 'dart:async';

import 'package:flutter/material.dart';
import 'package:venire_design_system/venire_design_system.dart';

import 'package:ptilo_flutter/workspace/ptilo_control_dial_store.dart';

/// 气泡工作区轮盘可绑定的快捷动作。
enum PtiloBubbleDialAction {
  backOneLevel('back_one_level', '返回上一级', Icons.arrow_back_rounded),
  collapseToFeed(
    'collapse_to_feed',
    '收起为气泡',
    Icons.keyboard_arrow_down_rounded,
  ),
  toggleBubbleBar('toggle_bubble_bar', '展开气泡列表', Icons.bubble_chart_rounded),
  refresh('refresh', '刷新当前页', Icons.refresh_rounded),
  toggleFloating(
    'toggle_floating',
    '悬浮 / 全屏切换',
    Icons.picture_in_picture_alt_rounded,
  ),
  toggleLayout('toggle_layout', '切换布局', Icons.view_quilt_rounded),
  openFilter('open_filter', '筛选作品', Icons.filter_list_rounded),
  openQuickReview('open_quick_review', '快速回顾', Icons.style_rounded),
  closeBubble('close_bubble', '关闭当前气泡', Icons.close_rounded),
  none('none', '无操作', Icons.block_rounded);

  const PtiloBubbleDialAction(this.storageKey, this.label, this.icon);
  final String storageKey;
  final String label;
  final IconData icon;

  static PtiloBubbleDialAction fromStorage(
    String? raw,
    PtiloBubbleDialAction fallback,
  ) => values.firstWhere((e) => e.storageKey == raw, orElse: () => fallback);
}

/// 气泡工作区底栏 / 轮盘持久化配置（复用通用 [VenireControlDialBindings] 模型与 JSON 编解码）。
class PtiloBubbleControlConfig {
  const PtiloBubbleControlConfig({
    this.placement = VenireControlDialPlacement.auto,
    this.tapAction = PtiloBubbleDialAction.backOneLevel,
    this.radialActions = defaultRadialActions,
    this.radius = 96.0,
    this.buttonSize = 50.0,
    this.longPressDelayMs = 140,
    this.hapticsEnabled = true,
  });

  static const List<PtiloBubbleDialAction> defaultRadialActions = [
    PtiloBubbleDialAction.collapseToFeed,
    PtiloBubbleDialAction.toggleBubbleBar,
    PtiloBubbleDialAction.refresh,
    PtiloBubbleDialAction.toggleFloating,
    PtiloBubbleDialAction.closeBubble,
  ];

  static const defaults = PtiloBubbleControlConfig();

  final VenireControlDialPlacement placement;
  final PtiloBubbleDialAction tapAction;
  final List<PtiloBubbleDialAction> radialActions;
  final double radius;
  final double buttonSize;
  final int longPressDelayMs;
  final bool hapticsEnabled;

  VenireControlDialBindings<PtiloBubbleDialAction> toBindings() =>
      VenireControlDialBindings<PtiloBubbleDialAction>(
        placement: placement,
        tapAction: tapAction,
        radialActions: radialActions,
        radius: radius,
        buttonSize: buttonSize,
        longPressDelayMs: longPressDelayMs,
        hapticsEnabled: hapticsEnabled,
      );

  factory PtiloBubbleControlConfig.fromBindings(
    VenireControlDialBindings<PtiloBubbleDialAction> b,
  ) => PtiloBubbleControlConfig(
    placement: b.placement,
    tapAction: b.tapAction,
    radialActions: List<PtiloBubbleDialAction>.unmodifiable(
      b.radialActions.isEmpty
          ? defaultRadialActions
          : b.radialActions.take(VenireControlDialBindings.maxRadialSlots),
    ),
    radius: b.radius,
    buttonSize: b.buttonSize,
    longPressDelayMs: b.longPressDelayMs,
    hapticsEnabled: b.hapticsEnabled,
  );

  Map<String, Object> toJson() =>
      toBindings().toJson(encodeAction: (a) => a.storageKey);

  factory PtiloBubbleControlConfig.fromJson(Map<String, dynamic> map) =>
      PtiloBubbleControlConfig.fromBindings(
        VenireControlDialBindings.fromJson<PtiloBubbleDialAction>(
          map,
          defaults: defaults.toBindings(),
          decodeAction: PtiloBubbleDialAction.fromStorage,
          noneAction: PtiloBubbleDialAction.none,
        ),
      );
}

/// 气泡工作区轮盘配置存储：直接复用通用 [PtiloDialConfigStore]（Rust SQLite 单一真源 + 自动云同步）。
class PtiloBubbleControlConfigStore
    extends PtiloDialConfigStore<PtiloBubbleDialAction> {
  PtiloBubbleControlConfigStore._()
    : super(
        settingKey: controlConfigSettingKey,
        prefsKey: 'ptilo.bubble.control_config.v1',
        defaults: PtiloBubbleControlConfig.defaults.toBindings(),
        encodeAction: (a) => a.storageKey,
        decodeAction: PtiloBubbleDialAction.fromStorage,
        noneAction: PtiloBubbleDialAction.none,
      );

  static final instance = PtiloBubbleControlConfigStore._();
  static const controlConfigSettingKey = 'navigation.bubbleControlConfig';

  PtiloBubbleControlConfig get config =>
      PtiloBubbleControlConfig.fromBindings(bindings);

  void update(PtiloBubbleControlConfig next) =>
      updateBindings(next.toBindings());
}

/// 气泡工作区操控轮盘 / 底栏：复用 `venire_design_system` 公共 `VenireControlDial`。
/// 未传入 [bottomBarBuilder] 时，底部展开/紧凑条自动同步渲染 `tapAction` 与全部 `radialActions`。
class PtiloBubbleControlDial extends StatelessWidget {
  const PtiloBubbleControlDial({
    super.key,
    required this.config,
    required this.isPhone,
    required this.bubbleCount,
    required this.onDispatchAction,
    this.bottomBarBuilder,
    this.isActionEnabled,
    this.bottomInset = 18.0,
  });

  final PtiloBubbleControlConfig config;
  final bool isPhone;
  final int bubbleCount;
  final ValueChanged<PtiloBubbleDialAction> onDispatchAction;
  final Widget Function(BuildContext context, {required bool compactCorner})?
  bottomBarBuilder;
  final bool Function(PtiloBubbleDialAction action)? isActionEnabled;
  final double bottomInset;

  @override
  Widget build(BuildContext context) {
    return VenireControlDial<PtiloBubbleDialAction>(
      dialKey: const ValueKey('ptilo_bubble_control_dial'),
      bindings: config.toBindings(),
      isPhone: isPhone,
      thumbBadgeCount: bubbleCount,
      bottomInset: bottomInset,
      actionSpecBuilder: (action) => VenireControlDialActionSpec(
        value: action,
        label: action.label,
        icon: action.icon,
        badgeCount: action == PtiloBubbleDialAction.toggleBubbleBar
            ? bubbleCount
            : 0,
        enabled:
            action != PtiloBubbleDialAction.none &&
            (isActionEnabled?.call(action) ?? true),
        isNone: action == PtiloBubbleDialAction.none,
      ),
      onDispatchAction: onDispatchAction,
      bottomBarBuilder: bottomBarBuilder,
    );
  }
}

/// 气泡工作区轮盘自定义入口（复用公共 [VenireControlDialSettingsTile] + 统一自适应浮窗）。
class PtiloBubbleControlDialCustomizer extends StatefulWidget {
  const PtiloBubbleControlDialCustomizer({
    super.key,
    this.store,
    this.title = '气泡工作区轮盘与底栏自定义',
    this.subtitle = '选择气泡内是否使用悬浮轮盘，并自由增删与调整各气泡功能位置（最多 8 个扇叶）',
    this.keyPrefix = 'bubble_dial',
    this.showTuningControls = true,
  });

  final PtiloBubbleControlConfigStore? store;
  final String title;
  final String subtitle;
  final String keyPrefix;
  final bool showTuningControls;

  @override
  State<PtiloBubbleControlDialCustomizer> createState() =>
      _PtiloBubbleControlDialCustomizerState();
}

class _PtiloBubbleControlDialCustomizerState
    extends State<PtiloBubbleControlDialCustomizer> {
  PtiloBubbleControlConfigStore get _store =>
      widget.store ?? PtiloBubbleControlConfigStore.instance;

  @override
  void initState() {
    super.initState();
    unawaited(_store.ensureHydrated());
  }

  @override
  Widget build(BuildContext context) {
    return VenireControlDialSettingsTile<PtiloBubbleDialAction>(
      listenable: _store,
      readBindings: () => _store.bindings,
      title: widget.title,
      subtitle: widget.subtitle,
      keyPrefix: widget.keyPrefix,
      showTuningControls: widget.showTuningControls,
      useDialToggleLabel: '气泡内使用悬浮轮盘',
      useDialToggleSubtitle: '开启后移动端气泡自动使用径向轮盘操控，关闭则固定为底部操作栏',
      availableActions: PtiloBubbleDialAction.values,
      actionSpecBuilder: (action) => VenireControlDialActionSpec(
        value: action,
        label: action.label,
        icon: action.icon,
        isNone: action == PtiloBubbleDialAction.none,
      ),
      onChanged: _store.updateBindings,
      onReset: _store.reset,
    );
  }
}
