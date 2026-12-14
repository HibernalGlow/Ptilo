import org.jetbrains.kotlin.gradle.dsl.JvmTarget

plugins {
    alias(libs.plugins.kotlin.multiplatform)
    alias(libs.plugins.android.kotlin.multiplatform.library)
}

// Compile the actual Gobley sources independently of the legacy CMP source generators.
val bindings = rootProject.layout.projectDirectory.dir("rust/bindings/ptilo-uniffi")

kotlin {
    android {
        namespace = "org.ptilo.bindings.rust"
        compileSdk {
            version = release(libs.versions.app.targetSdk.get().toInt()) {
                minorApiLevel = libs.versions.app.minorApiLevel.get().toInt()
            }
        }
        minSdk = libs.versions.app.minSdk.get().toInt()
        compilerOptions { jvmTarget.set(JvmTarget.JVM_17) }
    }
    val desktop = jvm {
        compilerOptions { jvmTarget.set(JvmTarget.JVM_17) }
    }
    sourceSets {
        commonMain {
            kotlin.srcDir(bindings.dir("generated/commonMain/kotlin"))
            dependencies {
                implementation(libs.kotlinx.coroutines.core)
                implementation("org.jetbrains.kotlinx:atomicfu:0.26.1")
            }
        }
        androidMain {
            kotlin.srcDir(bindings.dir("generated/androidMain/kotlin"))
            dependencies { implementation("net.java.dev.jna:jna:5.18.1@aar") }
        }
        jvmTest { kotlin.srcDir(bindings.dir("tests")) }
        jvmMain {
            kotlin.srcDir(bindings.dir("generated/jvmMain/kotlin"))
            dependencies { implementation("net.java.dev.jna:jna:5.18.1") }
        }
    }

    val tests = desktop.compilations.getByName("test")
    tasks.register<JavaExec>("telegramSmoke") {
        group = "verification"
        description = "Check generated suspend calls against PTILO_RUST_LIB with an isolated database."
        dependsOn(tests.compileTaskProvider)
        classpath(tests.output.allOutputs, tests.runtimeDependencyFiles)
        mainClass.set("TelegramSmokeKt")
        environment("PTILO_FREYA_DISABLE", "1")
        val library = providers.environmentVariable("PTILO_RUST_LIB")
        doFirst {
            val path = library.orNull
            require(path != null && File(path).isAbsolute && File(path).isFile) {
                "Set PTILO_RUST_LIB to an absolute path to the built ptilo_uniffi library"
            }
            systemProperty("uniffi.component.ptilo_uniffi.libraryOverride", path)
        }
    }
}
