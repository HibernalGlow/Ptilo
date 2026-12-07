package org.nsh07.pomodoro.di

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import android.os.Environment
import org.json.JSONArray
import org.json.JSONObject
import java.io.File

object AndroidPtiloRustRuntime {
    internal var directory: File? = null
        private set

    private fun hasAllFilesAccess(context: Context): Boolean {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            Environment.isExternalStorageManager()
        } else {
            context.checkSelfPermission(Manifest.permission.WRITE_EXTERNAL_STORAGE) ==
                PackageManager.PERMISSION_GRANTED
        }
    }

    fun initialize(context: Context) {
        check(directory == null) { "Ptilo Rust is already initialized" }
        val appContext = context.applicationContext
        PtiloAndroidTls.initialize(appContext)
        val rustDir = File(appContext.noBackupFilesDir, "ptilo-rust").apply { mkdirs() }
        val fallbackDb = File(rustDir, "ptilo_rust.db")
        val legacyRoomDb = appContext.getDatabasePath("ptilo_room.db")
        val hasPerm = hasAllFilesAccess(appContext)
        val extRoot = runCatching { Environment.getExternalStorageDirectory() }.getOrNull()
            ?: File("/storage/emulated/0")
        val freyaRoot = File(extRoot, ".freya")
        val spec = JSONObject().apply {
            put("platformOverrideRoot", freyaRoot.absolutePath)
            put("appPrivateRoot", rustDir.absolutePath)
            put("fallbackDbPath", fallbackDb.absolutePath)
            put("legacyDbPaths", JSONArray().apply {
                put(fallbackDb.absolutePath)
                put(legacyRoomDb.absolutePath)
            })
            put("hasStoragePermission", hasPerm)
            put("registerVenire", false)
        }
        PtiloAndroidTls.initializeStorageSpec("freya-init:$spec")
        val sharedConfigDir = File(freyaRoot, "projects/ptilo/config")
        directory = if (hasPerm && (sharedConfigDir.isDirectory || sharedConfigDir.mkdirs())) {
            sharedConfigDir
        } else {
            rustDir
        }
        check(PtiloRustEngineBridge.isAvailable) { PtiloRustEngineBridge.lastError ?: "Rust engine unavailable" }
    }
}

internal actual val ptiloAndroidRustDirectory: File?
    get() = AndroidPtiloRustRuntime.directory

internal actual fun resolvePtiloBridgeConfigDir(androidDir: File?): File =
    requireNotNull(androidDir) { "Android Ptilo Rust directory is uninitialized" }

internal actual fun resolvePtiloBridgeLogsDir(androidDir: File?): File {
    val dir = requireNotNull(androidDir) { "Android Ptilo Rust directory is uninitialized" }
    val parent = dir.parentFile
    return if (dir.name == "config" && parent != null) {
        File(parent, "logs").apply { mkdirs() }
    } else {
        dir
    }
}
