package org.nsh07.pomodoro.ui

import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import org.jetbrains.compose.resources.painterResource
import org.ptilo.core.domain.PtiloSettings
import tomato.shared.generated.resources.Res
import tomato.shared.generated.resources.info

/**
 * 顶级系统返回键与退出前二次确认弹窗（从 PtiloPixivPanel 抽离，职责单一）：
 * - 处理「我的」子页返回、顶栏临时入口（搜索 / 下载 / 设置）返回以及主界面退出二次确认。
 */
@Composable
internal fun PtiloMainBackHandlers(
    activeTab: PtiloTab,
    visibleTabs: List<PtiloTab>,
    meSubDest: MeSubDestination,
    settings: PtiloSettings,
    hasModalOverlay: Boolean,
    showExitConfirmDialog: Boolean,
    onPopMeSub: () -> Unit,
    onPopQuickTopBarPage: () -> Unit,
    onRequestExitConfirm: () -> Unit,
    onDismissExitConfirm: () -> Unit,
    onExitApp: () -> Unit
) {
    val strings = LocalPtiloStrings.current
    val isInMeSub = activeTab == PtiloTab.ME && meSubDest != MeSubDestination.ROOT
    val isInTopBarPage = (activeTab == PtiloTab.SEARCH || activeTab == PtiloTab.DOWNLOADS || activeTab == PtiloTab.SETTINGS) &&
        activeTab !in visibleTabs

    PtiloPlatformBackHandler(
        enabled = isInMeSub,
        predictiveEnabled = settings.predictiveBackEnabled,
        onBack = onPopMeSub
    )

    PtiloPlatformBackHandler(
        enabled = isInTopBarPage,
        predictiveEnabled = settings.predictiveBackEnabled,
        onBack = onPopQuickTopBarPage
    )

    val hasActiveChild = showExitConfirmDialog || hasModalOverlay || isInMeSub || isInTopBarPage
    PtiloPlatformBackHandler(
        enabled = !hasActiveChild && settings.confirmExitEnabled,
        predictiveEnabled = settings.predictiveBackEnabled,
        onBack = onRequestExitConfirm
    )

    if (showExitConfirmDialog) {
        AlertDialog(
            onDismissRequest = onDismissExitConfirm,
            icon = { Icon(painterResource(Res.drawable.info), contentDescription = null, tint = MaterialTheme.colorScheme.primary) },
            title = { Text(strings.confirmExitDialogTitle) },
            text = { Text(strings.confirmExitDialogMessage) },
            confirmButton = {
                TextButton(
                    onClick = {
                        onDismissExitConfirm()
                        onExitApp()
                    }
                ) {
                    Text(strings.confirmExitDialogConfirm, color = MaterialTheme.colorScheme.error)
                }
            },
            dismissButton = {
                TextButton(onClick = onDismissExitConfirm) {
                    Text(strings.confirmExitDialogDismiss)
                }
            }
        )
    }
}
