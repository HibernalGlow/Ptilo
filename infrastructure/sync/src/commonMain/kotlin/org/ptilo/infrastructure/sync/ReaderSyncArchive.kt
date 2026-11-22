package org.ptilo.infrastructure.sync

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import org.ptilo.core.domain.reader.ReaderAnchor
import org.ptilo.core.domain.reader.ReaderMark
import org.ptilo.core.domain.reader.ReaderPreferences

/** Wire projection of the novel reader: positions, annotations and reader preferences only. */
@Serializable
data class SyncedReaderProgress(
    @SerialName("i") val novelId: Long,
    @SerialName("a") val anchor: ReaderAnchor,
    @SerialName("v") val version: ReadingStamp = ReadingStamp()
)

@Serializable
data class SyncedReaderMarks(
    @SerialName("i") val novelId: Long,
    @SerialName("m") val marks: List<ReaderMark> = emptyList(),
    @SerialName("v") val version: ReadingStamp = ReadingStamp()
)

@Serializable
data class ReaderSyncArchive(
    @SerialName("p") val progress: List<SyncedReaderProgress> = emptyList(),
    @SerialName("m") val marks: List<SyncedReaderMarks> = emptyList(),
    @SerialName("f") val preferences: ReaderPreferences? = null,
    @SerialName("v") val preferencesVersion: ReadingStamp = ReadingStamp()
) {
    fun merge(other: ReaderSyncArchive): ReaderSyncArchive {
        val mergedProgress = (progress + other.progress)
            .groupBy { it.novelId }
            .map { (_, rows) -> rows.maxWith(compareBy<SyncedReaderProgress> { it.version }) }
            .sortedBy { it.novelId }
            .take(MAX_NOVELS)

        val mergedMarks = (marks + other.marks)
            .groupBy { it.novelId }
            .map { (novelId, rows) ->
                val byId = linkedMapOf<String, ReaderMark>()
                // Newest source wins on id collisions; older sources only contribute unique marks.
                rows.sortedWith(compareByDescending<SyncedReaderMarks> { it.version }).forEach { row ->
                    row.marks.forEach { mark -> if (mark.id !in byId) byId[mark.id] = clamp(mark) }
                }
                SyncedReaderMarks(novelId, byId.values.take(MAX_MARKS_PER_NOVEL).toList(), rows.maxOf { it.version })
            }
            .sortedBy { it.novelId }
            .take(MAX_NOVELS)

        val (mergedPreferences, preferencesVersion) = when {
            preferences == null -> other.preferences to other.preferencesVersion
            other.preferences == null -> preferences to this.preferencesVersion
            this.preferencesVersion >= other.preferencesVersion -> preferences to this.preferencesVersion
            else -> other.preferences to other.preferencesVersion
        }
        return ReaderSyncArchive(mergedProgress, mergedMarks, mergedPreferences, preferencesVersion)
    }

    companion object {
        const val MAX_NOVELS = 500
        const val MAX_MARKS_PER_NOVEL = 200
        const val MAX_QUOTE = 400
        const val MAX_NOTE = 2000

        fun clamp(mark: ReaderMark) = if (mark.quote.length <= MAX_QUOTE && mark.note.length <= MAX_NOTE) mark
        else mark.copy(quote = mark.quote.take(MAX_QUOTE), note = mark.note.take(MAX_NOTE))
    }
}
