package org.ptilo.core.domain.download

data class IllustDownloadPath(val relativePath: String, val skip: Boolean)

/** Shaft owns the destination decision. The caller still owns file transfer and persistence. */
expect fun planIllustDownloadPath(
    template: String,
    meta: ItemMeta,
    extension: String,
    numbering: PageNumbering = PageNumbering(),
    overwrite: OverwritePolicy = OverwritePolicy.Replace,
    exists: (String) -> Boolean = { false },
): IllustDownloadPath
