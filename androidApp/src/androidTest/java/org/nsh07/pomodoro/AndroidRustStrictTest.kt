package org.nsh07.pomodoro

import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.jsonPrimitive
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.koin.core.context.GlobalContext
import org.nsh07.pomodoro.di.PtiloRustEngineBridge
import org.nsh07.pomodoro.di.RustFirstPixivGateway
import org.nsh07.pomodoro.di.RustFirstPtiloStorageProvider
import org.ptilo.core.domain.AccountRepository
import org.ptilo.core.domain.KeepRepository
import org.ptilo.core.domain.PixivGateway
import org.ptilo.core.domain.PtiloSettings
import org.ptilo.infrastructure.storage.PtiloStorageProvider
import java.io.File

@RunWith(AndroidJUnit4::class)
class AndroidRustStrictTest {
    @Test
    fun packagedGobleyServesPingAndInjectedKeepRepositoryWritesRustSqlite() {
        assumeTrue(BuildConfig.PTILO_RUST_STRICT_QA)
        val bridge = PtiloRustEngineBridge
        assertTrue(bridge.isAvailable)
        assertEquals("venire-single-rust", bridge.dispatch("system.ping")?.get("engine")?.jsonPrimitive?.content)
        assertTrue(GlobalContext.get().get<PtiloStorageProvider>() is RustFirstPtiloStorageProvider)
        val keep = GlobalContext.get().get<KeepRepository>()
        val id = (System.nanoTime() and Long.MAX_VALUE).coerceAtLeast(1)
        val before = bridge.debugSnapshot.value
        try {
            assertTrue(keep.addKeep(id, System.currentTimeMillis()))
            assertTrue(keep.isKept(id))
            val context = InstrumentationRegistry.getInstrumentation().targetContext
            assertTrue(File(context.noBackupFilesDir, "ptilo-rust/ptilo_rust.db").length() > 0)
            val after = bridge.debugSnapshot.value
            assertTrue(after.rustOkCount > before.rustOkCount)
            assertEquals(before.kotlinFallbackCount, after.kotlinFallbackCount)
        } finally {
            keep.removeKeep(id)
        }
    }

    @Test
    fun unchangedAccountSnapshotDoesNotRepeatGobleyCalls() {
        assumeTrue(BuildConfig.PTILO_RUST_STRICT_QA)
        val accounts = GlobalContext.get().get<AccountRepository>()
        val initial = accounts.getActiveAccount()
        val before = PtiloRustEngineBridge.debugSnapshot.value.rustOkCount
        repeat(20) { assertEquals(initial, accounts.getActiveAccount()) }
        assertEquals(before, PtiloRustEngineBridge.debugSnapshot.value.rustOkCount)
    }

    @Test
    fun liveGuestFeedUsesRustWithoutAccount() = runBlocking {
        assumeTrue(BuildConfig.PTILO_RUST_STRICT_QA && onlineCheck("ptiloLiveGuest"))
        val gateway = GlobalContext.get().get<PixivGateway>()
        val bridge = PtiloRustEngineBridge
        val before = bridge.debugSnapshot.value
        assertTrue("live guest feed empty", gateway.getWalkthroughIllusts(PtiloSettings()).items.any { it.id > 0 })
        val after = bridge.debugSnapshot.value
        assertTrue(after.rustOkCount > before.rustOkCount)
        assertEquals(before.kotlinFallbackCount, after.kotlinFallbackCount)
    }

    @Test
    fun liveSignedInRecommendationRankingAndTrendingUseRust() = runBlocking {
        assumeTrue(BuildConfig.PTILO_RUST_STRICT_QA && onlineCheck("ptiloLiveAccount"))
        val koin = GlobalContext.get()
        assertTrue("Sign in to Pixiv in Ptilo Rust QA first", koin.get<AccountRepository>().getActiveAccount() != null)
        val bridge = PtiloRustEngineBridge
        val gateway = koin.get<PixivGateway>()
        val before = bridge.debugSnapshot.value
        val ranking = gateway.getIllustRanking(PtiloSettings(), mode = "day")
        val tags = gateway.getTrendingIllustTags(PtiloSettings())
        val recommended = gateway.getRecommendedIllusts(PtiloSettings())
        assertTrue("live illustration recommendations empty", recommended.items.any { it.id > 0 })
        recommended.nextCursor?.let { cursor ->
            assertTrue("live illustration recommendation page 2 empty",
                gateway.getRecommendedIllusts(PtiloSettings(), cursor).items.any { it.id > 0 })
        }
        assertTrue("live ranking empty", ranking.items.any { it.id > 0 })
        assertTrue("live trending tags empty", tags.any { it.tag.isNotBlank() })
        val after = bridge.debugSnapshot.value
        assertTrue(after.rustOkCount >= before.rustOkCount + 3)
        assertEquals(before.kotlinFallbackCount, after.kotlinFallbackCount)
    }

    private fun onlineCheck(key: String): Boolean = InstrumentationRegistry.getArguments().getString(key) == "true"

    @Test
    fun strictRoutingCannotBeTurnedOffAndRejectsInvalidFeedCursor() = runBlocking {
        assumeTrue(BuildConfig.PTILO_RUST_STRICT_QA)
        val bridge = PtiloRustEngineBridge
        bridge.setStrictRustNoFallback(false)
        assertTrue(bridge.strictRustNoFallback)
        val gateway = GlobalContext.get().get<PixivGateway>()
        assertTrue(gateway is RustFirstPixivGateway)
        val before = bridge.debugSnapshot.value
        val error = runCatching {
            gateway.getRecommendedIllusts(PtiloSettings(), cursor = "not-a-real-cursor")
        }.exceptionOrNull()
        assertTrue(error is IllegalStateException && error.message.orEmpty().contains("[RustStrict]") && error.message.orEmpty().contains("invalid Pixiv feed continuation cursor"))
        val after = bridge.debugSnapshot.value
        assertEquals(before.strictBlockedCount + 1, after.strictBlockedCount)
        assertEquals(before.kotlinFallbackCount, after.kotlinFallbackCount)
        assertFalse(bridge.dispatch("qa.unknownMethod")?.get("ok")?.jsonPrimitive?.content == "true")
    }
}
