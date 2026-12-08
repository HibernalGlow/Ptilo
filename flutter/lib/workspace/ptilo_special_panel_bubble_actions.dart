import 'package:flutter/material.dart';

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
    if (inBubble && isFloating && hideWhenFloatingHosted) {
      return const SizedBox.shrink();
    }

    final buttonStyle = IconButton.styleFrom(
      fixedSize: Size.square(buttonSize),
      minimumSize: Size.zero,
      padding: EdgeInsets.zero,
      visualDensity: VisualDensity.compact,
      tapTargetSize: MaterialTapTargetSize.shrinkWrap,
    );

    return Row(
      mainAxisSize: MainAxisSize.min,
      children: [
        if (inBubble) ...[
          if (onToggleFloating != null) ...[
            IconButton.filledTonal(
              key: const ValueKey('special_panel_toggle_floating'),
              style: buttonStyle,
              tooltip: isFloating ? '切换为独占全屏' : '切换为悬浮台',
              onPressed: onToggleFloating,
              icon: Icon(
                isFloating
                    ? Icons.open_in_full_rounded
                    : Icons.picture_in_picture_alt_rounded,
                size: 18,
              ),
            ),
            const SizedBox(width: 6),
          ],
          if (onMinimizeBubble != null) ...[
            IconButton.filledTonal(
              key: const ValueKey('special_panel_minimize_bubble'),
              style: buttonStyle,
              tooltip: '收起为气泡',
              onPressed: onMinimizeBubble,
              icon: const Icon(Icons.keyboard_arrow_down_rounded, size: 19),
            ),
            const SizedBox(width: 6),
          ],
          if (onCloseBubble != null)
            IconButton.filledTonal(
              key: const ValueKey('special_panel_close_bubble'),
              style: buttonStyle,
              tooltip: '关闭',
              onPressed: onCloseBubble,
              icon: const Icon(Icons.close_rounded, size: 18),
            ),
        ] else if (onPopOutToBubble != null)
          IconButton.filledTonal(
            key: const ValueKey('special_panel_pop_out_bubble'),
            style: buttonStyle,
            tooltip: '转为悬浮气泡',
            onPressed: onPopOutToBubble,
            icon: const Icon(Icons.picture_in_picture_alt_rounded, size: 18),
          ),
      ],
    );
  }
}
