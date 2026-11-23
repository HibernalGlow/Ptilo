package org.nsh07.pomodoro.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme.colorScheme
import androidx.compose.material3.MaterialTheme.shapes
import androidx.compose.material3.MaterialTheme.typography
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.RadioButton
import androidx.compose.material3.SegmentedListItem
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import org.nsh07.pomodoro.ui.workspace.LocalWorkspaceActive
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import org.jetbrains.compose.resources.painterResource
import org.nsh07.pomodoro.ui.theme.CustomColors.listItemColors
import org.nsh07.pomodoro.ui.theme.TomatoShapeDefaults.segmentedListItemShapes
import org.ptilo.core.domain.PtiloSettings
import org.ptilo.core.domain.network.PixivNetworkMode
import org.ptilo.core.domain.network.PixivNetworkTarget
import org.ptilo.infrastructure.network.PixivNetworkFactory
import org.nsh07.pomodoro.ui.selection.PtiloDisableSelection
import org.nsh07.pomodoro.ui.selection.PtiloSelectionContainer
import tomato.shared.generated.resources.Res
import tomato.shared.generated.resources.bolt
import tomato.shared.generated.resources.globe
import tomato.shared.generated.resources.grid_view
import tomato.shared.generated.resources.keyboard_arrow_right
import tomato.shared.generated.resources.mobile_lock_portrait
import tomato.shared.generated.resources.view_day

