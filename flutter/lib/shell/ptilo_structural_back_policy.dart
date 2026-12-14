import 'package:flutter/widgets.dart';
import 'package:venire_workspace_bubbles/venire_workspace_bubbles.dart';

/// 1:1 对齐 Ptilo `PtiloStructuralNavigation.kt`（`9eeadb18a` + `23412a3f5`）的结构化返回动作。
enum PtiloStructuralBackAction {
  collapseBubbleBar,
  navigateBackInWorkspace,
  closeModalDetail,
  closeQuickHub,
  closeRecommendR18,
  popTab,
  confirmExit,
}

/// 按严格前台优先级解析结构化返回行为：
/// 1. 展开态气泡栏（`BubbleBarVisualState.expanded`）：必须排在聚焦工作区之前，
///    防止用户在聚焦工作区内展开气泡条后按返回键越级退掉背后工作区；
/// 2. 聚焦工作区（`isWorkspaceFocused`）：内部若打开了局部详情（如特殊面板内点开作品详情），
///    `navigateBackInWorkspace()` 只关闭局部详情并保留面板保活状态，不把整个工作区一起退场；
/// 3. 主界面模态详情页（`hasModalDetail`）：关闭详情回到信息流；
/// 4. 子页和临时入口，最后才允许确认退出。
PtiloStructuralBackAction? resolvePtiloStructuralBackAction({
  required BubbleBarVisualState bubbleBarState,
  required bool isWorkspaceFocused,
  required bool hasModalDetail,
  required bool hasQuickHub,
  required bool hasRecommendR18,
  required bool hasTabHistory,
  required bool confirmExitEnabled,
}) {
  if (hasQuickHub) return PtiloStructuralBackAction.closeQuickHub;
  if (bubbleBarState == BubbleBarVisualState.expanded) {
    return PtiloStructuralBackAction.collapseBubbleBar;
  }
  if (isWorkspaceFocused) {
    return PtiloStructuralBackAction.navigateBackInWorkspace;
  }
  if (hasModalDetail) {
    return PtiloStructuralBackAction.closeModalDetail;
  }
  if (hasRecommendR18) return PtiloStructuralBackAction.closeRecommendR18;
  if (hasTabHistory) return PtiloStructuralBackAction.popTab;
  if (confirmExitEnabled) return PtiloStructuralBackAction.confirmExit;
  return null;
}

/// Inline children share the workspace's ModalRoute. Both PopScope entries
/// receive a rejected pop, so the child claims that event before the workspace
/// dispatches its fallback action in a microtask.
class PtiloNestedBackScope extends InheritedWidget {
  const PtiloNestedBackScope({
    super.key,
    required this.onConsume,
    required super.child,
  });

  final VoidCallback onConsume;

  static void consume(BuildContext context) => context
      .getInheritedWidgetOfExactType<PtiloNestedBackScope>()
      ?.onConsume();

  @override
  bool updateShouldNotify(PtiloNestedBackScope oldWidget) =>
      onConsume != oldWidget.onConsume;
}

/// 气泡内局部详情覆盖背景控件时，背景自身的系统返回/预测返回必须让位：
/// 返回键应先逐级弹出详情，而不是被背景搜索页/设置页抢去退回面板首页。
class PtiloCoveredSurfaceBackScope extends InheritedWidget {
  const PtiloCoveredSurfaceBackScope({
    super.key,
    required this.covered,
    required super.child,
  });

  final bool covered;

  static bool coveredOf(BuildContext context) =>
      context
          .dependOnInheritedWidgetOfExactType<PtiloCoveredSurfaceBackScope>()
          ?.covered ??
      false;

  @override
  bool updateShouldNotify(PtiloCoveredSurfaceBackScope oldWidget) =>
      covered != oldWidget.covered;
}
