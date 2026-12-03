package org.ptilo.reader

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme.shapes
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/**
 * Visual tokens a host can override to fit another theme. Null [itemShape] means
 * "use the host MaterialTheme shape", so the reader does not hard-code a skin.
 */
data class ReaderTokens(
    val gap: Dp = ReaderDefaults.Gap,
    val targetColumnWidth: Dp = ReaderDefaults.TargetColumnWidth,
    val maxColumns: Int = ReaderDefaults.MaxColumns,
    val itemSpacing: Dp = 8.dp,
    val itemBackground: Color = Color.Transparent,
    val itemShape: Shape? = null,
    val showPageDots: Boolean = true,
)

/**
 * A reusable image reader with two presentation modes (Paged, Adaptive).
 * Kototoro engine placement and operation bindings are commented out for now.
 */
@Composable
fun PtiloReader(
    pages: List<ReaderPage>,
    onOpenPage: (index: Int) -> Unit,
    image: @Composable (index: Int, modifier: Modifier) -> Unit,
    modifier: Modifier = Modifier,
    state: ReaderState = rememberReaderState(),
    initialPage: Int = 0,
    contentDescription: (index: Int) -> String = { "" },
    tokens: ReaderTokens = ReaderTokens(),
    onCurrentPageChange: (Int) -> Unit = {},
    dispatcher: Any? = null,
    onCommand: (Any) -> Unit = {},
    readingDirection: Int = 1,
    radialConfig: Any? = null,
    onLongClick: (() -> Unit)? = null,
) {
    if (pages.isEmpty()) return

    val shape = tokens.itemShape ?: shapes.largeIncreased

    Box(modifier = Modifier.fillMaxSize()) {
        when (state.mode) {
            ReaderMode.Paged -> PagedImageStrip(
                pages = pages,
                onOpen = onOpenPage,
                modifier = modifier,
                initialPage = initialPage,
                contentDescription = contentDescription,
                onCurrentPageChange = { page ->
                    state.focus(page)
                    onCurrentPageChange(page)
                },
                itemShape = shape,
                itemBackground = tokens.itemBackground,
                itemSpacing = tokens.itemSpacing,
                showPageDots = tokens.showPageDots,
                onLongClick = onLongClick,
                image = image,
            )

            ReaderMode.Adaptive -> AdaptiveImageGrid(
                pages = pages,
                tokens = tokens,
                onOpen = onOpenPage,
                modifier = modifier,
                contentDescription = contentDescription,
                itemShape = shape,
                image = image,
            )

            /*
             * Kototoro 引擎布局与操作绑定系统暂时停用，保留源码以备后续恢复。
             *
            ReaderMode.Engine -> EngineImageStrip(...)
            */
        }
    }
}
