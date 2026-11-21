import org.gradle.api.tasks.Sync
import org.jetbrains.kotlin.gradle.dsl.JvmTarget

plugins {
    alias(libs.plugins.kotlin.multiplatform)
    alias(libs.plugins.android.kotlin.multiplatform.library)
    alias(libs.plugins.kotlin.serialization)
}

// Build the naming engine from the pinned checkout without importing Shaft's Android app.
val syncShaftDownloadNaming = tasks.register<Sync>("syncShaftDownloadNaming") {
    val sourceRoot = rootProject.file("upstream/pixiv-shaft/app/src/main/java")
    val templateFile = "ceui/pixiv/download/template/Template.kt"
    val registryImport = "import ceui.pixiv.download.DownloadsRegistry"
    val registryNumbering = "DownloadsRegistry.store.loadOrFallback().pageNumbering"
    val contextCall = "TemplateContext(meta, ext, numbering)"
    inputs.property("namingPatchVersion", 1)
    from(sourceRoot) {
        include(
            "ceui/pixiv/download/template/**",
            "ceui/pixiv/download/model/**",
            "ceui/pixiv/download/sanitize/**",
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
    doFirst {
        val original = sourceRoot.resolve(templateFile)
        check(original.isFile) { "Initialize upstream/pixiv-shaft before building download naming." }
        val text = original.readText()
        check(registryImport in text && registryNumbering in text && contextCall in text) {
            "Shaft's template integration changed; review the download naming patch."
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
