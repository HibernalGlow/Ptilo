plugins {
    alias(libs.plugins.kotlin.jvm)
}

kotlin {
    jvmToolchain(17)
}

dependencies {
    api(project(":core:domain"))
    api(project(":infrastructure:config"))
    implementation(libs.sqlite.jdbc)
    testImplementation(libs.junit4)
}
