package org.ptilo.infrastructure.network.shaft

import org.ptilo.infrastructure.network.*

import kotlinx.serialization.Serializable
import org.ptilo.core.domain.ImageHostMode

@Serializable
enum class DirectStepStatus {
    INFO, OK, WARN, FAIL, RUNNING, HIGH_LATENCY, EXTREME_LATENCY
}

@Serializable
data class DirectTestStep(
    val label: String,
    val detail: String? = null,
    val status: DirectStepStatus = DirectStepStatus.INFO
)

@Serializable
enum class DirectTargetStatus {
    RUNNING, OK, HIGH_LATENCY, EXTREME_LATENCY, DEGRADED, POLLUTED, POLLUTED_BYPASSED, FAILED
}

@Serializable
data class DirectTargetReport(
    val title: String,
    val subtitle: String,
    val status: DirectTargetStatus = DirectTargetStatus.RUNNING,
    val steps: List<DirectTestStep> = emptyList(),
    val extraPill: String? = null,
    val statusPillOverride: String? = null
)

@Serializable
enum class DirectOverallStatus {
    CLEAN, HIGH_LATENCY, EXTREME_LATENCY, DEGRADED, POLLUTED, NETWORK_DOWN
}

@Serializable
data class DirectNetworkAlert(
    val title: String,
    val message: String
)

@Serializable
data class DirectTestSnapshot(
    val running: Boolean = false,
    val engineName: String = PlatformDirectConnectBridge.engineName,
    val supportsNativeCronet: Boolean = PlatformDirectConnectBridge.supportsNativeCronet,
    val supportsDirectApi: Boolean = PlatformDirectConnectBridge.supportsDirectApi,
    val dohEnabled: Boolean = false,
    val directConnect: Boolean = false,
    val proxyType: org.ptilo.core.domain.ProxyType = org.ptilo.core.domain.ProxyType.SYSTEM,
    val proxyRootMasked: String? = null,
    val imageHostLabel: String = ImageHostMode.PIXIV.displayName,
    val targets: List<DirectTargetReport> = emptyList(),
    val overall: DirectOverallStatus? = null,
    val overallSub: String? = null,
    val imageDownloadReport: DirectTargetReport? = null,
    val imageDownloadSlow: Boolean = false,
    val imageDimensionFailed: Boolean = false,
    val pollutionBypassed: Boolean = false,
    val imageTargetFailed: Boolean = false,
    val alerts: List<DirectNetworkAlert> = emptyList(),
    val rawLog: String = ""
)

/** Preserve completed diagnostics while closing unfinished work after failure or cancellation. */
fun DirectTestSnapshot.failed(message: String, status: DirectOverallStatus = DirectOverallStatus.DEGRADED): DirectTestSnapshot {
    fun DirectTargetReport.finish(): DirectTargetReport = copy(
        status = if (this.status == DirectTargetStatus.RUNNING) DirectTargetStatus.FAILED else this.status,
        steps = steps.map { step ->
            if (step.status == DirectStepStatus.RUNNING) step.copy(detail = message, status = DirectStepStatus.FAIL)
            else step
        }
    )
    return copy(
        running = false,
        overall = status,
        overallSub = message,
        targets = targets.map { it.finish() },
        imageDownloadReport = imageDownloadReport?.finish(),
        rawLog = rawLog + message + "\n"
    )
}
