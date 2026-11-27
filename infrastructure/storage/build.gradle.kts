import org.gradle.api.file.RegularFileProperty
import org.gradle.api.tasks.InputFile
import org.gradle.api.tasks.OutputFile
import org.gradle.api.tasks.Sync
import org.gradle.api.tasks.TaskAction
import org.jetbrains.kotlin.gradle.dsl.JvmTarget

plugins {
    alias(libs.plugins.kotlin.multiplatform)
    alias(libs.plugins.ksp)
    alias(libs.plugins.android.kotlin.multiplatform.library)
}

// 直接同步 upstream/pixiv-shaft 的纯 JVM SnapshotArchive.kt，保持与上游 .shaftsnap ZIP 格式一致
val syncUpstreamShaftSnapshotArchive = tasks.register<Sync>("syncUpstreamShaftSnapshotArchive") {
    from(rootProject.file("upstream/pixiv-shaft/app/src/main/java")) {
        include("ceui/pixiv/snapshot/SnapshotArchive.kt")
    }
    includeEmptyDirs = false
    into(layout.buildDirectory.dir("generated/upstream-shaft-snapshot/kotlin"))
}

abstract class ExtractShaftSnapshotException : DefaultTask() {
    @get:InputFile abstract val modelsFile: RegularFileProperty
    @get:OutputFile abstract val outputFile: RegularFileProperty

    @TaskAction
    fun generate() {
        val text = modelsFile.get().asFile.readText()
        val line = text.lineSequence().firstOrNull { it.trimStart().startsWith("class SnapshotException(") }
            ?: error("SnapshotException declaration not found in upstream SnapshotModels.kt")
        outputFile.get().asFile.apply {
            parentFile.mkdirs()
            writeText("// Generated from upstream/pixiv-shaft. Do not edit.\npackage ceui.pixiv.snapshot\n\n$line\n")
        }
    }
}

val extractShaftSnapshotException = tasks.register<ExtractShaftSnapshotException>("extractShaftSnapshotException") {
    modelsFile.set(rootProject.layout.projectDirectory.file("upstream/pixiv-shaft/app/src/main/java/ceui/pixiv/snapshot/SnapshotModels.kt"))
    outputFile.set(layout.buildDirectory.file("generated/upstream-shaft-snapshot-ex/ceui/pixiv/snapshot/SnapshotException.kt"))
}

kotlin {
    android {
        namespace = "org.ptilo.infrastructure.storage"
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
        commonMain.dependencies {
            api(project(":core:domain"))
            api(project(":infrastructure:config"))
            api(libs.androidx.room.runtime)
            implementation(libs.androidx.sqlite.bundled)
        }
        val androidJvmMain by creating {
            dependsOn(commonMain.get())
            kotlin.srcDir(syncUpstreamShaftSnapshotArchive)
            kotlin.srcDir(extractShaftSnapshotException.map { it.outputFile.get().asFile.parentFile.parentFile.parentFile.parentFile })
        }
        androidMain.get().dependsOn(androidJvmMain)
        jvmMain.get().dependsOn(androidJvmMain)
        commonTest.dependencies {
            implementation(libs.kotlin.test)
        }
        jvmTest.dependencies {
            implementation(project(":core:application"))
            implementation(libs.junit4)
            implementation(libs.sqlite.jdbc)
        }
    }
}

dependencies {
    add("kspAndroid", libs.androidx.room.compiler)
    add("kspJvm", libs.androidx.room.compiler)
}
