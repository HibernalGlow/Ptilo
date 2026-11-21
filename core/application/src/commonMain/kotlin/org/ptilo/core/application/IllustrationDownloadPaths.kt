package org.ptilo.core.application

import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import org.ptilo.core.domain.PixivIllust
import org.ptilo.core.domain.PlatformFileSystem
import org.ptilo.core.domain.PtiloSettings
import org.ptilo.core.domain.download.Author
import org.ptilo.core.domain.download.Flag
import org.ptilo.core.domain.download.ItemMeta
import org.ptilo.core.domain.download.OverwritePolicy
import org.ptilo.core.domain.download.PageNumbering
import org.ptilo.core.domain.download.planIllustDownloadPath

internal data class IllustrationDownloadPage(val url: String, val index: Int) {
    val extension: String = url.substringBefore('?').substringBefore('#').substringAfterLast('/')
        .substringAfterLast('.', "jpg").takeIf { it.length in 1..8 && it.all(Char::isLetterOrDigit) } ?: "jpg"
}

internal data class IllustrationDestination(val path: String, val skip: Boolean)

internal class IllustrationDownloadPaths(private val fileSystem: PlatformFileSystem) {
    private val lock = Mutex()
    private val inFlight = mutableMapOf<String, CompletableDeferred<Unit>>()

    fun canonicalPath(settings: PtiloSettings, illust: PixivIllust, dir: String, page: IllustrationDownloadPage): String =
        plan(settings, illust, dir, page, OverwritePolicy.Replace).path

    suspend fun <T> withDestination(
        settings: PtiloSettings,
        illust: PixivIllust,
        dir: String,
        page: IllustrationDownloadPage,
        action: suspend (IllustrationDestination) -> T,
    ): T {
        while (true) {
            val (destination, pending) = lock.withLock {
                val next = onDownloadPathIo {
                    plan(settings, illust, dir, page, settings.downloadOverwritePolicy) { path ->
                        fileSystem.exists(path) ||
                            (settings.downloadOverwritePolicy == OverwritePolicy.Rename && path in inFlight)
                    }
                }
                val existing = inFlight[next.path]
                if (existing == null) inFlight[next.path] = CompletableDeferred()
                next to existing
            }
            if (pending != null) {
                pending.await()
                continue
            }
            try {
                return action(destination)
            } finally {
                withContext(NonCancellable) {
                    lock.withLock { inFlight.remove(destination.path)?.complete(Unit) }
                }
            }
        }
    }

    private fun plan(
        settings: PtiloSettings,
        illust: PixivIllust,
        dir: String,
        page: IllustrationDownloadPage,
        policy: OverwritePolicy,
        exists: (String) -> Boolean = { false },
    ): IllustrationDestination {
        val item = ItemMeta(
            id = illust.id,
            title = illust.title.replace(Regex("[\\\\/:*?\"<>|]"), "_").ifBlank { "illust_${illust.id}" },
            author = Author(illust.user.id, illust.user.name),
            page = page.index,
            totalPages = illust.pageUrls.size,
            width = illust.width.takeIf { it > 0 },
            height = illust.height.takeIf { it > 0 },
            flags = buildSet {
                if (illust.isR18) add(Flag.R18)
                if (illust.isAi) add(Flag.AI)
                if (illust.seriesTitle != null) add(Flag.Series)
            },
            seriesTitle = illust.seriesTitle,
        )
        val planned = planIllustDownloadPath(
            template = settings.fileNameTemplate,
            meta = item,
            extension = page.extension,
            numbering = PageNumbering(settings.downloadPageIndexFrom1, settings.downloadPadPageNumber),
            overwrite = policy,
            exists = { exists(fileSystem.joinPath(dir, it)) },
        )
        return IllustrationDestination(fileSystem.joinPath(dir, planned.relativePath), planned.skip)
    }
}

internal expect suspend fun <T> onDownloadPathIo(operation: () -> T): T
