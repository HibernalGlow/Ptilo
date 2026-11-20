import org.jetbrains.kotlin.gradle.dsl.JvmTarget

plugins {
    alias(libs.plugins.kotlin.multiplatform)
    alias(libs.plugins.android.kotlin.multiplatform.library)
    alias(libs.plugins.kotlin.serialization)
    // 该模块通过 extraHostBindings 调用 Zipline.bind，必须由编译器插件改写
    alias(libs.plugins.zipline)
}

kotlin {
    android {
        namespace = "org.ptilo.plugins.host"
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
                api(project(":plugin-system:manager"))
                api(project(":plugins:ptilo-api"))
                api(project(":core:application"))
                api(libs.kotlinx.serialization.json)
            }
        }
        val androidJvmMain by creating {
            dependsOn(commonMain)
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
        val jvmTest by getting {
            dependencies {
                implementation(libs.junit4)
            }
        }
    }
}
