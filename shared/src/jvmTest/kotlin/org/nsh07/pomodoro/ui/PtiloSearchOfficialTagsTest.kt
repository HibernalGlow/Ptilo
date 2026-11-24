package org.nsh07.pomodoro.ui

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.material3.MaterialExpressiveTheme
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.runComposeUiTest
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.runBlocking
import org.nsh07.pomodoro.ui.pages.BookmarkTagItem
import org.nsh07.pomodoro.ui.widgets.PtiloWidgetScope
import org.nsh07.pomodoro.ui.widgets.PtiloWidgetSizeClass
import org.ptilo.core.application.PixivUseCases
import org.ptilo.core.contracts.BookmarkTagDto
import org.ptilo.core.domain.AccountRepository
import org.ptilo.core.domain.AccountSession
import org.ptilo.core.domain.PagedItems
import org.ptilo.core.domain.PixivGateway
import org.ptilo.core.domain.PtiloSettings
import org.ptilo.core.domain.SettingsRepository
import org.ptilo.core.domain.WidgetSpan
import java.lang.reflect.Proxy
import java.util.concurrent.atomic.AtomicReference
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith

@OptIn(ExperimentalTestApi::class)
class PtiloSearchOfficialTagsTest {
    @Test
    fun showsOfficialCategoriesWithNoSavedShortcutsAndRefreshesAfterExplorerEdits() = runComposeUiTest {
        val privateName = AtomicReference("非公开分类")
        val pixiv = testPixiv { visibility, cursor ->
            when {
                visibility == "private" -> PagedItems(listOf(BookmarkTagDto(privateName.get(), 4)))
                cursor == null -> PagedItems(listOf(BookmarkTagDto("公开分类", 6)), "second")
                else -> PagedItems(listOf(BookmarkTagDto("第二页分类", 2)))
            }
        }
        val searches = mutableListOf<String>()
        setContent {
            MaterialExpressiveTheme {
                ProvideExpressiveShapes(settings = PtiloSettings()) {
                    Box(Modifier.size(width = 360.dp, height = 440.dp)) {
                        FavoriteTagsWidget(
                            scope = PtiloWidgetScope(
                                id = SearchWidgetIds.FAVORITE_TAGS,
                                effectiveSpan = WidgetSpan.WIDE_2X1,
                                declaredSpan = WidgetSpan.BANNER_4X1,
                                sizeClass = PtiloWidgetSizeClass.WIDE,
                                widthDp = 360.dp,
                                heightDp = 132.dp,
                                isEditing = false,
                                flexibleHeight = true
                            ),
                            tags = emptyList(),
                            onSearch = { searches += it },
                            officialCatalog = rememberSearchOfficialTags(pixiv, account = 7L, novel = false)
                        )
                    }
                }
            }
        }
        waitUntil(timeoutMillis = 5_000) { onAllNodesWithText("第二页分类").fetchSemanticsNodes().isNotEmpty() }
        onNodeWithText("公开分类").assertIsDisplayed()
        onNodeWithText("非公开分类").assertIsDisplayed().performClick()
        runOnIdle { assertEquals(listOf("非公开分类"), searches) }

        privateName.set("重命名后的分类")
        invalidateOfficialTagShelf(OfficialTagShelf(7L, novel = false, "private"))
        waitUntil(timeoutMillis = 5_000) { onAllNodesWithText("重命名后的分类").fetchSemanticsNodes().isNotEmpty() }
        onNodeWithText("非公开分类").assertDoesNotExist()
        onNodeWithText("公开分类").assertIsDisplayed()
    }

    @Test
    fun preservesDistinctNamesAndMergesCountsAcrossPrivacyShelves() {
        assertEquals(
            listOf(BookmarkTagItem("夜空", 5), BookmarkTagItem("风景", 4), BookmarkTagItem("夜空 ", 1)),
            mergeOfficialTagShelves(
                listOf(BookmarkTagItem("夜空", 2), BookmarkTagItem("风景", 4)),
                listOf(BookmarkTagItem("夜空", 3), BookmarkTagItem("夜空 ", 1))
            )
        )
    }

    @Test
    fun rejectsCatalogPagesFromAnotherAccount() = runBlocking {
        val pixiv = testPixiv { _, _ -> PagedItems(listOf(BookmarkTagDto("不能显示的分类", 1))) }
        assertFailsWith<IllegalStateException> { pixiv.readOfficialTagCatalog(OfficialTagShelf(99L, false, "private")) }
        Unit
    }

    private fun testPixiv(load: (String, String?) -> PagedItems<BookmarkTagDto>) = PixivUseCases(
        pixivGateway = object : PixivGateway by unused() {
            override suspend fun getAllIllustBookmarkTags(settings: PtiloSettings, userId: Long, restrict: String, cursor: String?) =
                load(restrict, cursor)
        },
        accountRepository = object : AccountRepository by unused() {
            override fun getActiveAccount() = AccountSession(7L, "Tester", "tester", "", "a", "r", Long.MAX_VALUE, isActive = true)
        },
        settingsRepository = object : SettingsRepository by unused() {
            override fun load() = PtiloSettings()
        },
        historyRepository = unused()
    )

    private inline fun <reified T> unused(): T =
        Proxy.newProxyInstance(T::class.java.classLoader, arrayOf(T::class.java)) { _, method, _ ->
            error("Unexpected ${T::class.simpleName}.${method.name}")
        } as T
}
