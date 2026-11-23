package org.nsh07.pomodoro.ui

import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties

/**
 * 高频弹窗的统一外壳：
 * - 统一挂载 [expressiveDialogEntrance]，弹窗打开时按 M3 Expressive 弹性缩放 + 位移 + 淡入浮现；
 * - 统一继承全局 reducedMotion 降级（见 [LocalPtiloReducedMotion]），开启减弱动态效果后自动跳过入场动画；
 * - 调用方只在内容根容器上应用传入的 [content] 修饰符，避免各弹窗各写一套入场参数。
 *
 * 用法：
 * ```
 * PtiloExpressiveDialog(onDismissRequest = onDismiss) { entrance ->
 *     Surface(modifier = Modifier.widthIn(max = 520.dp).then(entrance)) { ... }
 * }
 * ```
 */
@Composable
fun PtiloExpressiveDialog(
    onDismissRequest: () -> Unit,
    properties: DialogProperties = DialogProperties(),
    content: @Composable (Modifier) -> Unit
) {
    Dialog(onDismissRequest = onDismissRequest, properties = properties) {
        content(Modifier.expressiveDialogEntrance())
    }
}
