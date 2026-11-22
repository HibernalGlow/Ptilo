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
import org.ptilo.core.inputbindings.OperationBindings
import org.ptilo.core.inputbindings.radial.RadialConfig
import org.ptilo.core.inputbindings.radial.decodeRadialConfig
import org.ptilo.core.inputbindings.radial.defaultRadialConfig
import org.ptilo.core.inputbindings.radial.isRadialConfigValid
import org.ptilo.core.domain.ImageReaderMode
import org.ptilo.core.domain.ReaderBindingPreset
import org.ptilo.reader.PtiloReader
import org.ptilo.reader.ReaderMode
import org.ptilo.reader.ReaderPage
import org.ptilo.reader.ReaderTokens
import org.ptilo.reader.bindings.ReaderActionDispatcher
import org.ptilo.reader.bindings.ReaderBindingDefaults
import org.ptilo.reader.bindings.ReaderCommand
import org.ptilo.reader.bindings.ReadingDirection
import org.ptilo.reader.rememberReaderState

internal fun ImageReaderMode.toReaderMode(): ReaderMode = when (this) {
    ImageReaderMode.PAGED -> ReaderMode.Paged
    ImageReaderMode.ADAPTIVE -> ReaderMode.Adaptive
    ImageReaderMode.ENGINE -> ReaderMode.Engine
}

internal fun ReaderBindingPreset.toReaderPreset() = when (this) {
    ReaderBindingPreset.DEFAULT -> org.ptilo.reader.bindings.ReaderBindingPreset.Default
    ReaderBindingPreset.RIGHT_HANDED -> org.ptilo.reader.bindings.ReaderBindingPreset.RightHanded
    ReaderBindingPreset.LEFT_HANDED -> org.ptilo.reader.bindings.ReaderBindingPreset.LeftHanded
}

/**
 * Compatibility adapter for the reusable [PtiloReader].
 *
 * The reader itself lives in the independent `:reader` module. This wrapper keeps
 * the original call-site signature (URL list + index-based image slot) so existing
 * inspectors do not need to change, and maps the app's [ReaderMode] preference to
 * the reader component.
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
    bindingPreset: ReaderBindingPreset = ReaderBindingPreset.DEFAULT,
    readingDirection: Int = 1,
    bindingsJson: String = "",
    radialJson: String = "",
    onCommand: (ReaderCommand) -> Unit = {},
    image: @Composable (index: Int, modifier: Modifier) -> Unit
) {
    if (urls.isEmpty()) return

    val pages = remember(urls) {
        urls.mapIndexed { index, url -> ReaderPage(id = index.toString(), source = url) }
    }
    val state = rememberReaderState(initialMode = mode, initialFocusedPage = initialPage)
    LaunchedEffect(mode) { state.setMode(mode) }

    // Operation bindings: a custom JSON package wins; blank/invalid falls back to the preset.
    val dispatcher = remember(bindingPreset, readingDirection, bindingsJson) {
        val config = if (bindingsJson.isBlank()) {
            ReaderBindingDefaults.config(bindingPreset.toReaderPreset())
        } else {
            runCatching { OperationBindings.decode(bindingsJson).also(OperationBindings::validate) }
                .getOrElse { ReaderBindingDefaults.config(bindingPreset.toReaderPreset()) }
        }
        ReaderActionDispatcher(
            config = config,
            readingDirection = ReadingDirection.fromReadMode(readingDirection),
        )
    }
    val radialConfig: RadialConfig = remember(radialJson) {
        if (radialJson.isBlank()) defaultRadialConfig()
        else runCatching { decodeRadialConfig(radialJson).takeIf(::isRadialConfigValid) }
            .getOrNull() ?: defaultRadialConfig()
    }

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
        ),
        onCurrentPageChange = onCurrentPageChange,
        dispatcher = dispatcher,
        onCommand = onCommand,
        readingDirection = readingDirection,
        radialConfig = radialConfig,
    )
}
