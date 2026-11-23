package org.ptilo.infrastructure.config

import org.ptilo.core.domain.AiFilterMode
import org.ptilo.core.domain.ImageHostMode
import org.ptilo.core.domain.ProxyType
import org.ptilo.core.domain.PtiloSettings
import org.ptilo.core.domain.R18FilterMode
import org.ptilo.core.domain.SearchSizeFilter
import org.ptilo.core.domain.SearchSortType
import org.ptilo.core.domain.ShapeRandomTrigger
import org.ptilo.core.domain.ThemePaletteStyle

internal fun getSettingsByKey(settings: PtiloSettings, key: String): String? {
    pixivNetworkTargetForKey(key)?.let { return settings.pixivNetworkPolicy.modeFor(it).name }
    return when (key.lowercase()) {
        "network.directconnect", "autofuckchina" -> settings.directConnect.toString()
        "network.usesecuredns", "usesecuredns" -> settings.useSecureDns.toString()
        "network.imagehostmode", "imagehostmode" -> settings.imageHostMode.name
        "network.customimagehost", "customimagehost" -> settings.customImageHost
        "network.appapiproxy", "appapiproxy" -> settings.appApiProxy
        "network.githubproxy", "githubproxy" -> settings.githubProxy
        "network.imagereadtimeout", "imagereadtimeout", "imagereadtimeoutseconds" -> settings.imageReadTimeoutSeconds.toString()
        "network.proxytype" -> settings.desktopProxyType.name
        "network.proxyhost" -> settings.desktopProxyHost
        "network.proxyport" -> settings.desktopProxyPort.toString()
        "network.allowinsecurenosni" -> settings.allowInsecureNoSniImageTls.toString()
        "download.dir" -> settings.desktopDownloadDir
        "download.concurrent", "maxconcurrentdownloads" -> settings.maxConcurrentDownloads.toString()
        "download.template" -> settings.fileNameTemplate
        "download.dirtemplate" -> settings.download.directoryTemplate
        "download.dategrouping" -> settings.download.dateGroupingMode.name
        "download.datesource" -> settings.download.dateGroupingSource.name
        "download.illustsubfolder" -> settings.download.createIllustSubfolder.toString()
        "download.overwrite" -> settings.downloadOverwritePolicy.name
        "download.pageindexfrom1" -> settings.downloadPageIndexFrom1.toString()
        "download.padpagenumber" -> settings.downloadPadPageNumber.toString()
        "search.sort" -> settings.searchSortType.name
        "search.ai" -> settings.aiFilter.name
        "search.r18" -> settings.r18Filter.name
        "search.size" -> settings.searchSizeFilter.name
        "ui.theme" -> settings.appTheme
        "ui.seedcolor" -> "0x${settings.seedColorArgb.toString(16).uppercase()}"
        "ui.blacktheme" -> settings.blackTheme.toString()
        "ui.palettestyle" -> settings.themePaletteStyle.name
        "ui.contrast" -> settings.themeContrastLevel.toString()
        "ui.shapetrigger" -> settings.shapeRandomTrigger.name
        "ui.shapeinterval" -> settings.shapeRandomIntervalSeconds.toString()
        "ui.shapemorph" -> settings.shapeMorphEnabled.toString()
        "ui.shapehero" -> settings.shapeFixedHeroPreset
        "ui.sidebar" -> settings.useSidebarNavigation.toString()
        "ui.language" -> settings.appLanguage
        "ui.predictiveback" -> settings.predictiveBackEnabled.toString()
        "ui.confirmexit" -> settings.confirmExitEnabled.toString()
        else -> null
    }
}

