package org.nsh07.pomodoro.ui

import androidx.compose.foundation.layout.Box
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.layout
import androidx.compose.ui.zIndex
import org.nsh07.pomodoro.ui.source.PtiloArtworkItem
import org.nsh07.pomodoro.ui.source.toPtiloArtworkItem
import org.nsh07.pomodoro.ui.workspace.ArtistWorkspace
import org.nsh07.pomodoro.ui.workspace.LocalWorkspaceActive
import org.nsh07.pomodoro.ui.workspace.SpecialPanelDetail

/**
 * 详情标签页 / 返回栈保活容器：
 * - [visible] == true 时正常测量、布局、绘制并透传前台激活态；
 * - [visible] == false 时保留在 Compose 组合树中（滚动位置、展开态、相关推荐与画师作品均不重载），
 *   仅跳过测量与绘制并将 [LocalWorkspaceActive] 置为 false，避免后台标签拦截按键/返回键或空转弹幕帧循环；
 * - 只有当对应标签页或历史项被显式关闭/出栈时才退出组合并释放资源。
 */
@Composable
internal fun PtiloKeepAliveDetailSlot(
    visible: Boolean,
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit
) {
    val parentActive = LocalWorkspaceActive.current
    CompositionLocalProvider(LocalWorkspaceActive provides (parentActive && visible)) {
        Box(
            modifier = modifier
                .zIndex(if (visible) 1f else -1f)
                .layout { measurable, constraints ->
                    if (!visible) {
                        layout(0, 0) {}
                    } else {
                        val placeable = measurable.measure(constraints)
                        layout(placeable.width, placeable.height) {
                            placeable.place(0, 0)
                        }
                    }
                }
        ) {
            content()
        }
    }
}

/** 解析画师工作区当前所有存活的插画详情标签页（兼容仅填充 artworkTabs 的调用方）。 */
internal fun resolveKeepAliveArtworkTabs(workspace: ArtistWorkspace): List<PtiloArtworkItem> {
    if (workspace.artworkItemTabs.isNotEmpty()) {
        return workspace.artworkItemTabs.distinctBy { it.key }
    }
    return workspace.artworkTabs.map { it.toPtiloArtworkItem() }.distinctBy { it.key }
}

/** 解析特殊面板气泡内当前详情返回栈中的所有存活条目（按 MediaKey / novelId 去重）。 */
internal fun resolveKeepAliveSpecialDetails(workspace: ArtistWorkspace): List<SpecialPanelDetail> {
    val result = mutableListOf<SpecialPanelDetail>()
    val seen = mutableSetOf<String>()
    fun append(detail: SpecialPanelDetail) {
        val key = specialPanelDetailKey(detail)
        if (seen.add(key)) {
            result.add(detail)
        } else {
            val idx = result.indexOfFirst { specialPanelDetailKey(it) == key }
            if (idx >= 0) result[idx] = detail
        }
    }
    workspace.specialPanelDetailHistory.forEach(::append)
    workspace.specialPanelDetail?.let(::append)
    return result
}

internal fun specialPanelDetailKey(detail: SpecialPanelDetail): String = when (detail) {
    is SpecialPanelDetail.Illust -> "illust:${detail.item.key}"
    is SpecialPanelDetail.Novel -> "novel:${detail.work.id}"
}
