import org.gradle.api.tasks.bundling.Zip

plugins {
    alias(libs.plugins.kotlin.multiplatform)
    alias(libs.plugins.kotlin.serialization)
    alias(libs.plugins.zipline)
}

group = "org.ptilo.sample"
version = "1.0.0"

kotlin {
    js(IR) {
        browser()
        binaries.executable()
    }

    sourceSets {
        val jsMain by getting {
            dependencies {
                implementation("org.ptilo:plugin-system-api")
                implementation("org.ptilo:plugins-ptilo-api")
                implementation(libs.zipline)
                implementation(libs.kotlinx.serialization.json)
            }
        }
    }
}

zipline {
    mainFunction.set("org.ptilo.sample.main")
}

// 轻量打包任务：直接将 Zipline 产物与 plugin.json 打成 .ptplugin ZIP 归档
val ziplineCompileTask = tasks.named("compileProductionExecutableKotlinJsZipline")
tasks.register<Zip>("packagePtiloPlugin") {
    group = "distribution"
    description = "将 Zipline 编译产物与 plugin.json 打包为 .ptplugin 插件包"
    dependsOn(ziplineCompileTask)

    archiveBaseName.set("ptilo-sample-plugin")
    archiveVersion.set(project.version.toString())
    archiveExtension.set("ptplugin")
    destinationDirectory.set(layout.buildDirectory.dir("distributions"))

    from(project.file("plugin.json"))
    from(layout.buildDirectory.dir("zipline/Production"))
}
