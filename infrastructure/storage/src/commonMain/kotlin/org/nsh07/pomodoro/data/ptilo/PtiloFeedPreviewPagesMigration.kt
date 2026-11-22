package org.nsh07.pomodoro.data.ptilo

import androidx.room3.migration.Migration
import androidx.sqlite.SQLiteConnection
import androidx.sqlite.execSQL

val PTILO_MIGRATION_4_5 = object : Migration(4, 5) {
    override suspend fun migrate(connection: SQLiteConnection) {
        connection.execSQL("ALTER TABLE ptilo_browse_history ADD COLUMN previewPagesJson TEXT NOT NULL DEFAULT '{}'")
        connection.execSQL("ALTER TABLE ptilo_watch_later ADD COLUMN previewPagesJson TEXT NOT NULL DEFAULT '{}'")
    }
}
