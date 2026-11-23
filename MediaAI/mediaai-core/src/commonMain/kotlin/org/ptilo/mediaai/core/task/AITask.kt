package org.ptilo.mediaai.core.task

import kotlinx.serialization.Serializable

@Serializable
enum class TaskState {
    IDLE,
    RUNNING,
    SUCCEEDED,
    FAILED,
    CANCELLED
}

@Serializable
data class TaskProgress(
    val current: Float,
    val total: Float = 1f,
    val stage: String = "",
    val etaSeconds: Float = 0f
) {
    val percentage: Float
        get() = if (total > 0f) (current / total).coerceIn(0f, 1f) else 0f
}

interface AITask<T> {
    val id: String
    val name: String
    suspend fun execute(onProgress: (TaskProgress) -> Unit = {}): Result<T>
}
