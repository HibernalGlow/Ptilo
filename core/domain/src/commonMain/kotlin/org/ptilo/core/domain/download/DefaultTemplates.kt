package org.ptilo.core.domain.download

/**
 * 每个 [Bucket] 的出厂模板。这是唯一写入目录约定的地方——其余逻辑都读
 * [DownloadConfig]。
 *
 * 移植自上游 `ceui.pixiv.download.template.DefaultTemplates`。默认值沿用 Shaft
 * 4.5.8 之前的旧路径/文件名格式，让升级用户的旧文件被新系统识别为「已下载」，
 * 而不是全部显示为「重新下载」。
 */
object DefaultTemplates {

    const val ILLUST = "ShaftImages/{title}_{id}[?p>1:_p{page}].{ext}"
    const val UGOIRA = "ShaftImages/{title}_{id}.gif"
    const val UGOIRA_ZIP = "ShaftImages/{title}_{id}.zip"
    const val UGOIRA_GIF = "ShaftImages/{title}_{id}.gif"
    const val UGOIRA_MP4 = "ShaftImages/{title}_{id}.mp4"
    const val NOVEL = "ShaftNovels/{title}_ID{id}.txt"
    const val NOVEL_SERIES = "Shaft/Novels/NovelSeries_{id}_Chapter_1~{chapters}_{series}.{ext}"
    const val CAPTION = "ShaftDescriptions/{title}_{id}.txt"
    const val BACKUP = "ShaftBackups/{title}_{created:yyyyMMdd_HHmmss}.json"
    const val LOG = "Shaft/Logs/{created:yyyyMMdd_HHmmss}.txt"
    const val TEMP = "ugoira/{id}/{title} {id}.{ext}"

    val SOURCES: Map<Bucket, String> = mapOf(
        Bucket.Illust to ILLUST,
        Bucket.Ugoira to UGOIRA,
        Bucket.UgoiraZip to UGOIRA_ZIP,
        Bucket.UgoiraGif to UGOIRA_GIF,
        Bucket.UgoiraMp4 to UGOIRA_MP4,
        Bucket.Novel to NOVEL,
        Bucket.NovelSeries to NOVEL_SERIES,
        Bucket.Caption to CAPTION,
        Bucket.Backup to BACKUP,
        Bucket.Log to LOG,
        Bucket.TempCache to TEMP,
    )

    fun compileAll(): Map<Bucket, Template> =
        SOURCES.mapValues { Template.compile(it.value) }
}
