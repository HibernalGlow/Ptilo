package org.nsh07.pomodoro.data.ptilo

import androidx.room3.ColumnInfo
import androidx.room3.Entity
import androidx.room3.Index
import androidx.room3.PrimaryKey
import androidx.room3.migration.Migration
import androidx.sqlite.SQLiteConnection
import androidx.sqlite.execSQL
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import org.ptilo.core.domain.statistics.BehaviorEvent
import org.ptilo.core.domain.statistics.BehaviorEventType
import org.ptilo.core.domain.statistics.DiscoverySource
import org.ptilo.infrastructure.storage.BehaviorEventsSchema

@Entity(
    tableName = "ptilo_behavior_events",
    indices = [Index(value = ["accountId", "occurredAt"])]
)
data class PtiloBehaviorEventEntity(
    @PrimaryKey val eventId: String,
    val accountId: Long,
    val eventType: String,
    val workId: Long,
    val workType: String,
    val authorId: Long,
    val authorName: String,
    val tagsJson: String,
    val source: String,
    val queryText: String,
    val pageCount: Int,
    val fileFormat: String,
    val fileBytes: Long,
    val durationMs: Long,
    val isR18: Boolean,
    val isAi: Boolean,
    val sessionId: String,
    val occurredAt: Long,
    @ColumnInfo(defaultValue = "''") val sourceId: String = "",
    @ColumnInfo(defaultValue = "''") val recallSessionId: String = ""
)

val PTILO_MIGRATION_3_4 = object : Migration(3, 4) {
    override suspend fun migrate(connection: SQLiteConnection) {
        BehaviorEventsSchema.roomStatements.forEach { connection.execSQL(it) }
    }
}

val PTILO_MIGRATION_9_10 = object : Migration(9, 10) {
    override suspend fun migrate(connection: SQLiteConnection) {
        connection.execSQL("ALTER TABLE `ptilo_behavior_events` ADD COLUMN `sourceId` TEXT NOT NULL DEFAULT ''")
        connection.execSQL("ALTER TABLE `ptilo_behavior_events` ADD COLUMN `recallSessionId` TEXT NOT NULL DEFAULT ''")
        connection.execSQL(
            """
            CREATE TABLE IF NOT EXISTS `ptilo_browse_history_v10` (
                `workId` INTEGER NOT NULL,
                `title` TEXT NOT NULL,
                `authorId` INTEGER NOT NULL,
                `authorName` TEXT NOT NULL,
                `coverUrl` TEXT NOT NULL,
                `workType` TEXT NOT NULL,
                `visitedAt` INTEGER NOT NULL,
                `previewPagesJson` TEXT NOT NULL DEFAULT '{}',
                PRIMARY KEY(`workId`, `workType`)
            )
            """.trimIndent()
        )
        connection.execSQL(
            """
            INSERT OR REPLACE INTO `ptilo_browse_history_v10` (`workId`, `title`, `authorId`, `authorName`, `coverUrl`, `workType`, `visitedAt`, `previewPagesJson`)
            SELECT `workId`, `title`, `authorId`, `authorName`, `coverUrl`, `workType`, `visitedAt`, `previewPagesJson` FROM `ptilo_browse_history`
            """.trimIndent()
        )
        connection.execSQL("DROP TABLE `ptilo_browse_history`")
        connection.execSQL("ALTER TABLE `ptilo_browse_history_v10` RENAME TO `ptilo_browse_history`")
    }
}

private val behaviorEventJson = Json { ignoreUnknownKeys = true }

internal fun BehaviorEvent.toEntity(): PtiloBehaviorEventEntity = PtiloBehaviorEventEntity(
    eventId = eventId,
    accountId = accountId,
    eventType = eventType.name,
    workId = workId,
    workType = workType,
    authorId = authorId,
    authorName = authorName,
    tagsJson = behaviorEventJson.encodeToString(tags),
    source = source.name,
    queryText = queryText,
    pageCount = pageCount,
    fileFormat = fileFormat,
    fileBytes = fileBytes,
    durationMs = durationMs,
    isR18 = isR18,
    isAi = isAi,
    sessionId = sessionId,
    occurredAt = occurredAt,
    sourceId = sourceId,
    recallSessionId = recallSessionId
)

internal fun PtiloBehaviorEventEntity.toDomain(): BehaviorEvent {
    val parsedTags = runCatching { behaviorEventJson.decodeFromString<List<String>>(tagsJson) }.getOrDefault(emptyList())
    return BehaviorEvent(
        eventId = eventId,
        accountId = accountId,
        eventType = BehaviorEventType.entries.find { it.name == eventType } ?: BehaviorEventType.WORK_VIEW,
        workId = workId,
        workType = workType,
        authorId = authorId,
        authorName = authorName,
        tags = parsedTags,
        source = DiscoverySource.entries.find { it.name == source } ?: DiscoverySource.UNKNOWN,
        queryText = queryText,
        pageCount = pageCount,
        fileFormat = fileFormat,
        fileBytes = fileBytes,
        durationMs = durationMs,
        isR18 = isR18,
        isAi = isAi,
        sessionId = sessionId,
        occurredAt = occurredAt,
        sourceId = sourceId,
        recallSessionId = recallSessionId
    )
}
