package org.ptilo.cli

import com.github.ajalt.clikt.core.CliktCommand
import com.github.ajalt.clikt.core.Context
import com.github.ajalt.clikt.core.requireObject
import com.github.ajalt.clikt.parameters.options.default
import com.github.ajalt.clikt.parameters.options.flag
import com.github.ajalt.clikt.parameters.options.option
import com.github.ajalt.clikt.parameters.types.choice
import com.github.ajalt.clikt.parameters.types.long
import io.github.vinceglb.filekit.FileKit
import io.github.vinceglb.filekit.databasesDir
import io.github.vinceglb.filekit.path
import java.io.File
import java.sql.DriverManager
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.builtins.serializer
import kotlinx.serialization.json.Json
import org.ptilo.core.application.FavoriteBookmarkSyncResult
import org.ptilo.core.application.syncFavoriteTagsToBookmarks
import org.ptilo.core.contracts.ErrorCode
import org.ptilo.core.contracts.PtiloResponse

internal fun loadDesktopFavoriteTags(database: File): List<String> {
    require(database.isFile) { "找不到桌面偏好数据库：${database.path}；可通过 --database 指定" }
    val uri = database.absoluteFile.toURI().toASCIIString()
    DriverManager.getConnection("jdbc:sqlite:$uri?mode=ro").use { connection ->
        connection.prepareStatement("SELECT value FROM string_preference WHERE `key` = ?").use { query ->
            query.setString(1, "ptilo_favorite_tags")
            query.executeQuery().use { rows ->
                if (!rows.next()) return emptyList()
                return Json.decodeFromString(ListSerializer(String.serializer()), rows.getString(1))
            }
        }
    }
}

class BookmarksTagSyncFavoritesCommand : CliktCommand(name = "sync-favorites") {
    private val rt by requireObject<CliRuntime>()
    private val database by option("--database", help = "桌面 app_database 路径（默认使用桌面端数据库）")
    private val type by option("--type", help = "作品类型").choice("all", "illust", "novel").default("all")
    private val restrict by option("--restrict", help = "收藏公开范围").choice("all", "public", "private").default("all")
    private val apply by option("--apply", help = "重新扫描并写入 Pixiv；还需在根命令添加 --yes").flag()
    private val delayMs by option("--delay-ms", help = "请求间隔（毫秒）").long().default(200L)
    override fun help(context: Context) = "将本地收藏标签按作品原始标签匹配到 Pixiv 收藏（默认仅预览）"

    override fun run() = runBlocking {
        if (apply && !rt.yes) {
            rt.emit(PtiloResponse.failure<FavoriteBookmarkSyncResult>(ErrorCode.CONFIRMATION_REQUIRED,
                "写入 Pixiv 需要同时指定根选项 --yes 和 --apply"), FavoriteBookmarkSyncResult.serializer()) { "" }
            return@runBlocking
        }
        val tags = try {
            val file = database?.let(::File) ?: run {
                FileKit.init(appId = "org.ptilo.desktop")
                File(FileKit.databasesDir.path, "app_database")
            }
            loadDesktopFavoriteTags(file)
        } catch (error: Exception) {
            rt.emit(PtiloResponse.failure<FavoriteBookmarkSyncResult>(ErrorCode.IO_ERROR,
                "读取本地收藏标签失败：${error.message}"), FavoriteBookmarkSyncResult.serializer()) { "" }
            return@runBlocking
        }
        rt.emit(rt.pixiv.syncFavoriteTagsToBookmarks(tags, type, restrict, apply, delayMs), FavoriteBookmarkSyncResult.serializer()) { result ->
            buildString {
                append(if (result.applied) "已执行" else "预览（未写入）")
                append("：扫描 ${result.scanned} 个作品，待更新 ${result.changes.size} 个，已更新 ${result.updated} 个")
                result.changes.forEach { append("\n${it.type}/${it.restrict} #${it.id} ${it.title}: +${it.addTags.joinToString(", ")}") }
                if (result.unmatchedTags.isNotEmpty()) append("\n未匹配作品的本地标签：${result.unmatchedTags.joinToString(", ")}")
                if (result.failures.isNotEmpty()) append("\n失败：\n${result.failures.joinToString("\n")}")
            }
        }
    }
}
