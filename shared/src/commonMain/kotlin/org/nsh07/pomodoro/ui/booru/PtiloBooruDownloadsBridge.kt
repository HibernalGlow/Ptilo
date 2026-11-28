package org.nsh07.pomodoro.ui.booru

import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.Dp
import org.ptilo.core.domain.PtiloSettings

/**
 * Booru 下载队列统计摘要，供主「下载中心」顶部三联指标卡与来源筛选计数统一聚合。
 */
internal data class BooruDownloadSummary(
    val total: Int = 0,
    val running: Int = 0,
    val completed: Int = 0,
    val failed: Int = 0
)

@Composable
internal expect fun rememberBooruDownloadSummary(settings: PtiloSettings): BooruDownloadSummary

/**
 * 跨平台桥接：将 Room 持久化 + HTTP Range 断点续传的 Booru 下载队列无缝并入 Ptilo 主「下载中心」页面。
 */
@Composable
internal expect fun PtiloBooruDownloadsPanel(
    settings: PtiloSettings,
    filterIndex: Int,
    bottomPadding: Dp,
    modifier: Modifier = Modifier
)
