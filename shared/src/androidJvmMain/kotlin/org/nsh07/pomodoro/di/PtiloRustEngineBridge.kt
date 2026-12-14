package org.nsh07.pomodoro.di

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.longOrNull
import org.nsh07.pomodoro.ui.PtiloRustDebugController
import org.nsh07.pomodoro.ui.PtiloRustDebugSnapshot
import org.nsh07.pomodoro.ui.openPtiloLocalDirectory
import org.ptilo.bindings.rust.dispatch as gobleyDispatch
import org.ptilo.bindings.rust.dispatchTelegram as gobleyTelegram
import java.io.File
import java.time.LocalTime
import java.time.format.DateTimeFormatter
import java.util.ArrayDeque
import java.util.Properties
import java.util.concurrent.ExecutorService
import java.util.concurrent.Executors
import java.util.concurrent.atomic.AtomicLong

/**
 * Gobley/UniFFI bridge connecting Ptilo CMP Android and Desktop to the shared
 * framework-agnostic Single-Rust engine,
 * with runtime strict-mode (disable Kotlin fallback), redacted parameter logging,
 * and non-blocking single-thread file logging.
 */
object PtiloRustEngineBridge {
    private const val MAX_RING_LOGS = 300
    private val SENSITIVE_KEY_TOKENS = listOf(
        "token", "cookie", "password", "secret", "apikey", "api_key",
        "authorization", "verifier", "codeorcallbackurl", "credential",
        "passphrase", "privatekey"
    )
    private val timeFormatter: DateTimeFormatter = DateTimeFormatter.ofPattern("HH:mm:ss.SSS")
    private val json = Json { ignoreUnknownKeys = true }

    private val androidDirectory = ptiloAndroidRustDirectory
    private val strictLockedByBuild = androidDirectory != null
    private val ptiloDir: File = resolvePtiloBridgeConfigDir(androidDirectory).apply { mkdirs() }
    private val configFile: File = File(ptiloDir, "rust_bridge_config.properties")
    private val logDir: File = resolvePtiloBridgeLogsDir(androidDirectory).apply { mkdirs() }
    val logFile: File = File(logDir, "rust_bridge.log")

    private val logLock = Any()
    private val ringBuffer = ArrayDeque<String>(MAX_RING_LOGS + 8)
    @Volatile
    private var cachedLogsSnapshot: List<String> = emptyList()

    private val logExecutor: ExecutorService = Executors.newSingleThreadExecutor { runnable ->
        Thread(runnable, "ptilo-rust-log-writer").apply { isDaemon = true }
    }

    private val rustOkCounter = AtomicLong(0L)
    private val rustErrCounter = AtomicLong(0L)
    private val fallbackCounter = AtomicLong(0L)
    private val strictBlockCounter = AtomicLong(0L)

    @Volatile
    var strictRustNoFallback: Boolean = false
        private set

    @Volatile
    var strictOverriddenByEnv: Boolean = false
        private set

    @Volatile
    var loggingEnabled: Boolean = true
        private set

    @Volatile
    var loggingOverriddenByEnv: Boolean = false
        private set

    @Volatile
    var fileLoggingEnabled: Boolean = true
        private set

    @Volatile
    var onlyLogIssues: Boolean = false
        private set

    @Volatile
    var logParamsEnabled: Boolean = true
        private set

    @Volatile
    var maxLogFileSizeMb: Int = 2
        private set

    @Volatile
    var lastError: String? = null
        private set

    private val observedAccountRevision = AtomicLong(-1L)
    internal val accountRevision: Long? get() = observedAccountRevision.get().takeIf { it >= 0L }

    val loadedLibraryPath: String?
    val isAvailable: Boolean

    private val _debugSnapshot: MutableStateFlow<PtiloRustDebugSnapshot>
    val debugSnapshot: StateFlow<PtiloRustDebugSnapshot>
        get() = _debugSnapshot.asStateFlow()

