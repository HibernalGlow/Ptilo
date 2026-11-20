package org.ptilo.core.application

import org.ptilo.core.contracts.ErrorCode
import org.ptilo.core.contracts.MutedTagDto
import org.ptilo.core.contracts.MutedUserDto
import org.ptilo.core.contracts.MutedWorkDto
import org.ptilo.core.contracts.PtiloMeta
import org.ptilo.core.contracts.PtiloResponse

/**
 * 屏蔽系统（Mute System）相关的 Use Cases：屏蔽标签、画师、作品及状态判定。
 */
fun PixivUseCases.addMuteTag(tag: String): PtiloResponse<Map<String, String>> {
    val cleanTag = tag.trim()
    if (cleanTag.isBlank()) {
        return PtiloResponse.failure(ErrorCode.INVALID_ARGUMENT, "屏蔽标签名不能为空")
    }
    val repo = muteRepository ?: return PtiloResponse.failure(ErrorCode.INTERNAL_ERROR, "MuteRepository 未配置")
    repo.addMuteTag(cleanTag)
    return PtiloResponse.success(
        data = mapOf("tag" to cleanTag, "status" to "muted"),
        meta = PtiloMeta(command = "mute.tag.add")
    )
}

fun PixivUseCases.removeMuteTag(tag: String): PtiloResponse<Map<String, String>> {
    val cleanTag = tag.trim()
    val repo = muteRepository ?: return PtiloResponse.failure(ErrorCode.INTERNAL_ERROR, "MuteRepository 未配置")
    val removed = repo.removeMuteTag(cleanTag)
    return PtiloResponse.success(
        data = mapOf("tag" to cleanTag, "status" to if (removed) "unmuted" else "not_found"),
        meta = PtiloMeta(command = "mute.tag.remove")
    )
}

fun PixivUseCases.getMutedTags(): PtiloResponse<List<MutedTagDto>> {
    val repo = muteRepository ?: return PtiloResponse.failure(ErrorCode.INTERNAL_ERROR, "MuteRepository 未配置")
    val list = repo.getMutedTags().map { MutedTagDto(it.tagName, it.createdAt) }
    return PtiloResponse.success(data = list, meta = PtiloMeta(command = "mute.tag.list"))
}

fun PixivUseCases.isMuted(
    workId: Long? = null,
    userId: Long? = null,
    tags: List<String> = emptyList(),
    workType: String = "illust"
): PtiloResponse<Boolean> {
    val repo = muteRepository ?: return PtiloResponse.success(false)
    if (workId != null && repo.isWorkMuted(workId, workType)) {
        return PtiloResponse.success(true)
    }
    if (userId != null && repo.isUserMuted(userId)) {
        return PtiloResponse.success(true)
    }
    if (tags.any { repo.isTagMuted(it) }) {
        return PtiloResponse.success(true)
    }
    return PtiloResponse.success(false)
}

fun PixivUseCases.addMuteUser(userId: Long, userName: String = ""): PtiloResponse<Map<String, String>> {
    if (userId <= 0L) {
        return PtiloResponse.failure(ErrorCode.INVALID_ARGUMENT, "无效的画师 ID: $userId")
    }
    val repo = muteRepository ?: return PtiloResponse.failure(ErrorCode.INTERNAL_ERROR, "MuteRepository 未配置")
    repo.addMuteUser(userId, userName)
    return PtiloResponse.success(
        data = mapOf("userId" to userId.toString(), "userName" to userName, "status" to "muted"),
        meta = PtiloMeta(command = "mute.user.add")
    )
}

fun PixivUseCases.removeMuteUser(userId: Long): PtiloResponse<Map<String, String>> {
    val repo = muteRepository ?: return PtiloResponse.failure(ErrorCode.INTERNAL_ERROR, "MuteRepository 未配置")
    val removed = repo.removeMuteUser(userId)
    return PtiloResponse.success(
        data = mapOf("userId" to userId.toString(), "status" to if (removed) "unmuted" else "not_found"),
        meta = PtiloMeta(command = "mute.user.remove")
    )
}

fun PixivUseCases.getMutedUsers(): PtiloResponse<List<MutedUserDto>> {
    val repo = muteRepository ?: return PtiloResponse.failure(ErrorCode.INTERNAL_ERROR, "MuteRepository 未配置")
    val list = repo.getMutedUsers().map { MutedUserDto(it.userId, it.userName, it.createdAt) }
    return PtiloResponse.success(data = list, meta = PtiloMeta(command = "mute.user.list"))
}

fun PixivUseCases.addMuteWork(workId: Long, workType: String = "illust", title: String = ""): PtiloResponse<Map<String, String>> {
    if (workId <= 0L) {
        return PtiloResponse.failure(ErrorCode.INVALID_ARGUMENT, "无效的作品 ID: $workId")
    }
    val repo = muteRepository ?: return PtiloResponse.failure(ErrorCode.INTERNAL_ERROR, "MuteRepository 未配置")
    repo.addMuteWork(workId, workType, title)
    return PtiloResponse.success(
        data = mapOf("workId" to workId.toString(), "workType" to workType, "status" to "muted"),
        meta = PtiloMeta(command = "mute.work.add")
    )
}

fun PixivUseCases.removeMuteWork(workId: Long, workType: String = "illust"): PtiloResponse<Map<String, String>> {
    val repo = muteRepository ?: return PtiloResponse.failure(ErrorCode.INTERNAL_ERROR, "MuteRepository 未配置")
    val removed = repo.removeMuteWork(workId, workType)
    return PtiloResponse.success(
        data = mapOf("workId" to workId.toString(), "workType" to workType, "status" to if (removed) "unmuted" else "not_found"),
        meta = PtiloMeta(command = "mute.work.remove")
    )
}

fun PixivUseCases.getMutedWorks(workType: String? = null): PtiloResponse<List<MutedWorkDto>> {
    val repo = muteRepository ?: return PtiloResponse.failure(ErrorCode.INTERNAL_ERROR, "MuteRepository 未配置")
    val list = repo.getMutedWorks(workType).map { MutedWorkDto(it.workId, it.workType, it.title, it.createdAt) }
    return PtiloResponse.success(data = list, meta = PtiloMeta(command = "mute.work.list"))
}
