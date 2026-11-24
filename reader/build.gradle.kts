import org.gradle.api.tasks.Sync
import org.jetbrains.kotlin.gradle.dsl.JvmTarget

plugins {
    alias(libs.plugins.kotlin.multiplatform)
    alias(libs.plugins.android.kotlin.multiplatform.library)
    alias(libs.plugins.compose.multiplatform)
    alias(libs.plugins.compose.compiler)
}

tasks.withType<Test> {
    // Compose Desktop UI tests run headless with the Skiko software surface.
    systemProperty("java.awt.headless", "true")
}

// Sync Kototoro's pure-Kotlin reader engine (pinned in upstream/kototoro) into generated
// sources, rewriting its package so it cannot collide with Ptilo or other upstreams.
val generatedKototoro = layout.buildDirectory.dir("generated/kototoro")
val kototoroStaging = layout.buildDirectory.dir("kototoro-staging")
/*
val syncKototoroReaderCore = tasks.register<Sync>("syncKototoroReaderCore") {
    val upstreamRoot = rootProject.layout.projectDirectory.dir("upstream/kototoro")
    val coreRoot = upstreamRoot.dir("reader-core/src/commonMain")
    val tapGridRoot = upstreamRoot.dir("core-ui/src/commonMain/kotlin")
    from(coreRoot) {
        include("kotlin/org/skepsun/kototoro/reader/core/**")
    }
    from(tapGridRoot) {
        include(
            "org/skepsun/kototoro/reader/domain/TapGridArea.kt",
            "org/skepsun/kototoro/reader/ui/tapgrid/TapAction.kt",
            "org/skepsun/kototoro/reader/ui/tapgrid/TapGridConfig.kt",
        )
    }
    filesMatching("**/*.kt") {
        filter { line ->
            line.replace("org.skepsun.kototoro.reader", "org.ptilo.reader.kototoro")
        }
    }
    doFirst {
        check(coreRoot.dir("kotlin/org/skepsun/kototoro/reader/core").asFile.isDirectory) {
            "Initialize upstream/kototoro (see upstream/kototoro/UPSTREAM.md) before building the reader."
        }
    }
    into(kototoroStaging)
}
// Copy staging into the compiled source dir while adding the Apache-2.0 "changed" banner.
val finalizeKototoroSources = tasks.register<Sync>("finalizeKototoroSources") {
    dependsOn(syncKototoroReaderCore)
    from(kototoroStaging)
    into(generatedKototoro)
    doLast {
        destinationDir.walkTopDown().filter { it.extension == "kt" }.forEach { file ->
            val banner = "// Generated from upstream/kototoro (Apache-2.0, changed: package rewritten). Do not edit.\n"
            val text = file.readText()
            if (!text.startsWith(banner)) file.writeText(banner + text)
        }
    }
}
*/

kotlin {
    android {
        namespace = "org.ptilo.reader"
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
        commonMain {
            // kotlin.srcDir(finalizeKototoroSources.map { it.destinationDir })
            dependencies {
                // api(project(":core:input-bindings"))
                implementation(libs.compose.ui)
                implementation(libs.compose.ui.graphics)
                implementation(libs.androidx.material3)
                implementation(libs.androidx.ui.tooling)
            }
        }
        commonTest.dependencies {
            implementation(libs.kotlin.test)
        }
        jvmTest.dependencies {
            implementation(libs.junit4)
            implementation(libs.compose.ui.test)
            // Align the transitive coroutines-test with the project's coroutines version.
            implementation("org.jetbrains.kotlinx:kotlinx-coroutines-test:${libs.versions.kotlinxCoroutines.get()}")
        }
    }
}
