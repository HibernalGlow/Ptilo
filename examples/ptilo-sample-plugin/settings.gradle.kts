pluginManagement {
    repositories {
        google()
        mavenCentral()
        gradlePluginPortal()
    }
}

dependencyResolutionManagement {
    repositories {
        google()
        mavenCentral()
    }
    versionCatalogs {
        create("libs") {
            from(files("../../gradle/libs.versions.toml"))
        }
    }
}

rootProject.name = "ptilo-sample-plugin"
includeBuild("../..") {
    dependencySubstitution {
        substitute(module("org.ptilo:plugin-system-api")).using(project(":plugin-system:api"))
        substitute(module("org.ptilo:plugins-ptilo-api")).using(project(":plugins:ptilo-api"))
    }
}
