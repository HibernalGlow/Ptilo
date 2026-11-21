import org.gradle.api.tasks.Sync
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
        val androidJvmMain by creating {
            dependsOn(commonMain.get())
            kotlin.srcDir(syncShaftDownloadNaming)
        }
        androidMain.get().dependsOn(androidJvmMain)
        jvmMain.get().dependsOn(androidJvmMain)

        commonMain.dependencies {
            api(project(":core:contracts"))
            api(libs.kotlinx.coroutines.core)
        }
        commonTest.dependencies {
            implementation(libs.kotlin.test)
        }
        jvmTest.dependencies {
            implementation(libs.junit4)
        }
    }
}
