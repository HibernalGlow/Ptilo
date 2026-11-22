package org.nsh07.pomodoro.ui.reader

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import kotlin.coroutines.cancellation.CancellationException
import org.nsh07.pomodoro.ui.quickreview.QuickReviewMedia
import org.nsh07.pomodoro.ui.quickreview.recordBookmarkedWork
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.ptilo.core.application.PixivUseCases
import org.ptilo.core.application.addNovelMarker
import org.ptilo.core.application.getNovelMarkers
import org.ptilo.core.application.removeNovelMarker
import org.ptilo.core.contracts.NovelReadDto
import org.ptilo.core.contracts.NovelSummaryDto
import org.ptilo.core.domain.defaultPlatformFileSystem
import org.ptilo.core.domain.randomUuidString
import org.ptilo.core.domain.reader.*

internal data class ReaderSelection(val start: Int, val end: Int, val text: String)
internal class ReaderSession(
    val source: ReaderSource,
    private val useCases: PixivUseCases,
    private val store: ReaderStore,
    parentScope: CoroutineScope,
    private val message: (String) -> Unit
) {
    private val scope = CoroutineScope(parentScope.coroutineContext + SupervisorJob(parentScope.coroutineContext[Job]))
    private var loadJob: Job? = null
    private var searchJob: Job? = null
    private var progressJob: Job? = null
    private var markerJob: Job? = null
    private var seriesJob: Job? = null
    private var lastSavedAnchor: ReaderAnchor? = null
    var content by mutableStateOf<NovelReadDto?>(null); private set
    var document by mutableStateOf<ReaderDocument?>(null); private set
    var loading by mutableStateOf(false); private set
    var error by mutableStateOf<String?>(null); private set
    var cached by mutableStateOf(false); private set
    var offset by mutableIntStateOf(0); private set
    var seekOffset by mutableIntStateOf(0); private set
    var seekRevision by mutableIntStateOf(0); private set
    var marks by mutableStateOf(emptyList<ReaderMark>()); private set
    var selection by mutableStateOf<ReaderSelection?>(null)
    var search by mutableStateOf(ReaderSearchResult()); private set
    var searchIndex by mutableIntStateOf(-1); private set
    var searchQuery = ""; private set
    var searchRegex = false; private set
    var searchMatchCase = false; private set
    var bookmarkBusy by mutableStateOf(false); private set
    var cloudMarker by mutableStateOf<Int?>(null); private set
    var cloudBusy by mutableStateOf(false); private set
    var series by mutableStateOf(emptyList<NovelSummaryDto>()); private set
    var seriesLoading by mutableStateOf(false); private set
    var images by mutableStateOf(emptyMap<String, String>()); private set
    private val resolvedImageUrls = mutableStateMapOf<String, String>()

    val isLocal get() = source.identity.startsWith("local:")
    val novelId get() = source.identity.removePrefix("pixiv:").toLongOrNull()
    val progress get() = (offset.toFloat() / (document?.source?.length ?: 1).coerceAtLeast(1)).coerceIn(0f, 1f)

    private suspend fun verifyAccount() {
        currentCoroutineContext().ensureActive()
        check(useCases.accountRepository.getActiveAccount()?.userId == source.accountId) { "账号已切换，请重新打开阅读器" }
    }
    fun load(refresh: Boolean = false) {
        loadJob?.cancel()
        loadJob = scope.launch {
            loading = true; error = null
            try {
                val saved = withContext(Dispatchers.IO) { store.cached(source) }
                val value = if (saved != null && !refresh && (isLocal || saved.images != null || !saved.text.contains("[uploadedimage:") && !saved.text.contains("[pixivimage:"))) { cached = true; saved } else {
                    val id = novelId ?: error("本地缓存不存在，请重新导入 TXT")
                    verifyAccount()
                    val response = useCases.readNovel(id, recordVisit = false)
                    currentCoroutineContext().ensureActive(); verifyAccount()
                    val fetched = response.data
                    if (fetched == null) {
                        if (saved != null) { cached = true; message("网络不可用，已使用离线缓存"); saved }
                        else error(response.error?.message ?: "无法读取小说")
                    } else {
                        check(fetched.id == id) { "正文 ID 与请求不一致" }
                        withContext(Dispatchers.IO) { store.cache(source, fetched) }
                        cached = false; fetched
                    }
                }
                if (!isLocal) {
                    try {
                        withContext(Dispatchers.IO) {
                            verifyAccount()
                            useCases.recordNovelVisit(value.id, value.title, value.authorName)
                        }
                    } catch (cancel: CancellationException) {
                        throw cancel
                    } catch (failure: Exception) {
                        message("保存浏览历史失败：${failure.message}")
                    }
                }
                val parsed = withContext(Dispatchers.Default) { ReaderParser.parse(value.text, isLocal) }
                val savedPosition = withContext(Dispatchers.IO) { store.progress(source) to store.marks(source) }
                verifyAccount()
                val resume = if (content == null) savedPosition.first.resolve(value.text) else ReaderAnchor.at(document?.source.orEmpty(), offset).resolve(value.text)
                content = value; document = parsed; marks = savedPosition.second
                images = value.images.orEmpty()
                resolvedImageUrls.clear()
                seek(resume)
            } catch (cancel: CancellationException) { throw cancel }
            catch (failure: Exception) { error = failure.message ?: "读取失败" }
            finally { loading = false }
        }
    }
    fun seek(position: Int) {
        offset = position.coerceIn(0, document?.source?.length ?: 0)
        seekOffset = offset; seekRevision++
        saveProgress()
    }
    fun visible(position: Int) {
        val next = position.coerceIn(0, document?.source?.length ?: 0)
        if (next == offset) return
        offset = next
        progressJob?.cancel()
        progressJob = scope.launch {
            delay(350)
            saveProgress()
        }
    }
    private fun saveProgress() {
        val text = document?.source ?: return
        val anchor = ReaderAnchor.at(text, offset)
        try {
            store.saveProgress(source, anchor)
            lastSavedAnchor = anchor
        } catch (failure: Exception) { message("保存阅读进度失败：${failure.message}") }
    }

    /** Apply state imported by reading sync without refetching the novel body or disrupting newer local reading. */
    fun refreshFromDisk() {
        scope.launch {
            try {
                val saved = withContext(Dispatchers.IO) { store.progress(source) to store.marks(source) }
                marks = saved.second
                val text = document?.source ?: return@launch
                // If local writes are newer than what the importer saw, keep the user's current position.
                if (saved.first == lastSavedAnchor) return@launch
                val target = saved.first.resolve(text).coerceIn(0, text.length)
                offset = target
                seekOffset = target
                seekRevision++
                lastSavedAnchor = saved.first
            } catch (_: Exception) { /* Keep current state; the next sync will retry. */ }
        }
    }
    fun addMark(bookmark: Boolean, note: String = "", color: Long = 0x66F1C453) {
        val doc = document ?: return
        val selected = selection.takeUnless { bookmark }
        if (!bookmark && selected == null) return
        val start = selected?.start ?: offset
        val end = selected?.end ?: start
        val quote = selected?.text ?: doc.source.substring(start.coerceAtMost(doc.source.length), (start + 80).coerceAtMost(doc.source.length))
        val mark = ReaderMark(randomUuidString(), ReaderAnchor.at(doc.source, start), end, quote, note, color, bookmark)
        persistMarks(marks + mark)
        selection = null
    }
    fun editMark(mark: ReaderMark, note: String, color: Long) = persistMarks(marks.map { if (it.id == mark.id) it.copy(note = note, color = color) else it })
    fun deleteMark(id: String) = persistMarks(marks.filterNot { it.id == id })
    private fun persistMarks(value: List<ReaderMark>) {
        try { store.saveMarks(source, value); marks = value }
        catch (failure: Exception) { message("保存标记失败：${failure.message}") }
    }
    fun search(query: String, regex: Boolean, matchCase: Boolean) {
        val doc = document ?: return
        if (query == searchQuery && regex == searchRegex && matchCase == searchMatchCase) return
        searchQuery = query
        searchRegex = regex
        searchMatchCase = matchCase
        searchJob?.cancel()
        searchJob = scope.launch {
            val result = withContext(Dispatchers.Default) { ReaderSearch.find(doc, query, regex, matchCase) }
            currentCoroutineContext().ensureActive()
            search = result
            searchIndex = if (result.hits.isEmpty()) -1 else 0
            result.hits.firstOrNull()?.let { seek(it.start) }
        }
    }
    fun nextHit(delta: Int) {
        if (search.hits.isEmpty()) return
        jumpToHit((searchIndex + delta + search.hits.size) % search.hits.size)
    }
    fun jumpToHit(index: Int) {
        val hit = search.hits.getOrNull(index) ?: return
        searchIndex = index
        seek(hit.start)
    }
    fun toggleBookmark() {
        val id = novelId ?: return
        val book = content ?: return
        if (bookmarkBusy) return
        bookmarkBusy = true
        scope.launch {
            try {
                verifyAccount()
                val result = if (book.isBookmarked) useCases.removeNovelBookmark(id) else useCases.addNovelBookmark(id)
                verifyAccount()
                check(result.ok) { result.error?.message ?: "收藏操作失败" }
                if (!book.isBookmarked) recordBookmarkedWork(result.meta?.activeUserId, id, QuickReviewMedia.NOVELS)
                content = content?.copy(isBookmarked = !book.isBookmarked)
                content?.let { updated -> withContext(Dispatchers.IO) { store.cache(source, updated) } }
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (failure: Exception) {
                message(failure.message ?: "收藏操作失败")
            } finally {
                bookmarkBusy = false
            }
        }
    }
    fun loadMarkers() {
        if (isLocal || source.accountId == null || markerJob?.isActive == true) return
        markerJob = scope.launch {
            cloudBusy = true
            try {
                var cursor: String? = null
                val visited = mutableSetOf<String?>()
                cloudMarker = null
                do {
                    check(visited.add(cursor)) { "云端标记分页循环" }
                    verifyAccount()
                    val response = useCases.getNovelMarkers(limit = Int.MAX_VALUE, cursor = cursor)
                    currentCoroutineContext().ensureActive(); verifyAccount()
                    val page = response.data ?: error(response.error?.message ?: "获取云端标记失败")
                    val found = page.items.firstOrNull { it.novel.id == novelId && !it.marker.isCancelled }
                    if (found != null) { cloudMarker = found.marker.page; break }
                    cursor = page.nextCursor
                } while (cursor != null)
            } catch (cancel: CancellationException) { throw cancel }
            catch (failure: Exception) { message(failure.message ?: "获取云端标记失败") }
            finally { cloudBusy = false }
        }
    }
    fun saveCloudMarker(remove: Boolean = false) {
        val id = novelId ?: return
        if (cloudBusy) return
        markerJob = scope.launch {
            cloudBusy = true
            try {
                verifyAccount()
                val page = document?.cloudPage(offset) ?: 1
                val result = if (remove) useCases.removeNovelMarker(id) else useCases.addNovelMarker(id, page)
                currentCoroutineContext().ensureActive(); verifyAccount()
                check(result.data != null) { result.error?.message ?: "云端标记操作失败" }
                cloudMarker = if (remove) null else page
                message(if (remove) "已删除云端标记" else "已标记原文分页 $page（不是屏幕页码）")
            } catch (cancel: CancellationException) { throw cancel }
            catch (failure: Exception) { message(failure.message ?: "云端标记操作失败") }
            finally { cloudBusy = false }
        }
    }
    fun loadSeries() {
        val id = content?.seriesId ?: return
        if (seriesLoading) return
        seriesJob = scope.launch {
            seriesLoading = true
            try {
                var cursor: String? = null
                val visited = mutableSetOf<String?>()
                val all = linkedMapOf<Long, NovelSummaryDto>()
                do {
                    check(visited.add(cursor)) { "系列目录分页循环" }
                    verifyAccount()
                    val response = useCases.getNovelSeries(id, cursor)
                    currentCoroutineContext().ensureActive(); verifyAccount()
                    val page = response.data ?: error(response.error?.message ?: "系列目录读取失败")
                    page.novels.forEach { all[it.id] = it }
                    series = all.values.toList()
                    cursor = page.nextCursor
                } while (cursor != null)
            } catch (cancel: CancellationException) { throw cancel }
            catch (failure: Exception) { message(failure.message ?: "系列目录读取失败") }
            finally { seriesLoading = false }
        }
    }
    fun export(format: String, outputDir: String?) {
        scope.launch {
            try {
                val id = novelId
                if (id != null) verifyAccount()
                val body = content ?: return@launch
                val path = withContext(Dispatchers.IO) { exportReaderLocal(body, format, outputDir) }
                message("已导出：$path")
            } catch (cancel: CancellationException) { throw cancel }
            catch (failure: Exception) { message(failure.message ?: "导出失败") }
        }
    }
    fun peekResolvedImage(target: String): String? {
        val firstPage = target.removeSuffix("-0")
        return resolvedImageUrls[target] ?: images[target] ?: images[firstPage].takeIf { firstPage != target }
    }
    suspend fun resolveImage(target: String): String? {
        peekResolvedImage(target)?.let { return it }
        val reference = target.substringAfter(':')
        if (!target.startsWith("pixivimage:")) return null
        val id = reference.substringBefore('-').toLongOrNull() ?: return null
        val page = reference.substringAfter('-', "0").toIntOrNull()?.coerceAtLeast(0) ?: 0
        verifyAccount()
        val result = useCases.getIllustrationDetail(id)
        currentCoroutineContext().ensureActive(); verifyAccount()
        val resolved = result.data?.pageUrls?.getOrNull(page)
        if (resolved != null) resolvedImageUrls[target] = resolved
        return resolved
    }
    fun removeOffline() {
        scope.launch {
            try { withContext(Dispatchers.IO) { store.deleteCache(source) }; message("已删除离线正文；进度与批注保留") }
            catch (cancel: CancellationException) { throw cancel }
            catch (failure: Exception) { message("删除缓存失败：${failure.message}") }
        }
    }
    fun dispose() { saveProgress(); scope.cancel() }
}
internal expect fun exportReaderLocal(content: NovelReadDto, format: String, outputDir: String?): String
