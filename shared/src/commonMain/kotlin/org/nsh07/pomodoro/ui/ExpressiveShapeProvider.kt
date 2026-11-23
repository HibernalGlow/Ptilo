package org.nsh07.pomodoro.ui

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.interaction.InteractionSource
import androidx.compose.foundation.interaction.collectIsHoveredAsState
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.MaterialTheme.motionScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Matrix
import androidx.compose.ui.graphics.Outline
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.Shape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Shapes
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.graphics.shapes.Morph
import com.materialkolor.PaletteStyle
import com.materialkolor.dynamiccolor.ColorSpec
import com.materialkolor.ktx.animateColorScheme
import com.materialkolor.rememberDynamicColorScheme
import kotlinx.coroutines.delay
import org.nsh07.pomodoro.data.TopicShape
import org.nsh07.pomodoro.ui.theme.CustomColors
import org.nsh07.pomodoro.ui.theme.LocalAppFonts
import org.nsh07.pomodoro.ui.theme.LocalBlackTheme
import org.nsh07.pomodoro.ui.theme.LocalDarkTheme
import org.nsh07.pomodoro.ui.theme.darkScheme
import org.nsh07.pomodoro.ui.theme.getAppFonts
import org.nsh07.pomodoro.ui.theme.lightScheme
import org.nsh07.pomodoro.ui.theme.typography
import org.ptilo.core.domain.PtiloSettings
import org.ptilo.core.domain.ShapeRandomTrigger
import org.ptilo.core.domain.ThemePaletteStyle
import org.ptilo.core.domain.currentTimeMillis
import androidx.compose.foundation.LocalIndication
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.LocalRippleThemeConfiguration
import androidx.compose.material3.MaterialExpressiveTheme
import androidx.compose.material3.RippleDefaults

/**
 * 扩展版 Tomato 主题容器（保留原生 Tomato `MaterialExpressiveTheme` + `MotionScheme.expressive()` +
 * `LocalAppFonts` + `CustomColors` + `LocalDarkTheme` + `LocalBlackTheme`，并新增
 * MaterialKolor 完整 `PaletteStyle` 与 `contrastLevel` 对比度支持 + 平滑色彩过渡动画）。
 */
@OptIn(ExperimentalMaterial3ExpressiveApi::class, ExperimentalMaterial3Api::class)
@Composable
fun PtiloTomatoTheme(
    darkTheme: Boolean,
    seedColor: Color,
    blackTheme: Boolean,
    paletteStyle: ThemePaletteStyle = ThemePaletteStyle.TONAL_SPOT,
    contrastLevel: Float = 0.0f,
    reducedMotion: Boolean = false,
    content: @Composable () -> Unit
) {
    val baseScheme = if (darkTheme) darkScheme else lightScheme
    val isAmoled = blackTheme && darkTheme
    CustomColors.black = isAmoled

    val kolorStyle = when (paletteStyle) {
        ThemePaletteStyle.TONAL_SPOT -> PaletteStyle.TonalSpot
        ThemePaletteStyle.EXPRESSIVE -> PaletteStyle.Expressive
        ThemePaletteStyle.VIBRANT -> PaletteStyle.Vibrant
        ThemePaletteStyle.FIDELITY -> PaletteStyle.Fidelity
        ThemePaletteStyle.FRUIT_SALAD -> PaletteStyle.FruitSalad
        ThemePaletteStyle.RAINBOW -> PaletteStyle.Rainbow
        ThemePaletteStyle.NEUTRAL -> PaletteStyle.Neutral
        ThemePaletteStyle.MONOCHROME -> PaletteStyle.Monochrome
    }

    val dynamicScheme = rememberDynamicColorScheme(
        seedColor = if (seedColor == Color.White) baseScheme.primary else seedColor,
        isDark = darkTheme,
        style = kolorStyle,
        contrastLevel = contrastLevel.toDouble().coerceIn(-1.0, 1.0),
        specVersion = if (isAmoled) ColorSpec.SpecVersion.SPEC_2021 else ColorSpec.SpecVersion.SPEC_2025,
        isAmoled = isAmoled
    )

    val targetScheme = if (
        seedColor == Color.White &&
        !isAmoled &&
        paletteStyle == ThemePaletteStyle.TONAL_SPOT &&
        contrastLevel == 0.0f
    ) {
        baseScheme
    } else {
        dynamicScheme
    }

    val animatedScheme = animateColorScheme(targetScheme)

    val effectiveMotionScheme = rememberPtiloMotionScheme(reducedMotion = reducedMotion)
    val expressiveIndication = rememberPtiloExpressiveIndication(reducedMotion = reducedMotion)

    CompositionLocalProvider(
        LocalAppFonts provides getAppFonts(),
        LocalDarkTheme provides darkTheme,
        LocalBlackTheme provides isAmoled,
        LocalPtiloReducedMotion provides reducedMotion,
        LocalRippleThemeConfiguration provides RippleDefaults.InsetFocusRingThemeConfiguration
    ) {
        MaterialExpressiveTheme(
            colorScheme = animatedScheme,
            typography = typography(),
            shapes = Shapes(
                extraSmall = RoundedCornerShape(6.dp),
                small = RoundedCornerShape(10.dp),
                medium = RoundedCornerShape(16.dp),
                large = RoundedCornerShape(24.dp),
                extraLarge = RoundedCornerShape(32.dp),
                largeIncreased = RoundedCornerShape(28.dp),
                extraLargeIncreased = RoundedCornerShape(36.dp),
                extraExtraLarge = RoundedCornerShape(44.dp)
            ),
            motionScheme = effectiveMotionScheme,
        ) {
            // 必须在 MaterialExpressiveTheme 内部覆盖 LocalIndication，否则会被 MaterialTheme 默认 ripple() 覆写
            CompositionLocalProvider(LocalIndication provides expressiveIndication) {
                content()
            }
        }
    }
}

