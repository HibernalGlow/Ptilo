import org.gradle.api.tasks.Sync
import org.gradle.api.file.DirectoryProperty
import org.gradle.api.file.RegularFileProperty
import org.gradle.api.tasks.InputFile
import org.gradle.api.tasks.OutputDirectory
import org.gradle.api.tasks.TaskAction
import org.jetbrains.kotlin.gradle.dsl.JvmTarget

plugins {
    alias(libs.plugins.kotlin.multiplatform)
    alias(libs.plugins.android.kotlin.multiplatform.library)
    alias(libs.plugins.kotlin.serialization)
}

// Build Shaft's destination planner without importing its Android app or storage implementations.
val syncShaftDownloadNaming = tasks.register<Sync>("syncShaftDownloadNaming") {
    val sourceRoot = rootProject.file("upstream/pixiv-shaft/app/src/main/java")
    val templateFile = "ceui/pixiv/download/template/Template.kt"
    val downloadsFile = "ceui/pixiv/download/Downloads.kt"
    val storageChoiceFile = "ceui/pixiv/download/config/StorageChoice.kt"
    val storageBackendFile = "ceui/pixiv/download/backend/StorageBackend.kt"
    val registryImport = "import ceui.pixiv.download.DownloadsRegistry"
    val registryNumbering = "DownloadsRegistry.store.loadOrFallback().pageNumbering"
    val contextCall = "TemplateContext(meta, ext, numbering)"
    val backendFactory = "private val backendFactory: (StorageChoice) -> StorageBackend,"
    val sanitizedPath = "FsSanitizer.clean(raw)"
    inputs.property("namingPatchVersion", 2)
    from(sourceRoot) {
        include(
            "ceui/pixiv/download/template/**",
            "ceui/pixiv/download/model/**",
            "ceui/pixiv/download/sanitize/**",
            downloadsFile,
            storageChoiceFile,
            storageBackendFile,
            "ceui/pixiv/download/config/Bucket*.kt",
            "ceui/pixiv/download/config/DownloadConfig.kt",
            "ceui/pixiv/download/config/OverwritePolicy.kt",
            "ceui/pixiv/download/config/ResolvedBucket.kt",
        )
        exclude("ceui/pixiv/download/model/DownloadRecordSlim.kt")
    }
    filesMatching(templateFile) {
        // Keep Ptilo's explicit settings and UTC naming across all hosts.
        filter { line ->
            if (line == registryImport) ""
            else line.replace(registryNumbering, "PageNumbering()")
                .replace(contextCall, "TemplateContext(meta, ext, numbering, java.time.ZoneOffset.UTC)")
        }
    }
    filesMatching(downloadsFile) {
        // Append the legacy extension before Shaft checks whether the final filename is occupied.
        filter { line ->
            line.replace(backendFactory, "$backendFactory\n    private val preparePath: (DownloadItem, RelativePath) -> RelativePath = { _, path -> path },")
                .replace(sanitizedPath, "preparePath(item, $sanitizedPath)")
        }
    }
    filesMatching(storageChoiceFile) {
        filter { line ->
            when (line.trim()) {
                "import android.net.Uri" -> ""
                "data object AppCache : StorageChoice" -> "$line\n    data object LocalDirectory : StorageChoice"
                "is Saf, AppCache -> this" -> line.replace("AppCache ->", "AppCache, LocalDirectory ->")
                else -> line.replace("treeUri: Uri", "treeUri: String")
            }
        }
    }
    filesMatching(storageBackendFile) {
        filter { line -> line.replace("import android.net.Uri", "").replace("val uri: Uri,", "val uri: String,") }
    }
    doFirst {
        val original = sourceRoot.resolve(templateFile)
        check(original.isFile) { "Initialize upstream/pixiv-shaft before building download naming." }
        val text = original.readText()
        check(registryImport in text && registryNumbering in text && contextCall in text) {
            "Shaft's template integration changed; review the download naming patch."
        }
        val downloads = sourceRoot.resolve(downloadsFile).readText()
        check(backendFactory in downloads && downloads.split(sanitizedPath).size == 3) {
            "Shaft's path planner changed; review the local path adapter."
        }
    }
    includeEmptyDirs = false
    into(layout.buildDirectory.dir("generated/shaft-download-naming"))
}

abstract class SyncShaftSearch : DefaultTask() {
    @get:InputFiles abstract val sources: ConfigurableFileCollection
    @get:InputFile abstract val illustRepo: RegularFileProperty
    @get:OutputDirectory abstract val output: DirectoryProperty

