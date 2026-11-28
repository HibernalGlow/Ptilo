package org.nsh07.pomodoro.ui

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material3.MaterialExpressiveTheme
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsOff
import androidx.compose.ui.test.assertIsOn
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.runComposeUiTest
import androidx.compose.ui.unit.dp
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

@OptIn(ExperimentalTestApi::class)
class PtiloTagExplorerSelectionTest {
    @Test
    fun selectingInTheCloudKeepsStatusAndPositionAt360Dp() = verifySelection(index = false)

    @Test
    fun selectingInTheIndexKeepsStatusAndPositionAt360Dp() = verifySelection(index = true)

    private fun verifySelection(index: Boolean) = runComposeUiTest {
        val favorite = ExplorerTag("夜空")
        val muted = ExplorerTag("Blue Night", isMuted = true)
        val official = ExplorerTag("Blue Night", 9)
        val tags = listOf(favorite, muted, official)
        val selection = mutableStateOf(emptySet<String>())
        val toggle: (ExplorerTag) -> Unit = { tag ->
            selection.value = if (tag.key in selection.value) selection.value - tag.key else selection.value + tag.key
        }
        setContent {
            MaterialExpressiveTheme {
                Box(Modifier.size(width = 360.dp, height = 480.dp)) {
                    if (index) {
                        LazyColumn { explorerIndex(tags, selection.value, toggle) }
                    } else {
                        ExplorerCloudPage(tags, maxCount = 9, selection.value, toggle)
                    }
                }
            }
        }
        val statuses = listOf("已收藏标签", "已屏蔽标签，也已收藏", "Pixiv 收藏分类，9 件收藏")
        if (index) {
            val category = onNode(tagStatus("${statuses.last()}，未选中")).getUnclippedBoundsInRoot()
            for (status in statuses.dropLast(1)) {
                val saved = onNode(tagStatus("$status，未选中")).getUnclippedBoundsInRoot()
                assertTrue(saved.bottom <= category.top, "收藏标签应显示在 Pixiv 分类之前：$status")
            }
        }
        statuses.forEach { status ->
            val before = onNode(tagStatus("$status，未选中")).assertIsOff().assertIsDisplayed()
            val bounds = before.getUnclippedBoundsInRoot()
            assertTrue(bounds.right <= 360.dp && bounds.left >= 0.dp && bounds.bottom - bounds.top >= 48.dp)
            before.performClick()
            val after = onNode(tagStatus("$status，已选中")).assertIsOn().assertIsDisplayed()
            assertEquals(bounds, after.getUnclippedBoundsInRoot())
        }
        runOnIdle { assertEquals(tags.map { it.key }.toSet(), selection.value) }
    }

    @Test
    fun oneTapUnfavoriteWorksInCloudAndIndex() = runComposeUiTest {
        val tag = ExplorerTag("夜空")
        var removedCloud: ExplorerTag? = null
        var removedIndex: ExplorerTag? = null
        setContent {
            MaterialExpressiveTheme {
                Box(Modifier.size(width = 360.dp, height = 640.dp)) {
                    LazyColumn {
                        item {
                            ExplorerCloudPage(
                                tags = listOf(tag),
                                maxCount = 0,
                                selected = emptySet(),
                                onSelect = {},
                                onRemoveTag = { removedCloud = it }
                            )
                        }
                        explorerIndex(
                            tags = listOf(ExplorerTag("星海")),
                            selected = emptySet(),
                            onSelect = {},
                            onRemoveTag = { removedIndex = it }
                        )
                    }
                }
            }
        }
        onNode(SemanticsMatcher.expectValue(SemanticsProperties.ContentDescription, listOf("取消收藏 夜空")))
            .assertIsDisplayed()
            .performClick()
        onNode(SemanticsMatcher.expectValue(SemanticsProperties.ContentDescription, listOf("取消收藏 星海")))
            .assertIsDisplayed()
            .performClick()
        runOnIdle {
            assertEquals("夜空", removedCloud?.name)
            assertEquals("星海", removedIndex?.name)
        }
    }

    private fun tagStatus(description: String): SemanticsMatcher =
        SemanticsMatcher.expectValue(SemanticsProperties.StateDescription, description)
}
