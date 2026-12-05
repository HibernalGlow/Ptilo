import org.jetbrains.kotlin.gradle.dsl.JvmTarget

plugins {
    alias(libs.plugins.kotlin.multiplatform)
    alias(libs.plugins.android.kotlin.multiplatform.library)
    alias(libs.plugins.kotlin.serialization)
}

kotlin {
    android {
        namespace = "org.ptilo.rpc"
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
            api(project(":core:contracts"))
            api(project(":core:domain"))
            api(project(":core:application"))
            implementation(libs.kotlinx.coroutines.core)
            implementation(libs.kotlinx.serialization.json)
        }

        val androidJvmMain by creating {
            dependsOn(commonMain.get())
            dependencies {
                implementation(project(":infrastructure:config"))
                implementation(project(":infrastructure:storage"))
                implementation(project(":infrastructure:pixiv-network"))
                implementation(libs.okhttp)
            }
        }

        androidMain.get().dependsOn(androidJvmMain)
        jvmMain.get().dependsOn(androidJvmMain)

        jvmMain.dependencies {
            implementation(libs.sqlite.jdbc)
        }

        commonTest.dependencies {
            implementation(libs.kotlin.test)
        }

        jvmTest.dependencies {
            implementation(libs.junit4)
            implementation(libs.sqlite.jdbc)
        }
    }
}

tasks.register<JavaExec>("runDaemon") {
    group = "application"
    description = "Run the Ptilo single-entry Localhost RPC daemon for Flutter desktop."
    mainClass.set("org.ptilo.rpc.PtiloRpcDaemonMainKt")
    val jvmTarget = kotlin.jvm()
    val compilation = jvmTarget.compilations.getByName("main")
    classpath = compilation.output.allOutputs + compilation.runtimeDependencyFiles
    standardInput = System.`in`
}
