package org.nsh07.pomodoro.ui.notification

import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import org.jetbrains.compose.resources.DrawableResource
import org.nsh07.pomodoro.ui.PtiloFeedProgressController
import org.nsh07.pomodoro.ui.PtiloNotificationDndStore
import org.nsh07.pomodoro.ui.formatFeedRelativeTime
import org.ptilo.core.domain.PtiloSettings
import tomato.shared.generated.resources.Res
import tomato.shared.generated.resources.restore

/**
 * 应用内通知通道分类：
 * 通知中心完全独立于脉搏中枢与底栏导航运行；任何外部容器（如桌面侧栏中枢、顶栏微胶囊）
 * 只能作为可选订阅者观察通知，并通过生命周期认领协议（claim/release）避免重复弹窗。
 */
enum class PtiloNotificationChannel {
    RESUME_PROGRESS
}

/**
 * 应用内统一通知载体，供独立顶栏浮层及所有可选订阅宿主（如脉搏中枢）共同消费。
 */
data class PtiloAppNotification(
    val id: String,
    val channel: PtiloNotificationChannel,
    val title: String,
    val compactLabel: String,
    val detailText: String,
    val actionLabel: String,
    val icon: DrawableResource,
    val isOngoing: Boolean = false,
    val onPrimaryAction: () -> Unit,
    val onDismiss: (() -> Unit)? = null,
    val onMuteForSession: (() -> Unit)? = null
)

/**
 * 独立的应用内通知中心：
 * - 单一事实源：集中管理活跃的进度恢复控制器与通知状态，不认识任何底栏、侧栏或脉搏中枢；
 * - 生命周期自动认领（Claim/Release）：只有当前真正可见并挂载在屏幕上的宿主才能认领通道；
 *   一旦宿主关闭、被隐藏或窗口空间不足而退出组合，自动释放认领，独立通知层瞬间恢复渲染。
 */
@Stable
class PtiloNotificationCenter {
    var settings by mutableStateOf(PtiloSettings())

    var activeProgressController by mutableStateOf<PtiloFeedProgressController?>(null)
        private set

    private val claims = mutableStateMapOf<String, Set<PtiloNotificationChannel>>()

    fun registerProgressController(controller: PtiloFeedProgressController) {
        activeProgressController = controller
    }

    fun unregisterProgressController(controller: PtiloFeedProgressController) {
        if (activeProgressController === controller) {
            activeProgressController = null
        }
    }

    fun claim(hostId: String, channels: Set<PtiloNotificationChannel>) {
        if (channels.isEmpty()) claims.remove(hostId)
        else claims[hostId] = channels
    }

    fun release(hostId: String) {
        claims.remove(hostId)
    }

    fun isClaimed(channel: PtiloNotificationChannel): Boolean =
        claims.values.any { channel in it }

    fun activeResumeNotification(): PtiloAppNotification? {
        val nav = settings.navigation
        if (!nav.inAppNotificationsEnabled || !nav.inAppNotifyResumeProgress) return null
        if (PtiloNotificationDndStore.mutedForSession) return null
        val controller = activeProgressController ?: return null
        return when {
            controller.isLocating -> PtiloAppNotification(
                id = "resume_locating_${controller.streamKey}",
                channel = PtiloNotificationChannel.RESUME_PROGRESS,
                title = "正在定位",
                compactLabel = "定位 ${controller.locatingPage}/5",
                detailText = "正在定位第 ${controller.locatingPage}/5 页…",
                actionLabel = "停止",
                icon = Res.drawable.restore,
                isOngoing = true,
                onPrimaryAction = { controller.cancelLocating() }
            )
            controller.showUndoTop -> PtiloAppNotification(
                id = "resume_undo_${controller.streamKey}",
                channel = PtiloNotificationChannel.RESUME_PROGRESS,
                title = "已恢复位置",
                compactLabel = "已定位 · 回顶部",
                detailText = "已定位到上次阅读位置",
                actionLabel = "回顶部",
                icon = Res.drawable.restore,
                onPrimaryAction = { controller.undoToTop() },
                onDismiss = { controller.dismissUndo() },
                onMuteForSession = { controller.muteForSession() }
            )
            controller.shouldShowBanner -> {
                val cp = controller.targetCheckpoint
                val compact = when {
                    cp == null -> "恢复进度"
                    cp.deviceId.isNotBlank() && cp.deviceId != controller.currentDeviceId ->
                        "接力 · 第${cp.approxIndex + 1}项"
                    else -> "第${cp.approxIndex + 1}项 · 恢复"
                }
                val detail = when {
                    cp == null -> "上次看到历史位置"
                    cp.deviceId.isNotBlank() && cp.deviceId != controller.currentDeviceId -> {
                        val deviceName = cp.deviceLabel.ifBlank { "其他设备" }
                        "接力 $deviceName · 第 ${cp.approxIndex + 1} 项"
                    }
                    else -> {
                        val timeDesc = formatFeedRelativeTime(cp.updatedAt)
                        "上次看到第 ${cp.approxIndex + 1} 项 · $timeDesc"
                    }
                }
                PtiloAppNotification(
                    id = "resume_banner_${controller.streamKey}",
                    channel = PtiloNotificationChannel.RESUME_PROGRESS,
                    title = "恢复进度",
                    compactLabel = compact,
                    detailText = detail,
                    actionLabel = "恢复",
                    icon = Res.drawable.restore,
                    onPrimaryAction = { controller.resume() },
                    onDismiss = { controller.dismissBanner() },
                    onMuteForSession = { controller.muteForSession() }
                )
            }
            else -> null
        }
    }

    /**
     * 独立通知浮层是否应该展示：
     * - 仅受「应用内通知」自身开关、勿扰状态与活跃通知决定；
     * - 若用户启用了「中枢可见时自动收起重复弹窗」且有可见宿主已认领该通道，则暂不重复弹出；
     *   宿主一旦关闭或不可见（自动 release），立刻恢复弹出。
     */
    fun shouldShowStandaloneOverlay(): Boolean {
        val active = activeResumeNotification() ?: return false
        if (settings.navigation.pulseHubSuppressDuplicatePopupWhenVisible && isClaimed(active.channel)) {
            return false
        }
        return true
    }

    /** 主界面已有独立通知中心接管时，瀑布流内联条自动静默，避免重复渲染。 */
    fun shouldSuppressInlineBanner(controller: PtiloFeedProgressController): Boolean =
        activeProgressController === controller || activeProgressController == null
}

val LocalNotificationCenter = compositionLocalOf<PtiloNotificationCenter?> { null }

@Composable
internal fun rememberPtiloNotificationCenter(settings: PtiloSettings): PtiloNotificationCenter {
    val center = remember { PtiloNotificationCenter() }
    center.settings = settings
    return center
}

/**
 * 可选宿主的声明式通知通道认领：
 * 仅在 [enabled] 为 true 且组件存活于组合树时生效，离开屏幕或关闭开关时自动释放。
 */
@Composable
internal fun ClaimNotificationChannelEffect(
    center: PtiloNotificationCenter?,
    hostId: String,
    enabled: Boolean,
    channels: Set<PtiloNotificationChannel>
) {
    DisposableEffect(center, hostId, enabled, channels) {
        if (center != null && enabled && channels.isNotEmpty()) {
            center.claim(hostId, channels)
        } else {
            center?.release(hostId)
        }
        onDispose {
            center?.release(hostId)
        }
    }
}