    @TaskAction
    fun generate() {
        val target = output.get().asFile.apply { mkdirs() }
        for (source in sources) {
            val upstream = source.readText()
            val portable = when (source.name) {
                "SearchFilterV3.kt" -> {
                    val start = "\n    companion object {"
                    val end = "\n    /** 已经设置了几个非默认维度"
                    check(upstream.indexOf(start) in 0 until upstream.indexOf(end)) {
                        "Shaft's Android defaults changed; review the search adapter."
                    }
                    (upstream.substringBefore(start) + start + "}\n" + end + upstream.substringAfter(end))
                        .replace("import ceui.lisa.activities.Shaft", "import kotlinx.datetime.DatePeriod\nimport kotlinx.datetime.minus")
                        .replace("java.time.LocalDate", "kotlinx.datetime.LocalDate")
                        .replace("today.minusDays(1)", "today - DatePeriod(days = 1)")
                        .replace("today.minusWeeks(1)", "today - DatePeriod(days = 7)")
                        .replace("today.minusMonths(1)", "today - DatePeriod(months = 1)")
                        .replace("today.minusMonths(6)", "today - DatePeriod(months = 6)")
                        .replace("today.minusYears(1)", "today - DatePeriod(years = 1)")
                }
                "SearchOptionsResponse.kt" -> upstream
                    .replace("import com.google.gson.annotations.SerializedName\n", "")
                    .replace("@SerializedName", "@kotlinx.serialization.SerialName")
                else -> upstream
            }
            val serializable = portable.replace(Regex("(?m)^(data|enum) class "), "@kotlinx.serialization.Serializable\n$0")
            target.resolve(source.name).writeText("// Generated from upstream/pixiv-shaft. Do not edit.\n$serializable")
        }

        // Direct-account route from SearchIllustRepo.initApi, with Shaft account borrowing disabled.
        val repo = illustRepo.get().asFile.readText()
        val start = "        val wantsPremiumOnlySort ="
        val end = "        // 仅喜欢数筛选"
        check(repo.indexOf(start) in 0 until repo.indexOf(end)) { "Review Shaft's illustration search routing." }
        val route = repo.substring(repo.indexOf(start), repo.indexOf(end)).lineSequence()
            .filterNot { it.trimStart().startsWith("//") }
            .filterNot { "wantsPremiumBookmarkFilter" in it || "(bookmarkMin ?:" in it }
            .joinToString("\n")
            .replace("PixivSearchParamUtil.POPULAR_SORT_VALUE", "SortType.POPULAR_DESC")
            .replace("remoteAppConfig.nana7miSearchEnabled", "false")
        target.resolve("DirectIllustSearchRoute.kt").writeText(
            "package ceui.pixiv.ui.search\n\n" +
                "internal fun usePopularPreview(sortType: String, isPremium: Boolean?): Boolean {\n" +
                route + "\n    return usePopularPreview\n}\n"
        )
    }
}

// Compile Shaft's filter rules and options schema from the pinned submodule.
val shaftKotlinRoot = rootProject.layout.projectDirectory.dir("upstream/pixiv-shaft/app/src/main/java/ceui")
val syncShaftSearch = tasks.register<SyncShaftSearch>("syncShaftSearch") {
    val search = shaftKotlinRoot.dir("pixiv/ui/search")
    sources.from(search.file("SortType.kt"), search.file("v3/SearchFilterV3.kt"), search.file("v3/SearchOptionsResponse.kt"))
    illustRepo.set(shaftKotlinRoot.file("lisa/repo/SearchIllustRepo.kt"))
    output.set(layout.buildDirectory.dir("generated/shaft-search"))
}

kotlin {
    android {
        namespace = "org.ptilo.core.domain"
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
        commonMain.get().kotlin.srcDir(syncShaftSearch)
        val androidJvmMain by creating {
            dependsOn(commonMain.get())
            kotlin.srcDir(syncShaftDownloadNaming)
        }
        androidMain.get().dependsOn(androidJvmMain)
        jvmMain.get().dependsOn(androidJvmMain)

        commonMain.dependencies {
            api(project(":core:contracts"))
            api(libs.kotlinx.coroutines.core)
            api("org.jetbrains.kotlinx:kotlinx-datetime:0.7.1")
        }
        commonTest.dependencies {
            implementation(libs.kotlin.test)
        }
        jvmTest.dependencies {
            implementation(libs.junit4)
        }
    }
}
