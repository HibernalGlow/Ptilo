package org.nsh07.pomodoro.ui

import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf

/**
 * 搜索限定画师项：用于按单个或多个画师限定搜索范围，支持从画师页一键带入。
 */
@Immutable
data class SearchArtistFilter(
    val userId: Long,
    val name: String,
    val avatarUrl: String = ""
)

/**
 * 跨页面回调：从画师工作区或画师弹窗一键打开「限定该画师的搜索」。
 */
internal val LocalOpenArtistScopedSearch = staticCompositionLocalOf<((SearchArtistFilter) -> Unit)?> { null }
