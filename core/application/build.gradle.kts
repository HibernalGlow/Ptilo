plugins {
    alias(libs.plugins.kotlin.jvm)
}

kotlin {
    jvmToolchain(17)
}

dependencies {
    api(project(":core:domain"))
    api(project(":core:contracts"))
    api(project(":infrastructure:config"))
    testImplementation(libs.junit4)
}
