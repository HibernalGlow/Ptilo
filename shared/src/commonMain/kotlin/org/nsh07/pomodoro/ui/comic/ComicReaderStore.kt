package org.nsh07.pomodoro.ui.comic

import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import org.nsh07.pomodoro.ui.reader.readerAtomicWrite
import org.nsh07.pomodoro.ui.reader.readerStorageKey
import org.ptilo.core.domain.PlatformFileSystem
import org.ptilo.core.domain.currentTimeMillis
import org.ptilo.core.domain.defaultPlatformFileSystem
import org.ptilo.core.domain.randomUuidString
import org.ptilo.core.domain.reader.ComicReaderBookmark
import org.ptilo.core.domain.reader.ComicReaderPreferences
import org.ptilo.core.domain.reader.ComicReaderProgress
import org.ptilo.infrastructure.sync.ComicReaderSyncArchive
import org.ptilo.infrastructure.sync.ComicReaderSyncBridge
import org.ptilo.infrastructure.sync.ReadingStamp
import org.ptilo.infrastructure.sync.SyncedComicBookmarks
import org.ptilo.infrastructure.sync.SyncedComicProgress

/** 本地漫画阅读器进度/书签/设置变动信号，用于驱动阅读云同步（值为 accountId）。 */
internal val comicReaderSyncRevision = MutableSharedFlow<Long>(extraBufferCapacity = 64)

/** 云端合并完成后递增，通知打开中的阅读器界面刷新书签与偏好。 */
internal val importedComicReaderRevision = MutableStateFlow(0L)

private val comicReaderFileLock = Any()

internal fun noteComicReaderSyncChange(accountId: Long?) {
    if (accountId != null && accountId > 0L) comicReaderSyncRevision.tryEmit(accountId)
}

@Serializable
internal data class ComicReaderKey(val accountId: Long?, val illustId: Long) {
    val storageKey: String get() = readerStorageKey("${accountId ?: "guest"}:comic:$illustId")
}

@Serializable
internal data class ComicReaderEnvelope<T>(val key: ComicReaderKey, val value: T)

@Serializable
internal data class ComicSyncIndexEntry(
    val illustId: Long,
    val progressVersion: ReadingStamp = ReadingStamp(),
    val bookmarksVersion: ReadingStamp = ReadingStamp()
)

@Serializable
internal data class ComicSyncIndex(
    val device: String = "",
    val tick: Long = 0,
    @SerialName("tc") val counter: Int = 0,
    val entries: List<ComicSyncIndexEntry> = emptyList(),
    val preferencesVersion: ReadingStamp = ReadingStamp()
)

/**
 * 漫画阅读器 V3 持久化存储：
 * - 参照小说阅读器 [org.nsh07.pomodoro.ui.reader.ReaderStore] 使用原子写入 + `.bak` 快照 + 混合逻辑时钟；
 * - 按账号隔离每个作品的阅读进度与页内书签，并支持无缝接入云同步归档 [ComicReaderSyncArchive]。
 */
