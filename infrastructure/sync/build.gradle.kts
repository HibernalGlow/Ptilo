import org.jetbrains.kotlin.gradle.dsl.JvmTarget

plugins {
    alias(libs.plugins.kotlin.multiplatform)
    alias(libs.plugins.android.kotlin.multiplatform.library)
    alias(libs.plugins.kotlin.serialization)
}

kotlin {
    android {
        namespace = "org.ptilo.infrastructure.sync"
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
        val commonMain by getting {
            dependencies {
                api(project(":core:domain"))
                api(project(":infrastructure:config"))
                api(libs.kotlinx.serialization.json)
                api("org.ptilo.mediaai:mediaai-core")
                api("org.ptilo.mediaai:mediaai-models")
                api("org.ptilo.mediaai:mediaai-runtime-cloud")
                api("org.ptilo.mediaai:mediaai-runtime-onnx")
                api("org.ptilo.mediaai:mediaai-vision")
                api("org.ptilo.mediaai:mediaai-comic")
            }
        }

        val androidJvmMain by creating {
            dependsOn(commonMain)
            dependencies {
                api(libs.okhttp)
                api(libs.kotlinx.coroutines.core)
            }
        }

        val androidMain by getting {
            dependsOn(androidJvmMain)
        }

        val jvmMain by getting {
            dependsOn(androidJvmMain)
        }

        val commonTest by getting {
            dependencies {
                implementation(libs.kotlin.test)
            }
        }
    }
}
