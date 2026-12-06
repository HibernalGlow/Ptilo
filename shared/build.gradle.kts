/*
 * Copyright (c) 2026 Nishant Mishra
 *
 * This file is part of Tomato - a minimalist pomodoro timer for Android.
 *
 * Tomato is free software: you can redistribute it and/or modify it under the terms of the GNU
 * General Public License as published by the Free Software Foundation, either version 3 of the
 * License, or (at your option) any later version.
 *
 * Tomato is distributed in the hope that it will be useful, but WITHOUT ANY WARRANTY; without even
 * the implied warranty of MERCHANTABILITY or FITNESS FOR A PARTICULAR PURPOSE. See the GNU General
 * Public License for more details.
 *
 * You should have received a copy of the GNU General Public License along with Tomato.
 * If not, see <https://www.gnu.org/licenses/>.
 */

import com.codingfeline.buildkonfig.compiler.FieldSpec.Type.BOOLEAN
import com.codingfeline.buildkonfig.compiler.FieldSpec.Type.INT
import com.codingfeline.buildkonfig.compiler.FieldSpec.Type.STRING
import org.gradle.api.tasks.testing.logging.TestExceptionFormat
import org.gradle.api.tasks.testing.logging.TestLogEvent
import org.jetbrains.kotlin.gradle.dsl.JvmTarget

plugins {
    alias(libs.plugins.kotlin.multiplatform)
    alias(libs.plugins.android.kotlin.multiplatform.library)
    alias(libs.plugins.compose.multiplatform)
    alias(libs.plugins.compose.compiler)
    alias(libs.plugins.kotlin.serialization)
    alias(libs.plugins.ksp)
    alias(libs.plugins.koin.compiler)

    alias(libs.plugins.buildKonfig)
}

tasks.withType(Test::class) {
    systemProperty("room.schemaDir", "$projectDir/schemas")
    // Compose desktop UI tests run headless in CI (Skiko software surface).
    systemProperty("java.awt.headless", "true")
    System.getProperty("ptilo.visualAudit.outDir")?.takeIf { it.isNotBlank() }?.let {
        systemProperty("ptilo.visualAudit.outDir", it)
    }
    testLogging {
        exceptionFormat = TestExceptionFormat.FULL
        events = setOf(TestLogEvent.PASSED, TestLogEvent.SKIPPED, TestLogEvent.FAILED)
        showStandardStreams = true
    }
}

koinCompiler {
    compileSafety.set(false)
}

// 直接复用 upstream/pixiv-shaft 的漫画阅读器核心纯 Kotlin 源码（预取器、会话统计追踪器）
// 并从上游 ComicReaderSettings.kt 实时提取核心枚举，确保 git submodule update --remote 可自动同步上游更新。
val syncUpstreamShaftComicReaderSources = tasks.register("syncUpstreamShaftComicReaderSources") {
    val upstreamDir = rootProject.file("upstream/pixiv-shaft/app/src/main/java/ceui/pixiv/ui/comic/reader")
    val pureFiles = listOf("ComicStatsTracker.kt", "ComicPagePrefetcher.kt")
    val settingsFile = upstreamDir.resolve("ComicReaderSettings.kt")
    val outputDir = layout.buildDirectory.dir("generated/upstream-shaft-comic/kotlin/ceui/pixiv/ui/comic/reader")
    inputs.files(pureFiles.map { upstreamDir.resolve(it) } + settingsFile)
    outputs.dir(outputDir)
    doLast {
        val out = outputDir.get().asFile
        out.mkdirs()
        pureFiles.forEach { name ->
            val src = upstreamDir.resolve(name).readText()
            out.resolve(name).writeText("// Synced directly from upstream/pixiv-shaft. Do not edit.\n$src")
        }
        val settingsSrc = settingsFile.readText()
        val enumLines = settingsSrc.lineSequence()
            .map { it.trim() }
            .filter { it.startsWith("enum class ") }
            .toList()
        check(enumLines.size >= 4) { "Expected ReadingMode/PageDirection/FitMode/FlipAnim enums in upstream ComicReaderSettings.kt" }
        val shim = buildString {
            appendLine("// Generated enums from upstream/pixiv-shaft ComicReaderSettings.kt. Do not edit.")
            appendLine("package ceui.pixiv.ui.comic.reader")
            appendLine()
            appendLine("/** 跨平台桥接单例：保留上游 ComicReaderSettings 的枚举定义与预取器所需的实时参数读取。 */")
            appendLine("object ComicReaderSettings {")
            enumLines.forEach { appendLine("    $it") }
            appendLine()
            appendLine("    @Volatile var preloadAhead: Int = 2")
            appendLine("    @Volatile var loadOriginal: Boolean = true")
            appendLine("}")
        }
        out.resolve("ComicReaderSettings.kt").writeText(shim)
    }
}

