package com.hibernalglow.ptilo

import android.app.Activity
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.hardware.display.DisplayManager
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.os.PowerManager
import android.view.Display
import io.flutter.plugin.common.BinaryMessenger
import io.flutter.plugin.common.EventChannel
import io.flutter.plugin.common.MethodChannel

/** Window-only preference; never changes the system's refresh-rate setting. */
internal class PtiloRefreshRateHost(private val activity: Activity, messenger: BinaryMessenger) {
    private val channel = MethodChannel(messenger, "dev.venire/ptilo_frame_rate")
    private val displayEvents = EventChannel(messenger, "dev.venire/ptilo_display_state")
    private val displayManager = activity.getSystemService(DisplayManager::class.java)
    private val powerManager = activity.getSystemService(PowerManager::class.java)
    private var requestedHz = 0
    private var eventSink: EventChannel.EventSink? = null
    private var lastState: Map<String, Any?>? = null

    private val displayListener = object : DisplayManager.DisplayListener {
        override fun onDisplayChanged(displayId: Int) {
            if (currentDisplay()?.displayId == displayId) onDisplayStateChanged()
        }

        override fun onDisplayAdded(displayId: Int) = onDisplayStateChanged()
        override fun onDisplayRemoved(displayId: Int) = onDisplayStateChanged()
    }

    private val powerSaverReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context, intent: Intent) {
            if (intent.action == PowerManager.ACTION_POWER_SAVE_MODE_CHANGED) onDisplayStateChanged()
        }
    }

    init {
        channel.setMethodCallHandler { call, result ->
            when (call.method) {
                "getDisplayState" -> result.success(displayState())
                "requestHz" -> when (val hz = call.arguments as? Int) {
                    0, 60, 120 -> {
                        requestedHz = hz
                        applyRequest()
                        result.success(null)
                    }
                    else -> result.error("invalid_hz", "Expected 0, 60, or 120", null)
                }
                else -> result.notImplemented()
            }
        }
        displayEvents.setStreamHandler(object : EventChannel.StreamHandler {
            override fun onListen(arguments: Any?, events: EventChannel.EventSink) {
                stopObserving()
                eventSink = events
                registerDisplayListener()
                registerPowerSaverReceiver()
                onDisplayStateChanged()
            }

            override fun onCancel(arguments: Any?) = stopObserving()
        })
    }

    private fun registerDisplayListener() {
        if (Build.VERSION.SDK_INT >= 36) {
            displayManager.registerDisplayListener(
                activity.mainExecutor,
                DisplayManager.EVENT_TYPE_DISPLAY_ADDED or
                    DisplayManager.EVENT_TYPE_DISPLAY_REMOVED or
                    DisplayManager.EVENT_TYPE_DISPLAY_CHANGED or
                    DisplayManager.EVENT_TYPE_DISPLAY_REFRESH_RATE,
                displayListener,
            )
        } else {
            displayManager.registerDisplayListener(displayListener, Handler(Looper.getMainLooper()))
        }
    }

    @Suppress("DEPRECATION")
    private fun registerPowerSaverReceiver() {
        val filter = IntentFilter(PowerManager.ACTION_POWER_SAVE_MODE_CHANGED)
        if (Build.VERSION.SDK_INT >= 33) {
            activity.registerReceiver(powerSaverReceiver, filter, Context.RECEIVER_NOT_EXPORTED)
        } else {
            activity.registerReceiver(powerSaverReceiver, filter)
        }
    }

    private fun stopObserving() {
        if (eventSink == null) return
        eventSink = null
        lastState = null
        activity.unregisterReceiver(powerSaverReceiver)
        displayManager.unregisterDisplayListener(displayListener)
    }

    @Suppress("DEPRECATION")
    private fun currentDisplay(): Display? = if (Build.VERSION.SDK_INT >= 30) {
        activity.display
    } else {
        activity.windowManager.defaultDisplay
    }

    private fun displayState(): Map<String, Any?> = mapOf(
        "refreshRate" to currentDisplay()?.refreshRate?.toDouble(),
        "powerSaver" to powerManager.isPowerSaveMode,
    )

    private fun onDisplayStateChanged() {
        val sink = eventSink ?: return
        val state = displayState()
        if (state != lastState) {
            lastState = state
            sink.success(state)
        }
        applyRequest()
    }

    private fun applyRequest() {
        val window = activity.window
        // Leave the display to the OS in Battery Saver. Exiting it re-applies
        // the saved window request, not the currently observed display rate.
        val hz = if (powerManager.isPowerSaveMode) 0 else requestedHz
        val display = if (hz == 0) null else currentDisplay()
        val current = display?.mode
        val modeId = if (display == null || current == null) 0 else {
            // Only change refresh rate, never physical resolution. Also avoid
            // requesting a mode above the selected target on 90/144 Hz panels.
            display.supportedModes.asSequence()
                .filter { it.physicalWidth == current.physicalWidth &&
                    it.physicalHeight == current.physicalHeight && it.refreshRate <= hz + 0.1f }
                .maxByOrNull { it.refreshRate }?.modeId ?: 0
        }
        val attributes = window.attributes
        if (attributes.preferredDisplayModeId == modeId) return
        attributes.preferredDisplayModeId = modeId
        window.attributes = attributes
    }

    fun detach() {
        stopObserving()
        displayEvents.setStreamHandler(null)
        requestedHz = 0
        applyRequest()
        channel.setMethodCallHandler(null)
    }
}
