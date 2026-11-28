package org.ptilo.core.domain.source

/**
 * Booru 标签翻译器（对齐 BooruFlow 标签本地化能力）：
 * - 内置常用高频 Booru 英文标签中文映射，支持用户自定义词典覆盖；
 * - 查不到译文时返回 null，由 UI 原样展示英文标签。
 */
object BooruTagTranslator {
    private val builtInZh: Map<String, String> = mapOf(
        "scenery" to "风景",
        "landscape" to "自然风光",
        "sky" to "天空",
        "clouds" to "云朵",
        "sunset" to "日落",
        "night" to "夜景",
        "starry_sky" to "星空",
        "city" to "城市",
        "cityscape" to "城市景观",
        "ocean" to "海洋",
        "forest" to "森林",
        "snow" to "雪景",
        "rain" to "雨景",
        "flowers" to "花卉",
        "cherry_blossoms" to "樱花",
        "original" to "原创",
        "arknights" to "明日方舟",
        "ptilopsis_(arknights)" to "白面鸮",
        "ptilopsis" to "白面鸮",
        "genshin_impact" to "原神",
        "honkai:_star_rail" to "崩坏：星穹铁道",
        "blue_archive" to "碧蓝档案",
        "azur_lane" to "碧蓝航线",
        "fate/grand_order" to "命运-冠位指定",
        "touhou" to "东方Project",
        "vocaloid" to "VOCALOID",
        "hatsune_miku" to "初音未来",
        "highres" to "高分辨率",
        "absurdres" to "超高分辨率",
        "commentary" to "含作者附言",
        "translated" to "已翻译",
        "comic" to "漫画",
        "monochrome" to "单色/黑白",
        "greyscale" to "灰度",
        "sketch" to "草图",
        "wallpaper" to "壁纸",
        "animated" to "动图/动画",
        "video" to "视频",
        "solo" to "单人",
        "long_hair" to "长发",
        "short_hair" to "短发",
        "silver_hair" to "银发",
        "white_hair" to "白发",
        "black_hair" to "黑发",
        "blonde_hair" to "金发",
        "blue_eyes" to "蓝瞳",
        "red_eyes" to "红瞳",
        "golden_eyes" to "金瞳",
        "school_uniform" to "校服",
        "dress" to "连衣裙",
        "glasses" to "眼镜",
        "wings" to "翅膀",
        "mecha" to "机甲",
        "cyberpunk" to "赛博朋克",
        "fantasy" to "奇幻",
        "architecture" to "建筑",
        "water" to "水面",
        "moon" to "月亮"
    )

    fun translate(tag: String, customOverrides: Map<String, String> = emptyMap()): String? {
        val key = tag.trim().lowercase().replace(' ', '_')
        if (key.isEmpty()) return null
        return customOverrides[key]?.takeIf { it.isNotBlank() } ?: builtInZh[key]
    }

    fun formatLabel(tag: String, translated: String? = null, customOverrides: Map<String, String> = emptyMap()): String {
        val zh = translated?.takeIf { it.isNotBlank() } ?: translate(tag, customOverrides)
        return if (zh != null && !zh.equals(tag, ignoreCase = true)) "$tag · $zh" else tag
    }

    /**
     * 解析用户导入的标签词库文本：
     * - 支持 JSON 对象 `{"tag":"译文"}`
     * - 支持 CSV (`tag,译文`)、TSV (`tag\t译文`)、`tag=译文` 或 `tag: 译文`（忽略 `#` 注释行与空行）
     */
    fun parseImportText(raw: String): Map<String, String> {
        val trimmed = raw.trim()
        if (trimmed.isEmpty()) return emptyMap()
        if (trimmed.startsWith("{")) {
            val parsedJson = runCatching {
                kotlinx.serialization.json.Json.decodeFromString<Map<String, String>>(trimmed)
            }.getOrNull()
            if (parsedJson != null) {
                return parsedJson.entries
                    .mapNotNull { (k, v) ->
                        val nk = k.trim().lowercase().replace(' ', '_')
                        val nv = v.trim()
                        if (nk.isNotEmpty() && nv.isNotEmpty()) nk to nv else null
                    }
                    .toMap()
            }
        }
        val result = LinkedHashMap<String, String>()
        trimmed.lineSequence().forEach { line ->
            val clean = line.trim()
            if (clean.isEmpty() || clean.startsWith("#")) return@forEach
            val sep = listOf('\t', ',', '=', ':').firstOrNull { clean.contains(it) } ?: return@forEach
            val idx = clean.indexOf(sep)
            val key = clean.substring(0, idx).trim().trim('"').lowercase().replace(' ', '_')
            val value = clean.substring(idx + 1).trim().trim('"')
            if (key.isNotEmpty() && value.isNotEmpty()) {
                result[key] = value
            }
        }
        return result
    }

    fun exportAsCsv(customOverrides: Map<String, String>): String =
        customOverrides.entries.sortedBy { it.key }.joinToString("\n") { (k, v) -> "$k,$v" }
}
