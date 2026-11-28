package org.nsh07.pomodoro.service

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import org.nsh07.pomodoro.MainActivity
import org.nsh07.pomodoro.R

data class PtiloDownloadNotificationItem(
    val taskId: String,
    val title: String,
    val downloadedBytes: Long = 0L,
    val totalBytes: Long = 0L,
    val completed: Boolean = false,
    val failed: Boolean = false
) {
    val progressPercent: Int
        get() = if (totalBytes > 0L) ((downloadedBytes * 100L) / totalBytes).toInt().coerceIn(0, 100) else -1
}

/**
 * 全局下载进度通知总线（对齐 Shaft `progressmanager`）：
 * 供下载执行器上报实时字节进度，驱动 [PtiloDownloadForegroundService] 更新系统通知栏进度条。
 */
object PtiloDownloadProgressBus {
    private val _items = MutableStateFlow<Map<String, PtiloDownloadNotificationItem>>(emptyMap())
    val items: StateFlow<Map<String, PtiloDownloadNotificationItem>> = _items.asStateFlow()

    @Volatile
    var onCancelAllRequested: (() -> Unit)? = null

    fun reportProgress(context: Context, item: PtiloDownloadNotificationItem) {
        _items.update { it + (item.taskId to item) }
        PtiloDownloadForegroundService.sync(context)
    }

    fun removeTask(context: Context, taskId: String) {
        _items.update { it - taskId }
        PtiloDownloadForegroundService.sync(context)
    }

    fun clearAll() {
        _items.value = emptyMap()
    }
}

/**
 * Android 下载进度前台服务（M4：对齐 Shaft `progressmanager`）：
 * - 前台数据同步服务 (`dataSync`)，展示实时进度条、当前任务名、活跃/完成数；
 * - 通知栏提供「取消全部」动作；
 * - 全部下载完成后自动发送完成汇总通知并安全退出前台服务。
 */
class PtiloDownloadForegroundService : Service() {

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        ensureChannels()
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_CANCEL_ALL -> {
                runCatching { PtiloDownloadProgressBus.onCancelAllRequested?.invoke() }
                PtiloDownloadProgressBus.clearAll()
                stopServiceCleanly()
            }
            ACTION_SYNC, null -> renderProgressNotification()
        }
        return START_NOT_STICKY
    }

    private fun renderProgressNotification() {
        val snapshot = PtiloDownloadProgressBus.items.value.values.toList()
        val active = snapshot.filter { !it.completed && !it.failed }
        val completed = snapshot.count { it.completed }
        val failed = snapshot.count { it.failed }

        if (active.isEmpty()) {
            if (completed > 0 || failed > 0) {
                postCompletionNotification(completed, failed)
                PtiloDownloadProgressBus.clearAll()
            }
            stopServiceCleanly()
            return
        }

        val current = active.first()
        val totalBytes = active.sumOf { it.totalBytes.coerceAtLeast(0L) }
        val downloadedBytes = active.sumOf { it.downloadedBytes.coerceAtLeast(0L) }
        val indeterminate = totalBytes <= 0L
        val pct = if (indeterminate) 0 else ((downloadedBytes * 100L) / totalBytes).toInt().coerceIn(0, 100)

        val openIntent = PendingIntent.getActivity(
            this,
            0,
            Intent(this, MainActivity::class.java).apply { flags = Intent.FLAG_ACTIVITY_SINGLE_TOP },
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val cancelIntent = PendingIntent.getService(
            this,
            10,
            Intent(this, PtiloDownloadForegroundService::class.java).apply { action = ACTION_CANCEL_ALL },
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val title = if (active.size == 1) {
            "正在下载：${current.title}"
        } else {
            "正在下载 ${active.size} 项任务"
        }
        val subtitle = buildString {
            if (!indeterminate) append("$pct% · ")
            append(current.title)
            if (completed > 0) append("（已完成 $completed 项）")
        }

        val notification = NotificationCompat.Builder(this, CHANNEL_PROGRESS)
            .setSmallIcon(R.drawable.tomato_logo_notification)
            .setContentTitle(title)
            .setContentText(subtitle)
            .setContentIntent(openIntent)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setProgress(100, pct, indeterminate)
            .addAction(0, "取消全部", cancelIntent)
            .build()

        runCatching {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                startForeground(NOTIFICATION_ID_PROGRESS, notification, ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC)
            } else {
                startForeground(NOTIFICATION_ID_PROGRESS, notification)
            }
        }.onFailure {
            runCatching { NotificationManagerCompat.from(this).notify(NOTIFICATION_ID_PROGRESS, notification) }
        }
    }

    private fun postCompletionNotification(completed: Int, failed: Int) {
        val openIntent = PendingIntent.getActivity(
            this,
            1,
            Intent(this, MainActivity::class.java).apply { flags = Intent.FLAG_ACTIVITY_SINGLE_TOP },
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val summary = buildString {
            append("已完成 $completed 项")
            if (failed > 0) append("，$failed 项失败")
        }
        val doneNotification = NotificationCompat.Builder(this, CHANNEL_DONE)
            .setSmallIcon(R.drawable.tomato_logo_notification)
            .setContentTitle("下载队列已结束")
            .setContentText(summary)
            .setContentIntent(openIntent)
            .setAutoCancel(true)
            .build()
        runCatching { NotificationManagerCompat.from(this).notify(NOTIFICATION_ID_DONE, doneNotification) }
    }

    private fun stopServiceCleanly() {
        runCatching { stopForeground(STOP_FOREGROUND_REMOVE) }
        stopSelf()
    }

    private fun ensureChannels() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val mgr = getSystemService(NOTIFICATION_SERVICE) as? NotificationManager ?: return
            mgr.createNotificationChannel(
                NotificationChannel(CHANNEL_PROGRESS, "作品下载进度", NotificationManager.IMPORTANCE_LOW).apply {
                    description = "实时显示插画、小说与模型下载进度"
                    setShowBadge(false)
                }
            )
            mgr.createNotificationChannel(
                NotificationChannel(CHANNEL_DONE, "下载完成提醒", NotificationManager.IMPORTANCE_DEFAULT).apply {
                    description = "下载队列全部完成时发送通知"
                }
            )
        }
    }

    companion object {
        private const val CHANNEL_PROGRESS = "ptilo_download_progress"
        private const val CHANNEL_DONE = "ptilo_download_done"
        private const val NOTIFICATION_ID_PROGRESS = 4201
        private const val NOTIFICATION_ID_DONE = 4202

        const val ACTION_SYNC = "org.nsh07.pomodoro.download.SYNC"
        const val ACTION_CANCEL_ALL = "org.nsh07.pomodoro.download.CANCEL_ALL"

        fun sync(context: Context) {
            val hasActive = PtiloDownloadProgressBus.items.value.values.any { !it.completed && !it.failed }
            val intent = Intent(context, PtiloDownloadForegroundService::class.java).apply { action = ACTION_SYNC }
            runCatching {
                if (hasActive && Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                    context.startForegroundService(intent)
                } else {
                    context.startService(intent)
                }
            }
        }
    }
}
