package com.hibernalglow.ptilo

import android.app.Activity
import android.content.Intent
import android.net.Uri
import android.provider.DocumentsContract
import android.provider.OpenableColumns
import android.util.Log
import io.flutter.embedding.engine.FlutterEngine
import io.flutter.plugin.common.MethodChannel
import java.io.File

/**
 * Rossi `com.zephyr.breeze/file_picker` 通道的 Venire 宿主实现。
 * 与 vendor/rossi 独立版 MainActivity 行为保持一致：旧版检测、备份 zip、外部漫画压缩包/文件夹选择与拷贝。
 * 通道名是 Dart 与原生的内部协议字符串，不能随包名改动。
 */
class RossiFilePickerHost(private val activity: Activity) {
    companion object {
        const val CHANNEL = "com.zephyr.breeze/file_picker"
        const val REQUEST_CODE_PICK_BACKUP_ZIP = 1001
        const val REQUEST_CODE_PICK_COMIC_ARCHIVE = 1002
        const val REQUEST_CODE_PICK_COMIC_DIRECTORY = 1003
        private const val TAG = "FilePicker"
        private const val COPY_BUFFER_SIZE = 256 * 1024
        private const val COPY_PROGRESS_LOG_STEP = 50L * 1024 * 1024
        private val INVALID_FILE_NAME_CHARS = Regex("[\\\\/:*?\"<>|\\u0000-\\u001f]")
    }

    private var pendingFilePickerResult: MethodChannel.Result? = null
    private var pendingFilePickerDestPath: String? = null
    private var pendingComicPickerResult: MethodChannel.Result? = null
    private var pendingComicPickerDestDir: String? = null

    fun attachTo(flutterEngine: FlutterEngine) {
        MethodChannel(flutterEngine.dartExecutor.binaryMessenger, CHANNEL).setMethodCallHandler { call, result ->
            when (call.method) {
                "isLegacyAppInstalled" -> {
                    val installed = try {
                        activity.packageManager.getPackageInfo("com.zephyr.breeze", 0)
                        true
                    } catch (_: android.content.pm.PackageManager.NameNotFoundException) {
                        false
                    }
                    result.success(installed)
                }
                "pickBackupZip" -> {
                    val destPath = call.argument<String>("destPath")
                    if (destPath == null) {
                        result.error("INVALID_ARGS", "destPath is required", null)
                    } else {
                        pendingFilePickerResult = result
                        pendingFilePickerDestPath = destPath
                        openBackupZipPicker()
                    }
                }
                "pickComicArchive" -> {
                    val destDir = call.argument<String>("destDir")
                    if (destDir == null) {
                        result.error("INVALID_ARGS", "destDir is required", null)
                    } else {
                        pendingComicPickerResult = result
                        pendingComicPickerDestDir = destDir
                        openComicArchivePicker()
                    }
                }
                "pickComicDirectory" -> {
                    val destDir = call.argument<String>("destDir")
                    if (destDir == null) {
                        result.error("INVALID_ARGS", "destDir is required", null)
                    } else {
                        pendingComicPickerResult = result
                        pendingComicPickerDestDir = destDir
                        openComicDirectoryPicker()
                    }
                }
                else -> result.notImplemented()
            }
        }
    }

