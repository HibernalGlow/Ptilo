package org.ptilo.reader

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme.shapes
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import org.ptilo.core.inputbindings.radial.RadialConfig
import org.ptilo.reader.bindings.RadialMenuOverlay
import org.ptilo.reader.bindings.ReaderActionDispatcher
import org.ptilo.reader.bindings.ReaderCommand
import org.ptilo.reader.bindings.ReadingDirection
import org.ptilo.reader.bindings.readerKeyInput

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
)

/**
 * A reusable image reader with two presentation modes.
 *
 * The component owns no networking and no image decoding: the host supplies a
 * rendering slot and receives [onOpenPage] when a page is chosen. The active
 * [ReaderMode] is read from [state], so hosts can switch modes without
 * recreating the component.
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
    dispatcher: ReaderActionDispatcher? = null,
    onCommand: (ReaderCommand) -> Unit = {},
    readingDirection: Int = 1,
    radialConfig: RadialConfig? = null,
) {
    if (pages.isEmpty()) return

    // A radial command opens the in-component overlay instead of reaching the host.
    var radialOpen by remember { mutableStateOf(false) }
    val handleCommand: (ReaderCommand) -> Unit = { command ->
        if (command == ReaderCommand.OpenRadial && radialConfig != null && dispatcher != null) {
            radialOpen = true
        } else {
            onCommand(command)
        }
    }

    val boundModifier = modifier.readerKeyInput(dispatcher, handleCommand)
    val shape = tokens.itemShape ?: shapes.largeIncreased

    Box(modifier = Modifier.fillMaxSize()) {
        when (state.mode) {
            ReaderMode.Paged -> PagedImageStrip(
                pages = pages,
                onOpen = onOpenPage,
                modifier = boundModifier,
                initialPage = initialPage,
                contentDescription = contentDescription,
                onCurrentPageChange = { page ->
                    state.focus(page)
                    onCurrentPageChange(page)
                },
                itemShape = shape,
                itemBackground = tokens.itemBackground,
                itemSpacing = tokens.itemSpacing,
                image = image,
            )

            ReaderMode.Adaptive -> AdaptiveImageGrid(
                pages = pages,
                tokens = tokens,
                onOpen = onOpenPage,
                modifier = boundModifier,
                contentDescription = contentDescription,
                itemShape = shape,
                image = image,
            )

            ReaderMode.Engine -> EngineImageStrip(
                pages = pages,
                onOpen = onOpenPage,
                modifier = boundModifier,
                initialPage = initialPage,
                direction = ReadingDirection.fromReadMode(readingDirection),
                contentDescription = contentDescription,
                onCurrentPageChange = { page ->
                    state.focus(page)
                    onCurrentPageChange(page)
                },
                image = image,
            )
        }

        if (radialOpen && radialConfig != null && dispatcher != null) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .align(Alignment.Center),
                contentAlignment = Alignment.Center,
            ) {
                RadialMenuOverlay(
                    config = radialConfig,
                    dispatcher = dispatcher,
                    onCommand = onCommand,
                    onDismiss = { radialOpen = false },
                )
            }
        }
    }
}
