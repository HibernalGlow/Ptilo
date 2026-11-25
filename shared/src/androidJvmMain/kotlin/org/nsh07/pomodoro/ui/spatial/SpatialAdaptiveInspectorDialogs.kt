package org.nsh07.pomodoro.ui.spatial

import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.runtime.Composable
import org.nsh07.pomodoro.ui.PtiloThumbnailBarCustomizeDialog
import org.nsh07.pomodoro.ui.ViewerPageThumbsDialog
import org.ptilo.core.domain.PtiloSettings

/**
 * SpatialAdaptiveInspector 的两个独立弹层：多图全页画廊与缩略图栏自定义。
 * 从画布主体拆出，保持主文件职责单一且行数在上限之内。
 */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
internal fun SpatialAdaptiveInspectorDialogs(
    showAllPagesGallery: Boolean,
    urls: List<String>,
    activePageIndex: Int,
    settings: PtiloSettings,
    onSelectPage: (Int) -> Unit,
    onDismissGallery: () -> Unit,
    showThumbnailCustomizeDialog: Boolean,
    onUpdateSettings: (PtiloSettings) -> Unit,
    onDismissCustomize: () -> Unit
) {
    if (showAllPagesGallery && urls.size > 1) {
        ViewerPageThumbsDialog(
            urls = urls,
            currentIndex = activePageIndex,
            settings = settings,
            onSelectPage = { idx ->
                onSelectPage(idx)
                onDismissGallery()
            },
            onDismiss = onDismissGallery
        )
    }

    if (showThumbnailCustomizeDialog) {
        PtiloThumbnailBarCustomizeDialog(
            settings = settings,
            onUpdateSettings = onUpdateSettings,
            onDismiss = onDismissCustomize
        )
    }
}