    init {
        loadConfig()
        val disabled = System.getenv("PTILO_DISABLE_RUST_ENGINE") == "1"
        val candidate = if (disabled || androidDirectory != null) null else locateEngineLibrary()
        var loaded: String? = null
        var ok = false
        var initMsg = if (disabled) {
            "disabled via PTILO_DISABLE_RUST_ENGINE=1"
        } else if (candidate == null) {
            "libptilo_uniffi not found in known paths"
        } else {
            "loading ${candidate.absolutePath}"
        }
        if (androidDirectory != null || candidate != null) {
            runCatching {
                val source = if (androidDirectory != null) {
                    "libptilo_uniffi.so (Gobley / UniFFI)"
                } else {
                    requireNotNull(candidate).absolutePath.also {
                        System.setProperty("uniffi.component.ptilo_uniffi.libraryOverride", it)
                    }
                }
                val ping = gobleyDispatch("system.ping", "{}")
                val parsed = json.parseToJsonElement(ping).jsonObject
                check(parsed["engine"]?.jsonPrimitive?.content == "venire-single-rust") {
                    "Unexpected system.ping response: $ping"
                }
                observeAccountRevision(parsed)
                loaded = source
                ok = true
                initMsg = "Active CMP backend: venire-single-rust ($source)"
            }.onFailure { err ->
                initMsg = "Failed to initialize Rust backend: ${err.message}"
                lastError = initMsg
                System.err.println("[PtiloRustEngine] $initMsg")
            }
        }
        loadedLibraryPath = loaded
        isAvailable = ok
        _debugSnapshot = MutableStateFlow(buildSnapshot())
        recordLog(
            "INIT",
            "system.init",
            0L,
            "$initMsg | strict=$strictRustNoFallback | log=$loggingEnabled | fileLog=$fileLoggingEnabled | issuesOnly=$onlyLogIssues"
        )
        publishSnapshot()
    }

    fun setStrictRustNoFallback(enabled: Boolean) {
        if (strictLockedByBuild) return
        strictRustNoFallback = enabled
        saveConfig()
        recordLog("CONFIG", "strictRustNoFallback", 0L, "strictRustNoFallback=$enabled")
        publishSnapshot()
    }

    fun setLoggingEnabled(enabled: Boolean) {
        if (!enabled) {
            recordLog("CONFIG", "loggingEnabled", 0L, "loggingEnabled=false (paused)")
        }
        loggingEnabled = enabled
        saveConfig()
        if (enabled) {
            recordLog("CONFIG", "loggingEnabled", 0L, "loggingEnabled=true (resumed)")
        }
        publishSnapshot()
    }

    fun setFileLoggingEnabled(enabled: Boolean) {
        fileLoggingEnabled = enabled
        saveConfig()
        recordLog("CONFIG", "fileLoggingEnabled", 0L, "fileLoggingEnabled=$enabled")
        publishSnapshot()
    }

    fun setOnlyLogIssues(enabled: Boolean) {
        onlyLogIssues = enabled
        saveConfig()
        recordLog("CONFIG", "onlyLogIssues", 0L, "onlyLogIssues=$enabled")
        publishSnapshot()
    }

    fun setLogParamsEnabled(enabled: Boolean) {
        logParamsEnabled = enabled
        saveConfig()
        recordLog("CONFIG", "logParamsEnabled", 0L, "logParamsEnabled=$enabled")
        publishSnapshot()
    }

    fun setMaxLogFileSizeMb(sizeMb: Int) {
        val clamped = sizeMb.coerceIn(1, 20)
        maxLogFileSizeMb = clamped
        saveConfig()
        recordLog("CONFIG", "maxLogFileSizeMb", 0L, "maxLogFileSizeMb=${clamped}MB")
        publishSnapshot()
    }

    fun clearLogs() {
        synchronized(logLock) {
            ringBuffer.clear()
            cachedLogsSnapshot = emptyList()
        }
        rustOkCounter.set(0L)
        rustErrCounter.set(0L)
        fallbackCounter.set(0L)
        strictBlockCounter.set(0L)
        logExecutor.execute {
            runCatching {
                if (logFile.exists()) logFile.writeText("")
            }
        }
        recordLog(
            "INIT",
            "system.clear",
            0L,
            "logs cleared | engine=${loadedLibraryPath ?: "none"} | strict=$strictRustNoFallback"
        )
        publishSnapshot()
    }

