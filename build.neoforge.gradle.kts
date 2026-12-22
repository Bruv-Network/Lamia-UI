plugins {
    id("java-library")
    id("maven-publish")
    id("net.neoforged.moddev")
}

fun prop(name: String): String = property(name) as String
fun propOrNull(name: String): String? = (findProperty(name) as String?)?.takeIf { it.isNotBlank() }

val mcVersion = stonecutter.current.version
val javaVersion = prop("java_version").toInt()
val modId = prop("mod.id")
// 1.21.11 already has 26.1's API shapes (only its obfuscation differs), as in Golem Core.
val modern = stonecutter.eval(mcVersion, ">=1.21.11")

group = prop("mod.group")
version = "${prop("mod.version")}+$mcVersion"
base.archivesName = "$modId-neoforge"

java { toolchain.languageVersion = JavaLanguageVersion.of(javaVersion) }

sourceSets["main"].java {
    exclude("dev/lamia/ui/platform/fabric/**", "dev/lamia/ui/platform/forge/**")
}

// The oldest NeoForge the jar accepts (neoforge.mods.toml): deps.neoforge_floor where a node sets one, else the build's.
val neoforgeFloor = propOrNull("deps.neoforge_floor") ?: prop("deps.neoforge")

neoForge {
    version = prop("deps.neoforge")

    runs {
        configureEach {
            ideName = "Lamia UI NeoForge ${name.replaceFirstChar { it.uppercase() }} ($mcVersion)"
            systemProperty("neoforge.enabledGameTestNamespaces", modId)
        }
        register("client") {
            client()
            gameDirectory = file("runs/client")
        }
        register("server") {
            server()
            gameDirectory = file("runs/server")
        }
        // Headless menu-sync GameTests: `gradlew :<node>-neoforge:runGameTestServer`.
        register("gameTestServer") {
            type = "gameTestServer"
            gameDirectory = file("runs/gametest")
        }
    }

    mods {
        register(modId) { sourceSet(sourceSets["main"]) }
    }
}

repositories {
    mavenCentral()
}

dependencies {
    implementation("dev.golem:golemcore-neoforge-$mcVersion:${prop("deps.golemcore")}+$mcVersion")
    compileOnly("org.jspecify:jspecify:1.0.0")
}
apply(from = rootProject.file("gradle/dev-viewers.gradle.kts"))
apply(from = rootProject.file("gradle/bench.gradle.kts"))

extra["mc_version"] = mcVersion
extra["java_version"] = javaVersion.toString()
extra["bundle.nest"] = "jarJar"
// ModDev has no separate library class path from 1.21.11 on: `implementation` reaches the game as it is.
extra["bundle.devRuntime"] = if (modern) "" else "additionalRuntimeClasspath"
apply(from = rootProject.file("gradle/lamia.gradle.kts"))

val modProps = mapOf(
    "mod_id" to modId,
    "mod_name" to prop("mod.name"),
    "mod_version" to prop("mod.version"),
    "mod_author" to prop("mod.author"),
    "mod_license" to prop("mod.license"),
    "mod_description" to prop("mod.description"),
    "minecraft_range" to prop("deps.minecraft_range"),
    "neoforge_version" to neoforgeFloor,
    "neoforge_loader_range" to prop("deps.neoforge_loader_range"),
    "golemcore_floor" to prop("deps.golemcore"),
    "java_version" to javaVersion.toString(),
    "pack_format_entry" to if (modern)
        "\"min_format\": ${prop("pack_format")}, \"max_format\": ${prop("pack_format")}"
    else
        "\"pack_format\": ${prop("pack_format")}",
)

tasks.processResources {
    inputs.properties(modProps)
    // 1.21.11's one pack.mcmeta cannot be valid for both its data and resource formats; without it the loader
    // describes the mod's pack itself (as Golem Core does).
    if (propOrNull("pack_format_data") != null) exclude("pack.mcmeta")
    filesMatching(listOf("META-INF/neoforge.mods.toml", "pack.mcmeta")) { expand(modProps) }
    exclude("fabric.mod.json", "META-INF/mods.toml")
}

tasks.named("createMinecraftArtifacts") { dependsOn(tasks.named("stonecutterGenerate")) }
tasks.compileJava { dependsOn(tasks.named("stonecutterGenerate")) }
tasks.processResources { dependsOn(tasks.named("stonecutterGenerate")) }

// A GameTest world is never reset between runs; start each from an empty one.
tasks.matching { it.name == "runGameTestServer" }.configureEach {
    doFirst { delete(layout.projectDirectory.dir("runs/gametest/world")) }
}


tasks.jar {
    from(files(rootProject.file("LICENSE"), rootProject.file("LICENSE.LESSER"))) { rename { "${it}_$modId" } }
}

apply(from = rootProject.file("../Golem-Core/gradle/mod/run-toolchain.gradle.kts"))
apply(from = rootProject.file("../Golem-Core/gradle/mod/harness-spec.gradle.kts"))
extra["loader"] = "neoforge"
apply(from = rootProject.file("../Golem-Core/gradle/mod/legacy-assets.gradle.kts"))
apply(from = rootProject.file("../Golem-Core/gradle/mod/shaders-26.3.gradle.kts"))
apply(from = rootProject.file("../Golem-Core/gradle/mod/release-jar.gradle.kts"))
apply(from = rootProject.file("../Golem-Core/gradle/mod/mod-metadata.gradle.kts"))
// Modrinth + CurseForge upload of this node's jar; run every node with the root `publishAllMods`.
apply(from = rootProject.file("../Golem-Core/gradle/mod/publish.gradle.kts"))

publishing {
    publications {
        create<MavenPublication>("mavenJava") {
            artifactId = "${base.archivesName.get()}-$mcVersion"
            from(components["java"])
        }
    }
}
apply(from = rootProject.file("../Golem-Core/gradle/mod/maven.gradle.kts"))
