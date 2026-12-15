import java.util.Properties
import java.io.File
import java.net.URI
import java.nio.file.Files
import java.nio.file.StandardCopyOption
import java.security.MessageDigest

plugins {
    id("com.android.application")
    id("dev.flutter.flutter-gradle-plugin")
}

fun loadKeystoreProperties(): Pair<Properties, File?>? {
    val candidates = listOf(
        rootProject.file("key.properties") to listOf("", "app"),
        rootProject.file("../../androidApp/key.properties") to listOf("", "app"),
        rootProject.file("../../../rossi/android/key.properties") to listOf("", "app"),
    )
    for ((propsFile, bases) in candidates) {
        if (!propsFile.isFile) continue
        val props = Properties()
        propsFile.inputStream().use { props.load(it) }
        val declared = props.getProperty("storeFile") ?: continue
        val store = bases.asSequence()
            .map { base ->
                if (base.isEmpty()) File(propsFile.parentFile, declared)
                else File(File(propsFile.parentFile, base), declared)
            }
            .plus(project.file(declared))
            .firstOrNull { it.isFile } ?: continue
        return props to store
    }
    return null
}

val keystore = loadKeystoreProperties()
val ptiloRustJniLibsDir = layout.buildDirectory.dir("generated/ptiloRustJniLibs")

fun flutterPlatformToAbi(platform: String): String = when (platform) {
    "android-arm" -> "armeabi-v7a"
    "android-arm64" -> "arm64-v8a"
    "android-x64" -> "x86_64"
    else -> throw GradleException("未知的 Flutter target-platform：$platform")
}

// Flutter 的 --target-platform 只决定 Dart AOT 产物；插件自带的预编译 .so（mpv/cronet/quickjs 等）
// 仍会按全部 ABI 进包，Flutter Gradle Plugin 在 apply 阶段也会把 defaultConfig.ndk.abiFilters
// 重置为全量 ABI 列表。这里按同一个 target-platform 参数重建 abiFilters（本文件在插件 apply
// 之后执行，故能覆盖），保证 APK 只含被请求的 ABI；未传参数时保留 Flutter 默认行为。
// cargokit 无法解析 AGP 9 的 minor API level 编译 SDK，见该文件注释。
apply(from = "cargokit_compile_sdk_compat.gradle")

val ptiloRequestedAbis: List<String> = (project.findProperty("target-platform") as String?)
    ?.split(',')
    ?.map { it.trim() }
    ?.filter { it.isNotEmpty() }
    ?.map(::flutterPlatformToAbi)
    .orEmpty()

android {
    namespace = "com.hibernalglow.ptilo"
    // flutter_local_notifications / androidx.core 1.19 要求依赖方编译到 37+；
    // 与 flutter/apps/unified 保持一致，显式带上 minor API level。
    compileSdk {
        version = release(37) {
            minorApiLevel = 2
        }
    }
    ndkVersion = "29.0.14206865"

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_21
        targetCompatibility = JavaVersion.VERSION_21
        isCoreLibraryDesugaringEnabled = true
    }

    defaultConfig {
        applicationId = "com.hibernalglow.ptilo"
        minSdk = maxOf(flutter.minSdkVersion, 26)
        targetSdk = flutter.targetSdkVersion
        versionCode = flutter.versionCode
        versionName = flutter.versionName
        if (ptiloRequestedAbis.isNotEmpty()) {
            ndk {
                abiFilters.clear()
                abiFilters.addAll(ptiloRequestedAbis)
            }
        }
    }

    val releaseSigningAvailable = keystore != null

    signingConfigs {
        create("release") {
            if (keystore != null) {
                val (props, storeFile) = keystore
                keyAlias = props.getProperty("keyAlias")
                keyPassword = props.getProperty("keyPassword")
                this.storeFile = storeFile
                storePassword = props.getProperty("storePassword")
            }
        }
    }

    val sharedSigning = if (releaseSigningAvailable) {
        signingConfigs["release"]
    } else {
        logger.lifecycle(
            "release signing unavailable (key.properties missing or keystore not found); " +
                "debug/profile/release all fall back to the debug key",
        )
        signingConfigs.getByName("debug")
    }

    buildTypes {
        getByName("debug").signingConfig = sharedSigning
        getByName("profile").signingConfig = sharedSigning
        getByName("release") {
            signingConfig = sharedSigning
            // 体积优先：R8 去掉未引用类/方法，并回收未引用资源。
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(
                getDefaultProguardFile("proguard-android-optimize.txt"),
                "proguard-ptilo-rust.pro",
            )
        }
    }

    val libcppJniLibsDir = layout.buildDirectory.dir("generated/libcppJniLibs")

    sourceSets {
        getByName("main") {
            jniLibs.srcDir(libcppJniLibsDir.get().asFile)
            jniLibs.srcDir(ptiloRustJniLibsDir.get().asFile)
        }
    }

    packaging {
        jniLibs {
            // Match the shared Rust staging script, including incremental builds.
            excludes += setOf("**/libvenire_xsh.so", "**/libvenire_go_hub.so")
            pickFirsts += "**/libc++_shared.so"
            // APK 体积优先：.so 在包里压缩，安装时解包到 nativeLibraryDir。
            useLegacyPackaging = true
        }
    }
}

