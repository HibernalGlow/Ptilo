package org.nsh07.pomodoro.data.ptilo

import androidx.room3.Entity
import androidx.room3.Index
import androidx.room3.PrimaryKey
import androidx.room3.migration.Migration
import androidx.sqlite.SQLiteConnection
import androidx.sqlite.execSQL

@Entity(
    tableName = "ptilo_keeps",
    indices = [Index(value = ["createdAt"])]
)
data class PtiloKeepEntity(
    @PrimaryKey val artworkId: Long,
    val createdAt: Long
)

val PTILO_MIGRATION_6_7 = object : Migration(6, 7) {
    override suspend fun migrate(connection: SQLiteConnection) {
        connection.execSQL(
            """CREATE TABLE IF NOT EXISTS `ptilo_keeps` (`artworkId` INTEGER NOT NULL, `createdAt` INTEGER NOT NULL, PRIMARY KEY(`artworkId`))"""
        )
        connection.execSQL(
            """CREATE INDEX IF NOT EXISTS `index_ptilo_keeps_createdAt` ON `ptilo_keeps` (`createdAt`)"""
        )
    }
}