internal class ComicReaderStore(
    private val fs: PlatformFileSystem = defaultPlatformFileSystem()
) : ComicReaderSyncBridge {
    private val json = Json { ignoreUnknownKeys = true; encodeDefaults = true }
    private val root get() = fs.ensureDirectory(fs.joinPath(fs.defaultConfigDir(), "comic-reader-v3"))
    private fun path(name: String) = fs.joinPath(root, name)

    private fun write(name: String, text: String) {
        val target = path(name)
        if (fs.exists(target)) readerAtomicWrite(fs, "$target.bak", fs.readText(target))
        readerAtomicWrite(fs, target, text)
    }

    private inline fun <reified T> read(name: String): T? {
        val file = path(name)
        for (candidate in listOf(file, "$file.bak")) {
            if (!fs.exists(candidate)) continue
            try {
                return json.decodeFromString<T>(fs.readText(candidate))
            } catch (cancel: kotlin.coroutines.cancellation.CancellationException) {
                throw cancel
            } catch (_: Exception) {
                // 仅在存在完好备份快照时恢复
            }
        }
        return null
    }

    private fun indexFile(accountId: Long?): String = "sync-index-${accountId ?: "guest"}.json"

    private fun readIndex(accountId: Long?): ComicSyncIndex =
        read<ComicSyncIndex>(indexFile(accountId)) ?: ComicSyncIndex(device = randomUuidString())

    private fun writeIndex(accountId: Long?, index: ComicSyncIndex) =
        write(indexFile(accountId), json.encodeToString(ComicSyncIndex.serializer(), index))

    private fun nextVersion(index: ComicSyncIndex): Pair<ReadingStamp, ComicSyncIndex> {
        val device = index.device.ifEmpty { randomUuidString() }
        val next = ReadingStamp(index.tick, device, index.counter).advance(currentTimeMillis())
        return next to index.copy(device = device, tick = next.tick, counter = next.counter)
    }

    private fun updatedIndex(
        index: ComicSyncIndex,
        illustId: Long,
        progressVersion: ReadingStamp? = null,
        bookmarksVersion: ReadingStamp? = null
    ): ComicSyncIndex {
        val existing = index.entries.firstOrNull { it.illustId == illustId } ?: ComicSyncIndexEntry(illustId)
        val updated = existing.copy(
            progressVersion = progressVersion?.let { maxOf(existing.progressVersion, it) } ?: existing.progressVersion,
            bookmarksVersion = bookmarksVersion?.let { maxOf(existing.bookmarksVersion, it) } ?: existing.bookmarksVersion
        )
        return index.copy(
            entries = (listOf(updated) + index.entries.filterNot { it.illustId == illustId })
                .take(ComicReaderSyncArchive.MAX_WORKS)
        )
    }

    private fun storedPreferences(): ComicReaderPreferences? = read<ComicReaderPreferences>("preferences.json")

    fun preferences(defaults: ComicReaderPreferences = ComicReaderPreferences()): ComicReaderPreferences =
        storedPreferences()?.normalized() ?: defaults

    fun savePreferences(value: ComicReaderPreferences, notifyAccount: Long? = null) {
        synchronized(comicReaderFileLock) {
            val normalized = value.normalized()
            val index = readIndex(notifyAccount)
            val (version, next) = nextVersion(index)
            write("preferences.json", json.encodeToString(normalized))
            writeIndex(notifyAccount, next.copy(preferencesVersion = version))
        }
        noteComicReaderSyncChange(notifyAccount)
    }

    fun progress(accountId: Long?, illustId: Long): ComicReaderProgress? {
        val key = ComicReaderKey(accountId, illustId)
        return read<ComicReaderEnvelope<ComicReaderProgress>>("${key.storageKey}.progress.json")
            ?.takeIf { it.key == key }
            ?.value
            ?.normalized()
    }

    fun saveProgress(
        accountId: Long?,
        illustId: Long,
        pageIndex: Int,
        totalPages: Int,
        notify: Boolean = true
    ) {
        val progress = ComicReaderProgress(
            pageIndex = pageIndex,
            totalPages = totalPages.coerceAtLeast(1),
            updatedAt = currentTimeMillis()
        ).normalized()
        synchronized(comicReaderFileLock) {
            val key = ComicReaderKey(accountId, illustId)
            val (version, index) = nextVersion(readIndex(accountId))
            write("${key.storageKey}.progress.json", json.encodeToString(ComicReaderEnvelope(key, progress)))
            writeIndex(accountId, updatedIndex(index, illustId, progressVersion = version))
        }
        if (notify) noteComicReaderSyncChange(accountId)
    }

    fun bookmarks(accountId: Long?, illustId: Long): List<ComicReaderBookmark> {
        val key = ComicReaderKey(accountId, illustId)
        return read<ComicReaderEnvelope<List<ComicReaderBookmark>>>("${key.storageKey}.bookmarks.json")
            ?.takeIf { it.key == key }
            ?.value
            .orEmpty()
    }

    fun addBookmark(
        accountId: Long?,
        illustId: Long,
        pageIndex: Int,
        totalPages: Int,
        previewUrl: String = "",
        note: String = "",
        notify: Boolean = true
    ): List<ComicReaderBookmark> {
        val entry = ComicReaderSyncArchive.clamp(
            ComicReaderBookmark(
                id = randomUuidString(),
                illustId = illustId,
                pageIndex = pageIndex,
                totalPages = totalPages.coerceAtLeast(1),
                previewUrl = previewUrl,
                note = note,
                createdAt = currentTimeMillis()
            )
        )
        val updated = synchronized(comicReaderFileLock) {
            val current = bookmarks(accountId, illustId)
            val next = (listOf(entry) + current.filterNot { it.pageIndex == entry.pageIndex && it.note == entry.note })
                .take(ComicReaderSyncArchive.MAX_BOOKMARKS_PER_WORK)
            writeBookmarksLocked(accountId, illustId, next)
            next
        }
        if (notify) noteComicReaderSyncChange(accountId)
        return updated
    }

    fun removeBookmark(
        accountId: Long?,
        illustId: Long,
        bookmarkId: String,
        notify: Boolean = true
    ): List<ComicReaderBookmark> {
        val updated = synchronized(comicReaderFileLock) {
            val next = bookmarks(accountId, illustId).filterNot { it.id == bookmarkId }
            writeBookmarksLocked(accountId, illustId, next)
            next
        }
        if (notify) noteComicReaderSyncChange(accountId)
        return updated
    }

    private fun writeBookmarksLocked(
        accountId: Long?,
        illustId: Long,
        list: List<ComicReaderBookmark>
    ) {
        val key = ComicReaderKey(accountId, illustId)
        val clamped = list.map(ComicReaderSyncArchive::clamp).take(ComicReaderSyncArchive.MAX_BOOKMARKS_PER_WORK)
        val (version, index) = nextVersion(readIndex(accountId))
        write("${key.storageKey}.bookmarks.json", json.encodeToString(ComicReaderEnvelope(key, clamped)))
        writeIndex(accountId, updatedIndex(index, illustId, bookmarksVersion = version))
    }

    override fun capture(accountId: Long?): ComicReaderSyncArchive = synchronized(comicReaderFileLock) {
        val index = readIndex(accountId)
        val entries = index.entries.take(ComicReaderSyncArchive.MAX_WORKS)
        val progressList = entries.mapNotNull { entry ->
            val p = progress(accountId, entry.illustId) ?: return@mapNotNull null
            SyncedComicProgress(entry.illustId, p, entry.progressVersion)
        }
        val bookmarksList = entries.mapNotNull { entry ->
            val hasVersion = entry.bookmarksVersion > ReadingStamp()
            val list = bookmarks(accountId, entry.illustId)
                .map(ComicReaderSyncArchive::clamp)
                .take(ComicReaderSyncArchive.MAX_BOOKMARKS_PER_WORK)
            if (list.isEmpty() && !hasVersion) null else SyncedComicBookmarks(entry.illustId, list, entry.bookmarksVersion)
        }
        ComicReaderSyncArchive(
            progress = progressList,
            bookmarks = bookmarksList,
            preferences = storedPreferences(),
            preferencesVersion = index.preferencesVersion
        )
    }

    override fun apply(accountId: Long?, archive: ComicReaderSyncArchive) {
        var changed = false
        synchronized(comicReaderFileLock) {
            var index = readIndex(accountId)
            archive.progress.forEach { row ->
                val normalized = row.progress.normalized()
                val key = ComicReaderKey(accountId, row.illustId)
                if (progress(accountId, row.illustId) != normalized) {
                    write("${key.storageKey}.progress.json", json.encodeToString(ComicReaderEnvelope(key, normalized)))
                    changed = true
                }
                index = updatedIndex(index, row.illustId, progressVersion = row.version)
            }
            archive.bookmarks.forEach { row ->
                val clamped = row.bookmarks.map(ComicReaderSyncArchive::clamp).take(ComicReaderSyncArchive.MAX_BOOKMARKS_PER_WORK)
                val key = ComicReaderKey(accountId, row.illustId)
                if (bookmarks(accountId, row.illustId) != clamped) {
                    write("${key.storageKey}.bookmarks.json", json.encodeToString(ComicReaderEnvelope(key, clamped)))
                    changed = true
                }
                index = updatedIndex(index, row.illustId, bookmarksVersion = row.version)
            }
            archive.preferences?.let { prefs ->
                val normalized = prefs.normalized()
                if (storedPreferences() != normalized) {
                    write("preferences.json", json.encodeToString(normalized))
                    changed = true
                }
                index = index.copy(preferencesVersion = maxOf(index.preferencesVersion, archive.preferencesVersion))
            }
            val newest = listOfNotNull(
                ReadingStamp(index.tick, index.device, index.counter),
                archive.preferencesVersion,
                archive.progress.maxOfOrNull { it.version },
                archive.bookmarks.maxOfOrNull { it.version }
            ).max()
            writeIndex(accountId, index.copy(tick = newest.tick, counter = newest.counter))
        }
        if (changed) importedComicReaderRevision.update { it + 1 }
    }
}
