package com.hibernalglow.ptilo

import android.Manifest
import android.app.NotificationManager
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.Environment
import android.os.Handler
import android.os.Looper
import android.os.PowerManager
import android.provider.Settings
import android.util.Log
import io.flutter.embedding.engine.FlutterEngine
import io.flutter.plugin.common.MethodChannel
import java.io.File
import java.util.concurrent.Callable
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit
import java.util.concurrent.TimeoutException

/**
 * `com.hibernalglow.freya/store` 通道：把 Dart 调用转成对 Rossi FreyaStoreProvider 的 ContentResolver.call。
 * 未安装 Rossi、权限未授予或跨进程调用超时/异常时均快速降级，不阻塞宿主启动。
 */
class FreyaStoreHost(private val appContext: Context) {
    companion object {
        const val CHANNEL = "com.hibernalglow.freya/store"
        private const val TAG = "FreyaStore"
        private const val PROVIDER_PKG = "com.hibernalglow.rossi"
        private const val PERMISSION = "com.hibernalglow.freya.permission.SHARED_STORE"
        private const val PROBE_TIMEOUT_MS = 1500L
        private const val CALL_TIMEOUT_MS = 3000L
        private val URI: Uri = Uri.parse("content://com.hibernalglow.rossi.freya_store")
        // 有界后台池：跨进程 Binder 超时或卡死时只取消当前任务，不拖死后续调用。
        private val workerExecutor = Executors.newCachedThreadPool { r ->
            Thread(r, "freya-store-io").apply { isDaemon = true }
        }
        private val waitExecutor = Executors.newCachedThreadPool { r ->
            Thread(r, "freya-store-wait").apply { isDaemon = true }
        }

        fun hasAllFilesAccess(context: Context): Boolean {
            return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                Environment.isExternalStorageManager()
            } else {
                context.checkSelfPermission(Manifest.permission.WRITE_EXTERNAL_STORAGE) ==
                    PackageManager.PERMISSION_GRANTED
            }
        }

