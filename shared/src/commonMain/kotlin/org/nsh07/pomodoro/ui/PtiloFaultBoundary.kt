package org.nsh07.pomodoro.ui

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.material3.MaterialTheme.colorScheme
import androidx.compose.material3.MaterialTheme.typography
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import org.koin.core.context.GlobalContext
import org.nsh07.pomodoro.ui.theme.TomatoTheme
import org.ptilo.core.domain.PtiloFaultRegistry
import org.ptilo.core.domain.PtiloFeatureFault

/**
 * 为单个功能模块创建带 [SupervisorJob] + [PtiloFaultRegistry.coroutineExceptionHandler] 的隔离协程作用域。
 * 任意子协程失败只会记录故障，绝不取消父作用域或拖垮主应用。
 */
@Composable
fun rememberPtiloSafeScope(
    featureId: String,
    featureTitle: String,
    vararg keys: Any?,
    onError: ((PtiloFeatureFault) -> Unit)? = null
): CoroutineScope {
    val parentScope = rememberCoroutineScope()
    val safeScope = remember(parentScope, featureId, *keys) {
        val handler = PtiloFaultRegistry.coroutineExceptionHandler(
            featureId = featureId,
            featureTitle = featureTitle,
            quarantine = false,
            onError = onError
        )
        CoroutineScope(parentScope.coroutineContext + SupervisorJob(parentScope.coroutineContext[Job]) + handler)
    }
    DisposableEffect(safeScope) {
        onDispose { safeScope.cancel() }
    }
    return safeScope
}

/**
 * 安全获取 Koin 依赖：缺少绑定时返回 null 并记录故障，而不是抛出 NoBeanDefFoundException 导致整应用闪退。
 */
inline fun <reified T : Any> ptiloSafeKoinGet(featureId: String, featureTitle: String): T? {
    return try {
        GlobalContext.getOrNull()?.getOrNull<T>()
    } catch (t: Throwable) {
        PtiloFaultRegistry.recordFault(featureId, featureTitle, t, quarantine = false)
        null
    }
}

/**
 * 功能级隔离容器：
 * - 在进入组合时向 [PtiloFaultRegistry] 注册当前活跃功能边界；
 * - 若该功能因未捕获异常被隔离（quarantined），自动降级渲染 MD3E 恢复卡片，
 *   保持顶部栏、导航栏与其他全部标签页正常可用。
 */
@Composable
fun PtiloFeatureIsolator(
    featureId: String,
    featureTitle: String,
    modifier: Modifier = Modifier,
    trackAsActive: Boolean = true,
    onRetry: (() -> Unit)? = null,
    content: @Composable () -> Unit
) {
    val allFaults by PtiloFaultRegistry.faults.collectAsState()
    val fault = allFaults[featureId]

    if (trackAsActive && fault?.quarantined != true) {
        SideEffect {
            PtiloFaultRegistry.setActiveFeature(featureId, featureTitle)
        }
    }

    Box(modifier = modifier) {
        if (fault != null && fault.quarantined) {
            PtiloFaultFallbackCard(
                fault = fault,
                onRetry = {
                    PtiloFaultRegistry.clearFault(featureId)
                    onRetry?.invoke()
                },
                modifier = Modifier
                    .align(Alignment.Center)
                    .padding(20.dp)
            )
        } else {
            content()
        }
    }
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun PtiloFaultFallbackCard(
    fault: PtiloFeatureFault,
    onRetry: () -> Unit,
    modifier: Modifier = Modifier
) {
    var showDetails by remember(fault.timestampMs) { mutableStateOf(false) }

    Surface(
        shape = RoundedCornerShape(24.dp),
        color = colorScheme.surfaceContainerLow,
        border = BorderStroke(1.dp, colorScheme.error.copy(alpha = 0.35f)),
        tonalElevation = 2.dp,
        modifier = modifier.widthIn(max = 520.dp).fillMaxWidth()
    ) {
        Column(
            modifier = Modifier.padding(20.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Surface(
                shape = CircleShape,
                color = colorScheme.errorContainer,
                contentColor = colorScheme.onErrorContainer
            ) {
                Text(
                    text = "功能已安全隔离 · 其他页面可继续使用",
                    style = typography.labelMedium,
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 5.dp)
                )
            }

            Text(
                text = "「${fault.featureTitle}」暂时不可用",
                style = typography.titleLargeEmphasized,
                color = colorScheme.onSurface
            )

            Text(
                text = fault.message,
                style = typography.bodyMedium,
                color = colorScheme.onSurfaceVariant,
                maxLines = 4,
                overflow = TextOverflow.Ellipsis
            )

            Row(
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Button(
                    onClick = onRetry,
                    shape = CircleShape
                ) {
                    Text("重试恢复")
                }
                OutlinedButton(
                    onClick = { showDetails = !showDetails },
                    shape = CircleShape
                ) {
                    Text(if (showDetails) "收起详情" else "查看异常详情")
                }
            }

            AnimatedVisibility(visible = showDetails) {
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = colorScheme.surfaceContainerHighest,
                    modifier = Modifier.fillMaxWidth().heightIn(max = 220.dp)
                ) {
                    Text(
                        text = "${fault.causeClass}\n${fault.stackTrace}",
                        style = typography.bodySmall.copy(fontFamily = FontFamily.Monospace),
                        color = colorScheme.onSurfaceVariant,
                        modifier = Modifier
                            .padding(12.dp)
                            .verticalScroll(rememberScrollState())
                    )
                }
            }
        }
    }
}

@Preview(name = "故障隔离降级卡片 · 360dp", widthDp = 360, heightDp = 320)
@Composable
private fun PtiloFaultFallbackCardPreview() {
    TomatoTheme {
        Surface(Modifier.fillMaxSize()) {
            Box(Modifier.fillMaxSize().padding(16.dp), contentAlignment = Alignment.Center) {
                PtiloFaultFallbackCard(
                    fault = PtiloFeatureFault(
                        featureId = "tab:DISCOVER",
                        featureTitle = "发现",
                        message = "发现页渲染出现异常，已自动隔离以保护主程序稳定运行。",
                        causeClass = "java.lang.IllegalArgumentException",
                        stackTrace = "IllegalArgumentException: Duplicate key in LazyRow"
                    ),
                    onRetry = {}
                )
            }
        }
    }
}
