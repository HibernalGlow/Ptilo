package org.nsh07.pomodoro

import org.ptilo.core.domain.PtiloFaultRegistry
import org.ptilo.core.domain.PtiloFeatureFault
import java.awt.AWTEvent
import java.awt.EventQueue
import java.awt.Toolkit
import java.io.File
import java.time.Instant

/**
 * 桌面端全局故障隔离护栏：
 * - 拦截 AWT EDT 上的未捕获 UI/组合/布局异常，自动将当前活跃功能隔离为降级卡片而不让主窗口闪退；
 * - 拦截后台线程未捕获异常并持久化崩溃日志至 `~/.ptilo/crash-reports/`，方便溯源定位。
 */
object PtiloDesktopCrashGuard {
    @Volatile
    private var installed = false

    fun install() {
        if (installed) return
        installed = true

        PtiloFaultRegistry.onPersistFault = ::persistFault

        val previousHandler = Thread.getDefaultUncaughtExceptionHandler()
        Thread.setDefaultUncaughtExceptionHandler { thread, throwable ->
            if (throwable is VirtualMachineError) {
                previousHandler?.uncaughtException(thread, throwable)
                return@setDefaultUncaughtExceptionHandler
            }
            val isEdt = thread.name.startsWith("AWT-EventQueue")
            PtiloFaultRegistry.recordActiveFeatureFault(throwable, quarantine = isEdt)
            System.err.println("[PtiloDesktopCrashGuard] Caught on ${thread.name}: ${throwable.message}")
            throwable.printStackTrace(System.err)
        }

        runCatching {
            val toolkitQueue = Toolkit.getDefaultToolkit().systemEventQueue
            toolkitQueue.push(object : EventQueue() {
                override fun dispatchEvent(event: AWTEvent) {
                    try {
                        super.dispatchEvent(event)
                    } catch (e: VirtualMachineError) {
                        throw e
                    } catch (t: Throwable) {
                        PtiloFaultRegistry.recordActiveFeatureFault(t, quarantine = true)
                        System.err.println("[PtiloDesktopCrashGuard] Isolated EDT fault: ${t.message}")
                        t.printStackTrace(System.err)
                    }
                }
            })
        }
    }

    private fun persistFault(fault: PtiloFeatureFault) {
        runCatching {
            val dir = File(System.getProperty("user.home"), ".ptilo/crash-reports").apply { mkdirs() }
            val report = buildString {
                appendLine("timestamp=${Instant.ofEpochMilli(fault.timestampMs)}")
                appendLine("featureId=${fault.featureId}")
                appendLine("featureTitle=${fault.featureTitle}")
                appendLine("quarantined=${fault.quarantined}")
                appendLine("causeClass=${fault.causeClass}")
                appendLine("message=${fault.message}")
                appendLine("--- stacktrace ---")
                appendLine(fault.stackTrace)
            }
            File(dir, "latest-crash.log").writeText(report)
            File(dir, "crash-${fault.timestampMs}.log").writeText(report)
        }
    }
}
