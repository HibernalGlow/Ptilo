package org.nsh07.pomodoro.data.ptilo

import androidx.room3.Entity
import androidx.room3.Index
import androidx.room3.PrimaryKey
import androidx.room3.migration.Migration
import androidx.sqlite.SQLiteConnection
import androidx.sqlite.execSQL

@Entity(
    tableName = "bookmark_mirror_table",
    primaryKeys = ["shelfKey", "targetId"],
    indices = [
        Index(value = ["shelfKey", "bookmarkSeq"]),
        Index(value = ["shelfKey", "createDateMs"]),
        Index(value = ["shelfKey", "totalBookmarks"]),
        Index(value = ["shelfKey", "totalView"]),
        Index(value = ["shelfKey", "textLength"]),
        Index(value = ["shelfKey", "title"]),
        Index(value = ["shelfKey", "aspectRatio"]),
        Index(value = ["shelfKey", "authorId", "bookmarkSeq"]),
        Index(value = ["shelfKey", "seriesId"]),
        Index(value = ["shelfKey", "workType", "bookmarkSeq"]),
        Index(value = ["shelfKey", "xRestrict", "bookmarkSeq"]),
        Index(value = ["shelfKey", "aiType", "bookmarkSeq"]),
        Index(value = ["shelfKey", "pageCount", "bookmarkSeq"]),
        Index(value = ["shelfKey", "orientation", "bookmarkSeq"]),
        Index(value = ["shelfKey", "generation"]),
        Index(value = ["targetId"])
    ]
)
data class BookmarkMirrorEntity(
    val shelfKey: String,
    val targetId: Long,
    val ownerUid: Long,
    val contentType: Int,
    val restrictCode: Int,
    val bookmarkSeq: Long,
    val payloadJson: String,
    val title: String,
    val authorId: Long,
    val authorName: String,
    val workType: String,
    val pageCount: Int,
    val width: Int,
    val height: Int,
    val aspectRatio: Float,
    val orientation: Int,
    val totalBookmarks: Int,
    val totalView: Int,
    val textLength: Int,
    val createDateMs: Long,
    val aiType: Int,
    val xRestrict: Int,
    val sanityLevel: Int,
    val isVisible: Boolean,
    val isMuted: Boolean,
    val seriesId: Long,
    val tagCount: Int,
    val searchText: String,
    val syncedAt: Long,
    val generation: Int
)

@Entity(
    tableName = "bookmark_mirror_tag_table",
    primaryKeys = ["shelfKey", "targetId", "tagName"],
    indices = [
        Index(value = ["shelfKey", "tagName"]),
        Index(value = ["shelfKey", "targetId"]),
        Index(value = ["targetId"])
    ]
)
data class BookmarkMirrorTagEntity(
    val shelfKey: String,
    val targetId: Long,
    val tagName: String,
    val displayName: String,
    val translatedName: String
)

@Entity(tableName = "bookmark_mirror_state_table")
data class BookmarkMirrorStateEntity(
    @PrimaryKey val shelfKey: String,
    val ownerUid: Long,
    val contentType: Int,
    val restrictCode: Int,
    val phase: Int,
    val nextUrl: String?,
    val generation: Int,
    val nextBackfillSeq: Long,
    val headSeqCursor: Long,
    val headBlockCeiling: Long,
    val pagesThisRun: Int,
    val itemsThisRun: Int,
    val firstCompletedAt: Long,
    val lastSyncedAt: Long,
    val lastFullSweepAt: Long,
    val lastErrorAt: Long,
    val lastError: String?,
    val consecutiveFailures: Int,
    val cooldownUntil: Long,
    val updatedAt: Long
)

