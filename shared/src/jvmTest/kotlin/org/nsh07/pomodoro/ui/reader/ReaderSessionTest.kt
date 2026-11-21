package org.nsh07.pomodoro.ui.reader

import java.lang.reflect.Proxy
import java.nio.file.Files
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertTrue
import kotlinx.coroutines.delay
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.ptilo.core.application.PixivUseCases
import org.ptilo.core.contracts.NovelReadDto
import org.ptilo.core.domain.AccountSession
import org.ptilo.core.domain.HistoryRepository
import org.ptilo.core.domain.NovelContent
import org.ptilo.core.domain.PixivGateway
import org.ptilo.core.domain.PlatformFileSystem
import org.ptilo.core.domain.defaultPlatformFileSystem
import org.ptilo.infrastructure.storage.JvmPtiloStorageProvider

class ReaderSessionTest {
    private val directory = Files.createTempDirectory("ptilo-reader-session").toFile()
    private val provider = JvmPtiloStorageProvider(directory)
    private val fs = object : PlatformFileSystem by defaultPlatformFileSystem() {
        override fun defaultConfigDir() = directory.absolutePath
    }
    private val store = ReaderStore(fs)
    private val source = ReaderSource.pixiv(1, 42)
    private val gateway = Proxy.newProxyInstance(
        PixivGateway::class.java.classLoader,
        arrayOf(PixivGateway::class.java)
    ) { _, method, _ -> error("offline: ${method.name}") } as PixivGateway

    @AfterTest
    fun cleanup() {
        directory.deleteRecursively()
    }

    @Test
    fun cachedAndOfflineRefreshRecordVisits(): Unit = runBlocking {
        provider.accountRepository.saveAndActivate(AccountSession(1, "user", "account", "", "token", "refresh", Long.MAX_VALUE))
        store.cache(source, NovelReadDto(42, "书名", "作者", "正文"))
        val messages = mutableListOf<String>()
        val useCases = PixivUseCases(gateway, provider.accountRepository, provider.settingsRepository, provider.historyRepository)
        val session = ReaderSession(source, useCases, store, this, messages::add)
        try {
            session.load()
            waitForLoad(session)
            assertEquals("正文", session.content?.text)
            assertTrue(session.cached)
            assertEquals(42L, provider.historyRepository.listRecent(10).single().workId)

            session.load(refresh = true)
            withTimeout(10_000) {
                while (messages.none { it.contains("离线缓存") }) delay(5)
                while (session.loading) delay(5)
            }
            assertEquals("正文", session.content?.text)
            assertTrue(session.cached)
            assertNotNull(provider.historyRepository.listRecent(10).firstOrNull { it.workId == 42L && it.workType == "novel" })
        } finally {
            session.dispose()
        }
    }

    @Test
    fun historyFailureDoesNotPreventOpeningCachedContent(): Unit = runBlocking {
        provider.accountRepository.saveAndActivate(AccountSession(1, "user", "account", "", "token", "refresh", Long.MAX_VALUE))
        store.cache(source, NovelReadDto(42, "书名", "作者", "正文"))
        val history = object : HistoryRepository by provider.historyRepository {
            override fun recordVisit(entry: org.ptilo.core.domain.BrowseHistoryEntry) {
                error("history unavailable")
            }
        }
        val messages = mutableListOf<String>()
        val useCases = PixivUseCases(gateway, provider.accountRepository, provider.settingsRepository, history)
        val session = ReaderSession(source, useCases, store, this, messages::add)
        try {
            session.load()
            waitForLoad(session)
            assertEquals("正文", session.content?.text)
            assertTrue(messages.any { it.contains("保存浏览历史失败") })
        } finally {
            session.dispose()
        }
    }

    @Test
    fun historyFailureDoesNotPreventOpeningNetworkContent(): Unit = runBlocking {
        provider.accountRepository.saveAndActivate(AccountSession(1, "user", "account", "", "token", "refresh", Long.MAX_VALUE))
        val online = Proxy.newProxyInstance(PixivGateway::class.java.classLoader, arrayOf(PixivGateway::class.java)) { _, method, _ ->
            check(method.name == "getNovelContent")
            NovelContent(42, "书名", "作者", "正文")
        } as PixivGateway
        val history = object : HistoryRepository by provider.historyRepository {
            override fun recordVisit(entry: org.ptilo.core.domain.BrowseHistoryEntry) = error("history unavailable")
        }
        val messages = mutableListOf<String>()
        val useCases = PixivUseCases(online, provider.accountRepository, provider.settingsRepository, history)
        val session = ReaderSession(source, useCases, store, this, messages::add)
        try {
            session.load()
            waitForLoad(session)
            assertEquals("正文", session.content?.text)
            assertEquals("正文", store.cached(source)?.text)
            assertTrue(messages.any { it.contains("保存浏览历史失败") })
        } finally {
            session.dispose()
        }
    }

    @Test
    fun legacyCacheWithImagesIsRefreshedAndPersisted(): Unit = runBlocking {
        provider.accountRepository.saveAndActivate(AccountSession(1, "user", "account", "", "token", "refresh", Long.MAX_VALUE))
        store.cache(source, NovelReadDto(42, "书名", "作者", "[uploadedimage:42]"))
        val urls = mapOf("uploadedimage:42" to "https://i.pximg.net/test.jpg", "pixivimage:42-2" to "https://i.pximg.net/page2.jpg")
        val online = Proxy.newProxyInstance(PixivGateway::class.java.classLoader, arrayOf(PixivGateway::class.java)) { _, method, _ ->
            check(method.name == "getNovelContent")
            NovelContent(42, "书名", "作者", "[uploadedimage:42]", images = urls)
        } as PixivGateway
        val useCases = PixivUseCases(online, provider.accountRepository, provider.settingsRepository, provider.historyRepository)
        val session = ReaderSession(source, useCases, store, this, {})
        try {
            session.load()
            waitForLoad(session)
            assertEquals(urls, session.content?.images)
            assertEquals(urls, store.cached(source)?.images)
            assertEquals(urls["uploadedimage:42"], session.resolveImage("uploadedimage:42"))
            assertEquals(urls["pixivimage:42-2"], session.resolveImage("pixivimage:42-2"))
        } finally { session.dispose() }
    }

    @Test
    fun legacyCacheWithImagesRemainsReadableOffline(): Unit = runBlocking {
        provider.accountRepository.saveAndActivate(AccountSession(1, "user", "account", "", "token", "refresh", Long.MAX_VALUE))
        store.cache(source, NovelReadDto(42, "书名", "作者", "[uploadedimage:42]"))
        val messages = mutableListOf<String>()
        val useCases = PixivUseCases(gateway, provider.accountRepository, provider.settingsRepository, provider.historyRepository)
        val session = ReaderSession(source, useCases, store, this, messages::add)
        try {
            session.load()
            waitForLoad(session)
            assertEquals("[uploadedimage:42]", session.content?.text)
            assertTrue(session.cached)
            assertTrue(messages.any { it.contains("离线缓存") })
        } finally { session.dispose() }
    }

    private suspend fun waitForLoad(session: ReaderSession) {
        withTimeout(10_000) {
            while (session.content == null && session.error == null) delay(5)
        }
        assertEquals(null, session.error)
    }
}
