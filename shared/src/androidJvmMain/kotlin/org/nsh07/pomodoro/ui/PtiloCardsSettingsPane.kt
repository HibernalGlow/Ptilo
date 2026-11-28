package org.nsh07.pomodoro.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme.colorScheme
import androidx.compose.material3.MaterialTheme.typography
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.launch
import org.jetbrains.compose.resources.DrawableResource
import org.jetbrains.compose.resources.painterResource
import org.nsh07.pomodoro.data.TopicShape
import org.nsh07.pomodoro.ui.selection.PtiloDisableSelection
import org.nsh07.pomodoro.ui.theme.CustomColors.detailPaneTopBarColors
import org.nsh07.pomodoro.ui.theme.LocalAppFonts
import org.nsh07.pomodoro.ui.theme.TomatoShapeDefaults.PANE_MAX_WIDTH
import org.ptilo.core.domain.CardAspectMode
import org.ptilo.core.domain.CardInfoStyle
import org.ptilo.core.domain.CardInformationPreferences
import org.ptilo.core.domain.FeedLayoutMode
import org.ptilo.core.domain.MultiImageLayoutMode
import org.ptilo.core.domain.PtiloSettings
import org.ptilo.core.domain.SocialPostColumnMode
import org.ptilo.core.domain.cardInformation
import org.ptilo.core.domain.withCardInformation
import kotlin.math.roundToInt
import tomato.shared.generated.resources.Res
import tomato.shared.generated.resources.arrow_back
import tomato.shared.generated.resources.bolt
import tomato.shared.generated.resources.bookmark
import tomato.shared.generated.resources.check
import tomato.shared.generated.resources.contrast
import tomato.shared.generated.resources.download
import tomato.shared.generated.resources.grid_view
import tomato.shared.generated.resources.info
import tomato.shared.generated.resources.mobile_text
import tomato.shared.generated.resources.palette
import tomato.shared.generated.resources.refresh
import tomato.shared.generated.resources.view_day

private enum class CardsSettingsPage(val label: String) {
    FRAME("画框样式"),
    INFO("信息元素"),
    FEED("信息流与手势"),
    ARTISTS("推荐画师")
}

private data class CardToggleSpec(
    val title: String,
    val subtitle: String,
    val icon: DrawableResource,
    val shape: TopicShape,
    val checked: Boolean,
    val onCheckedChange: (Boolean) -> Unit
)

