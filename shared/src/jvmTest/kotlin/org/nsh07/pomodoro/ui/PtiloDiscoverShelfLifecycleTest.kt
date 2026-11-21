package org.nsh07.pomodoro.ui

import androidx.compose.runtime.AbstractApplier
import androidx.compose.runtime.Composition
import androidx.compose.runtime.Recomposer
import androidx.compose.runtime.SideEffect
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import kotlinx.coroutines.yield
import org.ptilo.core.application.PixivUseCases
import org.ptilo.core.domain.AccountRepository
import org.ptilo.core.domain.PagedItems
import org.ptilo.core.domain.PixivGateway
import org.ptilo.core.domain.PixivIllust
import org.ptilo.core.domain.PtiloSettings
import org.ptilo.core.domain.SettingsRepository
import java.lang.reflect.Proxy
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNotSame
import kotlin.test.assertNull
import kotlin.test.assertSame
import kotlin.test.assertTrue

class PtiloDiscoverShelfLifecycleTest {
    @Test
    fun `switching tabs preserves the discover state and its in-flight request`() {
        val started = CompletableDeferred<Unit>()
        val response = CompletableDeferred<PagedItems<PixivIllust>>()
        withShelfComposition(fetch = { started.complete(Unit); response.await() }) { show ->
            val initial = assertNotNull(show(PtiloTab.DISCOVER, 1L))
            initial.openSubChannel(ShaftDiscoverSubChannel.LATEST)
            started.await()

            assertNull(show(PtiloTab.SEARCH, 1L))
            assertTrue(initial.subChannelLoading.value)
            response.complete(PagedItems(listOf(PixivIllust(id = 42L)), "next-page"))
            while (initial.subChannelLoading.value) yield()

            val restored = assertNotNull(show(PtiloTab.DISCOVER, 1L))
            assertSame(initial, restored)
            assertEquals(ShaftDiscoverSubChannel.LATEST, restored.activeSubChannel.value)
            assertEquals(listOf(42L), restored.subChannelItems.value.map { it.id })
            assertEquals("next-page", restored.subChannelNextCursor.value)
        }
    }

    @Test
    fun `switching accounts clears discover state and cancels the former account's request`() {
        val started = CompletableDeferred<Unit>()
        val cancelled = CompletableDeferred<Unit>()
        withShelfComposition(fetch = {
            started.complete(Unit)
            try {
                awaitCancellation()
            } finally {
                cancelled.complete(Unit)
            }
        }) { show ->
            val previous = assertNotNull(show(PtiloTab.DISCOVER, 1L))
            previous.openSubChannel(ShaftDiscoverSubChannel.LATEST)
            started.await()
            assertNull(show(PtiloTab.SEARCH, 1L))

            val current = assertNotNull(show(PtiloTab.DISCOVER, 2L))
            cancelled.await()
            assertNotSame(previous, current)
            assertNull(current.activeSubChannel.value)
            assertTrue(current.subChannelItems.value.isEmpty())
        }
    }

    private fun withShelfComposition(
        fetch: suspend () -> PagedItems<PixivIllust>,
        test: suspend ((PtiloTab, Long?) -> PtiloDiscoverShelfState?) -> Unit
    ) = runBlocking {
        withTimeout(5_000L) {
            val pixiv = PixivUseCases(
                pixivGateway = object : PixivGateway by unused() {
                    override suspend fun getNewIllusts(settings: PtiloSettings, contentType: String, cursor: String?) = fetch()
                },
                accountRepository = object : AccountRepository by unused() {
                    override fun getActiveAccount() = null
                },
                settingsRepository = object : SettingsRepository by unused() {
                    override fun load() = PtiloSettings()
                },
                historyRepository = unused()
            )
            val recomposer = Recomposer(coroutineContext)
            val composition = Composition(NoNodesApplier(), recomposer)
            try {
                test { tab, accountId ->
                    var visibleShelf: PtiloDiscoverShelfState? = null
                    composition.setContent {
                        val shelf = rememberDiscoverShelfState(pixiv, accountId)
                        if (tab == PtiloTab.DISCOVER) SideEffect { visibleShelf = shelf }
                    }
                    visibleShelf
                }
            } finally {
                composition.dispose()
                recomposer.cancel()
            }
        }
    }

    private inline fun <reified T> unused(): T =
        Proxy.newProxyInstance(T::class.java.classLoader, arrayOf(T::class.java)) { _, method, _ ->
            error("Unexpected ${T::class.simpleName}.${method.name}")
        } as T

    private class NoNodesApplier : AbstractApplier<Unit>(Unit) {
        override fun insertTopDown(index: Int, instance: Unit) = error("Unexpected node")
        override fun insertBottomUp(index: Int, instance: Unit) = error("Unexpected node")
        override fun move(from: Int, to: Int, count: Int) = error("Unexpected node")
        override fun remove(index: Int, count: Int) = error("Unexpected node")
        override fun onClear() = Unit
    }
}
