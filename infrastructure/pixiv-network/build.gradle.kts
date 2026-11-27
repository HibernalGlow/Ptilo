import java.util.zip.ZipFile
import org.gradle.api.file.RegularFileProperty
import org.gradle.api.tasks.InputFile
import org.gradle.api.tasks.OutputFile
import org.gradle.api.tasks.TaskAction
import org.gradle.api.tasks.Sync
import org.jetbrains.kotlin.gradle.dsl.JvmTarget

plugins {
    alias(libs.plugins.kotlin.multiplatform)
    alias(libs.plugins.android.kotlin.multiplatform.library)
    alias(libs.plugins.kotlin.serialization)
}

repositories {
    google()
    mavenCentral()
    maven("https://jitpack.io") {
        content { includeGroupByRegex("com\\.github\\..*") }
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

// 直接同步 upstream/pixiv-shaft 中零 Android 依赖的网络与诊断源码到独立构建目录，
// 既保留 `git submodule update --remote` 上游自动同步能力，又彻底隔离 Android KMP target 不扫描其余上游 UI 源码。
val syncUpstreamShaftNetworkSources = tasks.register<Sync>("syncUpstreamShaftNetworkSources") {
    val upstreamRoot = rootProject.file("upstream/pixiv-shaft/app/src/main/java")
    from(upstreamRoot) {
        include(
            "ceui/lisa/http/ImageHostManager.kt",
            "ceui/lisa/http/AppApiTimeouts.kt",
            "ceui/lisa/http/WebApiTimeouts.kt",
            "ceui/lisa/http/IPv4OnlyDns.kt",
            "ceui/lisa/http/PixivHeaders.kt",
            "ceui/lisa/http/ImageReadTimeout.kt",
            "ceui/lisa/http/NetworkFailureClassifier.kt",
            "ceui/pixiv/cache/ImageCacheQuota.kt",
            "ceui/pixiv/cache/OriginalImageCacheQuota.kt"
        )
    }
    includeEmptyDirs = false
    into(layout.buildDirectory.dir("generated/upstream-shaft/kotlin"))
}

abstract class SyncShaftSearchApi : DefaultTask() {
    @get:InputFile abstract val upstreamApi: RegularFileProperty
    @get:OutputFile abstract val apiSource: RegularFileProperty

    @TaskAction
    fun generate() {
        val api = upstreamApi.get().asFile.readText()
        val methods = listOf("searchIllust" to "ListIllust", "popularPreviewLegacy" to "ListIllust",
            "searchOptions" to "ceui.pixiv.ui.search.v3.SearchOptionsResponse")
        val declarations = methods.joinToString("\n\n") { (name, response) ->
            val signature = "    suspend fun $name("
            val method = api.indexOf(signature)
            val start = api.lastIndexOf("    @GET(", method)
            val end = api.indexOf("    ): $response", method)
            check(start >= 0 && method > start && end > method) { "Review Shaft API method $name." }
            // Keep the upstream Retrofit annotations and defaults; Ptilo owns JSON decoding.
            api.substring(start, end) + "    ): ResponseBody"
        }
        apiSource.get().asFile.apply {
            parentFile.mkdirs()
            writeText("""
                package org.ptilo.infrastructure.network.shaft

                import okhttp3.ResponseBody
                import retrofit2.http.GET
                import retrofit2.http.Query

                internal interface ShaftIllustSearchApi {
                $declarations
                }
            """.trimIndent())
        }
    }
}

val syncShaftSearchApi = tasks.register<SyncShaftSearchApi>("syncShaftSearchApi") {
    upstreamApi.set(rootProject.layout.projectDirectory.file("upstream/pixiv-shaft/app/src/main/java/ceui/pixiv/api/API.kt"))
    apiSource.set(layout.buildDirectory.file("generated/shaft-search-api/ShaftIllustSearchApi.kt"))
}

abstract class SyncShaftExtendedApis : DefaultTask() {
    @get:InputFile abstract val upstreamAppApi: RegularFileProperty
    @get:InputFile abstract val upstreamWebApi: RegularFileProperty
    @get:OutputFile abstract val outputSource: RegularFileProperty

    private fun extractMethod(source: String, methodName: String, returnType: String): String {
        val sig = "    suspend fun $methodName("
        val sigIdx = source.indexOf(sig)
        check(sigIdx >= 0) { "Shaft API method not found: $methodName" }
        val blockStart = listOf(
            source.lastIndexOf("    @FormUrlEncoded", sigIdx),
            source.lastIndexOf("    @GET", sigIdx),
            source.lastIndexOf("    @POST", sigIdx)
        ).filter { it >= 0 }.minOrNull()?.let { earliest ->
            // Pick the contiguous annotation block immediately above suspend fun
            val linesBefore = source.substring(0, sigIdx).lines()
            var firstAnnLine = linesBefore.size
            for (i in linesBefore.lastIndex downTo 0) {
                val trimmed = linesBefore[i].trim()
                if (trimmed.startsWith("@")) {
                    firstAnnLine = i
                } else if (trimmed.isNotEmpty()) {
                    break
                }
            }
            linesBefore.take(firstAnnLine).joinToString("\n").length + if (firstAnnLine > 0) 1 else 0
        } ?: error("Annotation not found for $methodName")
        val retToken = "): $returnType"
        val retIdx = source.indexOf(retToken, sigIdx)
        check(retIdx > sigIdx) { "Return type $returnType not found for $methodName" }
        return source.substring(blockStart, retIdx) + "): ResponseBody"
    }

    @TaskAction
    fun generate() {
        val appSrc = upstreamAppApi.get().asFile.readText()
        val webSrc = upstreamWebApi.get().asFile.readText()
        val appMethods = listOf(
            "generalGet" to "ResponseBody",
            "getUsersWhoLikeThisIllust" to "ListSimpleUser",
            "getUsersWhoLikeThisNovel" to "ListSimpleUser",
            "getUserRequestPlans" to "ceui.pixiv.ui.user.UserRequestPlansResponse",
            "getIllustComments" to "CommentResponse",
            "postIllustComment" to "PostCommentResponse",
            "getIllustReportTopicList" to "IllustReportTopicListResponse",
            "popularPreviewNovel" to "NovelResponse",
            "searchNovel" to "NovelResponse"
        ).joinToString("\n\n") { (name, ret) -> extractMethod(appSrc, name, ret) }

        val webMethods = listOf(
            "getUserWorkTags" to "WebResponse<List<UserWorkTag>>",
            "getUserIllustsByTag" to "WebResponse<UserTagIllustBody>",
            "getUserNovelsByTag" to "WebResponse<UserTagNovelBody>",
            "searchNovelsGroupedBySeries" to "WebResponse<WebNovelSearchBody>"
        ).joinToString("\n\n") { (name, ret) -> extractMethod(webSrc, name, ret) }

        outputSource.get().asFile.apply {
            parentFile.mkdirs()
            writeText(
                """
                package org.ptilo.infrastructure.network.shaft

                import okhttp3.ResponseBody
                import retrofit2.http.Field
                import retrofit2.http.FormUrlEncoded
                import retrofit2.http.GET
                import retrofit2.http.Header
                import retrofit2.http.POST
                import retrofit2.http.Path
                import retrofit2.http.Query
                import retrofit2.http.Url

                internal interface ShaftExtendedAppApi {
                $appMethods
                }

                internal interface ShaftExtendedWebApi {
                $webMethods
                }
                """.trimIndent() + "\n"
            )
        }
    }
}

val syncShaftExtendedApis = tasks.register<SyncShaftExtendedApis>("syncShaftExtendedApis") {
    upstreamAppApi.set(rootProject.layout.projectDirectory.file("upstream/pixiv-shaft/app/src/main/java/ceui/pixiv/api/API.kt"))
    upstreamWebApi.set(rootProject.layout.projectDirectory.file("upstream/pixiv-shaft/app/src/main/java/ceui/pixiv/api/PixivWebApi.kt"))
    outputSource.set(layout.buildDirectory.file("generated/shaft-extended-api/ShaftExtendedApis.kt"))
}

abstract class SyncShaftCommunityAndFanboxApis : DefaultTask() {
    @get:InputFile abstract val artlistApi: RegularFileProperty
    @get:InputFile abstract val plazaApi: RegularFileProperty
    @get:InputFile abstract val chatApi: RegularFileProperty
    @get:InputFile abstract val pixshaftApi: RegularFileProperty
    @get:InputFile abstract val fanboxApi: RegularFileProperty
    @get:OutputFile abstract val outputSource: RegularFileProperty

    private fun extractMethod(source: String, methodName: String): String {
        val sigRegex = Regex("""suspend\s+fun\s+${Regex.escape(methodName)}\s*\(""")
        val match = sigRegex.find(source) ?: error("Upstream API method not found: $methodName")
        val sigIdx = match.range.first
        val linesBefore = source.substring(0, sigIdx).lines()
        val sigLineIdx = linesBefore.lastIndex
        var firstAnnLine = sigLineIdx
        val sigLinePrefix = linesBefore[sigLineIdx].trim()
        if (!sigLinePrefix.startsWith("@")) {
            for (i in sigLineIdx - 1 downTo 0) {
                val trimmed = linesBefore[i].trim()
                if (trimmed.startsWith("@") && !trimmed.contains("suspend fun") && !trimmed.contains("):")) {
                    firstAnnLine = i
                } else {
                    break
                }
            }
        }
        val blockStart = if (firstAnnLine == 0) 0 else linesBefore.take(firstAnnLine).joinToString("\n").length + 1
        val openParen = source.indexOf('(', sigIdx)
        var depth = 0
        var closeParen = -1
        for (i in openParen until source.length) {
            when (source[i]) {
                '(' -> depth++
                ')' -> {
                    depth--
                    if (depth == 0) {
                        closeParen = i
                        break
                    }
                }
            }
        }
        check(closeParen > openParen) { "Unbalanced parens in $methodName" }
        var snippet = source.substring(blockStart, closeParen + 1)
        snippet = snippet.replace("retrofit2.http.", "")
        snippet = snippet.replace(Regex("""(@Body\s+\w+\s*:\s*)[A-Za-z0-9_.<>?]+"""), "$1RequestBody")
        return "    " + snippet.trimStart() + ": ResponseBody"
    }

    @TaskAction
    fun generate() {
        val artlistSrc = artlistApi.get().asFile.readText()
        val plazaSrc = plazaApi.get().asFile.readText()
        val chatSrc = chatApi.get().asFile.readText()
        val pixshaftSrc = pixshaftApi.get().asFile.readText()
        val fanboxSrc = fanboxApi.get().asFile.readText()

        val upstreamOrigin = Regex("""https://[a-z0-9.-]+""").find(pixshaftSrc)?.value?.trimEnd('/')?.plus("/")
            ?: "https://localhost/"

        val artlistMethods = listOf("lists", "detail", "works", "nextWorks", "create", "edit", "delete", "add", "remove", "save", "unsave")
            .joinToString("\n\n") { extractMethod(artlistSrc, it) }
        val plazaMethods = listOf("feed", "post", "create", "like", "unlike", "report", "delete")
            .joinToString("\n\n") { extractMethod(plazaSrc, it) }
        val chatMethods = listOf("history", "listConversations", "markRead")
            .joinToString("\n\n") { extractMethod(chatSrc, it) }
        val pixshaftMethods = listOf(
            "corpusWorks", "corpusTags", "fetchNana7miQuotaRaw", "fetchTranslateQuotaRaw",
            "afdianClaim", "referralState", "referralBind", "referralClaim", "referralActivate",
            "bindStatus", "bindRequest", "bindConfirm", "restoreRequest", "restoreConfirm"
        ).joinToString("\n\n") { extractMethod(pixshaftSrc, it) }
        val fanboxMethods = listOf(
            "postListHome", "postListHomeByUrl", "creatorListRecommended",
            "postGet", "postGetComments", "planListCreator"
        ).joinToString("\n\n") { extractMethod(fanboxSrc, it) }

        outputSource.get().asFile.apply {
            parentFile.mkdirs()
            writeText(
                """
                // Generated from upstream/pixiv-shaft. Do not edit.
                package org.ptilo.infrastructure.network.shaft

                import okhttp3.RequestBody
                import okhttp3.ResponseBody
                import retrofit2.http.Body
                import retrofit2.http.DELETE
                import retrofit2.http.GET
                import retrofit2.http.Header
                import retrofit2.http.PATCH
                import retrofit2.http.POST
                import retrofit2.http.PUT
                import retrofit2.http.Path
                import retrofit2.http.Query
                import retrofit2.http.Url

                internal const val SHAFT_UPSTREAM_COMMUNITY_BASE_URL: String = "$upstreamOrigin"

                internal interface ShaftArtlistRawApi {
                $artlistMethods
                }

                internal interface ShaftPlazaRawApi {
                $plazaMethods
                }

                internal interface ShaftChatRawApi {
                $chatMethods
                }

                internal interface ShaftPixshaftRawApi {
                $pixshaftMethods
                }

                internal interface ShaftFanboxRawApi {
                $fanboxMethods
                }
                """.trimIndent() + "\n"
            )
        }
    }
}

val syncShaftCommunityAndFanboxApis = tasks.register<SyncShaftCommunityAndFanboxApis>("syncShaftCommunityAndFanboxApis") {
    val root = rootProject.layout.projectDirectory
    artlistApi.set(root.file("upstream/pixiv-shaft/app/src/main/java/ceui/pixiv/ui/artlist/ArtlistApi.kt"))
    plazaApi.set(root.file("upstream/pixiv-shaft/app/src/main/java/ceui/pixiv/plaza/PlazaApi.kt"))
    chatApi.set(root.file("upstream/pixiv-shaft/app/src/main/java/ceui/pixiv/chat/api/ShaftChatApi.kt"))
    pixshaftApi.set(root.file("upstream/pixiv-shaft/app/src/main/java/ceui/pixiv/shaftapi/PixshaftApi.kt"))
    fanboxApi.set(root.file("upstream/pixiv-shaft/app/src/main/java/ceui/pixiv/api/FanboxApi.kt"))
    outputSource.set(layout.buildDirectory.file("generated/shaft-community-api/ShaftCommunityAndFanboxApis.kt"))
}

// Keep the upstream transfer algorithms intact and exclude Android URI/display entry points.
val syncUpstreamShaftTransferSources = tasks.register("syncUpstreamShaftTransferSources") {
    val sourceRoot = rootProject.file("upstream/pixiv-shaft/app/src/main/java")
    val paths = listOf(
        "ceui/pixiv/download/StageStore.kt",
        "ceui/pixiv/download/ImageIntegrityValidator.kt",
        "ceui/lisa/http/BufferCorruptionGuardInterceptor.kt"
    )
    val outputDir = layout.buildDirectory.dir("generated/upstream-shaft-transfer/kotlin")
    inputs.files(paths.map { sourceRoot.resolve(it) })
    outputs.dir(outputDir)
    doLast {
        paths.forEach { path ->
            var source = sourceRoot.resolve(path).readText()
            if (path.endsWith("ImageIntegrityValidator.kt")) {
                val start = source.indexOf("    /**\n     * 显示侧入口")
                val end = source.indexOf("    private fun isPng(", start)
                check(start >= 0 && end > start) { "Review Shaft image integrity platform entry points." }
                source = source.removeRange(start, end)
            }
            source = source.lineSequence().filterNot { line ->
                line.startsWith("import android.") || line.startsWith("import timber.") ||
                    line.startsWith("import java.nio.") || line.trimStart().startsWith("Timber.") ||
                    line.trimStart().startsWith("private data class ByteRepair(")
            }.joinToString("\n")
            outputDir.get().file(path).asFile.apply {
                parentFile.mkdirs()
                writeText(source + "\n")
            }
        }
    }
}

val syncUpstreamShaftTransferTests = tasks.register<Sync>("syncUpstreamShaftTransferTests") {
    from(rootProject.file("upstream/pixiv-shaft/app/src/test/java")) {
        include(
            "ceui/pixiv/download/StageStoreTest.kt",
            "ceui/pixiv/download/StageResumeHttpTest.kt",
            "ceui/pixiv/download/ImageIntegrityValidatorTest.kt"
        )
    }
    includeEmptyDirs = false
    into(layout.buildDirectory.dir("generated/upstream-shaft-transfer/tests"))
}

// Compile Shaft's original Java/native Cronet adapter, without a second Kotlin copy.
val syncUpstreamShaftAndroidNetworkSources = tasks.register<Sync>("syncUpstreamShaftAndroidNetworkSources") {
    from(rootProject.file("upstream/pixiv-shaft/app/src/main/java")) {
        include(
            "ceui/lisa/http/CronetInterceptor.java"
        )
    }
    includeEmptyDirs = false
    into(layout.buildDirectory.dir("generated/upstream-shaft-android/java"))
}

tasks.withType<JavaCompile>().configureEach {
    if (name.contains("Android", ignoreCase = true)) source(syncUpstreamShaftAndroidNetworkSources)
    if (name == "compileJvmMainJava") {
        sourceCompatibility = "17"
        targetCompatibility = "17"
    }
}
tasks.matching { it.name == "extractAndroidMainAnnotations" }.configureEach {
    dependsOn(syncUpstreamShaftAndroidNetworkSources)
}

kotlin {
    android {
        withJava()
        namespace = "org.ptilo.infrastructure.network"
        compileSdk {
            version = release(libs.versions.app.targetSdk.get().toInt()) {
                minorApiLevel = libs.versions.app.minorApiLevel.get().toInt()
            }
        }
        minSdk = libs.versions.app.minSdk.get().toInt()
        compilerOptions {
            jvmTarget.set(JvmTarget.JVM_17)
        }
        withHostTest {}
    }

    jvm {
        compilerOptions {
            jvmTarget.set(JvmTarget.JVM_17)
        }
    }

    sourceSets {
        val commonMain by getting {
            dependencies {
                api(project(":core:domain"))
            }
        }

        val androidJvmMain by creating {
            dependsOn(commonMain)
            kotlin.srcDir(syncUpstreamShaftNetworkSources)
            kotlin.srcDir(syncUpstreamShaftTransferSources)
            kotlin.srcDir(syncShaftSearchApi.map { it.apiSource.get().asFile.parentFile })
            kotlin.srcDir(syncShaftExtendedApis.map { it.outputSource.get().asFile.parentFile })
            kotlin.srcDir(syncShaftCommunityAndFanboxApis.map { it.outputSource.get().asFile.parentFile })
            dependencies {
                api(libs.okhttp)
                implementation(project(":infrastructure:pipixiv-transport"))
                api(libs.kotlinx.serialization.json)
                implementation("com.google.code.gson:gson:2.11.0")
                implementation("com.squareup.retrofit2:retrofit:3.0.0")
                implementation(libs.okhttp.logging.interceptor)
                implementation(files(extractPixivLoginClasses))
            }
        }

        val androidMain by getting {
            dependsOn(androidJvmMain)
            kotlin.srcDir(syncUpstreamShaftAndroidNetworkSources)
            dependencies {
                implementation(libs.cronet)
                implementation(libs.conscrypt.android)
            }
        }

        val jvmMain by getting {
            dependsOn(androidJvmMain)
            dependencies {
                implementation(libs.conscrypt.openjdk)
            }
        }

        val commonTest by getting {
            dependencies {
                implementation(libs.kotlin.test)
            }
        }

        val androidHostTest by getting {
            dependencies {
                implementation(libs.junit4)
            }
        }

        val jvmTest by getting {
            kotlin.srcDir(syncUpstreamShaftTransferTests)
            dependencies {
                implementation(libs.okhttp.mockwebserver)
                implementation(libs.junit4)
            }
        }
    }
}

dependencies {
    add(pixivLoginAar.name, "com.github.SoxiaLiSA:pixiv-login:1.4.1")
}
