package org.nsh07.pomodoro.ui.reader

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import org.ptilo.core.contracts.NovelReadDto
import org.ptilo.core.domain.PlatformFileSystem
import org.ptilo.core.domain.currentTimeMillis
import org.ptilo.core.domain.defaultPlatformFileSystem
import org.ptilo.core.domain.randomUuidString
import org.ptilo.core.domain.reader.ReaderAnchor
import org.ptilo.core.domain.reader.ReaderMark
import org.ptilo.core.domain.reader.ReaderPreferences
import org.ptilo.infrastructure.sync.ReadingStamp
import org.ptilo.infrastructure.sync.ReaderSyncArchive
import org.ptilo.infrastructure.sync.SyncedReaderMarks
import org.ptilo.infrastructure.sync.SyncedReaderProgress

@Serializable
data class ReaderSource(val accountId: Long?, val identity: String) {
    val storageKey: String get() = readerStorageKey("${accountId ?: "guest"}:$identity")
    companion object {
        fun pixiv(accountId: Long?, id: Long) = ReaderSource(accountId, "pixiv:$id")
        fun local(accountId: Long?, uri: String) = ReaderSource(accountId, "local:$uri")
    }
}
@Serializable
internal data class ReaderEnvelope<T>(val source: ReaderSource, val value: T)
@Serializable
internal data class ReaderLocalEntry(val source: ReaderSource, val title: String)

@Serializable
internal data class ReaderSyncIndexEntry(
    val identity: String,
    val progressVersion: ReadingStamp = ReadingStamp(),
    val marksVersion: ReadingStamp = ReadingStamp()
)

@Serializable
internal data class ReaderSyncIndex(
    val device: String = "",
    val tick: Long = 0,
    @SerialName("tc") val counter: Int = 0,
    val entries: List<ReaderSyncIndexEntry> = emptyList(),
    val preferencesVersion: ReadingStamp = ReadingStamp()
)

