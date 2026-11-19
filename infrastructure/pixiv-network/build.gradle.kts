plugins {
    alias(libs.plugins.kotlin.jvm)
    alias(libs.plugins.kotlin.serialization)
}

kotlin {
    jvmToolchain(17)
}

// 直接从 upstream/pixiv-shaft 子仓库复用零 Android 依赖的核心网络源码，
// 上游通过 `git submodule update --remote` 更新后自动同步。
sourceSets {
    main {
        kotlin {
            val upstreamRoot = rootProject.file("upstream/pixiv-shaft/app/src/main/java")
            val reusedUpstreamPaths = setOf(
                "ceui/lisa/http/ImageHostManager.kt",
                "ceui/lisa/http/AppApiTimeouts.kt",
                "ceui/lisa/http/WebApiTimeouts.kt",
                "ceui/lisa/http/IPv4OnlyDns.kt",
                "ceui/lisa/http/PixivHeaders.kt"
            )
            srcDir(upstreamRoot)
            // `include(...)` filters the whole Kotlin source set, which would also drop this module's
            // own `org.ptilo.infrastructure.network` sources. Exclude upstream files we don't reuse
            // instead, so both upstream and local sources are compiled. Directories must not be
            // excluded here, otherwise the whole subtree gets pruned.
            exclude { element ->
                val file = element.file
                file.isFile &&
                    file.startsWith(upstreamRoot) &&
                    file.relativeTo(upstreamRoot).invariantSeparatorsPath !in reusedUpstreamPaths
            }
        }
    }
}

dependencies {
    api(project(":core:domain"))
    api(libs.okhttp)
    testImplementation(libs.junit4)
}
