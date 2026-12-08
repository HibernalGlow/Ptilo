package com.hibernalglow.ptilo

import android.content.Context
import io.flutter.embedding.engine.FlutterEngine
import io.flutter.plugin.common.MethodChannel
import org.json.JSONArray
import org.json.JSONObject
import org.nsh07.pomodoro.di.PtiloAndroidTls
import java.io.File

/**
 * 独立版 Ptilo Android 纯 Rust FRB 宿主（已彻底移除 Kotlin 业务后端、Room3 与 OkHttp）：
 * 仅负责初始化 Android 系统 TLS 证书校验器，并将可写存储规范与图片缓存目录交给 Dart FRB。
 */
class PtiloAndroidBridgeHost(private val appContext: Context) {
    private val frbInitLock = Any()

    @Volatile
    private var frbTlsInitialized = false

    @Volatile
    private var preparedHostConfig: Map<String, String>? = null

    private fun ensureFrbHostPrepared(): Map<String, String> {
        preparedHostConfig?.let { return it }
        synchronized(frbInitLock) {
            preparedHostConfig?.let { return it }
            if (!frbTlsInitialized) {
                PtiloAndroidTls.initialize(appContext)
                frbTlsInitialized = true
            }
            val database = appContext.getDatabasePath("ptilo_rust.db")
            database.parentFile?.mkdirs()
            val legacyRoom = appContext.getDatabasePath("ptilo_room.db")
            val freyaRoot = FreyaStoreHost.resolveFreyaRoot()
            val hasPerm = FreyaStoreHost.hasAllFilesAccess(appContext)
            val appPrivate = appContext.filesDir.parentFile?.absolutePath
                ?: appContext.filesDir.absolutePath
            val spec = JSONObject().apply {
                put("platformOverrideRoot", freyaRoot.absolutePath)
                put("appPrivateRoot", appPrivate)
                put("fallbackDbPath", database.absolutePath)
                put("legacyDbPaths", JSONArray().apply {
                    put(database.absolutePath)
                    put(legacyRoom.absolutePath)
                })
                put("hasStoragePermission", hasPerm)
                put("registerVenire", true)
            }
            val cacheDir = File(appContext.cacheDir, "ptilo-frb-images").apply { mkdirs() }
            return mapOf(
                "cacheDir" to cacheDir.absolutePath,
                "storageSpec" to "freya-init:$spec",
            ).also { preparedHostConfig = it }
        }
    }

    fun attachTo(flutterEngine: FlutterEngine) {
        val channel = MethodChannel(
            flutterEngine.dartExecutor.binaryMessenger,
            CHANNEL_NAME,
        )
        channel.setMethodCallHandler { call, result ->
            when (call.method) {
                "ping" -> result.success(true)
                "prepareFrbHost" -> {
                    runCatching { ensureFrbHostPrepared() }.fold(
                        onSuccess = { result.success(it) },
                        onFailure = {
                            result.error(
                                "FRB_HOST_INIT",
                                it.message ?: it::class.simpleName,
                                null,
                            )
                        },
                    )
                }
                else -> result.notImplemented()
            }
        }
    }

    companion object {
        const val CHANNEL_NAME = "org.venire.ptilo/bridge"
    }
}
