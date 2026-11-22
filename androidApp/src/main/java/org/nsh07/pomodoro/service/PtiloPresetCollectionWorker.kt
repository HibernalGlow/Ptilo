package org.nsh07.pomodoro.service

import android.content.Context
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import android.os.BatteryManager
import android.os.PowerManager
import androidx.work.*
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import org.koin.core.component.KoinComponent
import org.koin.core.component.inject
import org.nsh07.pomodoro.ui.PresetCollectionPlatform
import org.ptilo.core.application.PresetCollectionScheduler
import org.ptilo.core.domain.PresetCollectionConditions
import org.ptilo.core.domain.PresetCollectionTrigger
import java.util.concurrent.TimeUnit

class PtiloPresetCollectionWorker(context: Context, params: WorkerParameters) : CoroutineWorker(context, params), KoinComponent {
    private val scheduler: PresetCollectionScheduler by inject()

    override suspend fun doWork(): Result {
        val trigger = inputData.getString("trigger")?.let(PresetCollectionTrigger::valueOf) ?: PresetCollectionTrigger.PERIODIC
        scheduler.runDue(trigger, allowed = { AndroidPresetCollectionHost.allowed(applicationContext, scheduler.conditions()) })
        // The repository controls backoff, not WorkManager's attempt counter.
        return Result.success()
    }
}

object AndroidPresetCollectionHost {
    private const val PERIODIC = "ptilo-preset-collection"
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    fun install(context: Context, scheduler: PresetCollectionScheduler) {
        val app = context.applicationContext
        val wm = WorkManager.getInstance(app)
        fun refreshPeriodic() = scope.launch {
            val request = PeriodicWorkRequestBuilder<PtiloPresetCollectionWorker>(15, TimeUnit.MINUTES)
                .setConstraints(constraints(scheduler.conditions())).build()
            wm.enqueueUniquePeriodicWork(PERIODIC, ExistingPeriodicWorkPolicy.UPDATE, request)
        }
        fun trigger(source: PresetCollectionTrigger, delaySeconds: Long) = scope.launch {
            val request = OneTimeWorkRequestBuilder<PtiloPresetCollectionWorker>()
                .setConstraints(constraints(scheduler.conditions()))
                .setInputData(workDataOf("trigger" to source.name)).setInitialDelay(delaySeconds, TimeUnit.SECONDS).build()
            wm.enqueueUniqueWork("$PERIODIC-${source.name}", ExistingWorkPolicy.KEEP, request)
        }
        PresetCollectionPlatform.settingsChanged = { refreshPeriodic(); Unit }
        PresetCollectionPlatform.foregroundAutomaticAllowed = { allowed(app, scheduler.conditions()) }
        refreshPeriodic()
        trigger(PresetCollectionTrigger.STARTUP, 20)
        val connectivity = app.getSystemService(ConnectivityManager::class.java)
        connectivity?.registerDefaultNetworkCallback(object : ConnectivityManager.NetworkCallback() {
            override fun onAvailable(network: Network) { trigger(PresetCollectionTrigger.NETWORK_RESTORED, 5) }
        })
    }

    private fun constraints(policy: PresetCollectionConditions) = Constraints.Builder()
        .setRequiredNetworkType(NetworkType.CONNECTED).setRequiresCharging(policy.charging)
        .setRequiresBatteryNotLow(policy.batteryNotLow).setRequiresDeviceIdle(policy.deviceIdle).build()

    internal fun allowed(context: Context, policy: PresetCollectionConditions): Boolean {
        val manager = context.getSystemService(ConnectivityManager::class.java) ?: return false
        val caps = manager.getNetworkCapabilities(manager.activeNetwork) ?: return false
        if (!caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_VALIDATED)) return false
        if (policy.wifiOnly && !caps.hasTransport(NetworkCapabilities.TRANSPORT_WIFI)) return false
        val battery = context.getSystemService(BatteryManager::class.java)
        if (policy.charging && battery?.isCharging != true) return false
        if (policy.batteryNotLow && (battery?.getIntProperty(BatteryManager.BATTERY_PROPERTY_CAPACITY) ?: 0) in 0..15) return false
        if (policy.deviceIdle && context.getSystemService(PowerManager::class.java)?.isDeviceIdleMode != true) return false
        return true
    }
}
