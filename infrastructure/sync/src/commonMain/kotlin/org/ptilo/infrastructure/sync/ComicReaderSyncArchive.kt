package org.ptilo.infrastructure.sync

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import org.ptilo.core.domain.reader.ComicReaderBookmark
import org.ptilo.core.domain.reader.ComicReaderPreferences
import org.ptilo.core.domain.reader.ComicReaderProgress

@Serializable
data class SyncedComicProgress(
    @SerialName("i") val illustId: Long,
    @SerialName("p") val progress: ComicReaderProgress,
    @SerialName("v") val version: ReadingStamp = ReadingStamp()
)

@Serializable
data class SyncedComicBookmarks(
    @SerialName("i") val illustId: Long,
    @SerialName("b") val bookmarks: List<ComicReaderBookmark> = emptyList(),
    @SerialName("v") val version: ReadingStamp = ReadingStamp()
)

/**
 * 漫画阅读器 V3 的云端同步归档：涵盖逐作品阅读进度、页内书签与阅读器偏好设置。
 * 采用与小说阅读器 [ReaderSyncArchive] 一致的混合逻辑时钟（[ReadingStamp]）确定性合并策略。
 */
@Serializable
data class ComicReaderSyncArchive(
    @SerialName("p") val progress: List<SyncedComicProgress> = emptyList(),
    @SerialName("b") val bookmarks: List<SyncedComicBookmarks> = emptyList(),
    @SerialName("f") val preferences: ComicReaderPreferences? = null,
    @SerialName("v") val preferencesVersion: ReadingStamp = ReadingStamp()
) {
    fun merge(other: ComicReaderSyncArchive): ComicReaderSyncArchive {
        val mergedProgress = (progress + other.progress)
            .groupBy { it.illustId }
            .map { (_, rows) ->
                val winner = rows.maxWith(compareBy<SyncedComicProgress>({ it.version }, { it.progress.updatedAt }))
                winner.copy(progress = winner.progress.normalized())
            }
            .sortedBy { it.illustId }
            .take(MAX_WORKS)

        val mergedBookmarks = (bookmarks + other.bookmarks)
            .groupBy { it.illustId }
            .map { (illustId, rows) ->
                // 以最新版本为主，同时兼容旧设备新增的不同 ID 书签；若最新版本明确删空则尊重最新版本
                val sorted = rows.sortedWith(compareByDescending<SyncedComicBookmarks> { it.version })
                val newest = sorted.first()
                val byId = linkedMapOf<String, ComicReaderBookmark>()
                newest.bookmarks.forEach { mark -> byId[mark.id] = clamp(mark) }
                // 若存在相同版本的并发写入，合并各自独有书签
                sorted.drop(1).filter { it.version == newest.version }.forEach { row ->
                    row.bookmarks.forEach { mark ->
                        if (mark.id !in byId) byId[mark.id] = clamp(mark)
                    }
                }
                SyncedComicBookmarks(
                    illustId = illustId,
                    bookmarks = byId.values.take(MAX_BOOKMARKS_PER_WORK).toList(),
                    version = newest.version
                )
            }
            .sortedBy { it.illustId }
            .take(MAX_WORKS)

        val (mergedPreferences, mergedPrefVersion) = when {
            preferences == null -> other.preferences?.normalized() to other.preferencesVersion
            other.preferences == null -> preferences.normalized() to this.preferencesVersion
            this.preferencesVersion >= other.preferencesVersion -> preferences.normalized() to this.preferencesVersion
            else -> other.preferences.normalized() to other.preferencesVersion
        }
        return ComicReaderSyncArchive(
            progress = mergedProgress,
            bookmarks = mergedBookmarks,
            preferences = mergedPreferences,
            preferencesVersion = mergedPrefVersion
        )
    }

    companion object {
        const val MAX_WORKS = 1000
        const val MAX_BOOKMARKS_PER_WORK = 100
        const val MAX_NOTE = 500
        const val MAX_URL = 512

        fun clamp(bookmark: ComicReaderBookmark): ComicReaderBookmark {
            val safeTotal = bookmark.totalPages.coerceAtLeast(1)
            return bookmark.copy(
                pageIndex = bookmark.pageIndex.coerceIn(0, safeTotal - 1),
                totalPages = safeTotal,
                note = bookmark.note.take(MAX_NOTE),
                previewUrl = bookmark.previewUrl.take(MAX_URL)
            )
        }
    }
}