@OptIn(ExperimentalMaterial3Api::class, ExperimentalMaterial3ExpressiveApi::class)
@Composable
internal fun CardsSettingsDetailPane(
    settings: PtiloSettings,
    bottomPadding: Dp,
    onBack: (() -> Unit)? = null,
    initialJumpItemIndex: Int? = null,
    onUpdateSettings: (PtiloSettings) -> Unit,
    @Suppress("UNUSED_PARAMETER") onOpenCardCustomize: () -> Unit = {}
) {
    val scope = rememberCoroutineScope()
    var previewLayout by rememberSaveable { mutableStateOf(FeedLayoutMode.MASONRY) }
    val pagerState = rememberPagerState(pageCount = { CardsSettingsPage.entries.size })

    LaunchedEffect(initialJumpItemIndex) {
        val targetPage = when {
            initialJumpItemIndex == null -> return@LaunchedEffect
            initialJumpItemIndex == 3 -> 1
            initialJumpItemIndex in 4..5 -> 3
            else -> 0
        }
        pagerState.animateScrollToPage(targetPage)
    }

    val resetCardDefaults = {
        onUpdateSettings(
            settings.copy(
                cards = settings.cards.copy(
                    cardAspectMode = CardAspectMode.MASONRY,
                    cardInfoStyle = CardInfoStyle.BELOW,
                    cardMinWidthDp = 210,
                    cardCornerRadiusDp = 18,
                    cardGridSpacingDp = 12,
                    cardBorderWidthDp = 0,
                    cardElevationDp = 1,
                    cardOverlayOpacity = 0.62f,
                    cardTitleMaxLines = 1,
                    cardShowTitle = true,
                    cardShowTags = false,
                    socialCardInformation = CardInformationPreferences(),
                    cardShowAuthor = true,
                    cardShowAuthorAvatar = true,
                    cardShowBookmarks = true,
                    cardShowBadges = true,
                    cardShowQuickDownload = false
                )
            )
        )
    }

    Box(contentAlignment = Alignment.TopCenter, modifier = Modifier.fillMaxSize()) {
        Scaffold(
            topBar = {
                TopAppBar(
                    title = {
                        Text("画框与卡片", fontFamily = LocalAppFonts.current.topBarTitle)
                    },
                    navigationIcon = {
                        if (onBack != null) {
                            PtiloDisableSelection {
                                FilledTonalIconButton(
                                    onClick = onBack,
                                    shapes = IconButtonDefaults.shapes(),
                                    modifier = Modifier.padding(start = 8.dp)
                                ) {
                                    Icon(painterResource(Res.drawable.arrow_back), contentDescription = "返回")
                                }
                            }
                        }
                    },
                    colors = detailPaneTopBarColors
                )
            },
            containerColor = detailPaneTopBarColors.containerColor,
            modifier = Modifier.widthIn(max = PANE_MAX_WIDTH).fillMaxSize()
        ) { innerPadding ->
            Column(
                verticalArrangement = Arrangement.spacedBy(10.dp),
                modifier = Modifier
                    .fillMaxSize()
                    .padding(top = innerPadding.calculateTopPadding())
                    .padding(horizontal = 16.dp)
            ) {
                CardsLivePreviewStage(
                    settings = settings,
                    previewLayout = previewLayout,
                    onPreviewLayoutChange = { previewLayout = it },
                    onResetDefaults = resetCardDefaults
                )

                PtiloDisableSelection {
                    PtiloConnectedTabGroup(
                        items = CardsSettingsPage.entries,
                        selectedItem = CardsSettingsPage.entries[pagerState.currentPage],
                        label = { it.label },
                        onSelect = { target ->
                            scope.launch { pagerState.animateScrollToPage(target.ordinal) }
                        },
                        fillWidth = true,
                        compact = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                }

                HorizontalPager(
                    state = pagerState,
                    modifier = Modifier.weight(1f).fillMaxWidth()
                ) { pageIndex ->
                    when (CardsSettingsPage.entries[pageIndex]) {
                        CardsSettingsPage.FRAME -> CardFrameStylePage(
                            settings = settings,
                            bottomPadding = bottomPadding,
                            onUpdateSettings = onUpdateSettings
                        )
                        CardsSettingsPage.INFO -> CardInfoElementsPage(
                            settings = settings,
                            layout = previewLayout,
                            bottomPadding = bottomPadding,
                            onUpdateSettings = onUpdateSettings
                        )
                        CardsSettingsPage.FEED -> CardFeedPresentationPage(
                            settings = settings,
                            bottomPadding = bottomPadding,
                            onUpdateSettings = onUpdateSettings
                        )
                        CardsSettingsPage.ARTISTS -> RecommendedArtistsCardPage(
                            settings = settings,
                            bottomPadding = bottomPadding,
                            onUpdateSettings = onUpdateSettings
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun CardFrameStylePage(
    settings: PtiloSettings,
    bottomPadding: Dp,
    onUpdateSettings: (PtiloSettings) -> Unit
) {
    LazyColumn(
        verticalArrangement = Arrangement.spacedBy(12.dp),
        contentPadding = PaddingValues(top = 4.dp, bottom = bottomPadding + 16.dp),
        modifier = Modifier.fillMaxSize()
    ) {
        item(key = "card-aspect-carousel") {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("图片裁剪比例（左右滑动预览）", style = typography.titleSmall, fontWeight = FontWeight.Bold, color = colorScheme.primary)
                CardAspectPeekCarousel(
                    selectedMode = settings.cardAspectMode,
                    cornerRadiusDp = settings.cardCornerRadiusDp,
                    onSelectMode = { mode ->
                        onUpdateSettings(settings.copy(cards = settings.cards.copy(cardAspectMode = mode)))
                    }
                )
            }
        }

        item(key = "card-geometry-sliders") {
            Surface(shape = RoundedCornerShape(24.dp), color = colorScheme.surfaceContainerHigh, modifier = Modifier.fillMaxWidth()) {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.padding(14.dp)) {
                    Text("画框几何与质感", style = typography.labelLarge, color = colorScheme.primary)
                    CompactSliderControl(
                        label = "卡片最小列宽（密度）",
                        valueText = "${settings.cardMinWidthDp} dp",
                        value = settings.cardMinWidthDp.toFloat(),
                        valueRange = 140f..320f,
                        onValueChange = { onUpdateSettings(settings.copy(cards = settings.cards.copy(cardMinWidthDp = it.roundToInt()))) }
                    )
                    CompactSliderControl(
                        label = "画框圆角大小",
                        valueText = "${settings.cardCornerRadiusDp} dp",
                        value = settings.cardCornerRadiusDp.toFloat(),
                        valueRange = 4f..32f,
                        onValueChange = { onUpdateSettings(settings.copy(cards = settings.cards.copy(cardCornerRadiusDp = it.roundToInt()))) }
                    )
                    CompactSliderControl(
                        label = "画框网格间距",
                        valueText = "${settings.cardGridSpacingDp} dp",
                        value = settings.cardGridSpacingDp.toFloat(),
                        valueRange = 4f..24f,
                        onValueChange = { onUpdateSettings(settings.copy(cards = settings.cards.copy(cardGridSpacingDp = it.roundToInt()))) }
                    )
                    CompactSliderControl(
                        label = "画框描边宽度",
                        valueText = "${settings.cardBorderWidthDp} dp",
                        value = settings.cardBorderWidthDp.toFloat(),
                        valueRange = 0f..4f,
                        onValueChange = { onUpdateSettings(settings.copy(cards = settings.cards.copy(cardBorderWidthDp = it.roundToInt()))) }
                    )
                    CompactSliderControl(
                        label = "画框阴影层级",
                        valueText = "${settings.cardElevationDp} dp",
                        value = settings.cardElevationDp.toFloat(),
                        valueRange = 0f..8f,
                        onValueChange = { onUpdateSettings(settings.copy(cards = settings.cards.copy(cardElevationDp = it.roundToInt()))) }
                    )
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun CardInfoElementsPage(
    settings: PtiloSettings,
    layout: FeedLayoutMode,
    bottomPadding: Dp,
    onUpdateSettings: (PtiloSettings) -> Unit
) {
    val info = settings.cardInformation(layout)
    val update: (CardInformationPreferences) -> Unit = { next ->
        onUpdateSettings(settings.withCardInformation(layout, next))
    }

    val toggleSpecs = buildList {
        if (info.style != CardInfoStyle.MINIMAL) {
            add(CardToggleSpec("作品标题", "显示标题文字", Res.drawable.mobile_text, TopicShape.ARCH, info.showTitle) { update(info.copy(showTitle = it)) })
            add(CardToggleSpec("作品标签", "展示主题标签", Res.drawable.bookmark, TopicShape.CLOVER_4_LEAF, info.showTags) { update(info.copy(showTags = it)) })
            add(
                CardToggleSpec(
                    if (layout == FeedLayoutMode.SOCIAL) "画师名与简介" else "画师名称",
                    "展示作者信息",
                    Res.drawable.palette,
                    TopicShape.FLOWER,
                    info.showAuthor
                ) { update(info.copy(showAuthor = it)) }
            )
            add(CardToggleSpec("画师头像", "显示作者头像", Res.drawable.info, TopicShape.COOKIE_9_SIDED, info.showAuthorAvatar) { update(info.copy(showAuthorAvatar = it)) })
            add(CardToggleSpec("收藏热度", "显示收藏数量", Res.drawable.bolt, TopicShape.SUNNY, info.showBookmarks) { update(info.copy(showBookmarks = it)) })
        }
        add(CardToggleSpec("作品角标", "页数 / AI / R-18", Res.drawable.contrast, TopicShape.COOKIE_7_SIDED, info.showBadges) { update(info.copy(showBadges = it)) })
        add(CardToggleSpec("快捷下载按钮", "卡片角标一键下载", Res.drawable.download, TopicShape.SOFT_BURST, info.showQuickDownload) { update(info.copy(showQuickDownload = it)) })
    }

    LazyColumn(
        verticalArrangement = Arrangement.spacedBy(10.dp),
        contentPadding = PaddingValues(top = 4.dp, bottom = bottomPadding + 16.dp),
        modifier = Modifier.fillMaxSize()
    ) {
        item(key = "info-style-card") {
            Surface(shape = RoundedCornerShape(24.dp), color = colorScheme.surfaceContainerHigh, modifier = Modifier.fillMaxWidth()) {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.padding(14.dp)) {
                    Text(
                        "当前编辑：${layout.displayName}（顶部切换可分别保存）",
                        style = typography.labelLarge,
                        color = colorScheme.primary
                    )
                    PtiloConnectedTabGroup(
                        items = CardInfoStyle.entries,
                        selectedItem = info.style,
                        label = {
                            when (it) {
                                CardInfoStyle.BELOW -> "图下信息栏"
                                CardInfoStyle.OVERLAY -> "图片叠层"
                                CardInfoStyle.MINIMAL -> "纯图极简"
                            }
                        },
                        onSelect = { update(info.copy(style = it)) },
                        fillWidth = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    if (info.style == CardInfoStyle.OVERLAY) {
                        CompactSliderControl(
                            label = "叠层不透明度",
                            valueText = "${(info.overlayOpacity * 100).roundToInt()}%",
                            value = info.overlayOpacity,
                            valueRange = 0.2f..0.95f,
                            onValueChange = { update(info.copy(overlayOpacity = it)) }
                        )
                    }
                    if (info.style != CardInfoStyle.MINIMAL && info.showTitle) {
                        FlowRow(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalArrangement = Arrangement.spacedBy(6.dp),
                            itemVerticalAlignment = Alignment.CenterVertically
                        ) {
                            Text("标题最大行数", style = typography.bodyMedium)
                            PtiloConnectedTabGroup(
                                items = (1..3).toList(),
                                selectedItem = info.titleMaxLines,
                                label = { "$it 行" },
                                onSelect = { update(info.copy(titleMaxLines = it)) },
                                compact = true
                            )
                        }
                    }
                }
            }
        }

        toggleSpecs.chunked(2).forEachIndexed { idx, pair ->
            item(key = "info-toggle-row-$idx") {
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
                    pair.forEach { spec ->
                        ExpressiveBentoToggleCard(
                            checked = spec.checked,
                            icon = spec.icon,
                            title = spec.title,
                            subtitle = spec.subtitle,
                            badgeShape = spec.shape,
                            onCheckedChange = spec.onCheckedChange,
                            modifier = Modifier.weight(1f)
                        )
                    }
                    if (pair.size == 1) Spacer(Modifier.weight(1f))
                }
            }
        }
    }
}

@Composable
private fun CardFeedPresentationPage(
    settings: PtiloSettings,
    bottomPadding: Dp,
    onUpdateSettings: (PtiloSettings) -> Unit
) {
    val fp = settings.feedPresentation
    val socialWidth = settings.socialFeedMinWidthDp.coerceIn(SOCIAL_MIN_WIDTH_MIN, SOCIAL_MIN_WIDTH_MAX)
    val multiColThreshold = settings.socialMultiColumnThresholdDp.coerceIn(
        SOCIAL_MULTI_COLUMN_THRESHOLD_MIN,
        SOCIAL_MULTI_COLUMN_THRESHOLD_MAX
    )
    val stepThreshold = fp.feedSwipeStepThresholdDp.coerceIn(
        FEED_SWIPE_STEP_THRESHOLD_MIN,
        FEED_SWIPE_STEP_THRESHOLD_MAX
    )

    val feedToggles = listOf(
        CardToggleSpec("瀑布流多图轮播", "卡片内横滑预览多图", Res.drawable.grid_view, TopicShape.FLOWER, fp.masonryMultiImageCarousel) {
            onUpdateSettings(settings.copy(feedPresentation = fp.copy(masonryMultiImageCarousel = it)))
        },
        CardToggleSpec("单图帖自适应合并", "跳过多图并排单图帖", Res.drawable.view_day, TopicShape.CLOVER_4_LEAF, settings.mergeSingleImagePosts) {
            onUpdateSettings(settings.copy(feedPresentation = fp.copy(mergeSingleImagePosts = it)))
        },
        CardToggleSpec("瀑布流轻滑翻项", "上滑平滑滚到下一行", Res.drawable.bolt, TopicShape.SUNNY, fp.masonrySwipeStepScroll) {
            onUpdateSettings(settings.copy(feedPresentation = fp.copy(masonrySwipeStepScroll = it)))
        },
        CardToggleSpec("信息流轻滑翻项", "上滑平滑切下一条帖", Res.drawable.refresh, TopicShape.COOKIE_9_SIDED, fp.socialSwipeStepScroll) {
            onUpdateSettings(settings.copy(feedPresentation = fp.copy(socialSwipeStepScroll = it)))
        },
        CardToggleSpec("多图按点击定位", "点第几张进第几页", Res.drawable.check, TopicShape.SOFT_BURST, settings.ptiloExtensions.openSocialImageAtPage) {
            onUpdateSettings(settings.copy(ptiloExtensions = settings.ptiloExtensions.copy(openSocialImageAtPage = it)))
        }
    )

    LazyColumn(
        verticalArrangement = Arrangement.spacedBy(10.dp),
        contentPadding = PaddingValues(top = 4.dp, bottom = bottomPadding + 16.dp),
        modifier = Modifier.fillMaxSize()
    ) {
        item(key = "feed-destinations") {
            Surface(shape = RoundedCornerShape(24.dp), color = colorScheme.surfaceContainerHigh, modifier = Modifier.fillMaxWidth()) {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.padding(14.dp)) {
                    Text("各入口信息流布局", style = typography.labelLarge, color = colorScheme.primary)
                    FeedLayoutDestination.entries.forEach { dest ->
                        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Text(dest.label, style = typography.bodyMedium)
                            PtiloConnectedTabGroup(
                                items = FeedLayoutMode.entries,
                                selectedItem = dest.mode(settings),
                                label = { it.displayName },
                                onSelect = { onUpdateSettings(dest.update(settings, it)) },
                                fillWidth = true,
                                compact = true,
                                modifier = Modifier.fillMaxWidth()
                            )
                        }
                    }
                }
            }
        }

        feedToggles.chunked(2).forEachIndexed { idx, pair ->
            item(key = "feed-toggle-row-$idx") {
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
                    pair.forEach { spec ->
                        ExpressiveBentoToggleCard(
                            checked = spec.checked,
                            icon = spec.icon,
                            title = spec.title,
                            subtitle = spec.subtitle,
                            badgeShape = spec.shape,
                            onCheckedChange = spec.onCheckedChange,
                            modifier = Modifier.weight(1f)
                        )
                    }
                    if (pair.size == 1) Spacer(Modifier.weight(1f))
                }
            }
        }

        item(key = "feed-social-sliders") {
            Surface(shape = RoundedCornerShape(24.dp), color = colorScheme.surfaceContainerHigh, modifier = Modifier.fillMaxWidth()) {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.padding(14.dp)) {
                    Text("社交信息流列宽与多图排列", style = typography.labelLarge, color = colorScheme.primary)
                    CompactSliderControl(
                        label = "信息流列宽（密度）",
                        valueText = "${socialDensityTierLabel(socialWidth)} · $socialWidth dp",
                        value = socialWidth.toFloat(),
                        valueRange = SOCIAL_MIN_WIDTH_MIN.toFloat()..SOCIAL_MIN_WIDTH_MAX.toFloat(),
                        onValueChange = { onUpdateSettings(settings.copy(feedPresentation = fp.copy(socialFeedMinWidthDp = it.roundToInt()))) }
                    )
                    CompactSliderControl(
                        label = "外层多列触发阈值",
                        valueText = "$multiColThreshold dp",
                        value = multiColThreshold.toFloat(),
                        valueRange = SOCIAL_MULTI_COLUMN_THRESHOLD_MIN.toFloat()..SOCIAL_MULTI_COLUMN_THRESHOLD_MAX.toFloat(),
                        onValueChange = { onUpdateSettings(settings.copy(feedPresentation = fp.copy(socialMultiColumnThresholdDp = it.roundToInt()))) }
                    )
                    if (fp.masonrySwipeStepScroll || fp.socialSwipeStepScroll) {
                        CompactSliderControl(
                            label = "轻滑翻项触发距离",
                            valueText = "$stepThreshold dp",
                            value = stepThreshold.toFloat(),
                            valueRange = FEED_SWIPE_STEP_THRESHOLD_MIN.toFloat()..FEED_SWIPE_STEP_THRESHOLD_MAX.toFloat(),
                            onValueChange = { onUpdateSettings(settings.copy(feedPresentation = fp.copy(feedSwipeStepThresholdDp = it.roundToInt()))) }
                        )
                    }
                    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text("多图排列", style = typography.bodyMedium)
                        PtiloConnectedTabGroup(
                            items = MultiImageLayoutMode.entries,
                            selectedItem = settings.multiImageLayoutMode,
                            label = { it.displayName },
                            onSelect = { onUpdateSettings(settings.copy(feedPresentation = fp.copy(multiImageLayoutMode = it))) },
                            fillWidth = true,
                            compact = true,
                            modifier = Modifier.fillMaxWidth()
                        )
                    }
                    if (!settings.mergeSingleImagePosts) {
                        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Text("单图帖子列数", style = typography.bodyMedium)
                            PtiloConnectedTabGroup(
                                items = SocialPostColumnMode.entries,
                                selectedItem = settings.socialPostColumnMode,
                                label = { it.displayName },
                                onSelect = { onUpdateSettings(settings.copy(feedPresentation = fp.copy(socialPostColumnMode = it))) },
                                fillWidth = true,
                                compact = true,
                                modifier = Modifier.fillMaxWidth()
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun RecommendedArtistsCardPage(
    settings: PtiloSettings,
    bottomPadding: Dp,
    onUpdateSettings: (PtiloSettings) -> Unit
) {
    LazyColumn(
        verticalArrangement = Arrangement.spacedBy(12.dp),
        contentPadding = PaddingValues(top = 4.dp, bottom = bottomPadding + 16.dp),
        modifier = Modifier.fillMaxSize()
    ) {
        item(key = "artist-preview-count") {
            Surface(shape = RoundedCornerShape(24.dp), color = colorScheme.surfaceContainerHigh, modifier = Modifier.fillMaxWidth()) {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.padding(14.dp)) {
                    Text("推荐画师展示密度", style = typography.labelLarge, color = colorScheme.primary)
                    CompactSliderControl(
                        label = "每位画师展示作品数",
                        valueText = "${settings.ptiloExtensions.recommendedArtistPreviewCount} 张",
                        value = settings.ptiloExtensions.recommendedArtistPreviewCount.toFloat(),
                        valueRange = 2f..12f,
                        steps = 9,
                        onValueChange = {
                            onUpdateSettings(
                                settings.copy(
                                    ptiloExtensions = settings.ptiloExtensions.copy(recommendedArtistPreviewCount = it.roundToInt())
                                )
                            )
                        }
                    )
                }
            }
        }
        item(key = "artist-refresh-switch") {
            ExpressiveSwitchItem(
                checked = settings.ptiloExtensions.refreshRecommendedArtistsOnFollowingEnter,
                icon = Res.drawable.refresh,
                title = "切到动态时刷新推荐画师",
                description = "默认关闭：沿用上次缓存的推荐画师；开启后每次进入关注动态都会重新推荐一批",
                index = 0,
                count = 1,
                onCheckedChange = {
                    onUpdateSettings(
                        settings.copy(
                            ptiloExtensions = settings.ptiloExtensions.copy(refreshRecommendedArtistsOnFollowingEnter = it)
                        )
                    )
                }
            )
        }
    }
}

@Composable
internal fun CompactSliderControl(
    label: String,
    valueText: String,
    value: Float,
    valueRange: ClosedFloatingPointRange<Float>,
    steps: Int = 0,
    onValueChange: (Float) -> Unit
) {
    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Text(label, style = typography.bodyMedium)
            Text(valueText, style = typography.labelLarge, fontWeight = FontWeight.Bold, color = colorScheme.primary)
        }
        Slider(value = value, onValueChange = onValueChange, valueRange = valueRange, steps = steps)
    }
}
