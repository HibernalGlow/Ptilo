package org.ptilo.core.application

import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import org.ptilo.core.contracts.FileOutputInfo
import org.ptilo.core.domain.PixivIllust
import org.ptilo.core.domain.PlatformFileSystem
import org.ptilo.core.domain.PtiloSettings
import org.ptilo.core.domain.download.Author
import org.ptilo.core.domain.download.ItemMeta
import org.ptilo.core.domain.download.OverwritePolicy
import org.ptilo.core.domain.download.planIllustrationCaptionPath

internal class IllustrationCaptionExports(private val fileSystem: PlatformFileSystem) {
    private val writeLock = Mutex()

    suspend fun export(
        illust: PixivIllust,
        settings: PtiloSettings,
        outputDir: String?,
        manual: Boolean = false,
    ): FileOutputInfo? {
        if (!manual && (!settings.autoExportIllustCaption || illust.type !in autoExportTypes)) return null
        val caption = shaftCleanCaption(illust.caption).trim()
        if (caption.isBlank() || (!manual && caption.length < settings.autoExportCaptionMinLength.coerceAtLeast(1))) {
            return null
        }
        val overwrite = settings.downloadOverwritePolicy
        val item = ItemMeta(id = illust.id, title = illust.title, author = Author(illust.user.id, illust.user.name))
        return writeLock.withLock {
            onDownloadPathIo {
                val dir = illustrationDownloadRoot(settings, outputDir, fileSystem)
                val plan = planIllustrationCaptionPath(item, overwrite) { relativePath ->
                    fileSystem.exists(fileSystem.joinPath(dir, relativePath))
                }
                val path = fileSystem.joinPath(dir, plan.relativePath)
                val size = if (plan.skip) {
                    fileSystem.fileSize(path)
                } else {
                    writeIllustrationCaption(path, shaftCaptionText(illust, caption), overwrite == OverwritePolicy.Replace)
                }
                FileOutputInfo(path, "txt", size)
            }
        }
    }

    private companion object {
        val autoExportTypes = setOf("illust", "manga")
    }
}

internal fun illustrationDownloadRoot(settings: PtiloSettings, outputDir: String?, fs: PlatformFileSystem): String =
    outputDir?.takeIf { it.isNotBlank() }
        ?: settings.illustPath.takeIf { it.isNotBlank() }
        ?: settings.desktopDownloadDir.takeIf { it.isNotBlank() }
        ?: fs.defaultDownloadsDir()

internal expect fun writeIllustrationCaption(path: String, text: String, replace: Boolean): Long