internal fun setSettingsByKey(settings: PtiloSettings, key: String, value: String): PtiloSettings? {
    pixivNetworkTargetForKey(key)?.let { return setPixivNetworkMode(settings, it, value) }
    return when (key.lowercase()) {
        "network.directconnect", "autofuckchina" -> settings.copy(
            network = settings.network.copy(directConnect = value.toBooleanStrictOrNull() ?: return null),
        )
        "network.usesecuredns", "usesecuredns" -> settings.copy(
            network = settings.network.copy(useSecureDns = value.toBooleanStrictOrNull() ?: return null),
        )
        "network.imagehostmode", "imagehostmode" -> {
            val mode = value.toIntOrNull()?.let { ImageHostMode.fromOrdinal(it) }
                ?: ImageHostMode.entries.find { it.name.equals(value, ignoreCase = true) }
                ?: return null
            settings.copy(network = settings.network.copy(imageHostMode = mode))
        }
        "network.customimagehost", "customimagehost" -> settings.copy(network = settings.network.copy(customImageHost = value.trim()))
        "network.appapiproxy", "appapiproxy" -> settings.copy(network = settings.network.copy(appApiProxy = value.trim()))
        "network.githubproxy", "githubproxy" -> settings.copy(network = settings.network.copy(githubProxy = value.trim()))
        "network.imagereadtimeout", "imagereadtimeout", "imagereadtimeoutseconds" -> {
            val sec = value.toIntOrNull() ?: return null
            settings.copy(network = settings.network.copy(imageReadTimeout = sec, imageReadTimeoutSeconds = sec))
        }
        "network.proxytype" -> {
            val type = ProxyType.entries.find { it.name.equals(value, ignoreCase = true) } ?: return null
            settings.copy(network = settings.network.copy(desktopProxyType = type))
        }
        "network.proxyhost" -> settings.copy(network = settings.network.copy(desktopProxyHost = value.trim()))
        "network.proxyport" -> settings.copy(network = settings.network.copy(desktopProxyPort = value.toIntOrNull() ?: return null))
        "network.allowinsecurenosni" -> settings.copy(
            network = settings.network.copy(
                allowInsecureNoSniImageTls = value.toBooleanStrictOrNull() ?: return null,
            ),
        )
        "download.dir" -> settings.copy(download = settings.download.copy(desktopDownloadDir = value.trim()))
        "download.concurrent", "maxconcurrentdownloads" -> {
            val n = value.toIntOrNull()?.coerceIn(1, 5) ?: return null
            settings.copy(download = settings.download.copy(downloadConcurrentTasks = n, maxConcurrentDownloads = n))
        }
        "download.template" -> settings.copy(download = settings.download.copy(fileNameTemplate = value.trim()))
        "download.dirtemplate" -> settings.copy(download = settings.download.copy(directoryTemplate = value.trim()))
        "download.dategrouping" -> {
            val mode = org.ptilo.core.domain.DateGroupingMode.entries.find { it.name.equals(value.trim(), ignoreCase = true) } ?: return null
            settings.copy(download = settings.download.copy(dateGroupingMode = mode))
        }
        "download.datesource" -> {
            val source = org.ptilo.core.domain.DateGroupingSource.entries.find { it.name.equals(value.trim(), ignoreCase = true) } ?: return null
            settings.copy(download = settings.download.copy(dateGroupingSource = source))
        }
        "download.illustsubfolder" -> settings.copy(
            download = settings.download.copy(
                createIllustSubfolder = value.toBooleanStrictOrNull() ?: return null,
            ),
        )
        "download.overwrite" -> settings.copy(
            download = settings.download.copy(
                downloadOverwritePolicy = downloadOverwritePolicy(value) ?: return null,
            ),
        )
        "download.pageindexfrom1" -> settings.copy(
            download = settings.download.copy(
                downloadPageIndexFrom1 = value.toBooleanStrictOrNull() ?: return null,
            ),
        )
        "download.padpagenumber" -> settings.copy(
            download = settings.download.copy(
                downloadPadPageNumber = value.toBooleanStrictOrNull() ?: return null,
            ),
        )
        "search.sort" -> {
            val sort = SearchSortType.entries.find { it.name.equals(value, ignoreCase = true) } ?: return null
            settings.copy(search = settings.search.copy(searchSortType = sort))
        }
        "search.ai" -> {
            val ai = AiFilterMode.entries.find { it.name.equals(value, ignoreCase = true) } ?: return null
            settings.copy(search = settings.search.copy(aiFilter = ai))
        }
        "search.r18" -> {
            val r18 = R18FilterMode.entries.find { it.name.equals(value, ignoreCase = true) } ?: return null
            settings.copy(search = settings.search.copy(r18Filter = r18))
        }
        "search.size" -> {
            val size = SearchSizeFilter.entries.find { it.name.equals(value, ignoreCase = true) } ?: return null
            settings.copy(search = settings.search.copy(searchSizeFilter = size))
        }
        "ui.theme" -> {
            val norm = value.trim().lowercase()
            if (norm !in setOf("auto", "light", "dark")) return null
            settings.copy(appearance = settings.appearance.copy(appTheme = norm))
        }
        "ui.seedcolor" -> {
            val cleaned = value.trim().removePrefix("#").removePrefix("0x").removePrefix("0X")
            val parsed = cleaned.toLongOrNull(16) ?: value.trim().toLongOrNull() ?: return null
            settings.copy(appearance = settings.appearance.copy(seedColorArgb = parsed))
        }
        "ui.blacktheme" -> settings.copy(appearance = settings.appearance.copy(blackTheme = value.toBooleanStrictOrNull() ?: return null))
        "ui.palettestyle" -> {
            val style = ThemePaletteStyle.entries.find { it.name.equals(value, ignoreCase = true) } ?: return null
            settings.copy(appearance = settings.appearance.copy(themePaletteStyle = style))
        }
        "ui.contrast" -> settings.copy(
            appearance = settings.appearance.copy(
                themeContrastLevel = value.toFloatOrNull()?.coerceIn(-1.0f, 1.0f) ?: return null,
            ),
        )
        "ui.shapetrigger" -> {
            val trigger = ShapeRandomTrigger.entries.find { it.name.equals(value, ignoreCase = true) } ?: return null
            settings.copy(appearance = settings.appearance.copy(shapeRandomTrigger = trigger))
        }
        "ui.shapeinterval" -> settings.copy(
            appearance = settings.appearance.copy(
                shapeRandomIntervalSeconds = value.toIntOrNull()?.coerceIn(10, 300) ?: return null,
            ),
        )
        "ui.shapemorph" -> settings.copy(
            appearance = settings.appearance.copy(
                shapeMorphEnabled = value.toBooleanStrictOrNull() ?: return null,
            ),
        )
        "ui.shapehero" -> settings.copy(appearance = settings.appearance.copy(shapeFixedHeroPreset = value.trim().uppercase()))
        "ui.sidebar" -> settings.copy(
            navigation = settings.navigation.copy(
                useSidebarNavigation = value.toBooleanStrictOrNull() ?: return null,
            ),
        )
        "ui.language" -> {
            val lang = value.trim().lowercase()
            if (lang !in setOf("zh", "en", "ja")) return null
            settings.copy(appearance = settings.appearance.copy(appLanguage = lang))
        }
        "ui.predictiveback" -> settings.copy(
            navigation = settings.navigation.copy(
                predictiveBackEnabled = value.toBooleanStrictOrNull() ?: return null,
            ),
        )
        "ui.confirmexit" -> settings.copy(
            navigation = settings.navigation.copy(
                confirmExitEnabled = value.toBooleanStrictOrNull() ?: return null,
            ),
        )
        else -> null
    }
}
