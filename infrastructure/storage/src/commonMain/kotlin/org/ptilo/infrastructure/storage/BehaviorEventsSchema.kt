package org.ptilo.infrastructure.storage

object BehaviorEventsSchema {
    val statements: List<String> = listOf(
        """
        CREATE TABLE IF NOT EXISTS behavior_events (
            event_id TEXT PRIMARY KEY NOT NULL,
            account_id INTEGER NOT NULL,
            event_type TEXT NOT NULL,
            work_id INTEGER NOT NULL,
            work_type TEXT NOT NULL,
            author_id INTEGER NOT NULL,
            author_name TEXT NOT NULL,
            tags_json TEXT NOT NULL,
            source TEXT NOT NULL,
            query_text TEXT NOT NULL,
            page_count INTEGER NOT NULL,
            file_format TEXT NOT NULL,
            file_bytes INTEGER NOT NULL,
            duration_ms INTEGER NOT NULL,
            is_r18 INTEGER NOT NULL,
            is_ai INTEGER NOT NULL,
            session_id TEXT NOT NULL,
            occurred_at INTEGER NOT NULL
        );
        """.trimIndent(),
        "CREATE INDEX IF NOT EXISTS idx_behavior_events_account_time ON behavior_events(account_id, occurred_at DESC);"
    )

    val roomStatements: List<String> = listOf(
        """
        CREATE TABLE IF NOT EXISTS `ptilo_behavior_events` (
            `eventId` TEXT NOT NULL,
            `accountId` INTEGER NOT NULL,
            `eventType` TEXT NOT NULL,
            `workId` INTEGER NOT NULL,
            `workType` TEXT NOT NULL,
            `authorId` INTEGER NOT NULL,
            `authorName` TEXT NOT NULL,
            `tagsJson` TEXT NOT NULL,
            `source` TEXT NOT NULL,
            `queryText` TEXT NOT NULL,
            `pageCount` INTEGER NOT NULL,
            `fileFormat` TEXT NOT NULL,
            `fileBytes` INTEGER NOT NULL,
            `durationMs` INTEGER NOT NULL,
            `isR18` INTEGER NOT NULL,
            `isAi` INTEGER NOT NULL,
            `sessionId` TEXT NOT NULL,
            `occurredAt` INTEGER NOT NULL,
            PRIMARY KEY(`eventId`)
        )
        """.trimIndent(),
        "CREATE INDEX IF NOT EXISTS `index_ptilo_behavior_events_accountId_occurredAt` ON `ptilo_behavior_events` (`accountId`, `occurredAt`)"
    )
}
