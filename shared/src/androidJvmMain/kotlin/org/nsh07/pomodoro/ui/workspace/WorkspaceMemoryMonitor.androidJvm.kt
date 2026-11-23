package org.nsh07.pomodoro.ui.workspace

internal actual fun readPlatformMemorySnapshot(): WorkspaceMemorySnapshot? {
    val runtime = Runtime.getRuntime()
    val maxBytes = runtime.maxMemory()
    if (maxBytes <= 0L || maxBytes == Long.MAX_VALUE) return null
    val usedBytes = (runtime.totalMemory() - runtime.freeMemory()).coerceAtLeast(0L)
    return WorkspaceMemorySnapshot(usedBytes = usedBytes, maxBytes = maxBytes)
}
