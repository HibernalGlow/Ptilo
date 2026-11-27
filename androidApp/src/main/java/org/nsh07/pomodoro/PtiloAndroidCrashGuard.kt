package org.nsh07.pomodoro

import android.content.Context
import org.ptilo.core.domain.PtiloFaultRegistry
import org.ptilo.core.domain.PtiloFeatureFault
import java.io.File

/**
 * Android 端全局崩溃哨兵与防闪退循环恢复：
 * - 持久化任意功能故障到应用私有目录 `filesDir/crash-reports/`；
 * - 若进程发生致命闪退，记录当时活跃的功能模块 ID 与时间戳；
 * - 60 秒内重启应用时自动将刚崩溃的功能模块标记为安全隔离态，用户可正常使用其他功能或点击「重试恢复」。
 */
object PtiloAndroidCrashGuard {
    private const val RECENT_CRASH_WINDOW_MS = 60_000L
    private const val SENTINEL_FILE = "last_fatal_feature.txt"

    @Volatile
    private var installed = false

    fun install(context: Context) {
        if (installed) return
        installed = true
        val crashDir = File(context.filesDir, "crash-reports").apply { mkdirs() }

        restoreRecentFatalQuarantine(crashDir)

        PtiloFaultRegistry.onPersistFault = { fault ->
            persistFault(crashDir, fault)
        }

        val previous = Thread.getDefaultUncaughtExceptionHandler()
        Thread.setDefaultUncaughtExceptionHandler { thread, throwable ->
            runCatching {
                val fault = PtiloFaultRegistry.recordActiveFeatureFault(throwable, quarantine = true)
                writeSentinel(crashDir, fault)
            }
            previous?.uncaughtException(thread, throwable)
        }
    }

    private fun restoreRecentFatalQuarantine(crashDir: File) {
        runCatching {
            val sentinel = File(crashDir, SENTINEL_FILE)
            if (!sentinel.isFile) return
            val lines = sentinel.readLines()
            sentinel.delete()
            val ts = lines.getOrNull(0)?.toLongOrNull() ?: return
            val featureId = lines.getOrNull(1)?.takeIf { it.isNotBlank() } ?: return
            val featureTitle = lines.getOrNull(2)?.takeIf { it.isNotBlank() } ?: "上次异常模块"
            val message = lines.getOrNull(3)?.takeIf { it.isNotBlank() } ?: "上次运行中发生异常，已自动隔离"
            val now = System.currentTimeMillis()
            if (now - ts in 0..RECENT_CRASH_WINDOW_MS) {
                val restored = restorePersistedLogDetails(crashDir, ts)
                if (restored != null) {
                    PtiloFaultRegistry.restoreFault(
                        PtiloFeatureFault(
                            featureId = featureId,
                            featureTitle = featureTitle,
                            message = restored.first.ifBlank { message },
                            causeClass = restored.second.ifBlank { "FatalException" },
                            stackTrace = restored.third.ifBlank { message },
                            timestampMs = ts,
                            quarantined = true,
                            hitCount = 1
                        )
                    )
                } else {
                    PtiloFaultRegistry.recordFault(
                        featureId = featureId,
                        featureTitle = featureTitle,
                        throwable = IllegalStateException(message),
                        quarantine = true
                    )
                }
            }
        }
    }

    private fun restorePersistedLogDetails(crashDir: File, expectedTs: Long): Triple<String, String, String>? {
        val logFile = File(crashDir, "latest-crash.log")
        if (!logFile.isFile) return null
        val text = logFile.readText()
        val lines = text.lines()
        val logTs = lines.firstOrNull { it.startsWith("timestamp=") }
            ?.removePrefix("timestamp=")?.toLongOrNull() ?: return null
        if (logTs != expectedTs) return null
        val causeClass = lines.firstOrNull { it.startsWith("causeClass=") }
            ?.removePrefix("causeClass=").orEmpty()
        val msgIdx = lines.indexOfFirst { it.startsWith("message=") }
        val message = if (msgIdx >= 0) lines[msgIdx].removePrefix("message=") else ""
        val traceMarkerIdx = lines.indexOf("--- stacktrace ---")
        val traceStart = when {
            traceMarkerIdx >= 0 -> traceMarkerIdx + 1
            msgIdx >= 0 -> msgIdx + 1
            else -> lines.indexOfFirst { it.startsWith("causeClass=") } + 1
        }
        val stackTrace = if (traceStart in 1..lines.lastIndex) {
            lines.drop(traceStart).joinToString("\n").trim()
        } else ""
        return Triple(message, causeClass, stackTrace)
    }

    private fun writeSentinel(crashDir: File, fault: PtiloFeatureFault) {
        val sentinel = File(crashDir, SENTINEL_FILE)
        sentinel.writeText(
            listOf(
                fault.timestampMs.toString(),
                fault.featureId,
                fault.featureTitle,
                fault.message.replace("\n", " ")
            ).joinToString("\n")
        )
    }

    private fun persistFault(crashDir: File, fault: PtiloFeatureFault) {
        runCatching {
            val report = buildString {
                appendLine("timestamp=${fault.timestampMs}")
                appendLine("featureId=${fault.featureId}")
                appendLine("featureTitle=${fault.featureTitle}")
                appendLine("causeClass=${fault.causeClass}")
                appendLine("message=${fault.message.replace("\n", " ")}")
                appendLine("--- stacktrace ---")
                appendLine(fault.stackTrace)
            }
            File(crashDir, "latest-crash.log").writeText(report)
        }
    }
}