/**
 * Material 3 Expressive 形状角色分池（受约束随机）：
 * 只对装饰与视觉焦点角色分配候选池；普通列表项、长文本卡片、输入框、导航栏、工具栏保持结构稳定，绝不随机。
 */
enum class ExpressiveShapeRole(
    val displayName: String,
    val description: String,
    val defaultShape: TopicShape,
    val pressedTarget: TopicShape,
    val pool: List<TopicShape>
) {
    HERO_DECOR(
        displayName = "Hero 徽标与标题点缀",
        description = "Logo 徽章、品牌装饰与关于页头图",
        defaultShape = TopicShape.COOKIE_12_SIDED,
        pressedTarget = TopicShape.SOFT_BURST,
        pool = listOf(
            TopicShape.COOKIE_12_SIDED,
            TopicShape.BURST,
            TopicShape.SOFT_BURST,
            TopicShape.SOFT_BOOM,
            TopicShape.PUFFY,
            TopicShape.SUNNY,
            TopicShape.VERY_SUNNY,
            TopicShape.FLOWER
        )
    ),
    AVATAR(
        displayName = "头像容器",
        description = "画师头像、关注画师列表与个人资料头像",
        defaultShape = TopicShape.FLOWER,
        pressedTarget = TopicShape.SOFT_BURST,
        pool = listOf(
            TopicShape.FLOWER,
            TopicShape.CLOVER_4_LEAF,
            TopicShape.CLOVER_8_LEAF,
            TopicShape.COOKIE_9_SIDED,
            TopicShape.SOFT_BURST,
            TopicShape.SUNNY
        )
    ),
    EMPTY_STATE(
        displayName = "空状态装饰",
        description = "收藏库、搜索与画师页空状态徽标",
        defaultShape = TopicShape.GHOSTISH,
        pressedTarget = TopicShape.FLOWER,
        pool = listOf(
            TopicShape.GHOSTISH,
            TopicShape.FLOWER,
            TopicShape.BUN,
            TopicShape.PUFFY_DIAMOND,
            TopicShape.CLOVER_4_LEAF,
            TopicShape.COOKIE_7_SIDED
        )
    ),
    FEATURE_BADGE(
        displayName = "特色徽章与焦点按钮",
        description = "状态徽章、核心操作强调容器",
        defaultShape = TopicShape.COOKIE_9_SIDED,
        pressedTarget = TopicShape.SOFT_BURST,
        pool = listOf(
            TopicShape.COOKIE_9_SIDED,
            TopicShape.COOKIE_6_SIDED,
            TopicShape.SUNNY,
            TopicShape.SOFT_BURST,
            TopicShape.FLOWER,
            TopicShape.GEM
        )
    ),
    MEDIA_ACCENT(
        displayName = "媒体与封面点缀",
        description = "热词封面与轻量视觉焦点装饰",
        defaultShape = TopicShape.ARCH,
        pressedTarget = TopicShape.GEM,
        pool = listOf(
            TopicShape.ARCH,
            TopicShape.GEM,
            TopicShape.CLOVER_4_LEAF,
            TopicShape.COOKIE_4_SIDED,
            TopicShape.FAN,
            TopicShape.CLAM_SHELL
        )
    )
}

