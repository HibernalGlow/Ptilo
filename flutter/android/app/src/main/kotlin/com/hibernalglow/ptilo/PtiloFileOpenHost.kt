package com.hibernalglow.ptilo

import android.app.Activity
import android.content.ActivityNotFoundException
import android.content.Intent
import android.net.Uri
import android.os.Environment
import android.provider.DocumentsContract
import io.flutter.embedding.engine.FlutterEngine
import io.flutter.plugin.common.MethodChannel
import java.io.File

/**
 * `com.hibernalglow.ptilo/file_open` 平台薄壳：仅负责“打开目录”。
 * 打开单个文件由 Dart 侧 open_filex 处理，这里不承载业务逻辑。
 * 回退顺序：DocumentsUI 定位目录 → resource/folder（第三方文件管理器）→ 系统文件管理器根。
 */
class PtiloFileOpenHost(private val activity: Activity) {
    companion object {
        const val CHANNEL = "com.hibernalglow.ptilo/file_open"
        private const val EXTERNAL_AUTHORITY = "com.android.externalstorage.documents"
    }

    fun attachTo(engine: FlutterEngine) {
        MethodChannel(engine.dartExecutor.binaryMessenger, CHANNEL).setMethodCallHandler { call, result ->
            when (call.method) {
                "openDirectory" -> {
                    val path = call.argument<String>("path")?.trim().orEmpty()
                    result.success(path.isNotEmpty() && openDirectory(path))
                }
                else -> result.notImplemented()
            }
        }
    }

    private fun openDirectory(path: String): Boolean {
        val dir = File(path).let { if (it.isFile) it.parentFile ?: it else it }
        documentUriFor(dir)?.let { uri ->
            if (tryStart(Intent(Intent.ACTION_VIEW).setDataAndType(uri, DocumentsContract.Document.MIME_TYPE_DIR))) return true
        }
        if (tryStart(Intent(Intent.ACTION_VIEW).setDataAndType(Uri.fromFile(dir), "resource/folder"))) return true
        val root = DocumentsContract.buildRootUri(EXTERNAL_AUTHORITY, "primary")
        return tryStart(Intent(Intent.ACTION_VIEW).setDataAndType(root, DocumentsContract.Root.MIME_TYPE_ITEM))
    }

    private fun documentUriFor(dir: File): Uri? {
        val base = Environment.getExternalStorageDirectory().absolutePath.trimEnd('/')
        val abs = dir.absolutePath
        if (abs != base && !abs.startsWith("$base/")) return null
        val rel = abs.removePrefix(base).trimStart('/')
        return DocumentsContract.buildDocumentUri(EXTERNAL_AUTHORITY, "primary:$rel")
    }

    private fun tryStart(intent: Intent): Boolean {
        intent.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK)
        return try {
            activity.startActivity(intent)
            true
        } catch (_: ActivityNotFoundException) {
            false
        } catch (_: SecurityException) {
            false
        } catch (_: Exception) {
            false
        }
    }
}
