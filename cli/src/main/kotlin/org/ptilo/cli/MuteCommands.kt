package org.ptilo.cli

import com.github.ajalt.clikt.core.CliktCommand
import com.github.ajalt.clikt.core.Context
import com.github.ajalt.clikt.core.requireObject
import com.github.ajalt.clikt.parameters.options.option
import com.github.ajalt.clikt.parameters.types.long
import kotlinx.serialization.Serializable
import kotlinx.serialization.builtins.MapSerializer
import kotlinx.serialization.builtins.serializer
import org.ptilo.core.application.addMuteTag
import org.ptilo.core.application.addMuteUser
import org.ptilo.core.application.addMuteWork
import org.ptilo.core.application.getMutedTags
import org.ptilo.core.application.getMutedUsers
import org.ptilo.core.application.getMutedWorks
import org.ptilo.core.application.removeMuteTag
import org.ptilo.core.application.removeMuteUser
import org.ptilo.core.application.removeMuteWork
import org.ptilo.core.contracts.ErrorCode
import org.ptilo.core.contracts.MutedTagDto
import org.ptilo.core.contracts.MutedUserDto
import org.ptilo.core.contracts.MutedWorkDto
import org.ptilo.core.contracts.PtiloResponse

@Serializable
data class MuteListResultDto(
    val tags: List<MutedTagDto>,
    val users: List<MutedUserDto>,
    val works: List<MutedWorkDto>
)

class MuteCommand : CliktCommand(name = "mute") {
    override fun help(context: Context) = "本地屏蔽系统管理（支持标签、画师与特定作品屏蔽）"
    override fun run() = Unit
}

class MuteListCommand : CliktCommand(name = "list") {
    override fun help(context: Context) = "列出全部已屏蔽的标签、画师与作品"
    private val rt by requireObject<CliRuntime>()

    override fun run() {
        val tags = rt.pixiv.getMutedTags().data.orEmpty()
        val users = rt.pixiv.getMutedUsers().data.orEmpty()
        val works = rt.pixiv.getMutedWorks().data.orEmpty()
        val summary = MuteListResultDto(tags, users, works)
        rt.emit(PtiloResponse.success(summary), MuteListResultDto.serializer()) { res ->
            buildString {
                appendLine("=== 屏蔽标签 (${res.tags.size}) ===")
                if (res.tags.isEmpty()) appendLine("  (无)")
                else res.tags.forEach { appendLine("  - ${it.tagName}") }
                appendLine("=== 屏蔽画师 (${res.users.size}) ===")
                if (res.users.isEmpty()) appendLine("  (无)")
                else res.users.forEach { appendLine("  - UID ${it.userId} ${it.userName}".trimEnd()) }
                appendLine("=== 屏蔽作品 (${res.works.size}) ===")
                if (res.works.isEmpty()) appendLine("  (无)")
                else res.works.forEach { appendLine("  - #${it.workId} [${it.workType}] ${it.title}".trimEnd()) }
            }.trimEnd()
        }
    }
}

class MuteAddCommand : CliktCommand(name = "add") {
    override fun help(context: Context) = "添加屏蔽规则 (--tag <tag> | --user <uid> | --work <id>)"
    private val rt by requireObject<CliRuntime>()
    private val tag by option("--tag", help = "屏蔽标签名称")
    private val user by option("--user", help = "屏蔽画师 UID").long()
    private val work by option("--work", help = "屏蔽作品 ID").long()

    override fun run() {
        val count = listOfNotNull(tag, user, work).size
        if (count != 1) {
            rt.emit(
                PtiloResponse.failure<Map<String, String>>(
                    ErrorCode.INVALID_ARGUMENT,
                    "请指定且仅指定 --tag、--user 或 --work 其中一项"
                ),
                MapSerializer(String.serializer(), String.serializer())
            ) { "" }
            return
        }
        when {
            tag != null -> {
                rt.emit(rt.pixiv.addMuteTag(tag!!), MapSerializer(String.serializer(), String.serializer())) {
                    "已添加标签屏蔽: $tag"
                }
            }
            user != null -> {
                rt.emit(rt.pixiv.addMuteUser(user!!), MapSerializer(String.serializer(), String.serializer())) {
                    "已添加画师屏蔽: UID $user"
                }
            }
            work != null -> {
                rt.emit(rt.pixiv.addMuteWork(work!!), MapSerializer(String.serializer(), String.serializer())) {
                    "已添加作品屏蔽: ID $work"
                }
            }
        }
    }
}

class MuteRemoveCommand : CliktCommand(name = "remove") {
    override fun help(context: Context) = "移除屏蔽规则 (--tag <tag> | --user <uid> | --work <id>)"
    private val rt by requireObject<CliRuntime>()
    private val tag by option("--tag", help = "移除屏蔽的标签")
    private val user by option("--user", help = "移除屏蔽的画师 UID").long()
    private val work by option("--work", help = "移除屏蔽的作品 ID").long()

    override fun run() {
        val count = listOfNotNull(tag, user, work).size
        if (count != 1) {
            rt.emit(
                PtiloResponse.failure<Map<String, String>>(
                    ErrorCode.INVALID_ARGUMENT,
                    "请指定且仅指定 --tag、--user 或 --work 其中一项"
                ),
                MapSerializer(String.serializer(), String.serializer())
            ) { "" }
            return
        }
        when {
            tag != null -> {
                rt.emit(rt.pixiv.removeMuteTag(tag!!), MapSerializer(String.serializer(), String.serializer())) {
                    "已移除标签屏蔽: $tag"
                }
            }
            user != null -> {
                rt.emit(rt.pixiv.removeMuteUser(user!!), MapSerializer(String.serializer(), String.serializer())) {
                    "已移除画师屏蔽: UID $user"
                }
            }
            work != null -> {
                rt.emit(rt.pixiv.removeMuteWork(work!!), MapSerializer(String.serializer(), String.serializer())) {
                    "已移除作品屏蔽: ID $work"
                }
            }
        }
    }
}