/**
 * 全部 35 种 Tomato / Material 3 Expressive 原生形状的中文友好名称。
 */
fun TopicShape.displayNameZh(): String = when (this) {
    TopicShape.CIRCLE -> "正圆 Circle"
    TopicShape.SQUARE -> "方圆 Square"
    TopicShape.SLANTED -> "斜切 Slanted"
    TopicShape.ARCH -> "拱门 Arch"
    TopicShape.FAN -> "折扇 Fan"
    TopicShape.ARROW -> "箭头 Arrow"
    TopicShape.SEMI_CIRCLE -> "半圆 SemiCircle"
    TopicShape.OVAL -> "椭圆 Oval"
    TopicShape.PILL -> "胶囊 Pill"
    TopicShape.TRIANGLE -> "三角 Triangle"
    TopicShape.DIAMOND -> "菱形 Diamond"
    TopicShape.CLAM_SHELL -> "贝壳 ClamShell"
    TopicShape.PENTAGON -> "五边 Pentagon"
    TopicShape.GEM -> "宝石 Gem"
    TopicShape.SUNNY -> "暖阳 Sunny"
    TopicShape.VERY_SUNNY -> "烈阳 VerySunny"
    TopicShape.COOKIE_4_SIDED -> "四瓣曲奇 Cookie4"
    TopicShape.COOKIE_6_SIDED -> "六瓣曲奇 Cookie6"
    TopicShape.COOKIE_7_SIDED -> "七瓣曲奇 Cookie7"
    TopicShape.COOKIE_9_SIDED -> "九瓣曲奇 Cookie9"
    TopicShape.COOKIE_12_SIDED -> "十二瓣曲奇 Cookie12"
    TopicShape.GHOSTISH -> "小幽灵 Ghostish"
    TopicShape.CLOVER_4_LEAF -> "四叶草 Clover4"
    TopicShape.CLOVER_8_LEAF -> "八叶草 Clover8"
    TopicShape.BURST -> "星爆 Burst"
    TopicShape.SOFT_BURST -> "柔星爆 SoftBurst"
    TopicShape.BOOM -> "漫爆 Boom"
    TopicShape.SOFT_BOOM -> "柔漫爆 SoftBoom"
    TopicShape.FLOWER -> "花朵 Flower"
    TopicShape.PUFFY -> "云朵 Puffy"
    TopicShape.PUFFY_DIAMOND -> "云菱 PuffyDiamond"
    TopicShape.PIXEL_CIRCLE -> "像素圆 PixelCircle"
    TopicShape.PIXEL_TRIANGLE -> "像素三角 PixelTri"
    TopicShape.BUN -> "团子 Bun"
    TopicShape.HEART -> "爱心 Heart"
}

/**
 * 独立的 Material 3 Expressive 形状管理层（ExpressiveShapeProvider）：
 * 1. 基于 Session Seed 确定性计算，绝不在 Composable 重组时调用随机函数，避免界面闪烁；
 * 2. 同组相邻元素防重复（index 与 index - 1 保证不出现相同形状）；
 * 3. 支持 5 种触发时机：固定 / 启动时随机 / 切 Tab 时随机 / 刷新时随机 / 定时轮换 + 手动摇一摇。
 */
@Stable
class ExpressiveShapeProvider(initialSeed: Long = currentTimeMillis()) {
    var settings by mutableStateOf(PtiloSettings())
        internal set

    var sessionSeed by mutableLongStateOf(initialSeed)
        private set

    var generation by mutableIntStateOf(0)
        private set

    var lastTriggerReason by mutableStateOf("启动初始化")
        private set

    fun reroll(reason: String = "手动换一组") {
        // 使用确定性步进混合时间戳，确保每次 reroll 都产生全新但可复现的 seed
        sessionSeed = mix64(sessionSeed xor (currentTimeMillis() + (generation + 1L) * 0x9E3779B97F4A7C15UL.toLong()))
        generation += 1
        lastTriggerReason = reason
    }

    fun onTabSwitched() {
        if (settings.shapeRandomTrigger == ShapeRandomTrigger.ON_TAB_SWITCH) {
            reroll("切换页面")
        }
    }

    fun onFeedRefreshed() {
        if (settings.shapeRandomTrigger == ShapeRandomTrigger.ON_REFRESH) {
            reroll("刷新内容")
        }
    }

