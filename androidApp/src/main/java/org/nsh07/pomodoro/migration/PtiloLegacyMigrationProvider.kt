package org.nsh07.pomodoro.migration

import android.content.ContentProvider
import android.content.ContentValues
import android.content.Context
import android.content.pm.PackageManager
import android.database.Cursor
import android.database.sqlite.SQLiteDatabase
import android.net.Uri
import android.os.Binder
import android.os.Build
import android.os.ParcelFileDescriptor
import android.util.Log
import java.io.File
import java.io.FileOutputStream
import java.security.MessageDigest
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

/**
 * 只读跨包数据迁移 Provider：
 * - 仅在旧 debug 包 (`org.nsh07.pomodoro.debug`) 中响应，不修改原库、不破坏旧版数据；
 * - 严格校验调用方包名 (`com.hibernalglow.ptilo`) 与签名证书 SHA-256 (`breeze-release`)；
 * - 导出 `ptilo_room.db` 时先复制主库与 WAL/SHM 到临时副本并在副本上 checkpoint，确保读到最新完整数据且零写入原库。
 */
class PtiloLegacyMigrationProvider : ContentProvider() {

    override fun onCreate(): Boolean = true

    override fun openFile(uri: Uri, mode: String): ParcelFileDescriptor? {
        val ctx = context ?: return null
        if (ctx.packageName != LEGACY_DEBUG_PACKAGE) {
            throw SecurityException("Legacy migration provider is inactive for ${ctx.packageName}")
        }
        if (mode != "r") {
            throw SecurityException("Legacy migration provider is read-only")
        }
        verifyAuthorizedCaller(ctx)

        val targetFile = when (uri.path) {
            PATH_PTILO_DB -> prepareCheckpointedDbCopy(ctx)
            PATH_SYNC_PREFS -> resolveSyncPrefsFile(ctx)
            PATH_FILES_BUNDLE -> preparePrivateFilesZip(ctx)
            else -> throw IllegalArgumentException("Unsupported migration path: ${uri.path}")
        } ?: return null

        if (!targetFile.isFile || targetFile.length() == 0L) return null
        return ParcelFileDescriptor.open(targetFile, ParcelFileDescriptor.MODE_READ_ONLY)
    }

    private fun verifyAuthorizedCaller(context: Context) {
        val callingUid = Binder.getCallingUid()
        val pm = context.packageManager
        val packages = pm.getPackagesForUid(callingUid).orEmpty()
        if (TARGET_PACKAGE !in packages) {
            throw SecurityException("Unauthorized caller package for uid=$callingUid")
        }
        val digests = signingSha256HexList(pm, TARGET_PACKAGE)
        if (ALLOWED_SIGNER_SHA256 !in digests) {
            throw SecurityException("Unauthorized caller signature for $TARGET_PACKAGE")
        }
    }

    private fun signingSha256HexList(pm: PackageManager, packageName: String): Set<String> {
        val signatures = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            val info = pm.getPackageInfo(packageName, PackageManager.GET_SIGNING_CERTIFICATES)
            val signingInfo = info.signingInfo ?: return emptySet()
            if (signingInfo.hasMultipleSigners()) {
                signingInfo.apkContentsSigners
            } else {
                signingInfo.signingCertificateHistory
            }
        } else {
            @Suppress("DEPRECATION")
            pm.getPackageInfo(packageName, PackageManager.GET_SIGNATURES).signatures
        } ?: return emptySet()

