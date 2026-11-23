package org.nsh07.pomodoro.ui

import androidx.compose.animation.AnimatedVisibilityScope
import androidx.compose.animation.BoundsTransform
import androidx.compose.animation.ExperimentalSharedTransitionApi
import androidx.compose.animation.SharedTransitionLayout
import androidx.compose.animation.SharedTransitionScope
import androidx.compose.animation.SharedTransitionScope.ResizeMode.Companion.scaleToBounds
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.MaterialTheme.motionScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.layout.ContentScale

/**
 * 全局共享元素作用域：由 [PtiloSharedTransitionHost] 注入，页面内任意位置都能通过
 * [Modifier.ptiloSharedArtwork] 参与跨容器共享元素动画，无需把 `SharedTransitionLayout`
 * 下沉到每个业务组件。
 */
@OptIn(ExperimentalSharedTransitionApi::class)
val LocalPtiloSharedTransitionScope = staticCompositionLocalOf<SharedTransitionScope?> { null }

/**
 * 当前内容所处的可见性作用域：共享元素的两端都必须位于某个 [AnimatedVisibilityScope] 内才能
 * 获得进出场补间。主面板的 Tab 容器与详情 `AnimatedContent` 分别向下注入，形成「列表端 + 详情端」
 * 的配对。
 */
val LocalPtiloSharedVisibilityScope = staticCompositionLocalOf<AnimatedVisibilityScope?> { null }

/**
 * 共享元素宿主：在确定的位置挂一次 [SharedTransitionLayout]，并把作用域向下透传。
 * 主面板与 Navigation3 容器都用它包裹，保证「瀑布流缩略图 → 悬浮居中详情 / 侧边栏详情」
 * 处于同一个共享元素布局树内。
 */
@OptIn(ExperimentalSharedTransitionApi::class)
@Composable
fun PtiloSharedTransitionHost(
    modifier: Modifier = Modifier,
    content: @Composable SharedTransitionScope.() -> Unit
) {
    SharedTransitionLayout(modifier = modifier) {
        val scope: SharedTransitionScope = this
        CompositionLocalProvider(LocalPtiloSharedTransitionScope provides scope) {
            scope.content()
        }
    }
}

/**
 * 作品共享元素键：按 `(作品 ID, 页序号)` 精确绑定，
 * 兼容多图卡片点选指定页进入详情后仍能命中同一张图。
 */
data class PtiloArtworkSharedKey(
    val artworkId: Long,
    val pageIndex: Int
)

fun ptiloArtworkSharedKey(artworkId: Long, pageIndex: Int = 0): PtiloArtworkSharedKey =
    PtiloArtworkSharedKey(artworkId, pageIndex)

/**
 * 作品画面的共享元素修饰符：
 * - 瀑布流卡片封面使用 `pageIndex = 0`，详情页首图使用同一组键即可自动连续运动；
 * - 不在 [PtiloSharedTransitionHost] 内、或开启了减弱动态效果时，自动退化为普通修饰符，
 *   调用方无需判断环境。
 */
@OptIn(ExperimentalSharedTransitionApi::class)
@Composable
fun Modifier.ptiloSharedArtwork(
    artworkId: Long,
    pageIndex: Int = 0,
    clipShape: Shape = MaterialTheme.shapes.medium,
    resizeMode: SharedTransitionScope.ResizeMode = scaleToBounds(ContentScale.Crop)
): Modifier {
    val scope = LocalPtiloSharedTransitionScope.current ?: return this
    val animatedVisibilityScope = LocalPtiloSharedVisibilityScope.current ?: return this
    if (LocalPtiloReducedMotion.current) return this
    val motion = motionScheme

    val sharedState = with(scope) {
        rememberSharedContentState(ptiloArtworkSharedKey(artworkId, pageIndex))
    }
    val boundsTransform = BoundsTransform { _, _ -> motion.defaultSpatialSpec() }

    return with(scope) {
        this@ptiloSharedArtwork.sharedBounds(
            sharedContentState = sharedState,
            animatedVisibilityScope = animatedVisibilityScope,
            boundsTransform = boundsTransform,
            enter = fadeIn(motion.fastEffectsSpec()),
            exit = fadeOut(motion.fastEffectsSpec()),
            resizeMode = resizeMode,
            clipInOverlayDuringTransition = OverlayClip(clipShape),
            renderInOverlayDuringTransition = true
        )
    }
}