    fun isRoleEnabled(role: ExpressiveShapeRole): Boolean = when (role) {
        ExpressiveShapeRole.HERO_DECOR -> settings.shapeApplyHero
        ExpressiveShapeRole.AVATAR -> settings.shapeApplyAvatars
        ExpressiveShapeRole.EMPTY_STATE -> settings.shapeApplyEmptyStates
        ExpressiveShapeRole.FEATURE_BADGE -> settings.shapeApplyBadges
        ExpressiveShapeRole.MEDIA_ACCENT -> settings.shapeApplyMediaAccents
    }

    /**
     * 解析某个角色与分组在给定索引下的目标形状：
     * - 当触发模式为 FIXED 或该角色关闭随机时，返回经典 Tomato 预设形状；
     * - 否则基于 (sessionSeed, role, groupKey) 确定性序列抽取，并保证相邻项 `index` 与 `index - 1` 绝不重复。
     */
    fun shapeFor(
        role: ExpressiveShapeRole,
        groupKey: String = "default",
        index: Int = 0
    ): TopicShape {
        val fixedFallback = if (role == ExpressiveShapeRole.HERO_DECOR) {
            TopicShape.entries.find { it.name == settings.shapeFixedHeroPreset } ?: role.defaultShape
        } else {
            role.defaultShape
        }

        if (settings.shapeRandomTrigger == ShapeRandomTrigger.FIXED || !isRoleEnabled(role)) {
            return fixedFallback
        }

        val pool = role.pool
        if (pool.size <= 1) return pool.firstOrNull() ?: fixedFallback

        val safeIndex = index.coerceIn(0, 64)
        var state = mix64(
            sessionSeed xor
                (role.ordinal.toLong() * 0x517CC1B727220A95L) xor
                (groupKey.hashCode().toLong() * 0x2545F4914F6CDD1DL)
        )

        var previousIndex = -1
        var currentIndex = 0
        for (step in 0..safeIndex) {
            state = mix64(state + step.toLong() + 0x9E3779B97F4A7C15UL.toLong())
            val positive = state ushr 1
            currentIndex = if (previousIndex < 0) {
                (positive % pool.size).toInt()
            } else {
                // 相邻防重复：在其余 (pool.size - 1) 个候选中抽取并跳过 previousIndex
                val candidate = (positive % (pool.size - 1)).toInt()
                if (candidate >= previousIndex) candidate + 1 else candidate
            }
            previousIndex = currentIndex
        }
        return pool[currentIndex]
    }

    private fun mix64(zInput: Long): Long {
        var z = zInput
        z = (z xor (z ushr 30)) * -0x40a7b892e31b1a47L
        z = (z xor (z ushr 27)) * -0x6b2fb644ecceee15L
        return z xor (z ushr 31)
    }
}

val LocalExpressiveShapeProvider = staticCompositionLocalOf { ExpressiveShapeProvider(initialSeed = 42L) }

/**
 * 在应用根节点挂载 `ExpressiveShapeProvider`，并负责 `TIMED` 模式下的定时自动轮换。
 */
@Composable
fun ProvideExpressiveShapes(
    settings: PtiloSettings,
    content: @Composable () -> Unit
) {
    val provider = remember { ExpressiveShapeProvider() }
    provider.settings = settings

    LaunchedEffect(settings.shapeRandomTrigger, settings.shapeRandomIntervalSeconds) {
        if (settings.shapeRandomTrigger == ShapeRandomTrigger.TIMED) {
            val intervalMs = settings.shapeRandomIntervalSeconds.coerceIn(10, 300) * 1000L
            while (true) {
                delay(intervalMs)
                provider.reroll("定时轮换 (${settings.shapeRandomIntervalSeconds}s)")
            }
        }
    }

    CompositionLocalProvider(LocalExpressiveShapeProvider provides provider) {
        content()
    }
}

/**
 * 跨平台 Compose Multiplatform 几何形状变形 Shape：
 * 直接基于 `androidx.graphics.shapes.Morph.forEachCubic(progress)` 构建原生 Compose `Path`，
 * 按容器宽高精确缩放，兼容桌面端 Skiko 与所有 MaterialShapes 35 种预设。
 */
