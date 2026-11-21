package org.ptilo.core.domain.download

import ceui.pixiv.download.Downloads
import ceui.pixiv.download.backend.StorageBackend
import ceui.pixiv.download.config.BucketDefaults
import ceui.pixiv.download.config.DownloadConfig
import ceui.pixiv.download.config.StorageChoice
import ceui.pixiv.download.model.Bucket
import ceui.pixiv.download.model.DownloadItem
import ceui.pixiv.download.model.RelativePath
import ceui.pixiv.download.sanitize.FsSanitizer
import ceui.pixiv.download.config.OverwritePolicy as ShaftOverwritePolicy
import ceui.pixiv.download.template.DefaultTemplates as ShaftDefaultTemplates

actual fun planIllustDownloadPath(
    template: String,
    meta: ItemMeta,
    extension: String,
    numbering: PageNumbering,
    overwrite: OverwritePolicy,
    exists: (String) -> Boolean,
): IllustDownloadPath = planDownload(
    item = DownloadItem(Bucket.Illust, extension, "image/$extension", "", meta.toShaft()),
    template = template,
    numbering = numbering,
    overwrite = overwrite,
    exists = exists,
)

actual fun planIllustrationCaptionPath(
    meta: ItemMeta,
    overwrite: OverwritePolicy,
    exists: (String) -> Boolean,
): IllustDownloadPath = planDownload(
    item = DownloadItem(Bucket.Caption, "txt", "text/plain", "", meta.toShaft()),
    template = ShaftDefaultTemplates.CAPTION,
    numbering = PageNumbering(),
    overwrite = overwrite,
    exists = exists,
)

private fun planDownload(
    item: DownloadItem,
    template: String,
    numbering: PageNumbering,
    overwrite: OverwritePolicy,
    exists: (String) -> Boolean,
): IllustDownloadPath {
    val config = DownloadConfig(
        defaults = BucketDefaults(template, StorageChoice.LocalDirectory, ShaftOverwritePolicy.valueOf(overwrite.name)),
        pageIndexFrom1 = numbering.indexFrom1,
        padPageNumber = numbering.padded,
    )
    val backend = LocalPathProbe(exists)
    val planner = Downloads(
        configProvider = { config },
        backendFactory = { backend },
        preparePath = { download, path -> path.withLegacyExtension(download.ext) },
    )
    val plan = planner.plan(item)
    return IllustDownloadPath(plan.path.joinTo(), plan.skip)
}

private fun RelativePath.withLegacyExtension(extension: String): RelativePath {
    if (extension.isEmpty() || filename.endsWith(".$extension", ignoreCase = true)) return this
    val name = FsSanitizer.cleanSegment("$filename.$extension", preserveExtension = true)
    return RelativePath(directory + name)
}

private class LocalPathProbe(private val pathExists: (String) -> Boolean) : StorageBackend {
    override val isContentScheme = false
    override fun exists(relPath: RelativePath): Boolean = pathExists(relPath.joinTo())
    override fun open(relPath: RelativePath, mime: String): Nothing = error("Destination planning cannot write files")
    override fun delete(relPath: RelativePath): Nothing = error("Destination planning cannot delete files")
}
