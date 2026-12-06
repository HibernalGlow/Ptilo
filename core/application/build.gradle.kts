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

abstract class GenerateShaftCaptionText : DefaultTask() {
    @get:InputFile abstract val exporter: RegularFileProperty
    @get:InputFile abstract val novelTask: RegularFileProperty
    @get:OutputDirectory abstract val output: DirectoryProperty

    @TaskAction
    fun generate() {
        // Reuse just the pure text routines; the exporter itself owns Android storage and app state.
        val content = extract(exporter, "    private fun buildContent(illust: Illust, caption: String): String {", "    }")
        val cleanup = extract(novelTask, "        fun replaceBrWithNewLine(input: String?): String {", "        }")
        val target = output.file("ShaftCaptionText.kt").get().asFile
        target.parentFile.mkdirs()
        target.writeText(
            """// Generated from upstream/pixiv-shaft.
               |package org.ptilo.core.application
               |
               |import org.ptilo.core.domain.PixivIllust
               |
               |internal fun shaftCaptionText(illust: PixivIllust, caption: String): String {$content
               |}
               |
               |internal fun shaftCleanCaption(input: String?): String {$cleanup
               |}
               |""".trimMargin()
        )
    }

    private fun extract(source: RegularFileProperty, declaration: String, closing: String): String {
        val file = source.get().asFile
        val lines = file.readLines()
        val start = lines.indexOf(declaration)
        val body = lines.drop(start + 1)
        val end = body.indexOf(closing)
        check(start >= 0 && end > 0) { "Shaft's caption text routine in ${file.name} changed; review the adapter." }
        return body.take(end).joinToString(separator = "\n", prefix = "\n")
    }
}

val generateShaftCaptionText = tasks.register<GenerateShaftCaptionText>("generateShaftCaptionText") {
    val shaft = rootProject.layout.projectDirectory.dir("upstream/pixiv-shaft/app/src/main/java/ceui/pixiv")
    exporter.set(shaft.file("download/IllustCaptionExporter.kt"))
    novelTask.set(shaft.file("ui/task/DownloadNovelTask.kt"))
    output.set(layout.buildDirectory.dir("generated/shaft-caption-text"))
}

kotlin {
    android {
        namespace = "org.ptilo.core.application"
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

    val gobleyBindings = rootProject.layout.projectDirectory.dir("rust/bindings/ptilo-uniffi/generated")
    sourceSets {
        commonMain.get().kotlin.srcDir(generateShaftCaptionText)
        val androidJvmMain by creating {
            dependsOn(commonMain.get())
            kotlin.srcDir(gobleyBindings.dir("commonMain/kotlin"))
            dependencies { implementation("org.jetbrains.kotlinx:atomicfu:0.26.1") }
        }
        androidMain {
            dependsOn(androidJvmMain)
            kotlin.srcDir(gobleyBindings.dir("androidMain/kotlin"))
            dependencies { implementation("net.java.dev.jna:jna:5.18.1@aar") }
        }
        jvmMain {
            dependsOn(androidJvmMain)
            kotlin.srcDir(gobleyBindings.dir("jvmMain/kotlin"))
            dependencies { implementation("net.java.dev.jna:jna:5.18.1") }
        }

        commonMain.dependencies {
            api(project(":core:domain"))
            api(project(":core:contracts"))
            api(project(":infrastructure:config"))
        }
        commonTest.dependencies {
            implementation(libs.kotlin.test)
        }
        jvmTest.dependencies {
            implementation(libs.junit4)
        }
    }
}
