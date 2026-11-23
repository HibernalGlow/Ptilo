package org.nsh07.pomodoro.ui.spherical

import androidx.compose.foundation.shape.GenericShape
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Outline
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.pow
import kotlin.math.sign
import kotlin.math.sin

/**
 * Wear OS Material 3 Expressive 10 瓣花饼（Cookie / Scallop）形状。
 */
internal fun ScallopedCookieShape(
    lobes: Int = 10,
    amplitude: Float = 0.055f,
    rotationRad: Float = 0f
): Shape = GenericShape { size, _ ->
    buildPolarLobePath(this, size, lobes, amplitude, rotationRad)
}

/**
 * Wear OS Material 3 Expressive 四叶草（4-Leaf Clover）遮罩，用于画师头像与多形状画廊。
 */
internal fun Clover4LeafShape(
    amplitude: Float = 0.088f
): Shape = GenericShape { size, _ ->
    buildPolarLobePath(this, size, lobes = 4, amplitude = amplitude, rotationRad = (PI / 4.0).toFloat())
}

/**
 * 超椭圆（Superellipse Squircle），用于收藏钮未选中态与花饼态之间的形变对比。
 */
internal fun SuperellipseSquircleShape(exponent: Float = 4.2f): Shape = GenericShape { size, _ ->
    val steps = 96
    val cx = size.width * 0.5f
    val cy = size.height * 0.5f
    val rx = size.width * 0.49f
    val ry = size.height * 0.49f
    for (i in 0 until steps) {
        val a = (i.toFloat() / steps) * (2.0 * PI)
        val ca = cos(a).toFloat()
        val sa = sin(a).toFloat()
        val x = cx + rx * sign(ca) * abs(ca).pow(2f / exponent)
        val y = cy + ry * sign(sa) * abs(sa).pow(2f / exponent)
        if (i == 0) moveTo(x, y) else lineTo(x, y)
    }
    close()
}

/**
 * Wear OS Edge-Hugging 底部贴边弧形按钮轮廓：顶部微平、底部大弧度贴合球冠底缘。
 */
internal val WearEdgeHuggingBottomShape: Shape = GenericShape { size, _ ->
    val w = size.width
    val h = size.height
    val topR = (h * 0.36f).coerceAtMost(w * 0.2f)
    moveTo(topR, 0f)
    lineTo(w - topR, 0f)
    quadraticTo(w, 0f, w, topR)
    cubicTo(w, h * 0.76f, w * 0.78f, h, w * 0.5f, h)
    cubicTo(w * 0.22f, h, 0f, h * 0.76f, 0f, topR)
    quadraticTo(0f, 0f, topR, 0f)
    close()
}

/**
 * 独立于 M3E 卡片圆角的球冠地平线圆润裁切形状：
 * 在组件局部坐标系内施加圆润 inset 裁切，防止边缘露出组件出现生硬矩形截断。
 */
internal class SphericalEdgeClipShape(
    private val clip: SphericalEdgeClipDp
) : Shape {
    override fun createOutline(size: Size, layoutDirection: LayoutDirection, density: Density): Outline {
        if (!clip.active) {
            return Outline.Rectangle(Rect(0f, 0f, size.width, size.height))
        }
        val l = with(density) { clip.left.dp.toPx() }.coerceIn(0f, size.width * 0.78f)
        val t = with(density) { clip.top.dp.toPx() }.coerceIn(0f, size.height * 0.78f)
        val r = with(density) { clip.right.dp.toPx() }.coerceIn(0f, size.width * 0.78f)
        val b = with(density) { clip.bottom.dp.toPx() }.coerceIn(0f, size.height * 0.78f)
        val radiusPx = with(density) { clip.cornerRadius.dp.toPx() }
        val rect = Rect(
            left = l,
            top = t,
            right = (size.width - r).coerceAtLeast(l + 4f),
            bottom = (size.height - b).coerceAtLeast(t + 4f)
        )
        return Outline.Rounded(RoundRect(rect, CornerRadius(radiusPx, radiusPx)))
    }
}

private fun buildPolarLobePath(
    path: Path,
    size: Size,
    lobes: Int,
    amplitude: Float,
    rotationRad: Float
) {
    val steps = 120
    val cx = size.width * 0.5f
    val cy = size.height * 0.5f
    for (i in 0 until steps) {
        val a = (i.toFloat() / steps) * (2.0 * PI).toFloat()
        val r = 0.5f - amplitude + amplitude * cos((lobes * (a + rotationRad)).toDouble()).toFloat()
        val x = cx + r * size.width * cos(a.toDouble()).toFloat()
        val y = cy + r * size.height * sin(a.toDouble()).toFloat()
        if (i == 0) path.moveTo(x, y) else path.lineTo(x, y)
    }
    path.close()
}
