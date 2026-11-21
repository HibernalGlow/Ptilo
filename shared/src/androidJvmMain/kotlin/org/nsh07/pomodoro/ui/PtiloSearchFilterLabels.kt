package org.nsh07.pomodoro.ui

import org.ptilo.core.domain.BookmarkRangeSpec
import org.ptilo.core.domain.DurationBucket
import org.ptilo.core.domain.IllustContentType
import org.ptilo.core.domain.KeywordUsersBucket
import org.ptilo.core.domain.RatioPattern
import org.ptilo.core.domain.ResolutionBucket
import org.ptilo.core.domain.ShaftAiMode
import org.ptilo.core.domain.ShaftR18Mode
import org.ptilo.core.domain.ShaftSearchTarget

internal val ShaftSearchTarget.displayName: String get() = when (this) {
    ShaftSearchTarget.PartialMatchForTags -> "标签与关键词"
    ShaftSearchTarget.ExactMatchForTags -> "标签完全一致"
    ShaftSearchTarget.TitleAndCaption -> "标题与简介"
    ShaftSearchTarget.NovelText -> "正文"
    ShaftSearchTarget.NovelKeyword -> "关键词"
}

internal fun BookmarkRangeSpec.displayLabel(): String = when {
    min != null && max != null -> "$min–$max"
    min != null -> "≥ $min"
    max != null -> "≤ $max"
    else -> "不限"
}

internal fun KeywordUsersBucket.displayLabel(): String = keywordSuffix().ifEmpty { "不限" }

internal val DurationBucket.displayName: String get() = when (this) {
    DurationBucket.Last24Hours -> "近 24 小时"
    DurationBucket.LastWeek -> "近一周"
    DurationBucket.LastMonth -> "近一月"
    DurationBucket.LastHalfYear -> "近半年"
    DurationBucket.LastYear -> "近一年"
}

internal val IllustContentType.displayName: String get() = when (this) {
    IllustContentType.IllustAndMangaAndUgoira -> "全部作品"
    IllustContentType.IllustAndUgoira -> "插画与动图"
    IllustContentType.Illust -> "插画"
    IllustContentType.Ugoira -> "动图"
    IllustContentType.Manga -> "漫画"
}

internal val ShaftAiMode.displayName: String get() = when (this) {
    ShaftAiMode.All -> "不限"
    ShaftAiMode.ExcludeAi -> "隐藏 AI"
    ShaftAiMode.OnlyAi -> "仅 AI"
}

internal val ShaftR18Mode.displayName: String get() = when (this) {
    ShaftR18Mode.All -> "不限"
    ShaftR18Mode.SafeOnly -> "仅全年龄"
    ShaftR18Mode.R18Only -> "仅 R-18"
}

internal val RatioPattern.displayName: String get() = when (this) {
    RatioPattern.Landscape -> "横向"
    RatioPattern.Portrait -> "纵向"
    RatioPattern.Square -> "正方形"
}

internal val ResolutionBucket.displayName: String get() = when (this) {
    ResolutionBucket.Above3000 -> "≥ 3000 px"
    ResolutionBucket.Between1000And2999 -> "1000–2999 px"
    ResolutionBucket.Below1000 -> "≤ 999 px"
}
