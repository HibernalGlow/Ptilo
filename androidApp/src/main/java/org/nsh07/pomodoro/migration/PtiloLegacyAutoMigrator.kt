package org.nsh07.pomodoro.migration

import android.content.Context
import android.net.Uri
import android.util.Log
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.util.zip.ZipInputStream

/**
 * 新包 (`com.hibernalglow.ptilo`) 启动时的自动迁移协调器：
 * - 在 `startKoin` 打开 Room 数据库之前执行；
 * - 仅在尚未迁移且本地 `ptilo_room.db` 尚不存在时触发，绝不覆盖新包已有数据，也绝不修改旧 debug 版数据；
 * - 若旧 debug 版尚未升级到过渡包或未安装，静默跳过且不写完成标记，待过渡包就位后下次启动自动迁移。
 */
object PtiloLegacyAutoMigrator {
    private const val TAG = "PtiloLegacyMigration"
    private const val MARKER_FILE = ".legacy_debug_migrated_v1"
    private val SQLITE_MAGIC = "SQLite format 3\u0000".toByteArray(Charsets.US_ASCII)

    fun migrateIfNeeded(context: Context) {
        if (context.packageName != PtiloLegacyMigrationProvider.TARGET_PACKAGE) return
        val marker = File(context.filesDir, MARKER_FILE)
        if (marker.isFile) return

        val targetDb = context.getDatabasePath(PtiloLegacyMigrationProvider.PTILO_DB_NAME)
        if (targetDb.isFile && !isTargetDbEffectivelyEmpty(targetDb)) {
            return
        }

        runCatching {
            val dbBytes = pullDatabase(context, targetDb) ?: return
            val prefsCopied = pullSyncPrefs(context)
            val filesExtracted = pullPrivateFilesBundle(context)
            marker.parentFile?.mkdirs()
            marker.writeText(
                "migratedAt=${System.currentTimeMillis()}\n" +
                    "source=${PtiloLegacyMigrationProvider.LEGACY_DEBUG_PACKAGE}\n" +
                    "dbBytes=$dbBytes\n" +
                    "prefsCopied=$prefsCopied\n" +
                    "filesExtracted=$filesExtracted\n"
            )
            Log.i(
                TAG,
                "Auto-migrated legacy debug data: dbBytes=$dbBytes, prefs=$prefsCopied, files=$filesExtracted"
            )
        }.onFailure { err ->
            Log.i(TAG, "Legacy debug migration skipped: ${err.javaClass.simpleName}: ${err.message}")
        }
    }

    private fun pullDatabase(context: Context, targetDb: File): Long? {
        val uri = buildUri(PtiloLegacyMigrationProvider.PATH_PTILO_DB)
        val pfd = runCatching { context.contentResolver.openFileDescriptor(uri, "r") }.getOrNull() ?: return null
        targetDb.parentFile?.mkdirs()
        val tempDb = File(targetDb.parentFile, "${targetDb.name}.migrating.tmp")
        tempDb.delete()
        var copied = 0L
        pfd.use { descriptor ->
            FileInputStream(descriptor.fileDescriptor).use { input ->
                FileOutputStream(tempDb).use { output ->
                    copied = input.copyTo(output, bufferSize = 64 * 1024)
                    output.fd.sync()
                }
            }
        }
        if (copied < SQLITE_MAGIC.size || !hasSqliteHeader(tempDb)) {
            tempDb.delete()
            return null
        }
        File("${targetDb.path}-wal").delete()
        File("${targetDb.path}-shm").delete()
        if (targetDb.exists()) targetDb.delete()
        if (!tempDb.renameTo(targetDb)) {
            tempDb.copyTo(targetDb, overwrite = true)
            tempDb.delete()
        }
        return copied
    }

    private fun pullSyncPrefs(context: Context): Boolean {
        val prefsDir = File(context.applicationInfo.dataDir, "shared_prefs").apply { mkdirs() }
        val target = File(prefsDir, PtiloLegacyMigrationProvider.SYNC_PREFS_FILE_NAME)
        if (target.isFile && target.length() > 0L) return false

        val uri = buildUri(PtiloLegacyMigrationProvider.PATH_SYNC_PREFS)
        val pfd = runCatching { context.contentResolver.openFileDescriptor(uri, "r") }.getOrNull() ?: return false
        val tmp = File(prefsDir, "${target.name}.migrating.tmp")
        tmp.delete()
        var copied = 0L
        pfd.use { descriptor ->
            FileInputStream(descriptor.fileDescriptor).use { input ->
                FileOutputStream(tmp).use { output ->
                    copied = input.copyTo(output, bufferSize = 16 * 1024)
                    output.fd.sync()
                }
            }
        }
        if (copied <= 0L) {
            tmp.delete()
            return false
        }
        if (!tmp.renameTo(target)) {
            tmp.copyTo(target, overwrite = true)
            tmp.delete()
        }
        return true
    }

    private fun pullPrivateFilesBundle(context: Context): Int {
        val uri = buildUri(PtiloLegacyMigrationProvider.PATH_FILES_BUNDLE)
        val pfd = runCatching { context.contentResolver.openFileDescriptor(uri, "r") }.getOrNull() ?: return 0
        val baseCanonical = context.filesDir.canonicalPath + File.separator
        var count = 0
        pfd.use { descriptor ->
            ZipInputStream(FileInputStream(descriptor.fileDescriptor)).use { zis ->
                while (true) {
                    val entry = zis.nextEntry ?: break
                    if (entry.isDirectory) continue
                    val outFile = File(context.filesDir, entry.name)
                    if (!outFile.canonicalPath.startsWith(baseCanonical)) continue
                    if (outFile.exists()) continue
                    outFile.parentFile?.mkdirs()
                    FileOutputStream(outFile).use { zis.copyTo(it) }
                    count++
                }
            }
        }
        return count
    }

    private fun isTargetDbEffectivelyEmpty(targetDb: File): Boolean {
        if (!targetDb.isFile || targetDb.length() <= 8_192L) return true
        val ignoredTables = setOf("android_metadata", "room_master_table", "sqlite_sequence", "ptilo_settings")
        return runCatching {
            android.database.sqlite.SQLiteDatabase.openDatabase(
                targetDb.absolutePath,
                null,
                android.database.sqlite.SQLiteDatabase.OPEN_READONLY
            ).use { db ->
                val tables = mutableListOf<String>()
                db.rawQuery("SELECT name FROM sqlite_master WHERE type='table'", null).use { c ->
                    while (c.moveToNext()) {
                        val name = c.getString(0)
                        if (name !in ignoredTables && !name.startsWith("sqlite_")) {
                            tables += name
                        }
                    }
                }
                tables.all { table ->
                    db.rawQuery("SELECT COUNT(*) FROM \"$table\"", null).use { c ->
                        !c.moveToFirst() || c.getLong(0) == 0L
                    }
                }
            }
        }.getOrDefault(false)
    }

    private fun hasSqliteHeader(file: File): Boolean {
        val header = ByteArray(SQLITE_MAGIC.size)
        FileInputStream(file).use { input ->
            if (input.read(header) != SQLITE_MAGIC.size) return false
        }
        return header.contentEquals(SQLITE_MAGIC)
    }

    private fun buildUri(path: String): Uri = Uri.Builder()
        .scheme("content")
        .authority(PtiloLegacyMigrationProvider.AUTHORITY)
        .encodedPath(path)
        .build()
}
