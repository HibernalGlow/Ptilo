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
import kotlin.math.min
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
 * 液态形变有机卡片轮廓：
 * 支持四角独立自适应边缘圆角，以及四条边独立的「内凹 (<0) / 外凸 (>0)」贝塞尔畸变，
 * 模拟组件在主图矩形与视口外缘之间被挤压产生的液态包裹形变。
 */
internal class LiquidDeformedCardShape(
    private val radii: CornerRadiiDp,
    private val deformation: LiquidDeformationDp
) : Shape {
    override fun createOutline(size: Size, layoutDirection: LayoutDirection, density: Density): Outline {
        val w = size.width
        val h = size.height
        if (w <= 4f || h <= 4f) {
            return Outline.Rectangle(Rect(0f, 0f, w, h))
        }
        val maxR = min(w, h) * 0.46f
        val tl = with(density) { radii.topStart.dp.toPx() }.coerceIn(4f, maxR)
        val tr = with(density) { radii.topEnd.dp.toPx() }.coerceIn(4f, maxR)
        val br = with(density) { radii.bottomEnd.dp.toPx() }.coerceIn(4f, maxR)
        val bl = with(density) { radii.bottomStart.dp.toPx() }.coerceIn(4f, maxR)

        // 外凸 (>0) 需要略微内缩基线以便弧顶刚好贴齐边界；内凹 (<0) 则直接向内弯曲
        val topBow = with(density) { deformation.topBow.dp.toPx() }.coerceIn(-h * 0.18f, h * 0.12f)
        val rightBow = with(density) { deformation.rightBow.dp.toPx() }.coerceIn(-w * 0.18f, w * 0.12f)
        val bottomBow = with(density) { deformation.bottomBow.dp.toPx() }.coerceIn(-h * 0.18f, h * 0.12f)
        val leftBow = with(density) { deformation.leftBow.dp.toPx() }.coerceIn(-w * 0.18f, w * 0.12f)

        val insetT = if (topBow > 0f) topBow * 0.55f else 0f
        val insetR = if (rightBow > 0f) rightBow * 0.55f else 0f
        val insetB = if (bottomBow > 0f) bottomBow * 0.55f else 0f
        val insetL = if (leftBow > 0f) leftBow * 0.55f else 0f

        val l = insetL
        val t = insetT
        val r = (w - insetR).coerceAtLeast(l + 4f)
        val b = (h - insetB).coerceAtLeast(t + 4f)

        val path = Path().apply {
            // 起点：左上角右端
            moveTo(l + tl, t)
            // 顶边：负值内凹 (y 增大)，正值外凸 (y 减小)
            quadraticTo((l + r) * 0.5f, t - topBow, r - tr, t)
            // 右上角
            quadraticTo(r, t, r, t + tr)
            // 右边：负值内凹 (x 减小)，正值外凸 (x 增大)
            quadraticTo(r + rightBow, (t + b) * 0.5f, r, b - br)
            // 右下角
            quadraticTo(r, b, r - br, b)
            // 底边：负值内凹 (y 减小)，正值外凸 (y 增大)
            quadraticTo((l + r) * 0.5f, b + bottomBow, l + bl, b)
            // 左下角
            quadraticTo(l, b, l, b - bl)
            // 左边：负值内凹 (x 增大)，正值外凸 (x 减小)
            quadraticTo(l - leftBow, (t + b) * 0.5f, l, t + tl)
            // 左上角
            quadraticTo(l, t, l + tl, t)
            close()
        }
        return Outline.Generic(path)
    }
}

/**
 * 独立于 M3E 卡片圆角的球冠地平线圆润裁切形状。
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
