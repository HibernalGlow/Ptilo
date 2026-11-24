package org.nsh07.pomodoro.ui

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.material3.MaterialExpressiveTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.MouseButton
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performMouseInput
import androidx.compose.ui.test.runComposeUiTest
import androidx.compose.ui.unit.dp
import org.nsh07.pomodoro.ui.widgets.PtiloWidgetScope
import org.nsh07.pomodoro.ui.widgets.PtiloWidgetSizeClass
import org.nsh07.pomodoro.ui.contextmenu.ptiloTagMenuClickable
import org.ptilo.core.contracts.WorkTagDto
import org.ptilo.core.domain.WidgetSpan
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

@OptIn(ExperimentalTestApi::class)
class PtiloTagMultiSelectTest {
    @Test
    fun favoriteNamesKeepSearchSpellingAndUseNormalizedKeys() {
        val saved = updateFavoriteTagNames(emptyMap(), listOf(" #Blue Sky ", "blue sky", "夜空", " # "), true)
        assertEquals(mapOf("blue sky" to "Blue Sky", "夜空" to "夜空"), saved)
        assertEquals(mapOf("夜空" to "夜空"), updateFavoriteTagNames(saved, listOf("BLUE SKY"), false))
    }

    @Test
    fun mixedSelectionOnlyChangesTagsThatNeedEachAction() {
        val actions = PtiloTagBatchActions(setOf("blue sky"), setOf("夜空")) { _, _ -> }
        val selected = listOf("Blue Sky", "夜空")
        assertEquals(listOf("夜空"), actions.targets(PtiloTagBatchAction.FAVORITE, selected))
        assertEquals(listOf("Blue Sky"), actions.targets(PtiloTagBatchAction.UNFAVORITE, selected))
        assertEquals(listOf("Blue Sky"), actions.targets(PtiloTagBatchAction.MUTE, selected))
        assertEquals(listOf("夜空"), actions.targets(PtiloTagBatchAction.UNMUTE, selected))
        assertEquals(selected, actions.targets(PtiloTagBatchAction.COPY, selected))
    }

    @Test
    fun primaryClickOpensTagMenuAndMultiSelectSupportsBatchActionsAt360dp() = runComposeUiTest {
        val searches = mutableListOf<String>()
        val applied = mutableListOf<Pair<PtiloTagBatchAction, List<String>>>()
        setContent {
            MaterialExpressiveTheme {
                Box(Modifier.size(width = 360.dp, height = 650.dp)) {
                    PtiloTagCollection(
                        tags = listOf(WorkTagDto("夜空"), WorkTagDto("星光")),
                        onTagClick = { searches += it },
                        initialExpanded = true,
                        batchActions = PtiloTagBatchActions(emptySet(), emptySet()) { action, tags -> applied += action to tags }
                    )
                }
            }
        }
        // 单击标签不再直接搜索，而是打开标签操作菜单；搜索从菜单里触发。
        onNodeWithText("夜空").performClick()
        onNodeWithText("搜索此标签").assertIsDisplayed().performClick()
        runOnIdle { assertEquals(listOf("夜空"), searches) }
        onNodeWithText("多选").performClick()
        onNodeWithText("夜空").performClick()
        onNodeWithText("星光").performClick()
        for (label in listOf("完成", "清空", "搜索所选", "批量操作")) {
            val bounds = onNodeWithText(label).assertIsDisplayed().getUnclippedBoundsInRoot()
            assertTrue(bounds.left >= 0.dp && bounds.right <= 360.dp)
        }
        onNodeWithText("批量操作").performClick()
        onNodeWithText("收藏标签（2）").performClick()
        runOnIdle { assertEquals(listOf(PtiloTagBatchAction.FAVORITE to listOf("夜空", "星光")), applied) }
        onNodeWithText("搜索所选").performClick()
        runOnIdle { assertEquals(listOf("夜空", "夜空 星光"), searches) }
    }

    @Test
    fun desktopPrimaryClickOpensCardTagMenu() = runComposeUiTest {
        val searches = mutableStateOf(0)
        setContent {
            MaterialExpressiveTheme {
                PtiloTagPill(
                    tag = ClassifiedCardTag("Blue Sky", TagHighlightKind.NORMAL),
                    overlay = false,
                    maxChipWidth = 200.dp,
                    onClick = { searches.value++ }
                )
            }
        }
        onNodeWithText("#Blue Sky").performClick()
        onNodeWithText("复制标签原名").assertIsDisplayed()
        runOnIdle { assertEquals(0, searches.value) }
    }

    @Test
    fun favoriteTagsWidgetSearchesSelectedTagsAt400By890Dp() = runComposeUiTest {
        val searches = mutableListOf<String>()
        setContent {
            MaterialExpressiveTheme {
                ProvideExpressiveShapes(settings = org.ptilo.core.domain.PtiloSettings()) {
                    Box(Modifier.size(width = 400.dp, height = 890.dp)) {
                        FavoriteTagsWidget(
                            scope = PtiloWidgetScope(
                                id = SearchWidgetIds.FAVORITE_TAGS,
                                effectiveSpan = WidgetSpan.WIDE_2X1,
                                declaredSpan = WidgetSpan.BANNER_4X1,
                                sizeClass = PtiloWidgetSizeClass.WIDE,
                                widthDp = 400.dp,
                                heightDp = 132.dp,
                                isEditing = false,
                                flexibleHeight = true
                            ),
                            tags = listOf("Blue Sky", "夜空"),
                            onSearch = { searches += it },
                            batchActions = PtiloTagBatchActions(setOf("blue sky", "夜空"), emptySet()) { _, _ -> }
                        )
                    }
                }
            }
        }
        onNodeWithText("多选").performClick()
        onNodeWithText("Blue Sky").performClick()
        onNodeWithText("夜空").performClick()
        onNodeWithText("搜索所选").assertIsDisplayed().performClick()
        runOnIdle { assertEquals(listOf("Blue Sky 夜空"), searches) }
    }

    @Test
    fun desktopSecondaryClickOpensMenuInsteadOfActivatingTag() = runComposeUiTest {
        val clicks = mutableStateOf(0)
        val menus = mutableStateOf(0)
        setContent {
            MaterialExpressiveTheme {
                Text("标签", Modifier.ptiloTagMenuClickable(onClick = { clicks.value++ }, onOpenMenu = { menus.value++ }))
            }
        }
        onNodeWithText("标签").performMouseInput {
            moveTo(center)
            press(MouseButton.Secondary)
            release(MouseButton.Secondary)
        }
        runOnIdle {
            assertEquals(0, clicks.value)
            assertEquals(1, menus.value)
        }
    }
}
