import org.jetbrains.kotlin.gradle.tasks.KotlinCompile

plugins {
    `java-library`
    alias(libs.plugins.kotlin.jvm)
    alias(libs.plugins.kotlin.serialization)
}

kotlin {
    jvmToolchain(17)
}

// A plain JVM compilation keeps the selected files from widening into app source sets
// when Android consumes the resulting portable jar.
fun piPixivSources(root: String, vararg paths: String) = fileTree(rootProject.file("upstream/pipixiv/$root")) {
    include(*paths)
}
val piPixivSourceFiles = files(
    piPixivSources(
        "common/network/src/androidJvmMain/kotlin",
        "com/mrl/pixiv/common/network/DirectSocketFactory.kt",
        "com/mrl/pixiv/common/network/OkHttpEch.kt",
        "com/mrl/pixiv/common/network/PixivEchConfig.kt",
        "com/mrl/pixiv/common/network/PixivEchTls.kt"
    ),
    piPixivSources("common/data/src/commonMain/kotlin", "com/mrl/pixiv/common/data/Constants.kt"),
    piPixivSources("common/core/src/commonMain/kotlin", "com/mrl/pixiv/common/serialize/Json.kt")
)
check(piPixivSourceFiles.files.size == 6) {
    "Initialize upstream/pipixiv and verify its pinned transport source roots."
}
tasks.named<KotlinCompile>("compileKotlin") {
    source(piPixivSourceFiles)
}

dependencies {
    // PiPixiv uses the non-null Response.body API in OkHttp 5.
    api(libs.okhttp)
    implementation(libs.kotlinx.serialization.json)
    implementation("co.touchlab:kermit:2.2.0")
    compileOnly(libs.conscrypt.openjdk)
    testImplementation(libs.junit4)
    testImplementation(libs.conscrypt.openjdk)
}