        val md = MessageDigest.getInstance("SHA-256")
        return signatures.map { sig ->
            md.digest(sig.toByteArray()).joinToString("") { "%02x".format(it) }
        }.toSet()
    }

    private fun prepareCheckpointedDbCopy(context: Context): File? {
        val sourceDb = context.getDatabasePath(PTILO_DB_NAME)
        if (!sourceDb.isFile || sourceDb.length() == 0L) return null

        val exportDir = File(context.cacheDir, "legacy-migration-export").apply { mkdirs() }
        val copyDb = File(exportDir, PTILO_DB_NAME)
        val copyWal = File(exportDir, "$PTILO_DB_NAME-wal")
        val copyShm = File(exportDir, "$PTILO_DB_NAME-shm")
        copyDb.delete()
        copyWal.delete()
        copyShm.delete()

        sourceDb.copyTo(copyDb, overwrite = true)
        File("${sourceDb.path}-wal").takeIf { it.isFile }?.copyTo(copyWal, overwrite = true)
        File("${sourceDb.path}-shm").takeIf { it.isFile }?.copyTo(copyShm, overwrite = true)

        runCatching {
            SQLiteDatabase.openDatabase(copyDb.absolutePath, null, SQLiteDatabase.OPEN_READWRITE).use { db ->
                db.rawQuery("PRAGMA wal_checkpoint(TRUNCATE)", null).use { cursor ->
                    cursor.moveToFirst()
                }
            }
        }.onFailure { err ->
            Log.w(TAG, "WAL checkpoint on temp copy failed, serving copied db anyway: ${err.message}")
        }
        copyWal.delete()
        copyShm.delete()
        return copyDb
    }

    private fun resolveSyncPrefsFile(context: Context): File? {
        val prefsDir = File(context.applicationInfo.dataDir, "shared_prefs")
        val file = File(prefsDir, SYNC_PREFS_FILE_NAME)
        return file.takeIf { it.isFile && it.length() > 0L }
    }

    private fun preparePrivateFilesZip(context: Context): File? {
        val candidates = listOf("community", "snapshots")
            .map { File(context.filesDir, it) }
            .filter { it.exists() }
        if (candidates.isEmpty()) return null

        val exportDir = File(context.cacheDir, "legacy-migration-export").apply { mkdirs() }
        val zipFile = File(exportDir, "private_files.zip")
        zipFile.delete()
        var entryCount = 0
        ZipOutputStream(FileOutputStream(zipFile)).use { zos ->
            val rootPath = context.filesDir.canonicalPath
            candidates.forEach { dir ->
                dir.walkTopDown().filter { it.isFile }.forEach { file ->
                    val rel = file.canonicalPath.removePrefix(rootPath).trimStart(File.separatorChar)
                    if (rel.isNotBlank() && !rel.contains("..")) {
                        zos.putNextEntry(ZipEntry(rel.replace(File.separatorChar, '/')))
                        file.inputStream().use { it.copyTo(zos) }
                        zos.closeEntry()
                        entryCount++
                    }
                }
            }
        }
        return if (entryCount > 0) zipFile else {
            zipFile.delete()
            null
        }
    }

    override fun query(
        uri: Uri,
        projection: Array<out String>?,
        selection: String?,
        selectionArgs: Array<out String>?,
        sortOrder: String?
    ): Cursor? = null

    override fun getType(uri: Uri): String = "application/octet-stream"
    override fun insert(uri: Uri, values: ContentValues?): Uri? = null
    override fun delete(uri: Uri, selection: String?, selectionArgs: Array<out String>?): Int = 0
    override fun update(uri: Uri, values: ContentValues?, selection: String?, selectionArgs: Array<out String>?): Int = 0

    companion object {
        private const val TAG = "PtiloLegacyMigration"
        const val LEGACY_DEBUG_PACKAGE = "org.nsh07.pomodoro.debug"
        const val TARGET_PACKAGE = "com.hibernalglow.ptilo"
        const val AUTHORITY = "$LEGACY_DEBUG_PACKAGE.ptilo_migration"
        const val PTILO_DB_NAME = "ptilo_room.db"
        const val SYNC_PREFS_FILE_NAME = "ptilo_sync_credentials_private.xml"
        const val PATH_PTILO_DB = "/db/$PTILO_DB_NAME"
        const val PATH_SYNC_PREFS = "/prefs/$SYNC_PREFS_FILE_NAME"
        const val PATH_FILES_BUNDLE = "/files/bundle.zip"
        private const val ALLOWED_SIGNER_SHA256 =
            "d0e198f57caa454a7e9424cc7595bfb434513f96c93a035c7b5f6d21e47e6ba1"
    }
}
