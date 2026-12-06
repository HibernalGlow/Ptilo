package org.nsh07.pomodoro.ui

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import org.nsh07.pomodoro.ui.source.toPtiloArtworkItem
import org.nsh07.pomodoro.ui.spherical.SphericalCapIllustInspector
import org.ptilo.core.contracts.IllustSummaryDto
import org.ptilo.core.domain.DetailPresentationStyle
import org.ptilo.core.domain.DetailSidebarSide
import kotlin.test.Test

/**
 * 补齐 Ptilo 作品/小说详情页全形态视觉基线截图：
 * - 侧栏停靠（右/左，固定/悬浮）
 * - 悬浮居中（竖图三栏翼式 / 横图双栏 / 超宽底栏三种便当拓扑）
 * - 圆顶展开（Dome Sheet）
 * - 球冠空间（Spherical Cap）
 * - 小说详情页（悬浮居中 / 圆顶展开）
 */
@OptIn(ExperimentalMaterial3Api::class)
class PtiloVisualAuditDetailModesTest {

    @Composable
    private fun SampleBackgroundFeed(env: VisualAuditEnvironment, tier: PtiloWindowTier) {
        PtiloRecommendPage(
            rankingPreviewItems = VisualAuditFixtures.illusts.take(4),
            recommendedItems = VisualAuditFixtures.illusts,
            trendingTags = VisualAuditFixtures.trendingTags,
            hasMore = true,
            selectedId = 101L,
            settings = env.settings,
            windowTier = tier,
            isLoading = false,
            error = null,
            isLoggedIn = true,
            bottomPadding = 24.dp,
            onRefresh = {},
            onLoadMore = {},
            onOpenLogin = {},
            onOpenFullRanking = {},
            onSelectIllust = {},
            onQuickDownload = {},
            onSelectTagSearch = {}
        )
    }

    @Composable
    private fun SampleIllustInspector(
        env: VisualAuditEnvironment,
        illust: IllustSummaryDto,
        style: DetailPresentationStyle,
        side: DetailSidebarSide = DetailSidebarSide.RIGHT,
        pinned: Boolean = true,
        isPhone: Boolean,
        isWideOverlay: Boolean = !isPhone && style != DetailPresentationStyle.SIDE_PANEL,
        bottomPadDp: Int = 16,
    ) {
        IllustInspectorPane(
            artworkItem = illust.toPtiloArtworkItem(),
            settings = env.settings,
            pixivUseCases = env.pixivUseCases,
            bottomPadding = bottomPadDp.dp,
            presentationStyle = style,
            sidebarSide = side,
            sidebarPinned = pinned,
            isPhone = isPhone,
            isWideOverlay = isWideOverlay,
            sidebarWidthDp = 420,
            onChangeStyle = { _, _ -> },
            onChangeSidebarWidth = {},
            onClose = {},
            onOpenArtist = {},
            onOpenSeries = { _, _ -> },
            onSelectRelated = {},
            onOpenViewer = { _, _ -> },
            onTagClick = {},
            onBookmark = {},
            onDownload = {}
        )
    }