kotlin {
    compilerOptions {
        jvmTarget = org.jetbrains.kotlin.gradle.dsl.JvmTarget.JVM_21
    }
}

val ptiloVerifierVersion = "0.2.0"
val ptiloVerifierRevision = "1aa691352a5e0c215210dfc9a3c2f2078639dc91"
val ptiloVerifierSha = "aa021794230fbc2f0be355999e2cf67398dd563de066a2e17001ffbd0b69101b"
val ptiloVerifierName = "rustls-platform-verifier-$ptiloVerifierVersion.aar"
val ptiloVerifierUrl = "https://raw.githubusercontent.com/rustls/rustls-platform-verifier/" +
    "$ptiloVerifierRevision/android-release-support/maven/org/rustls/rustls-platform-verifier/" +
    "$ptiloVerifierVersion/$ptiloVerifierName"
val ptiloVerifierAar = layout.buildDirectory.file("generated/ptiloVerifier/$ptiloVerifierName")
val preparePtiloVerifier = tasks.register("preparePtiloVerifier") {
    inputs.property("url", ptiloVerifierUrl)
    inputs.property("sha256", ptiloVerifierSha)
    outputs.file(ptiloVerifierAar)
    doLast {
        val destination = ptiloVerifierAar.get().asFile.toPath()
        Files.createDirectories(destination.parent)
        val download = Files.createTempFile(destination.parent, "verifier-", ".aar")
        try {
            val connection = URI.create(ptiloVerifierUrl).toURL().openConnection().apply {
                connectTimeout = 15_000
                readTimeout = 30_000
            }
            connection.getInputStream().use {
                Files.copy(it, download, StandardCopyOption.REPLACE_EXISTING)
            }
            val sha = MessageDigest.getInstance("SHA-256").digest(Files.readAllBytes(download))
                .joinToString("") { "%02x".format(it) }
            check(sha == ptiloVerifierSha) { "Unexpected SHA-256 for $ptiloVerifierName: $sha" }
            Files.move(download, destination, StandardCopyOption.REPLACE_EXISTING)
        } finally {
            Files.deleteIfExists(download)
        }
    }
}

// 纯 Rust 后端：已摘除全部 11 个 org.ptilo:* KMP 模块、Room3、OkHttp 与 core_jvm/ptilo_bridge。
dependencies {
    coreLibraryDesugaring("com.android.tools:desugar_jdk_libs:2.1.5")
    implementation(files(ptiloVerifierAar).builtBy(preparePtiloVerifier))
}

flutter {
    source = "../.."
}

