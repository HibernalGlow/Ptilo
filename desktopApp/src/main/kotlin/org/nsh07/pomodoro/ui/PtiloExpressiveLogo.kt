package org.nsh07.pomodoro.ui

import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.size
import androidx.compose.material3.MaterialTheme.colorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.painter.BitmapPainter
import androidx.compose.ui.graphics.painter.Painter
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.graphics.toComposeImageBitmap
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import org.jetbrains.skia.Data
import org.jetbrains.skia.Surface
import org.jetbrains.skia.svg.SVGDOM
import org.jetbrains.skia.svg.SVGLength
import org.jetbrains.skia.svg.SVGLengthUnit
import kotlin.math.roundToInt

private object PtiloSvgLoader {
    private val rawSvg: String by lazy {
        PtiloSvgLoader::class.java.classLoader
            ?.getResourceAsStream("ptilo_icon.svg")
            ?.bufferedReader()
            ?.use { it.readText() }
            .orEmpty()
    }

    private fun Color.toHexRgb(): String {
        val rgb = toArgb() and 0x00FFFFFF
        return "#%06X".format(rgb)
    }

    fun render(
        pxSize: Int,
        primaryColor: Color? = null,
        tertiaryColor: Color? = null,
        starAccentColor: Color? = null
    ): ImageBitmap? {
        if (rawSvg.isBlank()) return null
        val size = pxSize.coerceIn(32, 1024)
        val themedSvg = buildString {
            var content = rawSvg
            if (primaryColor != null) {
                content = content.replace("#6B5CE7", primaryColor.toHexRgb())
            }
            if (tertiaryColor != null) {
                content = content.replace("#9A8CFF", tertiaryColor.toHexRgb())
            }
            if (starAccentColor != null) {
                content = content.replace("#C8F0FF", starAccentColor.toHexRgb())
            }
            append(content)
        }
        return runCatching {
            val dom = SVGDOM(Data.makeFromBytes(themedSvg.toByteArray(Charsets.UTF_8)))
            dom.root?.apply {
                width = SVGLength(size.toFloat(), SVGLengthUnit.PX)
                height = SVGLength(size.toFloat(), SVGLengthUnit.PX)
            }
            val surface = Surface.makeRasterN32Premul(size, size)
            dom.render(surface.canvas)
            surface.makeImageSnapshot().toComposeImageBitmap()
        }.getOrNull()
    }
}

/**
 * 提供给桌面 `Window(icon = ...)` 使用的原生 SVG 渲染 Painter。
 */
@Composable
fun rememberPtiloWindowIconPainter(): Painter? {
    val bmp = remember { PtiloSvgLoader.render(pxSize = 256) }
    return remember(bmp) { bmp?.let { BitmapPainter(it) } }
}

/**
 * Ptilo Material 3 Expressive SVG 图标组件：
 * 直接加载 `desktopApp/src/main/resources/ptilo_icon.svg`（与仓库根目录 `assets/ptilo_icon.svg` 同源），
 * 使用 Skia SVGDOM 矢量渲染，并可随 Tomato 动态主题色实时适配。
 */
@Composable
fun PtiloExpressiveLogo(
    modifier: Modifier = Modifier,
    size: Dp = 64.dp,
    useDynamicColors: Boolean = true
) {
    val density = LocalDensity.current
    val pxSize = with(density) { (size.toPx() * 2f).roundToInt().coerceAtLeast(64) }
    val primary = if (useDynamicColors) colorScheme.primary else null
    val tertiary = if (useDynamicColors) colorScheme.tertiary else null
    val starAccent = if (useDynamicColors) colorScheme.tertiaryContainer else null

    val bitmap = remember(pxSize, primary, tertiary, starAccent) {
        PtiloSvgLoader.render(
            pxSize = pxSize,
            primaryColor = primary,
            tertiaryColor = tertiary,
            starAccentColor = starAccent
        )
    }

    if (bitmap != null) {
        Image(
            bitmap = bitmap,
            contentDescription = "Ptilo Logo",
            modifier = modifier.size(size)
        )
    }
}