@Composable
internal fun PtiloNetworkModeSettings(settings: PtiloSettings, onUpdate: (PtiloSettings) -> Unit) {
    var editingTarget by rememberSaveable { mutableStateOf<PixivNetworkTarget?>(null) }
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Surface(
            shape = shapes.extraLargeIncreased,
            color = colorScheme.primaryContainer,
            contentColor = colorScheme.onPrimaryContainer
        ) {
            Row(
                modifier = Modifier.fillMaxWidth().padding(16.dp),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Surface(shape = shapes.large, color = colorScheme.primary, contentColor = colorScheme.onPrimary) {
                    Box(Modifier.size(44.dp), contentAlignment = Alignment.Center) {
                        Icon(painterResource(Res.drawable.bolt), contentDescription = null)
                    }
                }
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text("连接方式", style = typography.titleLargeEmphasized, modifier = Modifier.semantics { heading() })
                    Text("点选请求类型，切换 PiPixiv 的 ECH 或 Shaft 的 QUIC。", style = typography.bodyMedium)
                }
            }
        }
        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
            PixivNetworkTarget.entries.forEachIndexed { index, target ->
                val mode = settings.pixivNetworkPolicy.modeFor(target)
                SegmentedListItem(
                    onClick = { editingTarget = target },
                    modifier = Modifier.fillMaxWidth().heightIn(min = 56.dp),
                    leadingContent = {
                        PtiloDisableSelection {
                            Icon(painterResource(target.icon), contentDescription = null)
                        }
                    },
                    content = { Text(target.displayName) },
                    supportingContent = { Text(mode.displayName, color = colorScheme.primary) },
                    trailingContent = {
                        PtiloDisableSelection {
                            Icon(painterResource(Res.drawable.keyboard_arrow_right), contentDescription = null)
                        }
                    },
                    colors = listItemColors,
                    shapes = segmentedListItemShapes(index, PixivNetworkTarget.entries.size)
                )
            }
        }
    }

    editingTarget?.takeIf { LocalWorkspaceActive.current }?.let { target ->
        PixivTransportPicker(
            target = target,
            selected = settings.pixivNetworkPolicy.modeFor(target),
            directConnect = settings.directConnect,
            onDismiss = { editingTarget = null },
            onSelect = { mode ->
                editingTarget = null
                onUpdate(settings.copy(
                    network = settings.network.copy(
                        pixivNetworkPolicy = settings.pixivNetworkPolicy.withMode(target, mode),
                    ),
                ))
            }
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun PixivTransportPicker(
    target: PixivNetworkTarget,
    selected: PixivNetworkMode,
    directConnect: Boolean,
    onDismiss: () -> Unit,
    onSelect: (PixivNetworkMode) -> Unit
) {
    val enhancedAvailable = PixivNetworkFactory.supportsEnhanced(target)
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        sheetMaxWidth = 560.dp,
        shape = shapes.extraLargeIncreased,
        containerColor = colorScheme.surfaceContainerLow
    ) {
        PixivTransportPickerContent(target, selected, directConnect, enhancedAvailable, onSelect)
    }
}

@Composable
internal fun PixivTransportPickerContent(
    target: PixivNetworkTarget,
    selected: PixivNetworkMode,
    directConnect: Boolean,
    enhancedAvailable: Boolean,
    onSelect: (PixivNetworkMode) -> Unit
) {
    Column(
        modifier = Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(start = 16.dp, end = 16.dp, bottom = 16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        PtiloSelectionContainer {
            Column(Modifier.padding(horizontal = 8.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text("${target.displayName} · 连接方式", style = typography.titleLargeEmphasized, modifier = Modifier.semantics { heading() })
                Text(target.purpose, style = typography.bodyMedium, color = colorScheme.onSurfaceVariant)
            }
        }
        Column(Modifier.selectableGroup(), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            PixivNetworkMode.entries.forEachIndexed { index, mode ->
                val unavailable = networkModeUnavailableReason(target, mode, enhancedAvailable)
                SegmentedListItem(
                    onClick = { onSelect(mode) },
                    enabled = unavailable == null,
                    selected = selected == mode,
                    modifier = Modifier.fillMaxWidth().heightIn(min = 56.dp),
                    content = { Text(mode.displayName) },
                    supportingContent = {
                        Text(
                            listOfNotNull(mode.summary(directConnect), unavailable).joinToString("\n"),
                            color = if (unavailable == null) colorScheme.onSurfaceVariant else colorScheme.onSurface
                        )
                    },
                    trailingContent = {
                        PtiloDisableSelection {
                            RadioButton(selected = selected == mode, enabled = unavailable == null, onClick = null)
                        }
                    },
                    colors = listItemColors,
                    shapes = segmentedListItemShapes(index, PixivNetworkMode.entries.size)
                )
            }
        }
    }
}

internal fun networkModeUnavailableReason(
    target: PixivNetworkTarget,
    mode: PixivNetworkMode,
    enhancedAvailable: Boolean
): String? = when (mode) {
    PixivNetworkMode.ENHANCED -> when {
        target == PixivNetworkTarget.IMAGE -> "此请求暂不支持 ECH。"
        !enhancedAvailable -> "当前平台未能启动 ECH 后端。"
        else -> null
    }
    PixivNetworkMode.QUIC -> if (target == PixivNetworkTarget.IMAGE) "图片请求不支持 QUIC。" else null
    else -> null
}

private val PixivNetworkTarget.icon
    get() = when (this) {
        PixivNetworkTarget.APP_API -> Res.drawable.view_day
        PixivNetworkTarget.OAUTH -> Res.drawable.mobile_lock_portrait
        PixivNetworkTarget.WEB -> Res.drawable.globe
        PixivNetworkTarget.IMAGE -> Res.drawable.grid_view
    }

private val PixivNetworkTarget.purpose
    get() = when (this) {
        PixivNetworkTarget.APP_API -> "作品详情、推荐和收藏等 Pixiv 应用请求"
        PixivNetworkTarget.OAUTH -> "登录后的令牌交换与刷新"
        PixivNetworkTarget.WEB -> "使用 Pixiv 网页接口的请求"
        PixivNetworkTarget.IMAGE -> "缩略图与原图的下载请求"
    }

private fun PixivNetworkMode.summary(directConnect: Boolean): String = when (this) {
    PixivNetworkMode.AUTO -> if (directConnect) "直连已开启，按请求自动选择可用传输。" else "直连已关闭，使用标准 HTTPS。"
    PixivNetworkMode.ENHANCED -> "PiPixiv 路线 · 要求服务端接受加密握手。"
    PixivNetworkMode.QUIC -> "Shaft 路线 · 优先尝试 HTTP/3，不可用时回退。"
    PixivNetworkMode.COMPATIBLE -> "通过自定义 DNS 直连，仍验证 HTTPS 证书。"
    PixivNetworkMode.STANDARD -> "不启用特殊直连策略。"
}