    @Test
    fun captureDetailPresentationModes() = withVisualAuditEnvironment { env ->
        val portraitIllust = VisualAuditFixtures.illusts[0] // 1000x1480, 3 pages
        val landscapeIllust = VisualAuditFixtures.illusts[2] // 1400x950, 1 page
        val ultrawideIllust = landscapeIllust.copy(id = 199L, title = "超宽全景 · 夕阳海岸线", width = 2400, height = 900)
        val sampleNovel = VisualAuditFixtures.novels.first()

        VisualAuditViewports.DESKTOP_AND_MOBILE.forEach { (platform, viewport) ->
            val tier = PtiloWindowTier.fromWidth(viewport.width)
            val isPhone = tier == PtiloWindowTier.PHONE

            // 1. 侧栏停靠（右侧固定 / 左侧固定）— 桌面端展示真实双栏停靠
            if (!isPhone) {
                runVisualAuditCapture(viewport, platform, "46a_inspector_illust_side_right_docked") {
                    VisualAuditHost(env, viewport) {
                        PtiloDockedDetailRow(
                            layout = PtiloDetailLayout.DOCKED_RIGHT,
                            motion = MaterialTheme.motionScheme,
                            detail = {
                                SampleIllustInspector(
                                    env = env,
                                    illust = portraitIllust,
                                    style = DetailPresentationStyle.SIDE_PANEL,
                                    side = DetailSidebarSide.RIGHT,
                                    pinned = true,
                                    isPhone = false,
                                    isWideOverlay = false
                                )
                            }
                        ) { contentModifier ->
                            Box(contentModifier) { SampleBackgroundFeed(env, tier) }
                        }
                    }
                }

                runVisualAuditCapture(viewport, platform, "46b_inspector_illust_side_left_docked") {
                    VisualAuditHost(env, viewport) {
                        PtiloDockedDetailRow(
                            layout = PtiloDetailLayout.DOCKED_LEFT,
                            motion = MaterialTheme.motionScheme,
                            detail = {
                                SampleIllustInspector(
                                    env = env,
                                    illust = portraitIllust,
                                    style = DetailPresentationStyle.SIDE_PANEL,
                                    side = DetailSidebarSide.LEFT,
                                    pinned = true,
                                    isPhone = false,
                                    isWideOverlay = false
                                )
                            }
                        ) { contentModifier ->
                            Box(contentModifier) { SampleBackgroundFeed(env, tier) }
                        }
                    }
                }

                // 2. 侧栏悬浮（右 / 左）
                runVisualAuditCapture(viewport, platform, "46c_inspector_illust_side_floating_right") {
                    VisualAuditHost(env, viewport) {
                        Box(Modifier.fillMaxSize()) {
                            SampleBackgroundFeed(env, tier)
                            PtiloDetailOverlays(
                                layout = PtiloDetailLayout.FLOATING_RIGHT,
                                isPhone = false,
                                motion = MaterialTheme.motionScheme,
                                onClose = {}
                            ) { style, wide, pad ->
                                SampleIllustInspector(
                                    env = env,
                                    illust = portraitIllust,
                                    style = style,
                                    side = DetailSidebarSide.RIGHT,
                                    pinned = false,
                                    isPhone = false,
                                    isWideOverlay = wide,
                                    bottomPadDp = pad.value.toInt()
                                )
                            }
                        }
                    }
                }

                runVisualAuditCapture(viewport, platform, "46d_inspector_illust_side_floating_left") {
                    VisualAuditHost(env, viewport) {
                        Box(Modifier.fillMaxSize()) {
                            SampleBackgroundFeed(env, tier)
                            PtiloDetailOverlays(
                                layout = PtiloDetailLayout.FLOATING_LEFT,
                                isPhone = false,
                                motion = MaterialTheme.motionScheme,
                                onClose = {}
                            ) { style, wide, pad ->
                                SampleIllustInspector(
                                    env = env,
                                    illust = portraitIllust,
                                    style = style,
                                    side = DetailSidebarSide.LEFT,
                                    pinned = false,
                                    isPhone = false,
                                    isWideOverlay = wide,
                                    bottomPadDp = pad.value.toInt()
                                )
                            }
                        }
                    }
                }
            }

            // 3. 悬浮居中（竖图三栏/双栏 + 横图双栏 + 超宽底栏）
            runVisualAuditCapture(viewport, platform, "47a_inspector_illust_floating_portrait") {
                VisualAuditHost(env, viewport) {
                    Box(Modifier.fillMaxSize()) {
                        SampleBackgroundFeed(env, tier)
                        PtiloDetailOverlays(
                            layout = PtiloDetailLayout.CENTER,
                            isPhone = isPhone,
                            motion = MaterialTheme.motionScheme,
                            onClose = {}
                        ) { style, wide, pad ->
                            SampleIllustInspector(
                                env = env,
                                illust = portraitIllust,
                                style = style,
                                isPhone = isPhone,
                                isWideOverlay = wide,
                                bottomPadDp = pad.value.toInt()
                            )
                        }
                    }
                }
            }

            runVisualAuditCapture(viewport, platform, "47b_inspector_illust_floating_landscape") {
                VisualAuditHost(env, viewport) {
                    Box(Modifier.fillMaxSize()) {
                        SampleBackgroundFeed(env, tier)
                        PtiloDetailOverlays(
                            layout = PtiloDetailLayout.CENTER,
                            isPhone = isPhone,
                            motion = MaterialTheme.motionScheme,
                            onClose = {}
                        ) { style, wide, pad ->
                            SampleIllustInspector(
                                env = env,
                                illust = landscapeIllust,
                                style = style,
                                isPhone = isPhone,
                                isWideOverlay = wide,
                                bottomPadDp = pad.value.toInt()
                            )
                        }
                    }
                }
            }

            runVisualAuditCapture(viewport, platform, "47c_inspector_illust_floating_ultrawide") {
                VisualAuditHost(env, viewport) {
                    Box(Modifier.fillMaxSize()) {
                        SampleBackgroundFeed(env, tier)
                        PtiloDetailOverlays(
                            layout = PtiloDetailLayout.CENTER,
                            isPhone = isPhone,
                            motion = MaterialTheme.motionScheme,
                            onClose = {}
                        ) { style, wide, pad ->
                            SampleIllustInspector(
                                env = env,
                                illust = ultrawideIllust,
                                style = style,
                                isPhone = isPhone,
                                isWideOverlay = wide,
                                bottomPadDp = pad.value.toInt()
                            )
                        }
                    }
                }
            }

            // 4. 圆顶展开（Dome Sheet）
            runVisualAuditCapture(viewport, platform, "47d_inspector_illust_dome_sheet") {
                VisualAuditHost(env, viewport) {
                    Box(Modifier.fillMaxSize()) {
                        SampleBackgroundFeed(env, tier)
                        PtiloDetailOverlays(
                            layout = PtiloDetailLayout.DOME,
                            isPhone = isPhone,
                            motion = MaterialTheme.motionScheme,
                            onClose = {}
                        ) { style, wide, pad ->
                            SampleIllustInspector(
                                env = env,
                                illust = portraitIllust,
                                style = style,
                                isPhone = isPhone,
                                isWideOverlay = wide,
                                bottomPadDp = pad.value.toInt()
                            )
                        }
                    }
                }
            }

            // 5. 球冠空间（Spherical Cap）
            runVisualAuditCapture(viewport, platform, "47e_inspector_illust_spherical_cap") {
                VisualAuditHost(env, viewport) {
                    SphericalCapIllustInspector(
                        illust = portraitIllust,
                        detailTags = VisualAuditFixtures.workTags,
                        detailCaption = "使用平板绘制的水彩风格海边日常练习，欢迎收藏与评论交流。",
                        pageUrls = listOf(
                            "https://img.invalid/101_p0.jpg",
                            "https://img.invalid/101_p1.jpg",
                            "https://img.invalid/101_p2.jpg"
                        ),
                        activePageIndex = 0,
                        relatedItems = VisualAuditFixtures.illusts.drop(1),
                        relatedStatus = InspectorLoadStatus.Ready,
                        comments = VisualAuditFixtures.comments,
                        commentsStatus = InspectorLoadStatus.Ready,
                        bookmarked = false,
                        isWatchLater = true,
                        settings = env.settings,
                        isPhone = isPhone,
                        showContainerControls = true,
                        presentationStyle = DetailPresentationStyle.FLOATING_CENTER,
                        sidebarSide = DetailSidebarSide.RIGHT,
                        onChangeStyle = { _, _ -> },
                        onSwitchToClassic = {},
                        onSelectPage = {},
                        onOpenViewer = { _, _ -> },
                        onOpenArtist = {},
                        onSelectRelated = {},
                        onTagClick = {},
                        onBookmark = {},
                        onDownload = {},
                        onOpenComments = {},
                        onClose = {}
                    )
                }
            }

            // 6. 小说详情页（悬浮居中 & 圆顶展开）
            runVisualAuditCapture(viewport, platform, "48a_inspector_novel_floating") {
                VisualAuditHost(env, viewport) {
                    Box(Modifier.fillMaxSize()) {
                        SampleBackgroundFeed(env, tier)
                        PtiloDetailOverlays(
                            layout = PtiloDetailLayout.CENTER,
                            isPhone = isPhone,
                            motion = MaterialTheme.motionScheme,
                            onClose = {}
                        ) { style, wide, pad ->
                            NovelInspectorPane(
                                novel = sampleNovel,
                                settings = env.settings,
                                pixivUseCases = env.pixivUseCases,
                                bottomPadding = pad,
                                presentationStyle = style,
                                sidebarSide = DetailSidebarSide.RIGHT,
                                isPhone = isPhone,
                                isWideOverlay = wide,
                                sidebarWidthDp = 420,
                                onChangeStyle = { _, _ -> },
                                onChangeSidebarWidth = {},
                                onClose = {},
                                onStartReading = {},
                                onOpenArtist = { _, _ -> },
                                onTagClick = {},
                                onBookmark = {},
                                onMessage = {}
                            )
                        }
                    }
                }
            }

            runVisualAuditCapture(viewport, platform, "48b_inspector_novel_dome") {
                VisualAuditHost(env, viewport) {
                    Box(Modifier.fillMaxSize()) {
                        SampleBackgroundFeed(env, tier)
                        PtiloDetailOverlays(
                            layout = PtiloDetailLayout.DOME,
                            isPhone = isPhone,
                            motion = MaterialTheme.motionScheme,
                            onClose = {}
                        ) { style, wide, pad ->
                            NovelInspectorPane(
                                novel = sampleNovel,
                                settings = env.settings,
                                pixivUseCases = env.pixivUseCases,
                                bottomPadding = pad,
                                presentationStyle = style,
                                sidebarSide = DetailSidebarSide.RIGHT,
                                isPhone = isPhone,
                                isWideOverlay = wide,
                                sidebarWidthDp = 420,
                                onChangeStyle = { _, _ -> },
                                onChangeSidebarWidth = {},
                                onClose = {},
                                onStartReading = {},
                                onOpenArtist = { _, _ -> },
                                onTagClick = {},
                                onBookmark = {},
                                onMessage = {}
                            )
                        }
                    }
                }
            }
        }
    }
}
