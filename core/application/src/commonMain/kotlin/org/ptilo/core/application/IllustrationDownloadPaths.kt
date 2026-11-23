package org.ptilo.core.application

import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import org.ptilo.core.domain.PixivIllust
import org.ptilo.core.domain.PlatformFileSystem
import org.ptilo.core.domain.PtiloSettings
import org.ptilo.core.domain.download.DownloadPathContext
import org.ptilo.core.domain.download.DownloadPathPlanner
import org.ptilo.core.domain.download.OverwritePolicy

internal data class IllustrationDownloadPage(val url: String, val index: Int) {
    val extension: String = url.substringBefore('?').substringBefore('#').substringAfterLast('/')
        .substringAfterLast('.', "jpg").takeIf { it.length in 1..8 && it.all(Char::isLetterOrDigit) } ?: "jpg"
}

internal data class IllustrationDestination(val path: String, val skip: Boolean)

internal class IllustrationDownloadPaths(private val fileSystem: PlatformFileSystem) {
    private val lock = Mutex()
    private val inFlight = mutableMapOf<String, CompletableDeferred<Unit>>()

    fun canonicalPath(settings: PtiloSettings, illust: PixivIllust, rootDir: String, page: IllustrationDownloadPage): String =
        plan(settings, illust, rootDir, page, OverwritePolicy.Replace).path

    suspend fun <T> withDestination(
        settings: PtiloSettings,
        illust: PixivIllust,
        rootDir: String,
        page: IllustrationDownloadPage,
        action: suspend (IllustrationDestination) -> T,
    ): T {
        while (true) {
            val (destination, pending) = lock.withLock {
                val next = onDownloadPathIo {
                    plan(settings, illust, rootDir, page, settings.downloadOverwritePolicy) { path ->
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
                onDownloadPathIo {
                    fileSystem.parentPath(destination.path)?.let(fileSystem::ensureDirectory)
                }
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
        rootDir: String,
        page: IllustrationDownloadPage,
        policy: OverwritePolicy,
        exists: (String) -> Boolean = { false },
    ): IllustrationDestination {
        val context = DownloadPathContext.fromIllust(illust = illust, page = page.index)
        val planned = DownloadPathPlanner.plan(
            settings = settings.download,
            context = context,
            extension = page.extension,
            overwrite = policy,
            exists = { exists(fileSystem.joinPath(rootDir, it)) },
        )
        return IllustrationDestination(fileSystem.joinPath(rootDir, planned.relativePath), planned.skip)
    }
}

internal expect suspend fun <T> onDownloadPathIo(operation: () -> T): T