// 直接复用 upstream/pixiv-shaft 的 RIFE 动图补帧核心纯 Kotlin 源码与模型下载器，确保上游更新无缝继承。
val syncUpstreamShaftRifeSources = tasks.register("syncUpstreamShaftRifeSources") {
    val upstreamDir = rootProject.file("upstream/pixiv-shaft/app/src/main/java")
    val filesToSync = listOf(
        "ceui/pixiv/ui/interpolate/RifeInterpolator.kt",
        "ceui/pixiv/ui/interpolate/RifeModel.kt",
        "ceui/pixiv/ui/interpolate/RifeModelManager.kt",
        "ceui/pixiv/ui/common/DownloadableModel.kt",
        "ceui/pixiv/ui/common/ModelDownloadManager.kt",
        "ceui/pixiv/ui/common/ModelArchiveInstaller.kt"
    )
    val outputDir = layout.buildDirectory.dir("generated/upstream-shaft-rife/kotlin")
    inputs.files(filesToSync.map { upstreamDir.resolve(it) })
    outputs.dir(outputDir)
    doLast {
        val out = outputDir.get().asFile
        filesToSync.forEach { relPath ->
            val srcFile = upstreamDir.resolve(relPath)
            check(srcFile.isFile) { "Upstream shaft file missing: $relPath" }
            val targetFile = out.resolve(relPath)
            targetFile.parentFile.mkdirs()
            val content = srcFile.readText()
            targetFile.writeText("// Synced directly from upstream/pixiv-shaft. Do not edit.\n$content")
        }
    }
}

compose.resources {
    publicResClass = true
    // Keep the historical package so existing `tomato.shared.generated.resources` imports stay valid
    // after the root project was renamed to Ptilo.
    packageOfResClass = "tomato.shared.generated.resources"
}

