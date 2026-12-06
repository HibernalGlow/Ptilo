package org.nsh07.pomodoro.di

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.put
import org.junit.Assume.assumeTrue
import org.ptilo.core.domain.AccountRepository
import org.ptilo.core.domain.AccountSession
import java.io.File
import java.nio.file.Files
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

class PtiloDesktopRustBridgeTest {
    @Test
    fun utf16RoundTripAndAccountRevisionInvalidation() {
        assumeTrue(!System.getenv("PTILO_TEST_ENGINE_LIB").isNullOrBlank())
        val testHome = File(System.getProperty("user.home"))
        assertEquals("ptilo-jni-test", testHome.name)
        val database = testHome.resolve("rust-test.db")
        assertEquals(database.absolutePath, System.getenv("PTILO_RUST_DB_PATH"))
        Files.deleteIfExists(database.toPath())
        val bridge = PtiloRustEngineBridge
        assertTrue(bridge.isAvailable)
        assertTrue(bridge.strictRustNoFallback)
        val repo = RustAccountRepository(NoKotlinFallback)
        val beforeEmpty = bridge.debugSnapshot.value.rustOkCount
        repeat(2) { assertNull(repo.getActiveAccount()) }
        assertEquals(1L, bridge.debugSnapshot.value.rustOkCount - beforeEmpty)
        val name = "画师🌸🔥\u0000\n\"quoted\"" + "𠮷💕".repeat(200)
        val one = account(11L, name)
        val two = account(12L, "second 🎨")
        repo.saveAndActivate(one)
        val before = bridge.debugSnapshot.value.rustOkCount
        assertEquals(name, repo.getActiveAccount()?.userName)
        repeat(430) { assertEquals(11L, repo.getActiveAccount()?.userId) }
        assertEquals(1L, bridge.debugSnapshot.value.rustOkCount - before)
        assertEquals(name, repo.getAllAccounts().single().userName)

        repo.saveAndActivate(two)
        assertEquals(12L, repo.getActiveAccount()?.userId)
        assertTrue(repo.switchAccount(11L))
        assertEquals(name, repo.getActiveAccount()?.userName)
        repo.updateTokens(11L, "updated-access", "updated-refresh", 12345L)
        assertEquals("updated-access", repo.getActiveAccount()?.accessToken)

        // Mutations may occur outside this repository (e.g. a Rust-side refresh).
        val revision = assertNotNull(bridge.accountRevision)
        assertNotNull(bridge.dispatchData("auth.update_tokens", buildJsonObject {
            put("userId", 11L)
            put("accessToken", "rotated-access")
            put("refreshToken", "rotated-refresh")
            put("expiresAt", 23456L)
        }))
        assertTrue(assertNotNull(bridge.accountRevision) > revision)
        assertEquals("rotated-access", repo.getActiveAccount()?.accessToken)
        assertTrue(repo.removeAccount(11L))
        assertNull(repo.getActiveAccount())
        assertFalse(repo.switchAccount(11L))
        assertTrue(repo.removeAccount(12L))
        assertTrue(repo.getAllAccounts().isEmpty())
        val afterEmpty = bridge.debugSnapshot.value.rustOkCount
        repeat(10) { assertNull(repo.getActiveAccount()) }
        assertEquals(afterEmpty, bridge.debugSnapshot.value.rustOkCount)
        assertEquals(0L, bridge.debugSnapshot.value.kotlinFallbackCount)
        assertEquals(0L, bridge.debugSnapshot.value.strictBlockedCount)
    }

    @Test
    fun readAdaptersPreserveNovelAndRichCommentFields() {
        val novel = assertNotNull(Json.parseToJsonElement("""
            {"id":7,"text":"🌸","prevNovelId":6,"nextNovelId":8,"seriesId":4,"seriesTitle":"series",
             "isBookmarked":true,"images":{"uploadedimage:9":"https://i.pximg.net/test.jpg"}}
        """.trimIndent()).jsonObject.toNovelContent(99L))
        assertEquals(7L, novel.novelId)
        assertEquals("🌸", novel.text)
        assertEquals(6L, novel.prevNovelId)
        assertEquals(8L, novel.nextNovelId)
        assertEquals(4L, novel.seriesId)
        assertEquals("series", novel.seriesTitle)
        assertTrue(novel.isBookmarked)
        assertEquals("https://i.pximg.net/test.jpg", novel.images["uploadedimage:9"])
        assertEquals("", Json.parseToJsonElement("""{"text":""}""").jsonObject.toNovelContent(1)?.text)
        assertNull(Json.parseToJsonElement("""{"text":null}""").jsonObject.toNovelContent(1))

        val comment = Json.parseToJsonElement("""
            {"id":11,"comment":"🔥","parentCommentId":10,"hasReplies":true,"replyCount":4,
             "stampId":301,"stampUrl":"https://i.pximg.net/stamp.png"}
        """.trimIndent()).jsonObject.toIllustComment()
        assertEquals("🔥", comment.comment)
        assertEquals(10L, comment.parentCommentId)
        assertTrue(comment.hasReplies)
        assertEquals(4, comment.replyCount)
        assertEquals(301L, comment.stampId)
        assertEquals("https://i.pximg.net/stamp.png", comment.stampUrl)
    }

    private fun account(id: Long, name: String) = AccountSession(
        userId = id,
        userName = name,
        userAccount = "fixture-$id",
        avatarUrl = "",
        accessToken = "fixture-access",
        refreshToken = "fixture-refresh",
        expiresAt = 0L,
    )

    private object NoKotlinFallback : AccountRepository {
        override fun getActiveAccount(): Nothing = error("unexpected Kotlin account read")
        override fun getAllAccounts(): Nothing = error("unexpected Kotlin account list")
        override fun saveAndActivate(account: AccountSession): Nothing = error("unexpected Kotlin write")
        override fun switchAccount(userId: Long): Nothing = error("unexpected Kotlin switch")
        override fun updateTokens(userId: Long, accessToken: String, refreshToken: String, expiresAt: Long): Nothing =
            error("unexpected Kotlin token update")
        override fun removeAccount(userId: Long): Nothing = error("unexpected Kotlin removal")
    }
}
