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

// PiPixiv provides the strict Conscrypt trust policy and the no-proxy sockets.
// These are source roots from the submodule, not generated copies. The source-set
// filters keep PiPixiv's other Android-network implementation out of this module
// until its Ktor client graph is intentionally adopted.
val piPixivTlsSources = objects
    .sourceDirectorySet("piPixivTls", "PiPixiv TLS sources")
    .apply {
        srcDir(rootProject.file(
            "upstream/pipixiv/common/network/src/androidJvmMain/kotlin/com/mrl/pixiv/common/network"
        ))
        include("PixivEchTls.kt", "DirectSocketFactory.kt")
    }

val piPixivConstantsSources = objects
    .sourceDirectorySet("piPixivConstants", "PiPixiv constants sources")
    .apply {
        srcDir(rootProject.file("upstream/pipixiv/common/data/src/commonMain/kotlin/com/mrl/pixiv/common/data"))
        include("Constants.kt")
    }


val conscryptVersion = "2.9.0"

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
            "ceui/lisa/http/CronetInterceptor.java",
            "ceui/lisa/http/RubySSLSocketFactory.java",
            "ceui/lisa/http/TrustAllCertManager.java"
        )
    }
    includeEmptyDirs = false
    into(layout.buildDirectory.dir("generated/upstream-shaft-android/java"))
}

// Reuse the same TLS implementation on JVM, removing Android-only logging and lint annotations.
val syncUpstreamShaftJvmTlsSources = tasks.register<Sync>("syncUpstreamShaftJvmTlsSources") {
    from(rootProject.file("upstream/pixiv-shaft/app/src/main/java")) {
        include("ceui/lisa/http/RubySSLSocketFactory.java", "ceui/lisa/http/TrustAllCertManager.java")
        filter { line: String ->
            if (line.startsWith("import android.") || line.startsWith("@SuppressLint(") ||
                line.trimStart().startsWith("Log.d(")) "" else line
        }
    }
    includeEmptyDirs = false
    into(layout.buildDirectory.dir("generated/upstream-shaft-jvm/java"))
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
            kotlin.source(piPixivTlsSources)
            kotlin.source(piPixivConstantsSources)
            kotlin.srcDir(syncShaftSearchApi.map { it.apiSource.get().asFile.parentFile })
            dependencies {
                api(libs.okhttp)
                compileOnly("org.conscrypt:conscrypt-openjdk-uber:$conscryptVersion")
                api(libs.kotlinx.serialization.json)
                implementation("com.google.code.gson:gson:2.11.0")
                implementation("com.squareup.retrofit2:retrofit:3.0.0")
                implementation("com.squareup.okhttp3:logging-interceptor:4.12.0")
                implementation(files(extractPixivLoginClasses))
            }
        }

        val androidMain by getting {
            dependsOn(androidJvmMain)
            kotlin.srcDir(syncUpstreamShaftAndroidNetworkSources)
            dependencies {
                implementation(libs.cronet)
                implementation("org.conscrypt:conscrypt-android:$conscryptVersion")
            }
        }

        val jvmMain by getting {
            dependsOn(androidJvmMain)
            kotlin.srcDir(syncUpstreamShaftJvmTlsSources)
            dependencies {
                implementation("org.conscrypt:conscrypt-openjdk-uber:$conscryptVersion")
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
                implementation("com.squareup.okhttp3:mockwebserver:4.12.0")
                implementation(libs.junit4)
            }
        }
    }
}

extensions.configure<JavaPluginExtension> {
    sourceSets.named("jvmMain") {
        java.srcDir(syncUpstreamShaftJvmTlsSources)
    }
}

dependencies {
    add(pixivLoginAar.name, "com.github.SoxiaLiSA:pixiv-login:1.4.1")
}
