package org.nsh07.pomodoro.data.ptilo

import androidx.room3.RoomDatabase
import androidx.sqlite.SQLiteDriver
import androidx.sqlite.driver.bundled.BundledSQLiteDriver
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.IO

fun buildPtiloRoomDatabase(
    builder: RoomDatabase.Builder<PtiloRoomDatabase>,
    driver: SQLiteDriver = BundledSQLiteDriver()
): PtiloRoomDatabase = builder
    .setDriver(driver)
    .setJournalMode(RoomDatabase.JournalMode.WRITE_AHEAD_LOGGING)
    .setQueryCoroutineContext(Dispatchers.IO)
    .addMigrations(
        PTILO_MIGRATION_1_2, PTILO_MIGRATION_2_3, PTILO_MIGRATION_3_4,
        PTILO_MIGRATION_4_5, PTILO_MIGRATION_5_6, PTILO_MIGRATION_6_7,
        PTILO_MIGRATION_7_8, PTILO_MIGRATION_8_9, PTILO_MIGRATION_9_10,
        PTILO_MIGRATION_10_11, PTILO_MIGRATION_11_12, PTILO_MIGRATION_12_13,
        PTILO_MIGRATION_13_14
    )
    .build()
