package org.nsh07.pomodoro.ui

import androidx.compose.runtime.staticCompositionLocalOf
import kotlinx.coroutines.flow.StateFlow

/**
 * Android 与桌面端 Single-Rust 引擎实时调试快照。
 */
data class PtiloRustDebugSnapshot(
    val engineAvailable: Boolean,
    val enginePath: String?,
    val strictRustNoFallback: Boolean,
    val strictOverriddenByEnv: Boolean = false,
    val strictLockedByBuild: Boolean = false,
    val loggingEnabled: Boolean,
    val loggingOverriddenByEnv: Boolean = false,
    val fileLoggingEnabled: Boolean = true,
    val onlyLogIssues: Boolean = false,
    val logParamsEnabled: Boolean = true,
    val maxLogFileSizeMb: Int = 2,
    val logFilePath: String,
    val rustOkCount: Long,
    val rustErrorCount: Long,
    val kotlinFallbackCount: Long,
    val strictBlockedCount: Long,
    val recentLogs: List<String>
)

interface PtiloRustDebugController {
    val snapshot: StateFlow<PtiloRustDebugSnapshot>
    fun setStrictRustNoFallback(enabled: Boolean)
    fun setLoggingEnabled(enabled: Boolean)
    fun setFileLoggingEnabled(enabled: Boolean)
    fun setOnlyLogIssues(enabled: Boolean)
    fun setLogParamsEnabled(enabled: Boolean)
    fun setMaxLogFileSizeMb(sizeMb: Int)
    fun clearLogs()
    fun openLogDirectory()
    fun runSelfPing()
}

val LocalPtiloRustDebugController = staticCompositionLocalOf<PtiloRustDebugController?> { null }
