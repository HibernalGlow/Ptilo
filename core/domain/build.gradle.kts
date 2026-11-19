plugins {
    alias(libs.plugins.kotlin.jvm)
    alias(libs.plugins.kotlin.serialization)
}

kotlin {
    jvmToolchain(17)
}

dependencies {
    api(project(":core:contracts"))
    api(libs.kotlinx.coroutines.core)
    testImplementation(libs.junit4)
}