val PTILO_MIGRATION_10_11 = object : Migration(10, 11) {
    override suspend fun migrate(connection: SQLiteConnection) {
        connection.execSQL(
            """CREATE TABLE IF NOT EXISTS bookmark_mirror_table (
                shelfKey TEXT NOT NULL,
                targetId INTEGER NOT NULL,
                ownerUid INTEGER NOT NULL,
                contentType INTEGER NOT NULL,
                restrictCode INTEGER NOT NULL,
                bookmarkSeq INTEGER NOT NULL,
                payloadJson TEXT NOT NULL,
                title TEXT NOT NULL,
                authorId INTEGER NOT NULL,
                authorName TEXT NOT NULL,
                workType TEXT NOT NULL,
                pageCount INTEGER NOT NULL,
                width INTEGER NOT NULL,
                height INTEGER NOT NULL,
                aspectRatio REAL NOT NULL,
                orientation INTEGER NOT NULL,
                totalBookmarks INTEGER NOT NULL,
                totalView INTEGER NOT NULL,
                textLength INTEGER NOT NULL,
                createDateMs INTEGER NOT NULL,
                aiType INTEGER NOT NULL,
                xRestrict INTEGER NOT NULL,
                sanityLevel INTEGER NOT NULL,
                isVisible INTEGER NOT NULL,
                isMuted INTEGER NOT NULL,
                seriesId INTEGER NOT NULL,
                tagCount INTEGER NOT NULL,
                searchText TEXT NOT NULL,
                syncedAt INTEGER NOT NULL,
                generation INTEGER NOT NULL,
                PRIMARY KEY(shelfKey, targetId)
            )"""
        )
        listOf(
            "CREATE INDEX IF NOT EXISTS index_bookmark_mirror_table_shelfKey_bookmarkSeq ON bookmark_mirror_table(shelfKey, bookmarkSeq)",
            "CREATE INDEX IF NOT EXISTS index_bookmark_mirror_table_shelfKey_createDateMs ON bookmark_mirror_table(shelfKey, createDateMs)",
            "CREATE INDEX IF NOT EXISTS index_bookmark_mirror_table_shelfKey_totalBookmarks ON bookmark_mirror_table(shelfKey, totalBookmarks)",
            "CREATE INDEX IF NOT EXISTS index_bookmark_mirror_table_shelfKey_totalView ON bookmark_mirror_table(shelfKey, totalView)",
            "CREATE INDEX IF NOT EXISTS index_bookmark_mirror_table_shelfKey_textLength ON bookmark_mirror_table(shelfKey, textLength)",
            "CREATE INDEX IF NOT EXISTS index_bookmark_mirror_table_shelfKey_title ON bookmark_mirror_table(shelfKey, title)",
            "CREATE INDEX IF NOT EXISTS index_bookmark_mirror_table_shelfKey_aspectRatio ON bookmark_mirror_table(shelfKey, aspectRatio)",
            "CREATE INDEX IF NOT EXISTS index_bookmark_mirror_table_shelfKey_authorId_bookmarkSeq ON bookmark_mirror_table(shelfKey, authorId, bookmarkSeq)",
            "CREATE INDEX IF NOT EXISTS index_bookmark_mirror_table_shelfKey_seriesId ON bookmark_mirror_table(shelfKey, seriesId)",
            "CREATE INDEX IF NOT EXISTS index_bookmark_mirror_table_shelfKey_workType_bookmarkSeq ON bookmark_mirror_table(shelfKey, workType, bookmarkSeq)",
            "CREATE INDEX IF NOT EXISTS index_bookmark_mirror_table_shelfKey_xRestrict_bookmarkSeq ON bookmark_mirror_table(shelfKey, xRestrict, bookmarkSeq)",
            "CREATE INDEX IF NOT EXISTS index_bookmark_mirror_table_shelfKey_aiType_bookmarkSeq ON bookmark_mirror_table(shelfKey, aiType, bookmarkSeq)",
            "CREATE INDEX IF NOT EXISTS index_bookmark_mirror_table_shelfKey_pageCount_bookmarkSeq ON bookmark_mirror_table(shelfKey, pageCount, bookmarkSeq)",
            "CREATE INDEX IF NOT EXISTS index_bookmark_mirror_table_shelfKey_orientation_bookmarkSeq ON bookmark_mirror_table(shelfKey, orientation, bookmarkSeq)",
            "CREATE INDEX IF NOT EXISTS index_bookmark_mirror_table_shelfKey_generation ON bookmark_mirror_table(shelfKey, generation)",
            "CREATE INDEX IF NOT EXISTS index_bookmark_mirror_table_targetId ON bookmark_mirror_table(targetId)"
        ).forEach { connection.execSQL(it) }

        connection.execSQL(
            """CREATE TABLE IF NOT EXISTS bookmark_mirror_tag_table (
                shelfKey TEXT NOT NULL,
                targetId INTEGER NOT NULL,
                tagName TEXT NOT NULL,
                displayName TEXT NOT NULL,
                translatedName TEXT NOT NULL,
                PRIMARY KEY(shelfKey, targetId, tagName)
            )"""
        )
        listOf(
            "CREATE INDEX IF NOT EXISTS index_bookmark_mirror_tag_table_shelfKey_tagName ON bookmark_mirror_tag_table(shelfKey, tagName)",
            "CREATE INDEX IF NOT EXISTS index_bookmark_mirror_tag_table_shelfKey_targetId ON bookmark_mirror_tag_table(shelfKey, targetId)",
            "CREATE INDEX IF NOT EXISTS index_bookmark_mirror_tag_table_targetId ON bookmark_mirror_tag_table(targetId)"
        ).forEach { connection.execSQL(it) }

        connection.execSQL(
            """CREATE TABLE IF NOT EXISTS bookmark_mirror_state_table (
                shelfKey TEXT NOT NULL,
                ownerUid INTEGER NOT NULL,
                contentType INTEGER NOT NULL,
                restrictCode INTEGER NOT NULL,
                phase INTEGER NOT NULL,
                nextUrl TEXT,
                generation INTEGER NOT NULL,
                nextBackfillSeq INTEGER NOT NULL,
                headSeqCursor INTEGER NOT NULL,
                headBlockCeiling INTEGER NOT NULL,
                pagesThisRun INTEGER NOT NULL,
                itemsThisRun INTEGER NOT NULL,
                firstCompletedAt INTEGER NOT NULL,
                lastSyncedAt INTEGER NOT NULL,
                lastFullSweepAt INTEGER NOT NULL,
                lastErrorAt INTEGER NOT NULL,
                lastError TEXT,
                consecutiveFailures INTEGER NOT NULL,
                cooldownUntil INTEGER NOT NULL,
                updatedAt INTEGER NOT NULL,
                PRIMARY KEY(shelfKey)
            )"""
        )
    }
}