    /** 返回 true 表示该 requestCode 已被本宿主处理。 */
    fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?): Boolean {
        if (requestCode == REQUEST_CODE_PICK_BACKUP_ZIP) {
            Log.i(TAG, "onActivityResult: resultCode=$resultCode, data=$data")
            val result = pendingFilePickerResult
            val destPath = pendingFilePickerDestPath
            pendingFilePickerResult = null
            pendingFilePickerDestPath = null
            val uri = data?.data
            if (resultCode == Activity.RESULT_OK && uri != null && destPath != null) {
                Thread {
                    try {
                        copyUriToFile(uri, File(destPath), ByteArray(COPY_BUFFER_SIZE))
                        Log.i(TAG, "拷贝完成：$destPath")
                        activity.runOnUiThread { result?.success(destPath) }
                    } catch (e: Exception) {
                        Log.e(TAG, "拷贝失败", e)
                        activity.runOnUiThread { result?.error("COPY_ERROR", e.message, e.stackTraceToString()) }
                    }
                }.start()
            } else {
                Log.i(TAG, "用户取消或失败")
                result?.success(null)
            }
            return true
        }
        if (requestCode == REQUEST_CODE_PICK_COMIC_ARCHIVE || requestCode == REQUEST_CODE_PICK_COMIC_DIRECTORY) {
            Log.i(TAG, "onActivityResult comic: requestCode=$requestCode, resultCode=$resultCode")
            val result = pendingComicPickerResult
            val destDir = pendingComicPickerDestDir
            pendingComicPickerResult = null
            pendingComicPickerDestDir = null
            val resultIntent = data
            val uri = resultIntent?.data
            if (resultCode == Activity.RESULT_OK && resultIntent != null && uri != null && destDir != null) {
                val isDirectory = requestCode == REQUEST_CODE_PICK_COMIC_DIRECTORY
                Thread {
                    try {
                        val copied = if (requestCode == REQUEST_CODE_PICK_COMIC_ARCHIVE) {
                            copyComicArchive(uri, destDir)
                        } else {
                            copyComicDirectory(uri, destDir)
                        }
                        val permissionOk = if (isDirectory) persistTreeReadPermission(uri, resultIntent) else null
                        val payload = if (isDirectory) {
                            copied + mapOf("treeUri" to uri.toString(), "permissionOk" to permissionOk)
                        } else {
                            copied
                        }
                        Log.i(TAG, "外部漫画拷贝完成，persistedTreePermission=$permissionOk")
                        activity.runOnUiThread { result?.success(payload) }
                    } catch (e: Exception) {
                        Log.e(TAG, "外部漫画拷贝失败", e)
                        activity.runOnUiThread { result?.error("COPY_ERROR", e.message, e.stackTraceToString()) }
                    }
                }.start()
            } else {
                Log.i(TAG, "用户取消外部漫画选择")
                result?.success(null)
            }
            return true
        }
        return false
    }

    private fun persistTreeReadPermission(treeUri: Uri, data: Intent): Boolean {
        val readFlag = data.flags and Intent.FLAG_GRANT_READ_URI_PERMISSION
        if (readFlag == 0) {
            Log.w(TAG, "SAF tree result did not include a readable URI grant")
            return false
        }
        return try {
            activity.contentResolver.takePersistableUriPermission(treeUri, readFlag)
            activity.contentResolver.persistedUriPermissions.any {
                it.uri == treeUri && it.isReadPermission
            }
        } catch (e: Exception) {
            Log.w(TAG, "Unable to persist SAF tree read permission", e)
            false
        }
    }

    @Suppress("DEPRECATION")
    private fun openBackupZipPicker() {
        val intent = Intent(Intent.ACTION_OPEN_DOCUMENT).apply {
            addCategory(Intent.CATEGORY_OPENABLE)
            type = "application/zip"
        }
        try {
            activity.startActivityForResult(intent, REQUEST_CODE_PICK_BACKUP_ZIP)
        } catch (e: Exception) {
            Log.e(TAG, "打开选择器失败", e)
            pendingFilePickerResult?.error("PICKER_ERROR", e.message, e.stackTraceToString())
            pendingFilePickerResult = null
            pendingFilePickerDestPath = null
        }
    }

    @Suppress("DEPRECATION")
    private fun openComicArchivePicker() {
        val intent = Intent(Intent.ACTION_OPEN_DOCUMENT).apply {
            addCategory(Intent.CATEGORY_OPENABLE)
            type = "*/*"
            putExtra(
                Intent.EXTRA_MIME_TYPES,
                arrayOf(
                    "application/zip",
                    "application/x-zip-compressed",
                    "application/x-rar-compressed",
                    "application/vnd.rar",
                    "application/x-7z-compressed",
                    "application/x-tar",
                    "application/octet-stream",
                ),
            )
        }
        try {
            activity.startActivityForResult(intent, REQUEST_CODE_PICK_COMIC_ARCHIVE)
        } catch (e: Exception) {
            Log.e(TAG, "打开压缩包选择器失败", e)
            pendingComicPickerResult?.error("PICKER_ERROR", e.message, e.stackTraceToString())
            pendingComicPickerResult = null
            pendingComicPickerDestDir = null
        }
    }

    @Suppress("DEPRECATION")
    private fun openComicDirectoryPicker() {
        val intent = Intent(Intent.ACTION_OPEN_DOCUMENT_TREE).apply {
            addFlags(
                Intent.FLAG_GRANT_READ_URI_PERMISSION or
                    Intent.FLAG_GRANT_PERSISTABLE_URI_PERMISSION or
                    Intent.FLAG_GRANT_PREFIX_URI_PERMISSION,
            )
        }
        try {
            activity.startActivityForResult(intent, REQUEST_CODE_PICK_COMIC_DIRECTORY)
        } catch (e: Exception) {
            Log.e(TAG, "打开文件夹选择器失败", e)
            pendingComicPickerResult?.error("PICKER_ERROR", e.message, e.stackTraceToString())
            pendingComicPickerResult = null
            pendingComicPickerDestDir = null
        }
    }

    private fun copyComicArchive(uri: Uri, destDir: String): Map<String, String> {
        val targetDir = File(destDir)
        targetDir.mkdirs()
        val target = File(targetDir, sanitizeFileName(queryDisplayName(uri) ?: "comic.cbz"))
        copyUriToFile(uri, target, ByteArray(COPY_BUFFER_SIZE))
        return mapOf("path" to target.absolutePath, "cleanupRoot" to targetDir.absolutePath)
    }

    private fun copyComicDirectory(treeUri: Uri, destDir: String): Map<String, String> {
        val targetDir = File(destDir)
        targetDir.mkdirs()
        val rootDocumentId = DocumentsContract.getTreeDocumentId(treeUri)
        val fallbackName = rootDocumentId.substringAfterLast(':').substringAfterLast('/').ifBlank { "comic" }
        val rootName = sanitizeFileName(
            queryDisplayName(DocumentsContract.buildDocumentUriUsingTree(treeUri, rootDocumentId)) ?: fallbackName,
        )
        val target = File(targetDir, rootName)
        target.mkdirs()
        copyDocumentChildren(treeUri, rootDocumentId, target, ByteArray(COPY_BUFFER_SIZE))
        return mapOf("path" to target.absolutePath, "cleanupRoot" to targetDir.absolutePath)
    }

    private fun copyDocumentChildren(treeUri: Uri, parentDocumentId: String, targetDir: File, buffer: ByteArray) {
        val childrenUri = DocumentsContract.buildChildDocumentsUriUsingTree(treeUri, parentDocumentId)
        val projection = arrayOf(
            DocumentsContract.Document.COLUMN_DOCUMENT_ID,
            DocumentsContract.Document.COLUMN_DISPLAY_NAME,
            DocumentsContract.Document.COLUMN_MIME_TYPE,
        )
        activity.contentResolver.query(childrenUri, projection, null, null, null)?.use { cursor ->
            while (cursor.moveToNext()) {
                val documentId = cursor.getString(0)
                val name = sanitizeFileName(cursor.getString(1) ?: "unnamed")
                val mimeType = cursor.getString(2)
                val childUri = DocumentsContract.buildDocumentUriUsingTree(treeUri, documentId)
                if (mimeType == DocumentsContract.Document.MIME_TYPE_DIR) {
                    val childDir = File(targetDir, name)
                    childDir.mkdirs()
                    copyDocumentChildren(treeUri, documentId, childDir, buffer)
                } else {
                    copyUriToFile(childUri, File(targetDir, name), buffer)
                }
            }
        } ?: throw IllegalStateException("Cannot list document children for $childrenUri")
    }

    private fun queryDisplayName(uri: Uri): String? {
        activity.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { cursor ->
            if (cursor.moveToFirst()) return cursor.getString(0)
        }
        return uri.lastPathSegment
    }

    private fun sanitizeFileName(raw: String): String {
        val cleaned = raw.replace(INVALID_FILE_NAME_CHARS, "_").trim().trimEnd('.')
        return if (cleaned.isEmpty() || cleaned == "." || cleaned == "..") "unnamed" else cleaned
    }

    private fun copyUriToFile(uri: Uri, destFile: File, buffer: ByteArray) {
        destFile.parentFile?.mkdirs()
        activity.contentResolver.openInputStream(uri)?.use { input ->
            destFile.outputStream().use { output ->
                var bytesRead: Int
                var totalCopied = 0L
                var nextProgressLog = COPY_PROGRESS_LOG_STEP
                while (input.read(buffer).also { bytesRead = it } > 0) {
                    output.write(buffer, 0, bytesRead)
                    totalCopied += bytesRead
                    if (totalCopied >= nextProgressLog) {
                        Log.i(TAG, "已拷贝 ${totalCopied / 1024 / 1024} MB")
                        nextProgressLog += COPY_PROGRESS_LOG_STEP
                    }
                }
            }
        } ?: throw IllegalStateException("Cannot open input stream for $uri")
    }
}
