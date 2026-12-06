package org.ptilo.infrastructure.storage

import androidx.room3.Room
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runBlocking
import org.nsh07.pomodoro.data.ptilo.PtiloRoomDatabase
import org.nsh07.pomodoro.data.ptilo.RoomPtiloStorageProvider
import org.nsh07.pomodoro.data.ptilo.buildPtiloRoomDatabase
import java.io.File
import java.io.RandomAccessFile
import org.ptilo.core.domain.FreyaDesktopStorage

class JvmPtiloStorageProvider private constructor(
    private val database: PtiloRoomDatabase
) : PtiloStorageProvider by RoomPtiloStorageProvider(database), AutoCloseable {
    constructor(directory: File? = null) : this(openDatabase(directory ?: FreyaDesktopStorage.roomDirectory()))

    override fun close() = database.close()

    companion object {
        private val migrationLock = Any()

        private fun openDatabase(directory: File): PtiloRoomDatabase {
            check(directory.isDirectory || directory.mkdirs() || directory.isDirectory) { "Cannot create Ptilo data directory" }
            val database = buildPtiloRoomDatabase(Room.databaseBuilder<PtiloRoomDatabase>(directory.resolve("ptilo_room.db").absolutePath))
            val legacy = directory.resolve("ptilo.db")
            try {
                synchronized(migrationLock) {
                    RandomAccessFile(directory.resolve("ptilo-storage.lock"), "rw").use { lockFile ->
                        lockFile.channel.lock().use {
                            runBlocking(Dispatchers.IO) { importLegacyPtiloDatabase(database, legacy) }
                        }
                    }
                }
                return database
            } catch (error: Throwable) {
                database.close()
                throw error
            }
        }
    }
}
