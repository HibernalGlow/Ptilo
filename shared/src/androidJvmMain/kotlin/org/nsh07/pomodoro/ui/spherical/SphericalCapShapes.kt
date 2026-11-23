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
 * 超椭圆（Superellipse Squircle），用于收藏钮未选中态与球冠外缘畸变轮廓。
 */
internal fun SuperellipseSquircleShape(exponent: Float = 4.2f): Shape = GenericShape { size, _ ->
    val steps = 96
    val cx = size.width * 0.5f
    val cy = size.height * 0.5f
    val rx = size.width * 0.495f
    val ry = size.height * 0.495f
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
 * 球形边缘畸变外轮廓（Spherical Dome Horizon Mask）：
 * 用低阶超椭圆 (exponent ~ 3.0) 将整个球冠视口的四角自然弯曲成球面大圆弧，
 * 告别生硬的四角矩形边界，让推到边缘的组件自然顺着球面弧度弯曲。
 */
internal fun SphericalCapHorizonShape(exponent: Float = 3.0f): Shape = SuperellipseSquircleShape(exponent)

/**
 * Material 3 Expressive 弧形箭头/弯月角楔（Expressive Boomerang Arrow）：
 * 外角紧贴容器角，内斜边呈深内凹圆弧朝向球冠中心，将矩形四角雕琢成强烈的球体椭圆感；
 * 可随相邻极区高度自适应拉伸，保持丝滑弯月箭头比例。
 */
internal fun ExpressiveCornerArrowShape(
    position: CornerWedgePosition,
    squeeze: Float = 0.5f
): Shape = GenericShape { size, _ ->
    val w = size.width
    val h = size.height
    val outerR = min(w, h) * 0.46f
    val tipR = min(w, h) * 0.16f

    fun mx(x: Float): Float = when (position) {
        CornerWedgePosition.TOP_LEFT, CornerWedgePosition.BOTTOM_LEFT -> x
        CornerWedgePosition.TOP_RIGHT, CornerWedgePosition.BOTTOM_RIGHT -> w - x
    }
    fun my(y: Float): Float = when (position) {
        CornerWedgePosition.TOP_LEFT, CornerWedgePosition.TOP_RIGHT -> y
        CornerWedgePosition.BOTTOM_LEFT, CornerWedgePosition.BOTTOM_RIGHT -> h - y
    }

    val arcDepth = 0.42f + squeeze * 0.14f
    moveTo(mx(outerR), my(0f))
    lineTo(mx(w - tipR), my(0f))
    quadraticTo(mx(w), my(0f), mx(w * 0.90f), my(h * 0.24f))
    // 深内凹球面弧线，与球冠超椭圆轮廓互相呼应
    cubicTo(
        mx(w * (1f - arcDepth)), my(h * 0.42f),
        mx(w * 0.42f), my(h * (1f - arcDepth)),
        mx(w * 0.24f), my(h * 0.90f)
    )
    quadraticTo(mx(0f), my(h), mx(0f), my(h - tipR))
    lineTo(mx(0f), my(outerR))
    quadraticTo(mx(0f), my(0f), mx(outerR), my(0f))
    close()
}

/**
 * 液态形变有机卡片轮廓：
 * 支持四角独立自适应边缘圆角，以及四条边独立的「内凹 (<0) / 外凸 (>0)」贝塞尔畸变。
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

        val topBow = with(density) { deformation.topBow.dp.toPx() }.coerceIn(-h * 0.14f, h * 0.11f)
        val rightBow = with(density) { deformation.rightBow.dp.toPx() }.coerceIn(-w * 0.14f, w * 0.11f)
        val bottomBow = with(density) { deformation.bottomBow.dp.toPx() }.coerceIn(-h * 0.14f, h * 0.11f)
        val leftBow = with(density) { deformation.leftBow.dp.toPx() }.coerceIn(-w * 0.14f, w * 0.11f)

        val insetT = if (topBow > 0f) topBow * 0.55f else 0f
        val insetR = if (rightBow > 0f) rightBow * 0.55f else 0f
        val insetB = if (bottomBow > 0f) bottomBow * 0.55f else 0f
        val insetL = if (leftBow > 0f) leftBow * 0.55f else 0f

        val l = insetL
        val t = insetT
        val r = (w - insetR).coerceAtLeast(l + 4f)
        val b = (h - insetB).coerceAtLeast(t + 4f)

        val path = Path().apply {
            moveTo(l + tl, t)
            quadraticTo((l + r) * 0.5f, t - topBow, r - tr, t)
            quadraticTo(r, t, r, t + tr)
            quadraticTo(r + rightBow, (t + b) * 0.5f, r, b - br)
            quadraticTo(r, b, r - br, b)
            quadraticTo((l + r) * 0.5f, b + bottomBow, l + bl, b)
            quadraticTo(l, b, l, b - bl)
            quadraticTo(l - leftBow, (t + b) * 0.5f, l, t + tl)
            quadraticTo(l, t, l + tl, t)
            close()
        }
        return Outline.Generic(path)
    }
}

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
