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

import org.jetbrains.compose.desktop.application.dsl.TargetFormat

plugins {
    alias(libs.plugins.kotlin.jvm)
    alias(libs.plugins.compose.multiplatform)
    alias(libs.plugins.compose.compiler)
    alias(libs.plugins.compose.hot.reload)
}

dependencies {
    implementation(project(":shared"))
    implementation(project(":core:contracts"))
    implementation(project(":core:domain"))
    implementation(project(":core:application"))
    implementation(project(":infrastructure:config"))
    implementation(project(":infrastructure:storage"))
    implementation(project(":infrastructure:pixiv-network"))
    implementation(libs.compose.ui)
    implementation(libs.androidx.material3)
    implementation(libs.androidx.adaptive)
    implementation(libs.material.kolor)
    implementation(libs.components.resources)
    implementation(compose.desktop.currentOs)

    implementation(project.dependencies.platform(libs.koin.bom))
    implementation(libs.koin.core)
    implementation(libs.koin.compose)
    implementation(libs.filekit.core)

    // 内置浏览器（JavaFX WebView）用于桌面端原生拦截 Pixiv OAuth PKCE 回调
    val jfxVersion = "21.0.5"
    val osName = System.getProperty("os.name").lowercase()
    val osArch = System.getProperty("os.arch").lowercase()
    val jfxClassifier = when {
        osName.contains("mac") && (osArch.contains("aarch64") || osArch.contains("arm")) -> "mac-aarch64"
        osName.contains("mac") -> "mac"
        osName.contains("win") -> "win"
        osArch.contains("aarch64") || osArch.contains("arm") -> "linux-aarch64"
        else -> "linux"
    }
    implementation("org.openjfx:javafx-base:$jfxVersion:$jfxClassifier")
    implementation("org.openjfx:javafx-graphics:$jfxVersion:$jfxClassifier")
    implementation("org.openjfx:javafx-controls:$jfxVersion:$jfxClassifier")
    implementation("org.openjfx:javafx-media:$jfxVersion:$jfxClassifier")
    implementation("org.openjfx:javafx-web:$jfxVersion:$jfxClassifier")
    implementation("org.openjfx:javafx-swing:$jfxVersion:$jfxClassifier")

    // 跨平台桌面端视频硬解运行库（open-ani/mediamp 0.5.1 libmpv + FFmpeg + dav1d，通吃 WebM/VP9/AV1/MP4）
    val mediampVersion = libs.versions.mediamp.get()
    val mediampRuntimeArtifact = when {
        osName.contains("mac") && (osArch.contains("aarch64") || osArch.contains("arm")) -> "mediamp-mpv-runtime-macos-arm64"
        osName.contains("mac") -> "mediamp-mpv-runtime-macos-x64"
        osName.contains("win") && (osArch.contains("aarch64") || osArch.contains("arm")) -> "mediamp-mpv-runtime-windows-arm64"
        osName.contains("win") -> "mediamp-mpv-runtime-windows-x64"
        else -> "mediamp-mpv-runtime-linux-x64"
    }
    runtimeOnly("org.openani.mediamp:$mediampRuntimeArtifact:$mediampVersion")
}

compose.desktop {
    application {
        mainClass = "org.nsh07.pomodoro.MainKt"

        nativeDistributions {
            packageName = "Ptilo"
            packageVersion = libs.versions.app.versionName.get()
            description = "Ptilo — Material 3 Expressive Pixiv Desktop & CLI Client"
            // jpackage 会把该字段原样写进 macOS Info.plist，裸 `&` 会让 plist 不是合法 XML，
            // 导致 app image 缺 identifier、DMG 打包被跳过，因此这里只用纯文本连接词。
            copyright = "Copyright (c) 2025-2026 Ptilo and Tomato Contributors"
            vendor = "Ptilo"
            licenseFile.set(project.file("../LICENSE"))

            targetFormats(
                TargetFormat.AppImage,
                TargetFormat.Deb,
                TargetFormat.Rpm,
                TargetFormat.Dmg,
                TargetFormat.Exe
            )

            val ogVersionName = libs.versions.app.versionName.get()
            val ogVersionCode = libs.versions.app.versionCode.get()

            linux {
                iconFile = project.file("../shared/src/jvmMain/composeResources/drawable/logo.png")
                shortcut = true
                menuGroup = "Graphics;Network;"
                appRelease = ogVersionCode
                appCategory = "GRAPHICS"

                debMaintainer = "ptilo@example.com"
                debPackageVersion = ogVersionName.replace('-', '~')

                rpmLicenseType = "GPLv3"
                rpmPackageVersion = getNativePackageVersion(ogVersionName, ogVersionCode)
            }
            macOS {
                iconFile = project.file("src/main/logo.icns")
                bundleID = "org.ptilo.desktop"
                appCategory = "public.app-category.graphics-design"
                packageVersion = getNativePackageVersion(ogVersionName, ogVersionCode)
                infoPlist {
                    extraKeysRawXml = """
                        <key>CFBundleURLTypes</key>
                        <array>
                            <dict>
                                <key>CFBundleURLName</key>
                                <string>org.ptilo.pixiv.oauth</string>
                                <key>CFBundleURLSchemes</key>
                                <array>
                                    <string>pixiv</string>
                                </array>
                            </dict>
                        </array>
                    """.trimIndent()
                }
            }
            windows {
                iconFile = project.file("src/main/logo.ico")
                description = "Ptilo"
                console = false
                dirChooser = true
                perUserInstall = true
                shortcut = true
                packageVersion = getNativePackageVersion(ogVersionName, ogVersionCode)
            }
        }

        buildTypes.release.proguard {
            isEnabled = false
            optimize = true
        }
    }
}

/**
 * Converts a SemVer string to a native-packager-friendly integer sequence.
 *
 * The patch component is replaced by the version code, which increments on every release and so
 * keeps pre-releases below the release they lead up to.
 *
 * Example:
 *
 * ```
 * "1.8.6"         with version code 34 -> "1.8.34"
 * "2.0.0-alpha01" with version code 36 -> "2.0.36"
 * ```
 */
fun getNativePackageVersion(semanticVersion: String, versionCode: String): String {
    val regex = """^(\d+)\.(\d+)\.(\d+)(?:-([a-zA-Z]+)(\d+))?$""".toRegex()

    val match = regex.matchEntire(semanticVersion)
        ?: throw IllegalArgumentException("Version string does not match the expected format: $semanticVersion")

    val (major, minor) = match.destructured

    return "$major.$minor.$versionCode"
}