val prepareLibcppShared = tasks.register("prepareLibcppShared") {
    val outDir = layout.buildDirectory.dir("generated/libcppJniLibs")
    val appExt = project.extensions.getByType(com.android.build.api.dsl.ApplicationExtension::class.java)
    val configuredNdkVersion = appExt.ndkVersion
    val configuredNdkDir = androidComponents.sdkComponents.ndkDirectory
    outputs.dir(outDir)
    doLast {
        val ndkDir = sequenceOf(
            configuredNdkDir.orNull?.asFile,
            System.getenv("ANDROID_NDK_HOME")?.let(::File),
            System.getenv("ANDROID_NDK_ROOT")?.let(::File),
            System.getenv("ANDROID_HOME")?.let { File(it, "ndk/$configuredNdkVersion") },
            System.getenv("ANDROID_SDK_ROOT")?.let { File(it, "ndk/$configuredNdkVersion") },
        ).firstOrNull { it != null && it.isDirectory }
            ?: error("找不到 Android NDK ($configuredNdkVersion)，无法为 libwindcore.so 打包 libc++_shared.so")

        val prebuiltDir = File(ndkDir, "toolchains/llvm/prebuilt")
            .listFiles()
            ?.firstOrNull { it.isDirectory }
            ?: error("NDK 目录下找不到 toolchains/llvm/prebuilt/*：$ndkDir")

        val abiToTriple = mapOf(
            "arm64-v8a" to "aarch64-linux-android",
            "x86_64" to "x86_64-linux-android",
            "armeabi-v7a" to "arm-linux-androideabi",
        )
        var copied = 0
        for ((abi, triple) in abiToTriple) {
            val src = File(prebuiltDir, "sysroot/usr/lib/$triple/libc++_shared.so")
            if (!src.isFile) continue
            val dst = File(outDir.get().asFile, "$abi/libc++_shared.so")
            dst.parentFile.mkdirs()
            src.copyTo(dst, overwrite = true)
            copied++
        }
        check(copied > 0) {
            "在 $prebuiltDir/sysroot/usr/lib 下未找到任何 libc++_shared.so"
        }
    }
}

val ptiloRepo = rootProject.layout.projectDirectory.dir("../../../..")
val ptiloPlatforms = providers.gradleProperty("target-platform")
    .orElse("android-arm,android-arm64,android-x64")
val androidApp = extensions.getByType(com.android.build.api.dsl.ApplicationExtension::class.java)
val ptiloNdk = androidComponents.sdkComponents.ndkDirectory
val ptiloMinSdk = checkNotNull(androidApp.defaultConfig.minSdk)
val buildPtiloRust = tasks.register<Exec>("buildPtiloRust") {
    val script = ptiloRepo.file("tools/ptilo_native/build_android.sh").asFile
    inputs.file(script)
    // xsh is suspended. The Rust build has no Go inputs (ADR-0031).
    inputs.files(fileTree(ptiloRepo.dir("core/venire_social_core")) {
        include("**/*.rs", "Cargo.toml")
    })
    inputs.files(fileTree(ptiloRepo.dir("vendor/ptilo/rust")) {
        include("**/*.rs", "**/Cargo.toml", "Cargo.lock", "**/*.sql")
        exclude("target/**")
    })
    inputs.files(fileTree(ptiloRepo.dir("vendor/ptilo/upstream/pixiv-api")) {
        include("Cargo.toml", "src/**")
    })
    inputs.property("targetPlatforms", ptiloPlatforms)
    inputs.property("minSdk", ptiloMinSdk)
    inputs.property("ndk", ptiloNdk.map { it.asFile.absolutePath })
    outputs.dir(ptiloRustJniLibsDir)
    val platforms = ptiloPlatforms.get().split(',').filter { it.isNotBlank() }
    commandLine(
        listOf("bash", script.absolutePath, ptiloNdk.get().asFile.absolutePath, ptiloMinSdk.toString(),
            ptiloRustJniLibsDir.get().asFile.absolutePath) + platforms,
    )
}

tasks.matching { it.name == "preBuild" || (it.name.startsWith("merge") && it.name.endsWith("JniLibFolders")) }
    .configureEach {
        dependsOn(prepareLibcppShared, buildPtiloRust)
    }

afterEvaluate {
    val app = extensions.getByType(com.android.build.api.dsl.ApplicationExtension::class.java)
    val mainApplicationId = app.defaultConfig.applicationId
    app.buildTypes.forEach { buildType ->
        check(buildType.applicationIdSuffix == null) {
            "buildType '${buildType.name}' 设置了 applicationIdSuffix=" +
                "'${buildType.applicationIdSuffix}'；debug / profile / release 必须共用包名 $mainApplicationId。"
        }
    }
}
