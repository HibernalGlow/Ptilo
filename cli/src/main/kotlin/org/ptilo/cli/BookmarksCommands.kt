package org.ptilo.cli

import com.github.ajalt.clikt.core.CliktCommand
import com.github.ajalt.clikt.core.Context
import com.github.ajalt.clikt.core.requireObject
import com.github.ajalt.clikt.parameters.arguments.argument
import com.github.ajalt.clikt.parameters.options.default
import com.github.ajalt.clikt.parameters.options.option
import com.github.ajalt.clikt.parameters.types.int
import com.github.ajalt.clikt.parameters.types.long
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.builtins.MapSerializer
import kotlinx.serialization.builtins.serializer
import org.ptilo.core.application.addBookmarkWithTags
import org.ptilo.core.application.getAllIllustBookmarkTags
import org.ptilo.core.application.getAllNovelBookmarkTags
import org.ptilo.core.application.getWorkBookmarkTags
import org.ptilo.core.application.listBookmarksByTag
import org.ptilo.core.application.listNovelBookmarksByTag
import org.ptilo.core.application.migrateBookmarkTag
import org.ptilo.core.contracts.BookmarkTagDto
import org.ptilo.core.contracts.BookmarkTagMigrationResultDto
import org.ptilo.core.contracts.ErrorCode
import org.ptilo.core.contracts.IllustSummaryDto
import org.ptilo.core.contracts.NovelSummaryDto
import org.ptilo.core.contracts.PagedResult
import org.ptilo.core.contracts.PtiloResponse

class BookmarksCommand : CliktCommand(name = "bookmarks") {
    override fun help(context: Context) = "管理 Pixiv 收藏"
    override fun run() = Unit
}

class BookmarksListCommand : CliktCommand(name = "list") {
    private val rt by requireObject<CliRuntime>()
    private val limit by option("--limit").int().default(20)
    private val tag by option("--tag", help = "按收藏标签筛选")
    private val type by option("--type", help = "illust 或 novel").default("illust")
    private val restrict by option("--restrict", help = "public 或 private")
    override fun run() = runBlocking {
        if (type == "novel") {
            val response = if (tag != null) {
                rt.pixiv.listNovelBookmarksByTag(tag!!, restrict, limit)
            } else {
                rt.pixiv.listNovelBookmarks(limit)
            }
            rt.emit(response, PagedResult.serializer(NovelSummaryDto.serializer())) { page ->
                page.items.joinToString("\n") { "#${it.id} | ${it.title} | by ${it.authorName}" }
            }
        } else {
            val response = if (tag != null) {
                rt.pixiv.listBookmarksByTag(tag!!, restrict, limit)
            } else {
                rt.pixiv.listBookmarks(limit)
            }
            rt.emit(response, PagedResult.serializer(IllustSummaryDto.serializer())) { page ->
                page.items.joinToString("\n") { "#${it.id} | ${it.title} | by ${it.authorName}" }
            }
        }
    }
}

class BookmarksTagsCommand : CliktCommand(name = "tags") {
    private val rt by requireObject<CliRuntime>()
    private val type by option("--type", help = "illust 或 novel").default("illust")
    private val restrict by option("--restrict", help = "public 或 private").default("public")
    private val workId by option("--work", help = "查看指定作品当前已勾选的收藏标签").long()
    override fun run() = runBlocking {
        if (workId != null) {
            rt.emit(rt.pixiv.getWorkBookmarkTags(workId!!), ListSerializer(BookmarkTagDto.serializer())) { tags ->
                tags.joinToString("\n") { "${it.name}${if (it.isRegistered) " ✓" else ""}" }
            }
            return@runBlocking
        }
        val response = if (type == "novel") {
            rt.pixiv.getAllNovelBookmarkTags(restrict)
        } else {
            rt.pixiv.getAllIllustBookmarkTags(restrict)
        }
        rt.emit(response, PagedResult.serializer(BookmarkTagDto.serializer())) { page ->
            page.items.joinToString("\n") { "${it.name} (${it.count})" }
        }
    }
}

