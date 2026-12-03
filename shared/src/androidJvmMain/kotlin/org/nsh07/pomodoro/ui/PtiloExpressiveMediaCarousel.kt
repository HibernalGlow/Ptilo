package org.nsh07.pomodoro.ui

import androidx.compose.material3.MaterialTheme.shapes
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import org.ptilo.core.domain.ImageReaderMode
import org.ptilo.core.domain.ReaderBindingPreset
import org.ptilo.reader.PtiloReader
import org.ptilo.reader.ReaderMode
import org.ptilo.reader.ReaderPage
import org.ptilo.reader.ReaderTokens
import org.ptilo.reader.rememberReaderState

internal fun ImageReaderMode.toReaderMode(): ReaderMode = when (this) {
    ImageReaderMode.PAGED -> ReaderMode.Paged
    ImageReaderMode.ADAPTIVE -> ReaderMode.Adaptive
    ImageReaderMode.ENGINE -> ReaderMode.Paged // Kototoro engine commented out; fallback to default Paged
}

internal fun ReaderBindingPreset.toReaderPreset(): Any? = null

/** 聚焦页宽度占可视宽度的比例；左右各留出空间给相邻页露边。 */
const val FOCUSED_PAGE_FRACTION = 0.80f

/**
 * 默认多图浏览条：
 * - 详情页多图使用原生 M3E HorizontalMultiBrowseCarousel 降低切页门槛；
 * - Kototoro 阅读器引擎与 Rossi 操作绑定系统已注释停用。
 */
@Composable
internal fun ExpressiveMediaCarousel(
    urls: List<String>,
    onOpen: (index: Int) -> Unit,
    modifier: Modifier = Modifier,
    initialPage: Int = 0,
    contentDescription: (index: Int) -> String = { "" },
    onCurrentPageChange: (Int) -> Unit = {},
    mode: ReaderMode = ReaderMode.Paged,
    itemShape: Shape = shapes.largeIncreased,
    itemBackground: Color = Color.Transparent,
    itemSpacing: Dp = 8.dp,
    showPageDots: Boolean = true,
    bindingPreset: ReaderBindingPreset = ReaderBindingPreset.DEFAULT,
    readingDirection: Int = 1,
    bindingsJson: String = "",
    radialJson: String = "",
    onCommand: ((Any) -> Unit)? = null,
    onLongClick: (() -> Unit)? = null,
    image: @Composable (index: Int, modifier: Modifier) -> Unit
) {
    if (urls.isEmpty()) return

    val pages = remember(urls) {
        urls.mapIndexed { index, url -> ReaderPage(id = index.toString(), source = url) }
    }
    val state = rememberReaderState(initialMode = mode, initialFocusedPage = initialPage)
    LaunchedEffect(mode) { state.setMode(mode) }

    /*
     * 操作绑定系统与轮盘快捷键已注释停用：
     * ReaderActionDispatcher / RadialMenuOverlay commented out.
     */

    PtiloReader(
        pages = pages,
        onOpenPage = onOpen,
        image = image,
        modifier = modifier,
        state = state,
        initialPage = initialPage,
        contentDescription = contentDescription,
        tokens = ReaderTokens(
            itemShape = itemShape,
            itemBackground = itemBackground,
            itemSpacing = itemSpacing,
            showPageDots = showPageDots,
        ),
        onCurrentPageChange = onCurrentPageChange,
        readingDirection = readingDirection,
        onLongClick = onLongClick,
    )
}
