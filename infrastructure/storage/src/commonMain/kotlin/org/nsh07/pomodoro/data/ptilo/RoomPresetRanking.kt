package org.nsh07.pomodoro.data.ptilo

import androidx.room3.RoomDatabase
import androidx.room3.useReaderConnection
import org.ptilo.core.domain.*

internal class RoomPresetRanking(private val db: RoomDatabase) {
    suspend fun rank(account: Long, revision: String, q: PresetRankQuery, now: Long): List<PresetRankRow> = db.useReaderConnection { r ->
        val growth = q.sort == PresetRankSort.BOOKMARK_GROWTH || q.sort == PresetRankSort.VIEW_GROWTH
        val window = q.periodMs.coerceIn(3_600_000, 2_592_000_000)
        val args = mutableListOf<Any?>(account, revision, q.fromDay, q.fromDay, q.toDay, q.toDay, q.fromEpochMs, q.fromEpochMs, q.toEpochMs, q.toEpochMs)
        val baseArgCount = args.size
        val from = if (growth) {
            args.addAll(listOf(now, window, now, now, window * 2, now, window))
            """rank_base b JOIN work_popularity_snapshots latest ON latest.source=b.source AND latest.workId=b.workId
                    AND latest.capturedAt=(SELECT MAX(s.capturedAt) FROM work_popularity_snapshots s
                       WHERE s.source=b.source AND s.workId=b.workId AND s.capturedAt>COALESCE(b.archivedAt,?)-?
                       AND s.capturedAt<=COALESCE(b.archivedAt,?))
               JOIN work_popularity_snapshots earlier ON earlier.source=b.source AND earlier.workId=b.workId
                    AND earlier.capturedAt=(SELECT MAX(s.capturedAt) FROM work_popularity_snapshots s
                       WHERE s.source=b.source AND s.workId=b.workId AND s.capturedAt>=COALESCE(b.archivedAt,?)-?
                       AND s.capturedAt<=COALESCE(b.archivedAt,?)-?)"""
        } else "rank_base b"
        val score = when (q.sort) {
            PresetRankSort.BOOKMARKS -> "b.bookmarks"
            PresetRankSort.VIEWS -> "b.views"
            PresetRankSort.PUBLISHED -> "b.publishedAt"
            PresetRankSort.RATE -> "100.0 * b.bookmarks / NULLIF(b.views,0)"
            PresetRankSort.BOOKMARK_GROWTH -> "latest.bookmarks-earlier.bookmarks"
            PresetRankSort.VIEW_GROWTH -> "latest.views-earlier.views"
            PresetRankSort.FORMULA -> "b.bookmarks * ? + b.views * ? + COALESCE(100.0 * b.bookmarks / NULLIF(b.views,0),0) * ?"
        }
        if (q.sort == PresetRankSort.FORMULA) args.addAll(baseArgCount, listOf(q.weights.bookmarks, q.weights.views, q.weights.rate))
        val where = if (q.sort == PresetRankSort.RATE) {
            args.add(q.minimumViews.coerceAtLeast(1)); "WHERE b.views>=? AND b.bookmarks IS NOT NULL"
        } else ""
        val samples = if (growth) "earlier.capturedAt,latest.capturedAt" else "NULL,NULL"
        args.addAll(listOf(q.limit.coerceIn(1, 200), q.offset.coerceAtLeast(0)))
        r.rows("""$base SELECT b.payload,b.observedAt,$score AS score,$samples FROM $from $where
            ORDER BY score DESC,b.publishedAt DESC,b.source ASC,b.workId DESC LIMIT ? OFFSET ?""", *args.toTypedArray()) {
            PresetRankRow(it.workPayload(), it.nullLong(1), it.nullDouble(2), it.nullLong(3), it.nullLong(4))
        }
    }

    suspend fun totals(account: Long, revision: String, q: PresetRankQuery) = db.useReaderConnection { r ->
        r.rows("""$base, sorted AS (
          SELECT bookmarks, ROW_NUMBER() OVER (ORDER BY bookmarks) AS rowNumber, COUNT(*) OVER () AS sampleCount
          FROM rank_base WHERE bookmarks IS NOT NULL)
          SELECT COUNT(*),COUNT(CASE WHEN bookmarks IS NOT NULL AND views IS NOT NULL THEN 1 END),
            (SELECT AVG(bookmarks) FROM sorted WHERE rowNumber IN ((sampleCount+1)/2,(sampleCount+2)/2)),
            COALESCE(SUM(views),0),MAX(observedAt),COUNT(CASE WHEN archivedAt IS NULL AND linkedAt>seenAt THEN 1 END)
            FROM rank_base""", account, revision, q.fromDay, q.fromDay, q.toDay, q.toDay, q.fromEpochMs, q.fromEpochMs, q.toEpochMs, q.toEpochMs) {
            PresetRankTotals(it.getLong(0), it.getLong(1), it.nullDouble(2), it.getLong(3), it.nullLong(4), it.getLong(5))
        }.single()
    }

