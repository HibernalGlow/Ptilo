/*
 * Copyright (c) 2025-2026 Nishant Mishra
 *
 * This file is part of Tomato - a minimalist pomodoro timer for Android.
 *
 * Tomato is free software: you can redistribute it and/or modify it under the terms of the GNU
 * General Public License as published by the Free Software Foundation, either version 3 of the
 * License, or (at your option) any later version.
 *
 * Tomato is distributed in the hope that it will be useful, but WITHOUT ANY WARRANTY; without even
 * the implied warranty of MERCHANTABILITY or FITNESS FOR A PARTICULAR PURPOSE. See the GNU General
 * Public License for more details.
 *
 * You should have received a copy of the GNU General Public License along with Tomato.
 * If not, see <https://www.gnu.org/licenses/>.
 */

pluginManagement {
    repositories {
        google {
            content {
                includeGroupByRegex("com\\.android.*")
                includeGroupByRegex("com\\.google.*")
                includeGroupByRegex("androidx.*")
            }
        }
        mavenCentral()
        gradlePluginPortal()
    }
}

plugins {
    id("org.gradle.toolchains.foojay-resolver-convention") version "1.0.0"
}

dependencyResolutionManagement {
    repositoriesMode.set(RepositoriesMode.PREFER_PROJECT)
    repositories {
        google()
        mavenCentral()
        maven("https://jitpack.io") {
            content { includeGroupByRegex("com\\.github\\..*") }
        }
    }
}

rootProject.name = "Ptilo"
include(":androidApp")
include(":desktopApp")
include(":shared")

// Reusable Reader component (framework-agnostic image browsing / adaptive grid)
include(":reader")

// Ptilo Core & Clean-room Infrastructure
include(":core:contracts")
include(":core:domain")
include(":core:application")
// include(":core:input-bindings")
include(":infrastructure:config")
include(":infrastructure:pixiv-network")
include(":infrastructure:booru-network")
include(":infrastructure:media-player")
include(":infrastructure:pipixiv-transport")
include(":infrastructure:storage")
include(":infrastructure:sync")

// Reusable Generic Plugin System (Decoupled from Ptilo)
include(":plugin-system:api")
include(":plugin-system:zipline")
include(":plugin-system:manager")

// Reusable Generic Gesture Command Engine (Decoupled from Ptilo, CMP/Compose ready)
include(":gesture-engine:core")
include(":gesture-engine:compose")

// Ptilo Plugin Contracts & Host Adapter
include(":plugins:ptilo-api")
include(":plugins:ptilo-host")

// Ptilo Agent-First CLI & Optional MCP Boundary
include(":cli")
include(":mcp")
include(":rpc-bridge")

// Standalone MediaAI subproject (Composite Build)
includeBuild("MediaAI")

