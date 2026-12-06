/*
 * Copyright (c) 2025-2026 Nishant Mishra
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

import java.util.Properties
import org.gradle.api.tasks.testing.logging.TestExceptionFormat
import org.gradle.api.tasks.testing.logging.TestLogEvent
import org.jetbrains.kotlin.gradle.dsl.JvmTarget

plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.compose.multiplatform)
    alias(libs.plugins.compose.compiler)
    alias(libs.plugins.kotlin.serialization)
    alias(libs.plugins.ksp)
    alias(libs.plugins.koin.compiler)
}

tasks.withType(Test::class) {
    testLogging {
        exceptionFormat = TestExceptionFormat.FULL
        events = setOf(TestLogEvent.PASSED, TestLogEvent.SKIPPED, TestLogEvent.FAILED)
        showStandardStreams = true
    }
}

// Release 签名材料由 Infisical 在构建前现场写出（见 script/android/prepare_signing_from_infisical.py）：
// androidApp/key.properties + androidApp/keystore.jks，两者均已加入 .gitignore，不入库。
val keystoreProperties = Properties()
val keystorePropertiesFile = project.file("key.properties")
if (keystorePropertiesFile.exists()) {
    keystorePropertiesFile.inputStream().use { keystoreProperties.load(it) }
}
val releaseSigningAvailable = keystorePropertiesFile.exists() &&
    keystoreProperties.getProperty("keyAlias") != null &&
    keystoreProperties.getProperty("storeFile") != null

// This is a separate, opt-in FOSS debug APK with its own application data.
val rustStrictQa = providers.gradleProperty("ptiloRustStrictQa").map { it.toBooleanStrict() }.orElse(false).get()
val rustQaJniDir = providers.gradleProperty("ptiloRustQaJniDir").orNull?.let(::file)
val rustQaTlsVerifier = providers.gradleProperty("ptiloRustQaTlsVerifier").orNull?.let(::file)
if (rustStrictQa) {
    require(rustQaTlsVerifier?.isFile == true) { "Missing Rust QA TLS verifier AAR; run script/android/build_rust_strict_apk.sh" }
    require(rustQaJniDir != null) { "Use script/android/build_rust_strict_apk.sh to build the Rust QA APK" }
    require(!providers.gradleProperty("ptiloLegacyDebugBridge").orNull.equals("true", ignoreCase = true))
    require(providers.gradleProperty("ptiloAbis").orNull in listOf(null, "arm64-v8a"))
}

android {
    namespace = "org.nsh07.pomodoro"
    compileSdk {
        version = release(libs.versions.app.targetSdk.get().toInt()) {
            minorApiLevel = libs.versions.app.minorApiLevel.get().toInt()
        }
    }

    val legacyDebugBridge = (findProperty("ptiloLegacyDebugBridge") as String?)
        ?.equals("true", ignoreCase = true) == true

    defaultConfig {
        // 独立包名，避免与原版 Tomato (org.nsh07.pomodoro) 冲突；
        // 仅传 -PptiloLegacyDebugBridge=true 时临时切回原旧 debug 包名以覆盖安装导出数据。
        applicationId = if (legacyDebugBridge) "org.nsh07.pomodoro.debug" else "com.hibernalglow.ptilo"

        minSdk = libs.versions.app.minSdk.get().toInt()
        targetSdk = libs.versions.app.targetSdk.get().toInt()
        versionCode = libs.versions.app.versionCode.get().toInt()
        versionName = libs.versions.app.versionName.get()

        buildConfigField("boolean", "PTILO_RUST_STRICT_QA", "false")
        manifestPlaceholders["ptiloAppLabel"] = "@string/app_name"

        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"

        androidResources {
            generateLocaleConfig = true
        }

        // 只打真机架构：arm64-v8a 覆盖 2017 年后的全部 Android 设备。
        // x86/x86_64 仅供模拟器，armeabi-v7a 是 32 位老设备，三者合计约 30MB 原生库。
        // 需要模拟器包时用 -PptiloAbis=x86_64 覆盖。
        val abiOverride = (findProperty("ptiloAbis") as String?)
            ?.split(",")
            ?.map { it.trim() }
            ?.filter { it.isNotEmpty() }
            ?: listOf("arm64-v8a")
        ndk {
            abiFilters += abiOverride
        }
    }

    signingConfigs {
        create("release") {
            if (releaseSigningAvailable) {
                keyAlias = keystoreProperties.getProperty("keyAlias")
                keyPassword = keystoreProperties.getProperty("keyPassword")
                storeFile = keystoreProperties.getProperty("storeFile")?.let { project.file(it) }
                storePassword = keystoreProperties.getProperty("storePassword")
            }
        }
    }

    buildTypes {
        release {
            isMinifyEnabled = true
            proguardFiles("proguard-rules-ech.pro")
            isShrinkResources = true
            signingConfig = if (releaseSigningAvailable) {
                signingConfigs.getByName("release")
            } else {
                logger.lifecycle(
                    "release signing unavailable (androidApp/key.properties missing); " +
                        "falling back to debug signing"
                )
                signingConfigs.getByName("debug")
            }
            buildConfigField("String", "REVENUECAT_API_KEY", "\"goog_jBpRIBjTYvhKYluCqkPXSHbuFbX\"")
        }
        debug {
            // 默认与 release 共用 com.hibernalglow.ptilo 与 release 签名，覆盖安装即可共享数据目录。
            // 仅在构建「旧 debug 过渡迁移包」时传 -PptiloLegacyDebugBridge=true，保留原 org.nsh07.pomodoro.debug 包名与 debug 签名。
            val legacyDebugBridge = (findProperty("ptiloLegacyDebugBridge") as String?)
                ?.equals("true", ignoreCase = true) == true
            if (legacyDebugBridge) {
                applicationIdSuffix = ""
            } else if (releaseSigningAvailable) {
                signingConfig = signingConfigs.getByName("release")
            }
            if (rustStrictQa) {
                applicationIdSuffix = ".rustqa"
                buildConfigField("boolean", "PTILO_RUST_STRICT_QA", "true")
                manifestPlaceholders["ptiloAppLabel"] = "Ptilo Rust QA"
            }
            buildConfigField("String", "REVENUECAT_API_KEY", "\"test_YwOIjOuWhXcnCqSuqlIzMlstGeW\"")
        }
    }

    flavorDimensions += "version"
    productFlavors {
        create("foss") {
            dimension = "version"
            isDefault = true
            proguardFiles(
                getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules-foss.pro"
            )
        }
        create("play") {
            dimension = "version"
            versionNameSuffix = "-play"
            proguardFiles(
                getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules-play.pro"
            )
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    buildFeatures {
        compose = true
        buildConfig = true
    }
    packaging {
        jniLibs {
            useLegacyPackaging = true
        }
    }
    dependenciesInfo {
        includeInApk = false
        includeInBundle = false
    }
    sourceSets {
        if (rustStrictQa) getByName("debug").jniLibs.srcDir(requireNotNull(rustQaJniDir))
        getByName("main") {
            res.directories.addAll(
                listOf(
                    "src/main/res",
                    "${project(":shared").projectDir}/src/commonMain/composeResources"
                )
            )
        }
    }
}

androidComponents {
    beforeVariants { variant ->
        if (rustStrictQa && (variant.buildType != "debug" || ("version" to "foss") !in variant.productFlavors)) {
            variant.enable = false
        }
    }
}


kotlin {
    compilerOptions {
        jvmTarget.set(JvmTarget.JVM_17)
    }
}
ksp {
    arg("room.schemaLocation", "$projectDir/schemas")
}

koinCompiler {
    compileSafety.set(false)
}

dependencies {
    if (rustStrictQa) "debugImplementation"(files(requireNotNull(rustQaTlsVerifier)))
    androidTestImplementation(libs.androidx.junit)
    androidTestImplementation("androidx.test:runner:1.3.0")
    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.lifecycle.runtime)
    implementation(libs.androidx.lifecycle.viewmodel)
    implementation(libs.androidx.lifecycle.viewmodel.compose)
    implementation(libs.androidx.activity.compose)
    implementation(libs.androidx.adaptive)
    implementation(libs.compose.ui)
    implementation(libs.androidx.material3)

    implementation(libs.androidx.glance.appwidget)
    implementation(libs.androidx.glance.material3)
    implementation(libs.androidx.glance.preview)
    implementation(libs.androidx.glance.appwidget.preview)
    implementation("androidx.work:work-runtime-ktx:2.10.0")

    "playImplementation"(libs.revenuecat.purchases)
    "playImplementation"(libs.revenuecat.purchases.ui)

    // koin
    implementation(project.dependencies.platform(libs.koin.bom))
    implementation(libs.koin.core)
    implementation(libs.koin.android)
    implementation(libs.ncnn.android.shaft)

    implementation(project(":shared"))
}