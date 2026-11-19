import java.util.zip.ZipFile

plugins {
    alias(libs.plugins.kotlin.jvm)
    alias(libs.plugins.kotlin.serialization)
}

kotlin {
    jvmToolchain(17)
}

repositories {
    google()
    mavenCentral()
    maven("https://jitpack.io") {
        content { includeGroupByRegex("com\\.github\\..*") }
    }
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
            exclude { element ->
                val file = element.file
                file.isFile &&
                    file.startsWith(upstreamRoot) &&
                    file.relativeTo(upstreamRoot).invariantSeparatorsPath !in reusedUpstreamPaths
            }
        }
    }
}

val pixivLoginAar = configurations.create("pixivLoginAar") {
    isTransitive = false
}

val extractPixivLoginClasses = tasks.register("extractPixivLoginClasses") {
    val aarFiles = project.objects.fileCollection().from(pixivLoginAar)
    val outputJar = layout.buildDirectory.file("generated/pixiv-login/pixiv-login-classes.jar")
    inputs.files(aarFiles)
    outputs.file(outputJar)
    doLast {
        val resolved = aarFiles.singleFile
        val outFile = outputJar.get().asFile
        outFile.parentFile.mkdirs()
        if (resolved.name.endsWith(".aar", ignoreCase = true)) {
            ZipFile(resolved).use { zip ->
                val entry = zip.getEntry("classes.jar")
                    ?: error("classes.jar not found in ${resolved.name}")
                zip.getInputStream(entry).use { input ->
                    outFile.outputStream().use { input.copyTo(it) }
                }
            }
        } else {
            resolved.copyTo(outFile, overwrite = true)
        }
    }
}

dependencies {
    api(project(":core:domain"))
    api(libs.okhttp)
    add(pixivLoginAar.name, "com.github.SoxiaLiSA:pixiv-login:1.4.1")
    runtimeOnly(files(extractPixivLoginClasses))
    testImplementation(libs.junit4)
}
