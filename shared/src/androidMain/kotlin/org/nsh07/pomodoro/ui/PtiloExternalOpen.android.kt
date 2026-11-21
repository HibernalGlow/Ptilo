package org.nsh07.pomodoro.ui

import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalContext
import androidx.core.content.FileProvider
import java.io.File
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

@Composable
internal actual fun rememberPtiloExternalOpener(): PtiloExternalOpener {
    val context = LocalContext.current.applicationContext
    return remember(context) { AndroidPtiloExternalOpener(context) }
}

private class AndroidPtiloExternalOpener(
    private val context: Context
) : PtiloExternalOpener {
    override val supportsCustomProgramPath: Boolean = false

    override suspend fun pickProgram(title: String): String? = null

    override suspend fun openFile(
        fileName: String,
        bytes: ByteArray,
        mimeType: String,
        programPath: String?
    ): Result<Unit> = runCatching {
        val targetFile = withContext(Dispatchers.IO) {
            val dir = File(context.cacheDir, "ptilo_external_open").apply { mkdirs() }
            File(dir, fileName).apply { writeBytes(bytes) }
        }
        val uri = FileProvider.getUriForFile(
            context,
            "${context.packageName}.fileprovider",
            targetFile
        )
        val baseIntent = Intent(Intent.ACTION_VIEW).apply {
            setDataAndType(uri, mimeType)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        val launchIntent = if (programPath == ANDROID_CHOOSER_PROGRAM_MARKER) {
            Intent.createChooser(baseIntent, "选择打开程序").apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
        } else {
            baseIntent
        }
        context.startActivity(launchIntent)
    }

    override suspend fun openUrl(
        url: String,
        programPath: String?
    ): Result<Unit> = runCatching {
        val baseIntent = Intent(Intent.ACTION_VIEW, Uri.parse(url)).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        val launchIntent = if (programPath == ANDROID_CHOOSER_PROGRAM_MARKER) {
            Intent.createChooser(baseIntent, "选择打开浏览器").apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
        } else {
            baseIntent
        }
        context.startActivity(launchIntent)
    }
}