kotlin {
    android {
        namespace = "org.nsh07.pomodoro.shared"
        compileSdk {
            version = release(libs.versions.app.targetSdk.get().toInt()) {
                minorApiLevel = libs.versions.app.minorApiLevel.get().toInt()
            }
        }
        minSdk = libs.versions.app.minSdk.get().toInt()

        compilerOptions {
            jvmTarget.set(JvmTarget.JVM_17)
        }

        androidResources {
            enable = true
        }

        withHostTest {}
    }

    jvm()

    sourceSets {
        commonMain.dependencies {
            api(project(":core:contracts"))
            api(project(":reader"))
            api(project(":gesture-engine:compose"))
            api(project(":core:domain"))
            api(project(":core:application"))
            api(project(":infrastructure:config"))
            api(project(":infrastructure:storage"))
            api(project(":infrastructure:pixiv-network"))
            api(project(":infrastructure:booru-network"))
            api(project(":infrastructure:media-player"))
            api(project(":infrastructure:sync"))
            api(project(":plugins:ptilo-host"))
            api(libs.kotlinx.serialization.json)
            implementation(libs.components.resources)
            implementation(libs.compose.ui)
            implementation(libs.compose.ui.graphics)
            implementation(libs.androidx.ui.tooling)
            implementation(libs.androidx.lifecycle.runtime)
            implementation(libs.androidx.lifecycle.viewmodel)
            implementation(libs.androidx.lifecycle.viewmodel.compose)
            implementation(libs.androidx.material3)
            implementation(libs.androidx.adaptive)

            implementation(libs.androidx.navigation3.ui)
            implementation(libs.androidx.compose.adaptive.navigation3)

            implementation(project.dependencies.platform(libs.koin.bom))
            implementation(libs.koin.core)
            implementation(libs.koin.compose)
            implementation(libs.koin.compose.viewmodel)

            implementation(libs.androidx.room.runtime)

            implementation(libs.vico.compose.m3)
            implementation(libs.kizitonwose.calendar.compose.multiplatform)
            implementation(libs.material.kolor)
            implementation(libs.reorderable)

            implementation(libs.filekit.core) // file handling
        }

        commonTest.dependencies {
            implementation(libs.kotlin.test)
        }

        val androidJvmMain by creating {
            dependsOn(commonMain.get())
            kotlin.srcDir(syncUpstreamShaftComicReaderSources.map { layout.buildDirectory.dir("generated/upstream-shaft-comic/kotlin").get() })
        }

        androidMain {
            dependsOn(androidJvmMain)
            kotlin.srcDir(syncUpstreamShaftRifeSources.map { layout.buildDirectory.dir("generated/upstream-shaft-rife/kotlin").get() })
            dependencies {
                implementation(libs.androidx.activity.compose)
                implementation(libs.androidx.core.ktx)

                implementation(libs.koin.android)
            }
        }

        androidInstrumentedTest.dependencies {
            implementation(libs.androidx.junit)
            implementation(libs.androidx.espresso.core)
            implementation(libs.androidx.ui.test.junit4)
        }

        jvmMain {
            dependsOn(androidJvmMain)
            dependencies {
                implementation(libs.kotlinx.coroutines.swing)
                implementation(libs.androidx.sqlite.bundled)

                implementation(libs.filekit.dialogs.compose)

                implementation(libs.jlayer.player) // MP3 playback
            }
        }

        jvmTest.dependencies {
            implementation(libs.androidx.room.testing)
            implementation(libs.androidx.sqlite.bundled)
            implementation(libs.compose.ui.test)
        }
    }
}

buildkonfig {
    packageName = "org.nsh07.pomodoro"
    defaultConfigs {
        buildConfigField(INT, "VERSION_CODE", libs.versions.app.versionCode.get())
        buildConfigField(STRING, "VERSION_NAME", libs.versions.app.versionName.get())
        buildConfigField(STRING, "DATABASE_NAME", "app_database")
    }

    targetConfigs {
        create("jvm") {
            buildConfigField(
                BOOLEAN,
                "DEBUG",
                if (
                    gradle.startParameter.taskNames.any {
                        it.contains("run", true)
                    }
                ) "true" else "false"
            )
        }
    }
}

dependencies {
    add("kspAndroid", libs.androidx.room.compiler)
    add("kspJvm", libs.androidx.room.compiler)
}

ksp {
    arg("room.schemaLocation", "$projectDir/schemas")
}

androidComponents {
    onVariants { variant ->
        variant.sources.res?.addStaticSourceDirectory("src/commonMain/composeResources")
    }
}

val testRustEngine = providers.environmentVariable("PTILO_TEST_ENGINE_LIB")
tasks.named<Test>("jvmTest") {
    if (testRustEngine.isPresent) {
        val enginePath = testRustEngine.get()
        val testHome = temporaryDir.resolve("ptilo-jni-test")
        inputs.file(enginePath)
        jvmArgs("-Xcheck:jni")
        // Never touch the interactive app's settings, log, or signed-in database.
        systemProperty("user.home", testHome.absolutePath)
        environment("PTILO_RUST_ENGINE_LIB", enginePath)
        environment("PTILO_RUST_DB_PATH", testHome.resolve("rust-test.db").absolutePath)
        environment("PTILO_DISABLE_RUST_ENGINE", "0")
        environment("PTILO_RUST_STRICT", "1")
        environment("PTILO_RUST_LOG", "0")
        environment("PTILO_RUST_FILE_LOG", "0")
    }
}