/** Small progress writes are synchronous so disposal cannot cancel the final saved position. */
internal class ReaderStore(private val fs: PlatformFileSystem = defaultPlatformFileSystem()) {
    private val json = Json { ignoreUnknownKeys = true; encodeDefaults = true }
    private val root get() = fs.ensureDirectory(fs.joinPath(fs.defaultConfigDir(), "novel-reader-v1"))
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
            try { return json.decodeFromString<T>(fs.readText(candidate)) }
            catch (cancel: kotlin.coroutines.cancellation.CancellationException) { throw cancel }
            catch (_: Exception) { /* Recover only from a prior complete snapshot. */ }
        }
        return null
    }

    private fun readIndex(): ReaderSyncIndex =
        read<ReaderSyncIndex>("sync-index.json") ?: ReaderSyncIndex(device = randomUuidString())

    private fun writeIndex(index: ReaderSyncIndex) =
        write("sync-index.json", json.encodeToString(ReaderSyncIndex.serializer(), index))

    private fun nextVersion(index: ReaderSyncIndex): Pair<ReadingStamp, ReaderSyncIndex> {
        val device = index.device.ifEmpty { randomUuidString() }
        val next = ReadingStamp(index.tick, device, index.counter).advance(currentTimeMillis())
        return next to index.copy(device = device, tick = next.tick, counter = next.counter)
    }

    private fun updatedIndex(
        index: ReaderSyncIndex,
        identity: String,
        progressVersion: ReadingStamp? = null,
        marksVersion: ReadingStamp? = null
    ): ReaderSyncIndex {
        val existing = index.entries.firstOrNull { it.identity == identity } ?: ReaderSyncIndexEntry(identity)
        val updated = existing.copy(
            progressVersion = progressVersion?.let { maxOf(existing.progressVersion, it) } ?: existing.progressVersion,
            marksVersion = marksVersion?.let { maxOf(existing.marksVersion, it) } ?: existing.marksVersion
        )
        return index.copy(entries = listOf(updated) + index.entries.filterNot { it.identity == identity })
    }

    private fun storedPreferences(): ReaderPreferences? = read<ReaderPreferences>("preferences.json")

    fun preferences(defaults: ReaderPreferences = ReaderPreferences()): ReaderPreferences =
        storedPreferences()?.normalized() ?: defaults

    fun savePreferences(value: ReaderPreferences, notifyAccount: Long? = null) = synchronized(readerFileLock) {
        val normalized = value.normalized()
        val index = readIndex()
        val (version, next) = nextVersion(index)
        write("preferences.json", json.encodeToString(normalized))
        writeIndex(next.copy(preferencesVersion = version))
        if (notifyAccount != null) noteReaderSyncChange(notifyAccount)
    }

    fun progress(source: ReaderSource): ReaderAnchor =
        read<ReaderEnvelope<ReaderAnchor>>("${source.storageKey}.progress.json")?.takeIf { it.source == source }?.value ?: ReaderAnchor()

    fun saveProgress(source: ReaderSource, anchor: ReaderAnchor, notify: Boolean = true) {
        synchronized(readerFileLock) {
            val (version, index) = nextVersion(readIndex())
            write("${source.storageKey}.progress.json", json.encodeToString(ReaderEnvelope(source, anchor)))
            writeIndex(updatedIndex(index, source.identity, progressVersion = version))
        }
        if (notify) noteReaderSyncChange(source.accountId)
    }

    fun marks(source: ReaderSource): List<ReaderMark> =
        read<ReaderEnvelope<List<ReaderMark>>>("${source.storageKey}.marks.json")?.takeIf { it.source == source }?.value.orEmpty()

    fun saveMarks(source: ReaderSource, marks: List<ReaderMark>, notify: Boolean = true) {
        val clamped = marks.map(ReaderSyncArchive::clamp).take(ReaderSyncArchive.MAX_MARKS_PER_NOVEL)
        synchronized(readerFileLock) {
            val (version, index) = nextVersion(readIndex())
            write("${source.storageKey}.marks.json", json.encodeToString(ReaderEnvelope(source, clamped)))
            writeIndex(updatedIndex(index, source.identity, marksVersion = version))
        }
        if (notify) noteReaderSyncChange(source.accountId)
    }

    /** Snapshot of account-scoped reader state for the reading sync `reader` resource. */
    fun capture(accountId: Long): ReaderSyncArchive = synchronized(readerFileLock) {
        val index = readIndex()
        val entries = index.entries.filter { it.identity.startsWith("pixiv:") }.take(ReaderSyncArchive.MAX_NOVELS)
        val progress = entries.mapNotNull { entry ->
            val id = entry.identity.removePrefix("pixiv:").toLongOrNull() ?: return@mapNotNull null
            val anchor = progress(ReaderSource(accountId, entry.identity))
            if (anchor == ReaderAnchor()) null else SyncedReaderProgress(id, anchor, entry.progressVersion)
        }
        val marks = entries.mapNotNull { entry ->
            val id = entry.identity.removePrefix("pixiv:").toLongOrNull() ?: return@mapNotNull null
            val value = marks(ReaderSource(accountId, entry.identity))
                .map(ReaderSyncArchive::clamp).take(ReaderSyncArchive.MAX_MARKS_PER_NOVEL)
            if (value.isEmpty()) null else SyncedReaderMarks(id, value, entry.marksVersion)
        }
        ReaderSyncArchive(progress, marks, storedPreferences(), index.preferencesVersion)
    }

    /** Apply merged reader state back to the per-source files the reader UI reads. */
    fun apply(accountId: Long, archive: ReaderSyncArchive) = synchronized(readerFileLock) {
        var index = readIndex()
        archive.progress.forEach { row ->
            val source = ReaderSource.pixiv(accountId, row.novelId)
            if (progress(source) != row.anchor) {
                write("${source.storageKey}.progress.json", json.encodeToString(ReaderEnvelope(source, row.anchor)))
            }
            index = updatedIndex(index, source.identity, progressVersion = row.version)
        }
        archive.marks.forEach { row ->
            val source = ReaderSource.pixiv(accountId, row.novelId)
            val clamped = row.marks.map(ReaderSyncArchive::clamp).take(ReaderSyncArchive.MAX_MARKS_PER_NOVEL)
            if (marks(source) != clamped) {
                write("${source.storageKey}.marks.json", json.encodeToString(ReaderEnvelope(source, clamped)))
            }
            index = updatedIndex(index, source.identity, marksVersion = row.version)
        }
        archive.preferences?.let { prefs ->
            val normalized = prefs.normalized()
            if (storedPreferences() != normalized) write("preferences.json", json.encodeToString(normalized))
            index = index.copy(preferencesVersion = maxOf(index.preferencesVersion, archive.preferencesVersion))
        }
        // Keep the logical clock at least as new as everything imported so the next local write wins.
        val newest = listOfNotNull(
            ReadingStamp(index.tick, index.device, index.counter),
            archive.preferencesVersion,
            archive.progress.maxOfOrNull { it.version },
            archive.marks.maxOfOrNull { it.version }
        ).max()
        writeIndex(index.copy(tick = newest.tick, counter = newest.counter))
    }

    fun cached(source: ReaderSource): NovelReadDto? =
        read<ReaderEnvelope<NovelReadDto>>("${source.storageKey}.text.json")?.takeIf { it.source == source }?.value
    fun cache(source: ReaderSource, value: NovelReadDto) = write("${source.storageKey}.text.json", json.encodeToString(ReaderEnvelope(source, value)))
    fun deleteCache(source: ReaderSource) {
        listOf("", ".bak").forEach { fs.deleteFile(path("${source.storageKey}.text.json$it")) }
    }
    fun localEntries(accountId: Long?): List<ReaderLocalEntry> = read<List<ReaderLocalEntry>>("local-library.json").orEmpty().filter { it.source.accountId == accountId }
    fun rememberLocal(source: ReaderSource, title: String) {
        val all = read<List<ReaderLocalEntry>>("local-library.json").orEmpty()
        write("local-library.json", json.encodeToString((listOf(ReaderLocalEntry(source, title)) + all.filter { it.source != source }).take(200)))
    }
}
internal expect fun readerStorageKey(value: String): String
internal expect fun readerAtomicWrite(fs: PlatformFileSystem, path: String, text: String)
