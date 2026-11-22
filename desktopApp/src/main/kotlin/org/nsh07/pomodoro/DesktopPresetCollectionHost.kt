package org.nsh07.pomodoro

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import org.nsh07.pomodoro.ui.PresetCollectionPlatform
import org.ptilo.core.application.PresetCollectionScheduler
import org.ptilo.core.domain.PresetCollectionTrigger
import java.awt.AWTEvent
import java.awt.Toolkit
import java.awt.event.AWTEventListener
import java.net.NetworkInterface
import java.util.concurrent.atomic.AtomicLong

internal suspend fun hostDesktopPresetCollection(scheduler: PresetCollectionScheduler) {
    val lastInput = AtomicLong(System.currentTimeMillis())
    val listener = AWTEventListener { lastInput.set(System.currentTimeMillis()) }
    val toolkit = Toolkit.getDefaultToolkit()
    toolkit.addAWTEventListener(listener, AWTEvent.KEY_EVENT_MASK or AWTEvent.MOUSE_EVENT_MASK or AWTEvent.MOUSE_MOTION_EVENT_MASK)
    PresetCollectionPlatform.foregroundAutomaticAllowed = ::desktopNetworkAvailable
    try {
        withContext(Dispatchers.IO) {
            delay(20_000)
            var online = desktopNetworkAvailable()
            if (online) scheduler.runDue(PresetCollectionTrigger.STARTUP, allowed = ::desktopNetworkAvailable)
            while (true) {
                delay(30_000)
                val nowOnline = desktopNetworkAvailable()
                if (nowOnline && (!online || System.currentTimeMillis() - lastInput.get() >= 60_000)) {
                    try {
                        scheduler.runDue(if (online) PresetCollectionTrigger.PERIODIC else PresetCollectionTrigger.NETWORK_RESTORED,
                            allowed = ::desktopNetworkAvailable)
                    } catch (cancelled: CancellationException) { throw cancelled }
                    catch (_: Exception) { /* Recheck on the next tick; the durable job is unchanged. */ }
                }
                online = nowOnline
            }
        }
    } finally {
        toolkit.removeAWTEventListener(listener)
        PresetCollectionPlatform.foregroundAutomaticAllowed = { true }
    }
}

private fun desktopNetworkAvailable(): Boolean = runCatching {
    NetworkInterface.getNetworkInterfaces()?.asSequence()?.any { it.isUp && !it.isLoopback && it.inetAddresses.hasMoreElements() } == true
}.getOrDefault(false)