    suspend fun samples(account: Long, revision: String, work: Long) = db.useReaderConnection { r ->
        r.rows("""SELECT s.capturedAt,s.bookmarks,s.views FROM preset_work_links l JOIN preset_collection_versions v ON v.id=l.revisionId
          JOIN work_popularity_snapshots s USING(source,workId) WHERE v.accountId=? AND v.id=? AND l.workId=?
          AND (v.archivedAt IS NULL OR s.capturedAt<=v.archivedAt) ORDER BY s.capturedAt""", account, revision, work) {
            PresetWorkSample(it.getLong(0), it.getLong(1), it.getLong(2))
        }
    }

    suspend fun insights(account: Long, revision: String) = db.useReaderConnection { r ->
        suspend fun buckets(sql: String) = r.rows("$base $sql", account, revision, null, null, null, null, null, null, null, null) {
            PresetRankBucket(it.getText(0), it.getLong(1))
        }
        PresetRankInsights(
            buckets("SELECT publishedDay,COUNT(*) FROM rank_base WHERE publishedDay IS NOT NULL GROUP BY publishedDay ORDER BY publishedDay"),
            buckets("""SELECT CASE WHEN bookmarks<100 THEN '0–99' WHEN bookmarks<1000 THEN '100–999' ELSE '1000+' END AS bucket, COUNT(*)
              FROM rank_base WHERE bookmarks IS NOT NULL GROUP BY bucket ORDER BY MIN(bookmarks)"""),
            buckets("""SELECT t.value,COUNT(DISTINCT b.workId) AS n FROM rank_base b,json_each(b.payload,'$.tags') t
              WHERE t.value<>'' GROUP BY t.value ORDER BY n DESC,t.value LIMIT 20"""),
            buckets("""SELECT MAX(json_extract(payload,'$.author')),COUNT(*) AS n FROM rank_base
              GROUP BY json_extract(payload,'$.authorId') ORDER BY n DESC,1 LIMIT 20""")
        )
    }

    suspend fun overlap(account: Long, first: String, second: String) = db.useReaderConnection { r ->
        r.rows("""WITH members AS (SELECT source,workId, MAX(CASE WHEN revisionId=? THEN 1 ELSE 0 END) AS a,
                MAX(CASE WHEN revisionId=? THEN 1 ELSE 0 END) AS b FROM preset_work_links l JOIN preset_collection_versions v ON v.id=l.revisionId
                WHERE v.accountId=? AND revisionId IN (?,?) GROUP BY source,workId)
            SELECT COUNT(CASE WHEN a=1 AND b=1 THEN 1 END),COUNT(CASE WHEN a=1 AND b=0 THEN 1 END),
                COUNT(CASE WHEN a=0 AND b=1 THEN 1 END) FROM members""", first, second, account, first, second) {
            PresetRankOverlap(it.getLong(0), it.getLong(1), it.getLong(2))
        }.single()
    }
}

private const val base = """WITH members AS (
    SELECT l.source,l.workId,l.linkedAt,v.seenAt,v.archivedAt,
      CASE WHEN v.archivedAt IS NULL THEN w.payload ELSE l.frozenPayload END AS payload,
      CASE WHEN v.archivedAt IS NULL THEN w.publishedDay ELSE l.frozenDay END AS publishedDay,
      CASE WHEN v.archivedAt IS NULL THEN w.publishedAt ELSE l.frozenPublishedAt END AS publishedAt,
      CASE WHEN v.archivedAt IS NULL THEN w.bookmarks ELSE l.frozenBookmarks END AS bookmarks,
      CASE WHEN v.archivedAt IS NULL THEN w.views ELSE l.frozenViews END AS views,
      CASE WHEN v.archivedAt IS NULL THEN w.observedAt ELSE l.frozenObservedAt END AS observedAt
    FROM preset_work_links l JOIN preset_collection_versions v ON v.id=l.revisionId JOIN collected_works w USING(source,workId)
    WHERE v.accountId=? AND v.id=?),
    rank_base AS (SELECT * FROM members WHERE (? IS NULL OR publishedDay>=?) AND (? IS NULL OR publishedDay<=?) AND (? IS NULL OR publishedAt>=?) AND (? IS NULL OR publishedAt<=?))"""
