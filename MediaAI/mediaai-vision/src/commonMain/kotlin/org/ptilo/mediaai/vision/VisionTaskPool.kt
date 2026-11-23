package org.ptilo.mediaai.vision

import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import org.ptilo.mediaai.core.task.AITask
import org.ptilo.mediaai.core.task.TaskProgress

class VisionTaskPool(
    maxConcurrentGpuTasks: Int = 1
) {
    private val semaphore = Semaphore(maxConcurrentGpuTasks)

    suspend fun <T> runTask(
        task: AITask<T>,
        onProgress: (TaskProgress) -> Unit = {}
    ): Result<T> = semaphore.withPermit {
        task.execute(onProgress)
    }
}
