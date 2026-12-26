import 'package:flutter/material.dart';
import 'package:venire_workspace_bubbles/venire_workspace_bubbles.dart';
import 'package:venire_design_system/venire_design_system.dart';

/// 1:1 复刻原版 `PtiloSpecialPanelBubbleActions.kt`：
/// - 位于常规 Tab / 子页 / 弹窗且支持气泡挂起时展示「转为悬浮气泡」按钮；
/// - 位于气泡宿主内时展示「悬浮台↔全屏切换」「收起为气泡」「关闭」动作组
///   （当宿主悬浮台顶部条已接管窗口动作时可经由 [hideWhenFloatingHosted] 自动隐藏避免重复）。
class PtiloSpecialPanelBubbleActions extends StatelessWidget {
  const PtiloSpecialPanelBubbleActions({
    super.key,
    this.onPopOutToBubble,
    this.onMinimizeBubble,
    this.onCloseBubble,
    this.onToggleFloating,
    this.isFloating = false,
    this.hideWhenFloatingHosted = true,
    this.buttonSize = 36,
  });

  final VoidCallback? onPopOutToBubble;
  final VoidCallback? onMinimizeBubble;
  final VoidCallback? onCloseBubble;
  final VoidCallback? onToggleFloating;
  final bool isFloating;
  final bool hideWhenFloatingHosted;
  final double buttonSize;

  @override
  Widget build(BuildContext context) {
    final inBubble = onMinimizeBubble != null || onCloseBubble != null;
    if (!inBubble && onPopOutToBubble == null) return const SizedBox.shrink();
    final hosted = WorkspaceStageScope.maybeOf(context)?.hostsWindowActions ?? false;
    if (inBubble && (isFloating || hosted) && hideWhenFloatingHosted) {
      return const SizedBox.shrink();
    }

    final items = <ConnectedButtonItem>[
      if (inBubble) ...[
        if (onToggleFloating != null)
          ConnectedButtonItem(
            key: const ValueKey('special_panel_toggle_floating'),
            tooltip: isFloating ? '切换为独占全屏' : '切换为悬浮台',
            onPressed: onToggleFloating,
            icon: VenireAutoGlyphIcon.fromIconData(isFloating
                  ? Icons.open_in_full_rounded
                  : Icons.picture_in_picture_alt_rounded),
          ),
        if (onMinimizeBubble != null)
          ConnectedButtonItem(
            key: const ValueKey('special_panel_minimize_bubble'),
            tooltip: '收起为气泡',
            onPressed: onMinimizeBubble,
            icon: const GlyphIcon(AppGlyphs.chevronDown),
          ),
        if (onCloseBubble != null)
          ConnectedButtonItem(
            key: const ValueKey('special_panel_close_bubble'),
            tooltip: '关闭',
            onPressed: onCloseBubble,
            icon: const GlyphIcon(AppGlyphs.close),
          ),
      ] else if (onPopOutToBubble != null)
        ConnectedButtonItem(
          key: const ValueKey('special_panel_pop_out_bubble'),
          tooltip: '转为悬浮气泡',
          onPressed: onPopOutToBubble,
          icon: const GlyphIcon(AppGlyphs.pip),
        ),
    ];

    return ConnectedButtonGroup(
      size: ConnectedButtonSize.s,
      height: buttonSize,
      items: items,
    );
  }
}
