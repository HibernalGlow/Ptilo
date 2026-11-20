plugins {
    alias(libs.plugins.kotlin.jvm)
    alias(libs.plugins.kotlin.serialization)
}

kotlin {
    jvmToolchain(17)
}

dependencies {
    api(project(":core:contracts"))
    api(project(":core:application"))
    api(project(":plugins:ptilo-host"))
    testImplementation(libs.junit4)
}
