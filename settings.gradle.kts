pluginManagement {
    repositories {
        mavenCentral()
        gradlePluginPortal()
        maven("https://maven.fabricmc.net/") { name = "Fabric" }
        maven("https://maven.neoforged.net/releases/") { name = "NeoForged" }
        maven("https://maven.kikugie.dev/releases") { name = "KikuGie" }
        maven("https://maven.kikugie.dev/snapshots") { name = "KikuGie Snapshots" }
    }
}

plugins {
    id("org.gradle.toolchains.foojay-resolver-convention") version "1.0.0"
    id("dev.kikugie.stonecutter") version "0.9.8"
    // Picks the right Fabric Loom variant per node (remapping below 26.1, unobfuscated from 26.1).
    id("dev.kikugie.loom-back-compat") version "0.4.2"
}

// Every node Golem Core supports. Keep in step with ../Golem-Core/settings.gradle.kts.
val nodes = listOf(
    "26.4" to listOf("fabric", "neoforge"),
    "26.3" to listOf("fabric", "neoforge"),
    "26.2" to listOf("fabric", "neoforge"),
    "26.1" to listOf("fabric", "neoforge"),
    "1.21.11" to listOf("fabric", "neoforge"),
    "1.21.1" to listOf("fabric", "neoforge"),
    "1.20.1" to listOf("fabric", "forge"),
)

stonecutter {
    create(rootProject) {
        // The logical version is given apart from the node name, or Stonecutter reads "-neoforge" as a pre-release tag.
        for ((version, loaders) in nodes) loaders.forEach {
            version("$version-$it", version).buildscript = "build.$it.gradle.kts"
        }
        vcsVersion = "26.1-neoforge"
    }
}

rootProject.name = "lamiaui"

// Golem Core as a composite build, so changes to it are picked up without a publish. Each Golem Core node publishes
// as golemcore-<loader>-<mc>, not its project name.
includeBuild("../Golem-Core") {
    dependencySubstitution {
        for ((mc, loaders) in nodes) loaders.forEach { loader ->
            substitute(module("dev.golem:golemcore-$loader-$mc")).using(project(":$mc-$loader"))
        }
    }
}
