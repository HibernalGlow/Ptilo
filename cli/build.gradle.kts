plugins {
    alias(libs.plugins.kotlin.jvm)
    alias(libs.plugins.kotlin.serialization)
    application
}

kotlin {
    jvmToolchain(17)
}

application {
    mainClass.set("org.ptilo.cli.MainKt")
    applicationName = "ptilo"
}

dependencies {
    implementation(project(":core:contracts"))
    implementation(project(":core:domain"))
    implementation(project(":core:application"))
    implementation(project(":infrastructure:config"))
    implementation(project(":infrastructure:storage"))
    implementation(project(":infrastructure:sync"))
    implementation(project(":infrastructure:pixiv-network"))
    implementation(project(":infrastructure:booru-network"))
    implementation(project(":plugins:ptilo-host"))
    implementation(project(":mcp"))

    implementation(libs.filekit.core)
    implementation(libs.sqlite.jdbc)
    implementation(libs.clikt)
    implementation(libs.kotlinx.coroutines.core)
    testImplementation(libs.junit4)
}
