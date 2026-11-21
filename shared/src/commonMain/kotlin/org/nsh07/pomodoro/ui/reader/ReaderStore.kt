package org.nsh07.pomodoro.ui.reader

import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import org.ptilo.core.contracts.NovelReadDto
import org.ptilo.core.domain.PlatformFileSystem
import org.ptilo.core.domain.defaultPlatformFileSystem
import org.ptilo.core.domain.reader.ReaderAnchor
import org.ptilo.core.domain.reader.ReaderMark
import org.ptilo.core.domain.reader.ReaderPreferences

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
    fun preferences(defaults: ReaderPreferences = ReaderPreferences()): ReaderPreferences =
        (read<ReaderPreferences>("preferences.json") ?: defaults).normalized()
    fun savePreferences(value: ReaderPreferences) = write("preferences.json", json.encodeToString(value.normalized()))
    fun progress(source: ReaderSource): ReaderAnchor =
        read<ReaderEnvelope<ReaderAnchor>>("${source.storageKey}.progress.json")?.takeIf { it.source == source }?.value ?: ReaderAnchor()
    fun saveProgress(source: ReaderSource, anchor: ReaderAnchor) = write("${source.storageKey}.progress.json", json.encodeToString(ReaderEnvelope(source, anchor)))
    fun marks(source: ReaderSource): List<ReaderMark> =
        read<ReaderEnvelope<List<ReaderMark>>>("${source.storageKey}.marks.json")?.takeIf { it.source == source }?.value.orEmpty()
    fun saveMarks(source: ReaderSource, marks: List<ReaderMark>) = write("${source.storageKey}.marks.json", json.encodeToString(ReaderEnvelope(source, marks)))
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