        fun hasNotificationPermission(context: Context): Boolean {
            val nm = context.getSystemService(NotificationManager::class.java)
            val enabled = nm?.areNotificationsEnabled() ?: true
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                val granted = context.checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) ==
                    PackageManager.PERMISSION_GRANTED
                return enabled && granted
            }
            return enabled
        }

        fun hasMediaStoragePermission(context: Context): Boolean {
            if (hasAllFilesAccess(context)) return true
            return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                context.checkSelfPermission(Manifest.permission.READ_MEDIA_IMAGES) ==
                    PackageManager.PERMISSION_GRANTED
            } else {
                context.checkSelfPermission(Manifest.permission.READ_EXTERNAL_STORAGE) ==
                    PackageManager.PERMISSION_GRANTED
            }
        }

        fun hasInstallPackagesPermission(context: Context): Boolean {
            return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                context.packageManager.canRequestPackageInstalls()
            } else {
                true
            }
        }

        fun isIgnoringBatteryOptimizations(context: Context): Boolean {
            val pm = context.getSystemService(PowerManager::class.java)
            return pm?.isIgnoringBatteryOptimizations(context.packageName) ?: true
        }

        fun resolveFreyaRoot(): File {
            val extRoot = runCatching { Environment.getExternalStorageDirectory() }
                .getOrNull()
                ?: File("/storage/emulated/0")
            return File(extRoot, ".freya")
        }

        private fun platformContextMap(context: Context): Map<String, Any?> {
            val extRoot = runCatching { Environment.getExternalStorageDirectory().absolutePath }
                .getOrDefault("/storage/emulated/0")
            val freyaRoot = resolveFreyaRoot().absolutePath
            val appPrivateRoot = context.filesDir.parentFile?.absolutePath ?: context.filesDir.absolutePath
            return mapOf(
                "externalStorageRoot" to extRoot,
                "freyaRoot" to freyaRoot,
                "appPrivateRoot" to appPrivateRoot,
                "hasStoragePermission" to hasAllFilesAccess(context),
                "sdkInt" to Build.VERSION.SDK_INT,
            )
        }

        private fun permissionStatusMap(context: Context): Map<String, Any?> {
            return mapOf(
                "platform" to "android",
                "sdkInt" to Build.VERSION.SDK_INT,
                "packageName" to context.packageName,
                "freyaRoot" to resolveFreyaRoot().absolutePath,
                "allFilesAccess" to hasAllFilesAccess(context),
                "notifications" to hasNotificationPermission(context),
                "storage" to hasMediaStoragePermission(context),
                "installPackages" to hasInstallPackagesPermission(context),
                "batteryOptimization" to isIgnoringBatteryOptimizations(context),
            )
        }

        private fun openAppDetailsSettings(context: Context): Boolean {
            val detailsIntent = Intent(
                Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                Uri.parse("package:${context.packageName}"),
            ).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            return runCatching { context.startActivity(detailsIntent) }.isSuccess
        }

        private fun openManageStorageSettings(context: Context): Boolean {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                val appIntent = Intent(
                    Settings.ACTION_MANAGE_APP_ALL_FILES_ACCESS_PERMISSION,
                    Uri.parse("package:${context.packageName}"),
                ).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                if (runCatching { context.startActivity(appIntent) }.isSuccess) return true
                val globalIntent = Intent(Settings.ACTION_MANAGE_ALL_FILES_ACCESS_PERMISSION)
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                if (runCatching { context.startActivity(globalIntent) }.isSuccess) return true
            }
            return openAppDetailsSettings(context)
        }

        private fun openNotificationSettings(context: Context): Boolean {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                val intent = Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS)
                    .putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName)
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                if (runCatching { context.startActivity(intent) }.isSuccess) return true
            }
            return openAppDetailsSettings(context)
        }

        private fun openInstallPackagesSettings(context: Context): Boolean {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                val intent = Intent(
                    Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES,
                    Uri.parse("package:${context.packageName}"),
                ).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                if (runCatching { context.startActivity(intent) }.isSuccess) return true
            }
            return openAppDetailsSettings(context)
        }

        private fun openBatteryOptimizationSettings(context: Context): Boolean {
            val directIntent = Intent(
                Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS,
                Uri.parse("package:${context.packageName}"),
            ).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            if (runCatching { context.startActivity(directIntent) }.isSuccess) return true
            val listIntent = Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            if (runCatching { context.startActivity(listIntent) }.isSuccess) return true
            return openAppDetailsSettings(context)
        }

        private fun handleRequestPermission(context: Context, permission: String?): Boolean {
            return when (permission) {
                "allFilesAccess" -> openManageStorageSettings(context)
                "notifications" -> openNotificationSettings(context)
                "storage" -> openAppDetailsSettings(context)
                "installPackages" -> openInstallPackagesSettings(context)
                "batteryOptimization" -> openBatteryOptimizationSettings(context)
                "appSettings" -> openAppDetailsSettings(context)
                else -> openAppDetailsSettings(context)
            }
        }
    }

    private val main = Handler(Looper.getMainLooper())

    fun attachTo(flutterEngine: FlutterEngine) {
        MethodChannel(flutterEngine.dartExecutor.binaryMessenger, CHANNEL).setMethodCallHandler { call, result ->
            val method = call.method
            if (method == "getPlatformFreyaContext") {
                result.success(platformContextMap(appContext))
                return@setMethodCallHandler
            }
            if (method == "requestManageExternalStorage") {
                result.success(openManageStorageSettings(appContext))
                return@setMethodCallHandler
            }
            if (method == "getPermissionStatus") {
                result.success(permissionStatusMap(appContext))
                return@setMethodCallHandler
            }
            if (method == "requestPermission") {
                val permission = call.argument<String>("permission")
                result.success(handleRequestPermission(appContext, permission))
                return@setMethodCallHandler
            }
            val key = call.argument<String>("key")
            val jsonArg = call.argument<String>("json")
            val valueArg = call.argument<String>("value")
            val keysArg = call.argument<List<String>>("keys")?.let(::ArrayList)
            val timeoutMs = if (method == "probe") PROBE_TIMEOUT_MS else CALL_TIMEOUT_MS

            waitExecutor.execute {
                val future = workerExecutor.submit(Callable<Any?> {
                    when (method) {
                        "probe" -> probe()
                        else -> {
                            val extras = Bundle()
                            jsonArg?.let { extras.putString("json", it) }
                            valueArg?.let { extras.putString("value", it) }
                            keysArg?.let { extras.putStringArrayList("keys", it) }
                            val out = appContext.contentResolver.call(URI, method, key, extras)
                            out?.let { b -> b.keySet().associateWith { b.get(it) } }
                        }
                    }
                })
                try {
                    val payload = future.get(timeoutMs, TimeUnit.MILLISECONDS)
                    main.post { result.success(payload) }
                } catch (_: TimeoutException) {
                    future.cancel(true)
                    Log.w(TAG, "$method timed out after ${timeoutMs}ms")
                    if (method == "probe") {
                        main.post { result.success(mapOf("available" to false, "reason" to "probe-timeout")) }
                    } else {
                        main.post { result.error("FREYA_STORE_TIMEOUT", "$method timed out", null) }
                    }
                } catch (t: Throwable) {
                    val cause = (t as? java.util.concurrent.ExecutionException)?.cause ?: t
                    Log.w(TAG, "$method failed", cause)
                    if (method == "probe") {
                        main.post {
                            result.success(
                                mapOf("available" to false, "reason" to (cause.message ?: "probe-failed")),
                            )
                        }
                    } else {
                        main.post { result.error("FREYA_STORE", cause.message ?: cause::class.simpleName, null) }
                    }
                }
            }
        }
    }

    private fun probe(): Map<String, Any?> {
        val pm = appContext.packageManager
        val installed = try { pm.getPackageInfo(PROVIDER_PKG, 0); true } catch (_: PackageManager.NameNotFoundException) { false }
        if (!installed) return mapOf("available" to false, "reason" to "rossi-not-installed")
        if (appContext.checkSelfPermission(PERMISSION) != PackageManager.PERMISSION_GRANTED) {
            val sameSig = pm.checkSignatures(appContext.packageName, PROVIDER_PKG) == PackageManager.SIGNATURE_MATCH
            val reason = if (sameSig) "permission-not-granted-reinstall-venire" else "signature-mismatch"
            Log.w(TAG, "probe: $reason")
            return mapOf("available" to false, "reason" to reason)
        }
        return try {
            appContext.contentResolver.call(URI, "ping", null, null)
            mapOf("available" to true)
        } catch (t: Throwable) {
            Log.w(TAG, "probe ping failed", t)
            mapOf("available" to false, "reason" to (t.message ?: t::class.simpleName ?: "ping-failed"))
        }
    }
}
