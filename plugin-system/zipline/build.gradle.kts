import org.jetbrains.kotlin.gradle.dsl.JvmTarget

plugins {
    alias(libs.plugins.kotlin.multiplatform)
    alias(libs.plugins.android.kotlin.multiplatform.library)
    alias(libs.plugins.kotlin.serialization)
    // 必须应用 Zipline 编译器插件：JVM 侧 Zipline.bind 是运行期会抛异常的桩，
    // 只有编译器插件会在编译期把它替换成真正的适配器调用。
    alias(libs.plugins.zipline)
}

kotlin {
    android {
        namespace = "org.ptilo.plugin.zipline"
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
                api(project(":plugin-system:api"))
                api(libs.zipline)
                // ZiplineFile：解包 .zipline 容器（Zipline 头 + QuickJS 字节码）后交给 loadJsModule
                api(libs.zipline.loader)
                api(libs.okio)
                api(libs.kotlinx.coroutines.core)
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
    }
}