    // Telegram never enters the legacy parameter logger or Kotlin fallback.
    suspend fun dispatchTelegram(method: String, params: JsonObject = buildJsonObject {}): JsonObject =
        withContext(Dispatchers.IO) {
            require(method.startsWith("telegram."))
            check(isAvailable) { "Rust engine unavailable" }
            json.parseToJsonElement(gobleyTelegram(method, params.toString())).jsonObject
        }

    fun dispatch(method: String, params: JsonObject = buildJsonObject {}): JsonObject? {
        require(!method.startsWith("telegram.")) { "Use dispatchTelegram" }
        if (!isAvailable) {
            lastError = "engine not loaded"
            rustErrCounter.incrementAndGet()
            recordLog("RUST_ERR", method, 0L, "engine not loaded")
            publishSnapshot()
            return null
        }
        val startedNs = System.nanoTime()
        return runCatching {
            val raw = gobleyDispatch(method, params.toString())
            val elapsedMs = (System.nanoTime() - startedNs) / 1_000_000L
            val parsed = json.parseToJsonElement(raw).jsonObject
            observeAccountRevision(parsed)
            val okFlag = parsed["ok"]?.jsonPrimitive?.content
            if (okFlag == "false") {
                val errText = parsed["error"]?.toString()?.take(240) ?: raw.take(240)
                lastError = errText
                rustErrCounter.incrementAndGet()
                recordLog("RUST_ERR", method, elapsedMs, errText)
            } else {
                lastError = null
                rustOkCounter.incrementAndGet()
                if (!onlyLogIssues) {
                    val detail = if (logParamsEnabled) summarizeParams(params) else ""
                    recordLog("RUST_OK", method, elapsedMs, detail)
                }
            }
            publishSnapshot()
            JsonObject(parsed - "_accountRevision")
        }.onFailure { err ->
            val elapsedMs = (System.nanoTime() - startedNs) / 1_000_000L
            val errMsg = err.message ?: err::class.simpleName.orEmpty()
            lastError = errMsg
            rustErrCounter.incrementAndGet()
            recordLog("RUST_ERR", method, elapsedMs, "exception: $errMsg")
            publishSnapshot()
        }.getOrNull()
    }

    private fun observeAccountRevision(response: JsonObject) {
        response["_accountRevision"]?.jsonPrimitive?.longOrNull?.let { revision ->
            observedAccountRevision.accumulateAndGet(revision, ::maxOf)
        }
    }

    fun dispatchData(method: String, params: JsonObject = buildJsonObject {}): JsonElement? {
        val resp = dispatch(method, params) ?: return null
        if (resp["ok"]?.jsonPrimitive?.content == "false") return null
        return resp["data"] ?: resp
    }

    fun stateViewJson(): JsonObject? = dispatch("state.view")

    fun stateDispatchJson(eventJson: String): JsonObject? {
        val eventObj = runCatching { json.parseToJsonElement(eventJson).jsonObject }.getOrNull()
            ?: return null
        return dispatch("state.dispatch", buildJsonObject { put("event", eventObj) })
    }

    inline fun <T> fallbackOrThrow(method: String, reason: String, fallback: () -> T): T {
        if (strictRustNoFallback) {
            recordStrictBlock(method, reason)
            throw IllegalStateException("[RustStrict] $method blocked Kotlin fallback ($reason)")
        }
        recordFallback(method, reason)
        return fallback()
    }

    suspend inline fun <T> fallbackOrThrowSuspend(
        method: String,
        reason: String,
        crossinline fallback: suspend () -> T
    ): T {
        if (strictRustNoFallback) {
            recordStrictBlock(method, reason)
            throw IllegalStateException("[RustStrict] $method blocked Kotlin fallback ($reason)")
        }
        recordFallback(method, reason)
        return fallback()
    }

    @PublishedApi
    internal fun recordFallback(method: String, reason: String) {
        fallbackCounter.incrementAndGet()
        recordLog("FALLBACK_KT", method, 0L, reason)
        publishSnapshot()
    }

