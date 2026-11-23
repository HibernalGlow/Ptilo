import org.jetbrains.kotlin.gradle.dsl.JvmTarget

plugins {
    alias(libs.plugins.kotlin.multiplatform)
    alias(libs.plugins.android.kotlin.multiplatform.library)
    alias(libs.plugins.kotlin.serialization)
}

kotlin {
    android {
        namespace = "org.ptilo.mediaai.runtime.onnx"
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
            api(project(":mediaai-core"))
            api(project(":mediaai-models"))
            api(libs.kotlinx.coroutines.core)
        }
        androidMain.dependencies {
            implementation(libs.onnxruntime.android.shaft)
        }
        jvmMain.dependencies {
            implementation(libs.onnxruntime.desktop)
        }
        commonTest.dependencies {
            implementation(libs.kotlin.test)
        }
        jvmTest.dependencies {
            implementation(libs.junit4)
        }
    }
}