class MorphingPolygonShape(
    private val morph: Morph,
    private val progress: Float,
    private val rotationDegrees: Float = 0f
) : Shape {
    override fun createOutline(
        size: Size,
        layoutDirection: LayoutDirection,
        density: Density
    ): Outline {
        val path = Path()
        val clamped = progress.coerceIn(0f, 1f)
        var first = true
        morph.forEachCubic(clamped) { cubic ->
            if (first) {
                path.moveTo(cubic.anchor0X, cubic.anchor0Y)
                first = false
            }
            path.cubicTo(
                cubic.control0X, cubic.control0Y,
                cubic.control1X, cubic.control1Y,
                cubic.anchor1X, cubic.anchor1Y
            )
        }
        path.close()

        val matrix = Matrix()
        if (rotationDegrees != 0f) {
            matrix.translate(x = 0.5f, y = 0.5f)
            matrix.rotateZ(rotationDegrees)
            matrix.translate(x = -0.5f, y = -0.5f)
        }
        matrix.scale(x = size.width, y = size.height)
        path.transform(matrix)
        return Outline.Generic(path)
    }
}

/**
 * 记住并驱动目标 `TopicShape` 之间的 M3E Spring 几何形变：
 * - 当 `target` 随 Seed / 触发时机变化时，自动构造 `Morph(from, to)` 并以 `motionScheme.defaultSpatialSpec()` 平滑变形；
 * - 若关闭 `shapeMorphEnabled`，直接返回静态 `target.toShape()`。
 */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun rememberExpressiveMorphShape(
    target: TopicShape,
    morphEnabled: Boolean = LocalExpressiveShapeProvider.current.settings.shapeMorphEnabled && !LocalPtiloReducedMotion.current
): Shape {
    if (!morphEnabled) {
        return target.toShape()
    }

    var fromShape by remember { mutableStateOf(target) }
    var toShape by remember { mutableStateOf(target) }
    val progress = remember { Animatable(1f) }
    val spatialSpec = motionScheme.defaultSpatialSpec<Float>()

    LaunchedEffect(target) {
        if (target != toShape) {
            fromShape = toShape
            toShape = target
            progress.snapTo(0f)
            progress.animateTo(1f, animationSpec = spatialSpec)
        }
    }

    if (fromShape == toShape || progress.value >= 0.999f) {
        return toShape.toShape()
    }

    val morph = remember(fromShape, toShape) {
        Morph(fromShape.toRoundedPolygon(), toShape.toRoundedPolygon())
    }
    return MorphingPolygonShape(morph = morph, progress = progress.value)
}

/**
 * 快捷方法：直接按角色与分组获取当前带平滑变形的 M3E 形状。
 */
@Composable
fun rememberRoleMorphShape(
    role: ExpressiveShapeRole,
    groupKey: String = "default",
    index: Int = 0
): Shape {
    val provider = LocalExpressiveShapeProvider.current
    val target = provider.shapeFor(role = role, groupKey = groupKey, index = index)
    return rememberExpressiveMorphShape(
        target = target,
        morphEnabled = provider.settings.shapeMorphEnabled && !LocalPtiloReducedMotion.current
    )
}

/**
 * 交互驱动的形状变形（例如悬停/按下时从基础形状平滑形变到强调形状）。
 */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun rememberInteractiveRoleMorphShape(
    role: ExpressiveShapeRole,
    interactionSource: InteractionSource,
    groupKey: String = "default",
    index: Int = 0
): Shape {
    val provider = LocalExpressiveShapeProvider.current
    val baseTopic = provider.shapeFor(role = role, groupKey = groupKey, index = index)
    val isPressed by interactionSource.collectIsPressedAsState()
    val isHovered by interactionSource.collectIsHoveredAsState()

    if (!provider.settings.shapeMorphEnabled || LocalPtiloReducedMotion.current) {
        return baseTopic.toShape()
    }

    val activeTarget = when {
        isPressed -> if (role.pressedTarget != baseTopic) role.pressedTarget else TopicShape.PILL
        isHovered -> {
            val nextIdx = (role.pool.indexOf(baseTopic) + 1).mod(role.pool.size)
            role.pool[nextIdx]
        }
        else -> baseTopic
    }

    // 当处于交互态时用更快的 fastSpatialSpec 做状态形变
    val interactionProgress by animateFloatAsState(
        targetValue = if (isPressed || isHovered) 1f else 0f,
        animationSpec = motionScheme.fastSpatialSpec(),
        label = "shape_interaction_morph"
    )

    if (isPressed || isHovered || interactionProgress > 0.001f) {
        val targetForMorph = remember(baseTopic, activeTarget) {
            if (activeTarget != baseTopic) activeTarget else role.pressedTarget
        }
        val morph = remember(baseTopic, targetForMorph) {
            Morph(baseTopic.toRoundedPolygon(), targetForMorph.toRoundedPolygon())
        }
        return MorphingPolygonShape(morph = morph, progress = interactionProgress)
    }

    return rememberExpressiveMorphShape(target = baseTopic, morphEnabled = true)
}