    @PublishedApi
    internal fun recordStrictBlock(method: String, reason: String) {
        strictBlockCounter.incrementAndGet()
        recordLog("STRICT_BLOCK", method, 0L, reason)
        publishSnapshot()
    }

    private fun summarizeParams(params: JsonObject): String {
        if (params.isEmpty()) return "{}"
        return params.entries.joinToString(", ", limit = 4) { (k, v) ->
            val lowerKey = k.lowercase()
            val rawText = v.toString()
            val lowerVal = rawText.lowercase()
            val isSensitive = SENSITIVE_KEY_TOKENS.any { it in lowerKey } ||
                "bearer " in lowerVal ||
                "basic " in lowerVal ||
                "pixiv://account/login" in lowerVal
            val safeVal = if (isSensitive) "***" else rawText.take(48)
            "$k=$safeVal"
        }
    }

    private fun recordLog(tag: String, method: String, elapsedMs: Long, detail: String) {
        val ts = LocalTime.now().format(timeFormatter)
        val timing = if (elapsedMs > 0L) " (${elapsedMs}ms)" else ""
        val suffix = if (detail.isNotBlank()) " — $detail" else ""
        val line = "[$ts] [$tag] $method$timing$suffix"
        if (loggingEnabled || tag == "INIT" || tag == "CONFIG") {
            println("[PtiloRustEngine] $line")
            synchronized(logLock) {
                if (ringBuffer.size >= MAX_RING_LOGS) {
                    ringBuffer.removeFirst()
                }
                ringBuffer.addLast(line)
                cachedLogsSnapshot = ringBuffer.toList()
            }
            if (fileLoggingEnabled || tag == "INIT" || tag == "CONFIG") {
                val maxBytes = maxLogFileSizeMb.coerceIn(1, 20) * 1024L * 1024L
                logExecutor.execute {
                    runCatching {
                        if (logFile.exists() && logFile.length() > maxBytes) {
                            logFile.writeText("")
                        }
                        logFile.appendText("$line\n")
                    }
                }
            }
        }
    }

    private fun publishSnapshot() {
        _debugSnapshot.value = buildSnapshot()
    }

    private fun buildSnapshot(): PtiloRustDebugSnapshot = PtiloRustDebugSnapshot(
        engineAvailable = isAvailable,
        enginePath = loadedLibraryPath,
        strictRustNoFallback = strictRustNoFallback,
        strictOverriddenByEnv = strictOverriddenByEnv,
        strictLockedByBuild = strictLockedByBuild,
        loggingEnabled = loggingEnabled,
        loggingOverriddenByEnv = loggingOverriddenByEnv,
        fileLoggingEnabled = fileLoggingEnabled,
        onlyLogIssues = onlyLogIssues,
        logParamsEnabled = logParamsEnabled,
        maxLogFileSizeMb = maxLogFileSizeMb,
        logFilePath = logFile.absolutePath,
        rustOkCount = rustOkCounter.get(),
        rustErrorCount = rustErrCounter.get(),
        kotlinFallbackCount = fallbackCounter.get(),
        strictBlockedCount = strictBlockCounter.get(),
        recentLogs = cachedLogsSnapshot
    )

    private fun parseEnvBool(name: String): Boolean? = when (System.getenv(name)?.trim()?.lowercase()) {
        "1", "true" -> true
        "0", "false" -> false
        else -> null
    }

