package org.ptilo.core.domain

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineExceptionHandler
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update

/**
 * 单个功能模块的故障快照，用于在模块异常时隔离展示降级卡片而不拖垮整个应用。
 */
data class PtiloFeatureFault(
    val featureId: String,
    val featureTitle: String,
    val message: String,
    val causeClass: String,
    val stackTrace: String,
    val timestampMs: Long = currentTimeMillis(),
    val quarantined: Boolean = true,
    val hitCount: Int = 1
)

/**
 * 跨平台功能级故障隔离与熔断注册表：
 * - 任意业务协程、数据转换或 UI 渲染模块发生异常时，记录故障并可隔离单个功能模块；
 * - 其他模块保持正常运行，用户可在隔离卡片上查看详情或一键恢复重试；
 * - 支持挂载平台侧持久化日志回调（如写入 `~/.ptilo/crash-reports/` 或 Android `filesDir`）。
 */
object PtiloFaultRegistry {
    private const val MAX_HISTORY = 40

    private val _faults = MutableStateFlow<Map<String, PtiloFeatureFault>>(emptyMap())
    val faults: StateFlow<Map<String, PtiloFeatureFault>> = _faults.asStateFlow()

    private val _history = MutableStateFlow<List<PtiloFeatureFault>>(emptyList())
    val history: StateFlow<List<PtiloFeatureFault>> = _history.asStateFlow()

    @kotlin.concurrent.Volatile
    private var activeFeatureId: String = "app:root"

    @kotlin.concurrent.Volatile
    private var activeFeatureTitle: String = "主界面"

    @kotlin.concurrent.Volatile
    var onPersistFault: ((PtiloFeatureFault) -> Unit)? = null

    fun setActiveFeature(featureId: String, featureTitle: String) {
        activeFeatureId = featureId
        activeFeatureTitle = featureTitle
    }

    fun currentActiveFeature(): Pair<String, String> = activeFeatureId to activeFeatureTitle

    fun recordFault(
        featureId: String,
        featureTitle: String,
        throwable: Throwable,
        quarantine: Boolean = true
    ): PtiloFeatureFault {
        val existing = _faults.value[featureId]
        val fault = PtiloFeatureFault(
            featureId = featureId,
            featureTitle = featureTitle,
            message = throwable.message?.takeIf { it.isNotBlank() }
                ?: throwable::class.simpleName
                ?: "未知异常",
            causeClass = throwable::class.qualifiedName ?: throwable::class.simpleName ?: "Throwable",
            stackTrace = throwable.stackTraceToString().take(4000),
            timestampMs = currentTimeMillis(),
            quarantined = quarantine,
            hitCount = (existing?.hitCount ?: 0) + 1
        )
        _faults.update { it + (featureId to fault) }
        _history.update { (listOf(fault) + it).take(MAX_HISTORY) }
        runCatching { onPersistFault?.invoke(fault) }
        return fault
    }

    fun recordActiveFeatureFault(
        throwable: Throwable,
        quarantine: Boolean = true
    ): PtiloFeatureFault {
        val (id, title) = currentActiveFeature()
        return recordFault(id, title, throwable, quarantine)
    }

    /** 恢复跨进程重启前的故障快照（保留原始异常类名与堆栈）。 */
    fun restoreFault(fault: PtiloFeatureFault) {
        _faults.update { it + (fault.featureId to fault) }
        _history.update { (listOf(fault) + it).take(MAX_HISTORY) }
    }

    fun isQuarantined(featureId: String): Boolean =
        _faults.value[featureId]?.quarantined == true

    fun faultFor(featureId: String): PtiloFeatureFault? =
        _faults.value[featureId]

    fun clearFault(featureId: String) {
        _faults.update { it - featureId }
    }

    fun clearAll() {
        _faults.value = emptyMap()
    }

    /**
     * 为指定功能模块创建隔离的 [CoroutineExceptionHandler]，防止未捕获协程异常导致整进程崩溃。
     */
    fun coroutineExceptionHandler(
        featureId: String,
        featureTitle: String,
        quarantine: Boolean = false,
        onError: ((PtiloFeatureFault) -> Unit)? = null
    ): CoroutineExceptionHandler = CoroutineExceptionHandler { _, throwable ->
        if (throwable is CancellationException) return@CoroutineExceptionHandler
        val fault = recordFault(featureId, featureTitle, throwable, quarantine = quarantine)
        runCatching { onError?.invoke(fault) }
    }
}

/**
 * 同步安全执行：捕获除 [CancellationException] 外的全部 [Throwable]，记入 [PtiloFaultRegistry] 并返回降级值。
 */
inline fun <T> ptiloSafeRun(
    featureId: String,
    featureTitle: String,
    fallback: T,
    quarantine: Boolean = false,
    block: () -> T
): T = try {
    block()
} catch (ce: CancellationException) {
    throw ce
} catch (t: Throwable) {
    PtiloFaultRegistry.recordFault(featureId, featureTitle, t, quarantine = quarantine)
    fallback
}

/**
 * 挂起安全执行：捕获除 [CancellationException] 外的全部 [Throwable]，记入 [PtiloFaultRegistry] 并返回降级值。
 */
suspend inline fun <T> ptiloSafeSuspend(
    featureId: String,
    featureTitle: String,
    fallback: T,
    quarantine: Boolean = false,
    crossinline block: suspend () -> T
): T = try {
    block()
} catch (ce: CancellationException) {
    throw ce
} catch (t: Throwable) {
    PtiloFaultRegistry.recordFault(featureId, featureTitle, t, quarantine = quarantine)
    fallback
}

/**
 * 为 Compose Lazy 列表生成严格唯一的稳定 Key：
 * 若上游接口返回了重复 ID（如推荐分页、发现货架、热榜拼接），自动为重复项附加位置后缀，
 * 彻底杜绝 `IllegalArgumentException: Key "..." was already used` 导致的闪退。
 */
fun <T> buildUniqueLazyKeys(items: List<T>, rawKey: (T) -> Any): List<Any> {
    if (items.isEmpty()) return emptyList()
    val seen = HashMap<Any, Int>(items.size)
    return ArrayList<Any>(items.size).apply {
        for (item in items) {
            val base = rawKey(item)
            val count = seen[base] ?: 0
            seen[base] = count + 1
            add(if (count == 0) base else "$base#dup$count")
        }
    }
}
