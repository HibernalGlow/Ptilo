package org.ptilo.core.domain.download

/**
 * 把（可能由用户手写的）模板 [source] 渲染成 [RelativePath]，并在模板损坏时优雅降级。
 *
 * 为什么需要：文件名渲染常常发生在不能抛异常、也没人 catch 的同步调用点。若持久化的
 * 模板含不受支持的条件（例如 `[?p<100:…]`），直接抛异常会把整个下载流程带崩。此处在
 * 任何编译/渲染失败时回退到该桶的 [DefaultTemplates] 源，等同于用户点了「重置」，保证
 * 仍能产出一个合理文件名。
 *
 * 移植自上游 `ceui.pixiv.download.template.SafeTemplateRender`。与上游的差异：上游用
 * `ConcurrentHashMap` 缓存编译结果，这里在 `commonMain` 不引入并发原语，直接每次编译
 * （模板通常只有几十个 token，编译成本可忽略，且无状态天然线程安全）。
 */
object SafeTemplateRender {

    fun render(
        source: String,
        bucket: Bucket,
        meta: ItemMeta,
        ext: String,
        numbering: PageNumbering,
    ): RelativePath = try {
        val raw = Template.compile(source).render(meta, ext, numbering).forceUgoiraExt(bucket, ext)
        FsSanitizer.clean(raw)
    } catch (e: Exception) {
        val fallback = DefaultTemplates.SOURCES[bucket] ?: DefaultTemplates.ILLUST
        val raw = Template.compile(fallback).render(meta, ext, numbering).forceUgoiraExt(bucket, ext)
        FsSanitizer.clean(raw)
    }

    /**
     * 动图桶：渲染结果的后缀必须等于真实容器 [ext]。
     *
     * 默认模板与全部预设都把 `.gif` 写死在模板串里（不是 `{ext}` 占位符）。用户把动图
     * 保存格式切成 mp4 后，不能拿到一个内容是 H.264、名字却叫 `.gif` 的文件——相册、
     * 分享、第三方 app 都按后缀判类型。这里是所有渲染路径的唯一必经点。
     */
    private fun RelativePath.forceUgoiraExt(bucket: Bucket, ext: String): RelativePath {
        if ((bucket != Bucket.Ugoira && bucket != Bucket.UgoiraZip && bucket != Bucket.UgoiraGif && bucket != Bucket.UgoiraMp4) || ext.isEmpty()) return this
        if (filename.endsWith(".$ext", ignoreCase = true)) return this
        val dot = filename.lastIndexOf('.')
        val stem = if (dot > 0) filename.substring(0, dot) else filename
        return RelativePath(directory + "$stem.$ext")
    }
}