    private fun loadConfig() {
        val props = Properties()
        runCatching {
            if (configFile.isFile) {
                configFile.inputStream().use { props.load(it) }
            }
        }
        val envStrict = if (strictLockedByBuild) null else parseEnvBool("PTILO_RUST_STRICT")
        val envLog = parseEnvBool("PTILO_RUST_LOG")
        strictOverriddenByEnv = envStrict != null
        loggingOverriddenByEnv = envLog != null

        strictRustNoFallback = strictLockedByBuild || (envStrict ?: props.getProperty("strictRustNoFallback", "false").toBoolean())
        loggingEnabled = envLog ?: props.getProperty("loggingEnabled", "true").toBoolean()
        fileLoggingEnabled = parseEnvBool("PTILO_RUST_FILE_LOG")
            ?: props.getProperty("fileLoggingEnabled", "true").toBoolean()
        onlyLogIssues = parseEnvBool("PTILO_RUST_LOG_ISSUES_ONLY")
            ?: props.getProperty("onlyLogIssues", "false").toBoolean()
        logParamsEnabled = parseEnvBool("PTILO_RUST_LOG_PARAMS")
            ?: props.getProperty("logParamsEnabled", if (strictLockedByBuild) "false" else "true").toBoolean()
        maxLogFileSizeMb = (System.getenv("PTILO_RUST_LOG_MAX_MB")?.trim()?.toIntOrNull()
            ?: props.getProperty("maxLogFileSizeMb", "2").toIntOrNull()
            ?: 2).coerceIn(1, 20)
    }

    private fun saveConfig() {
        runCatching {
            val props = Properties()
            props.setProperty("strictRustNoFallback", strictRustNoFallback.toString())
            props.setProperty("loggingEnabled", loggingEnabled.toString())
            props.setProperty("fileLoggingEnabled", fileLoggingEnabled.toString())
            props.setProperty("onlyLogIssues", onlyLogIssues.toString())
            props.setProperty("logParamsEnabled", logParamsEnabled.toString())
            props.setProperty("maxLogFileSizeMb", maxLogFileSizeMb.toString())
            configFile.outputStream().use { props.store(it, "Ptilo Rust Engine Bridge Debug Config") }
        }
    }

    private fun locateEngineLibrary(): File? {
        val os = System.getProperty("os.name", "").lowercase()
        val libName = when {
            os.contains("mac") -> "libptilo_uniffi.dylib"
            os.contains("win") -> "ptilo_uniffi.dll"
            else -> "libptilo_uniffi.so"
        }
        val envPath = System.getenv("PTILO_RUST_ENGINE_LIB")?.trim()
        val candidates = buildList {
            if (!envPath.isNullOrEmpty()) add(File(envPath))
            add(File("/Volumes/BOX/rossi-target/release/$libName"))
            add(File("/Volumes/BOX/rossi-target/debug/$libName"))
            add(File("/Volumes/BOX/ptilo-engine-target/release/$libName"))
            add(File("/Volumes/BOX/ptilo-engine-target/debug/$libName"))
            add(File("rust/target/release/$libName"))
            add(File("rust/target/debug/$libName"))
            add(File("../rust/target/release/$libName"))
            add(File("../rust/target/debug/$libName"))
        }
        return candidates.firstOrNull { it.isFile && it.length() > 0L }
    }
}

object PtiloEngineDebugController : PtiloRustDebugController {
    override val snapshot: StateFlow<PtiloRustDebugSnapshot>
        get() = PtiloRustEngineBridge.debugSnapshot

    override fun setStrictRustNoFallback(enabled: Boolean) {
        PtiloRustEngineBridge.setStrictRustNoFallback(enabled)
    }

    override fun setLoggingEnabled(enabled: Boolean) {
        PtiloRustEngineBridge.setLoggingEnabled(enabled)
    }

    override fun setFileLoggingEnabled(enabled: Boolean) {
        PtiloRustEngineBridge.setFileLoggingEnabled(enabled)
    }

    override fun setOnlyLogIssues(enabled: Boolean) {
        PtiloRustEngineBridge.setOnlyLogIssues(enabled)
    }

    override fun setLogParamsEnabled(enabled: Boolean) {
        PtiloRustEngineBridge.setLogParamsEnabled(enabled)
    }

    override fun setMaxLogFileSizeMb(sizeMb: Int) {
        PtiloRustEngineBridge.setMaxLogFileSizeMb(sizeMb)
    }

    override fun clearLogs() {
        PtiloRustEngineBridge.clearLogs()
    }

    override fun openLogDirectory() {
        openPtiloLocalDirectory(requireNotNull(PtiloRustEngineBridge.logFile.parentFile).absolutePath)
    }

    override fun runSelfPing() {
        PtiloRustEngineBridge.dispatch("system.ping")
    }
}