class BookmarksTagCommand : CliktCommand(name = "tag") {
    override fun help(context: Context) = "批量重命名或删除收藏标签"
    override fun run() = Unit
}

private fun requireConfirmation(rt: CliRuntime): PtiloResponse<BookmarkTagMigrationResultDto>? =
    if (rt.yes) null
    else PtiloResponse.failure(ErrorCode.INVALID_ARGUMENT, "批量修改收藏标签会影响大量作品，请追加 --yes 确认")

private fun migrationSummary(result: BookmarkTagMigrationResultDto): String = buildString {
    append("${result.operation} '${result.tag}'")
    if (result.newTag != null) append(" -> '${result.newTag}'")
    append(": scanned=${result.scanned}, updated=${result.updated}, failed=${result.failed}")
    if (result.cancelled) append(", cancelled=true")
    if (result.failures.isNotEmpty()) append("\n").append(result.failures.joinToString("\n"))
}

class BookmarksTagRenameCommand : CliktCommand(name = "rename") {
    private val rt by requireObject<CliRuntime>()
    private val oldTag by argument(help = "原收藏标签名")
    private val newTag by argument(help = "新收藏标签名")
    private val type by option("--type", help = "illust、novel 或 all").default("all")
    private val restrict by option("--restrict", help = "public、private 或省略表示两者")
    private val delayMs by option("--delay-ms", help = "每次写入后的节流毫秒数").long().default(0L)
    override fun run() = runBlocking {
        requireConfirmation(rt)?.let {
            rt.emit(it, BookmarkTagMigrationResultDto.serializer()) { "" }
            return@runBlocking
        }
        val response = rt.pixiv.migrateBookmarkTag(
            tag = oldTag,
            newTag = newTag,
            restrict = restrict,
            workType = type,
            requestDelayMs = delayMs
        )
        rt.emit(response, BookmarkTagMigrationResultDto.serializer(), ::migrationSummary)
    }
}

class BookmarksTagDeleteCommand : CliktCommand(name = "delete") {
    private val rt by requireObject<CliRuntime>()
    private val tag by argument(help = "要删除的收藏标签名")
    private val type by option("--type", help = "illust、novel 或 all").default("all")
    private val restrict by option("--restrict", help = "public、private 或省略表示两者")
    private val delayMs by option("--delay-ms", help = "每次写入后的节流毫秒数").long().default(0L)
    override fun run() = runBlocking {
        requireConfirmation(rt)?.let {
            rt.emit(it, BookmarkTagMigrationResultDto.serializer()) { "" }
            return@runBlocking
        }
        val response = rt.pixiv.migrateBookmarkTag(
            tag = tag,
            restrict = restrict,
            workType = type,
            requestDelayMs = delayMs
        )
        rt.emit(response, BookmarkTagMigrationResultDto.serializer(), ::migrationSummary)
    }
}

class BookmarksAddCommand : CliktCommand(name = "add") {
    private val rt by requireObject<CliRuntime>()
    private val illustId by argument(help = "插画 ID").long()
    private val restrict by option("--restrict").default("public")
    private val tags by option("--tags", help = "逗号分隔的收藏标签；提供时覆盖该作品现有标签")
    override fun run() = runBlocking {
        val parsedTags = tags?.split(",")?.map { it.trim() }?.filter { it.isNotEmpty() }.orEmpty()
        val response = if (tags != null) {
            rt.pixiv.addBookmarkWithTags(illustId, restrict = restrict, tags = parsedTags)
        } else {
            rt.pixiv.addBookmark(illustId, restrict)
        }
        rt.emit(response, MapSerializer(String.serializer(), String.serializer())) {
            "已收藏插画 #$illustId ($restrict)${if (tags != null) " tags=${parsedTags.joinToString("|")}" else ""}"
        }
    }
}

class BookmarksRemoveCommand : CliktCommand(name = "remove") {
    private val rt by requireObject<CliRuntime>()
    private val illustId by argument(help = "插画 ID").long()
    override fun run() = runBlocking {
        rt.emit(rt.pixiv.removeBookmark(illustId), MapSerializer(String.serializer(), String.serializer())) {
            "已取消收藏插画 #$illustId"
        }
    }
}
