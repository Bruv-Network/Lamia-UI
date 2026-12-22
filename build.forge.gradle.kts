plugins {
    id("java-library")
    id("maven-publish")
    id("net.neoforged.moddev.legacyforge")
}

fun prop(name: String): String = property(name) as String
fun propOrNull(name: String): String? = (findProperty(name) as String?)?.takeIf { it.isNotBlank() }

val mcVersion = stonecutter.current.version
val javaVersion = prop("java_version").toInt()
val modId = prop("mod.id")

group = prop("mod.group")
version = "${prop("mod.version")}+$mcVersion"
base.archivesName = "$modId-forge"

java { toolchain.languageVersion = JavaLanguageVersion.of(javaVersion) }

sourceSets["main"].java {
    exclude("dev/lamia/ui/platform/fabric/**", "dev/lamia/ui/platform/neoforge/**")
}

legacyForge {
    version = prop("deps.forge")
    runs {
        configureEach {
            ideName = "Lamia UI Forge ${name.replaceFirstChar { it.uppercase() }} ($mcVersion)"
            systemProperty("forge.enabledGameTestNamespaces", modId)
        }
        register("client") {
            client()
            gameDirectory = file("runs/client")
        }
        register("server") {
            server()
            gameDirectory = file("runs/server")
        }
        // Headless menu-sync GameTests: `gradlew :1.20.1-forge:runGameTestServer`.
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
    modImplementation("dev.golem:golemcore-forge-$mcVersion:${prop("deps.golemcore")}+$mcVersion")
    compileOnly("org.jspecify:jspecify:1.0.0")
}
apply(from = rootProject.file("gradle/dev-viewers.gradle.kts"))

extra["mc_version"] = mcVersion
extra["java_version"] = javaVersion.toString()
extra["bundle.nest"] = "jarJar"
extra["bundle.devRuntime"] = "additionalRuntimeClasspath"
apply(from = rootProject.file("gradle/lamia.gradle.kts"))

val modProps = mapOf(
    "mod_id" to modId,
    "mod_name" to prop("mod.name"),
    "mod_version" to prop("mod.version"),
    "mod_author" to prop("mod.author"),
    "mod_license" to prop("mod.license"),
    "mod_description" to prop("mod.description"),
    "minecraft_range" to prop("deps.minecraft_range"),
    "forge_loader_range" to prop("deps.forge_loader_range"),
    "golemcore_floor" to prop("deps.golemcore"),
    "java_version" to javaVersion.toString(),
    "pack_format_entry" to "\"pack_format\": ${prop("pack_format")}",
)

tasks.processResources {
    inputs.properties(modProps)
    filesMatching(listOf("META-INF/mods.toml", "pack.mcmeta")) { expand(modProps) }
    exclude("fabric.mod.json", "META-INF/neoforge.mods.toml")
}

tasks.compileJava {
    dependsOn(tasks.named("stonecutterGenerate"))
    options.release = javaVersion
}
tasks.processResources { dependsOn(tasks.named("stonecutterGenerate")) }

// A GameTest world is never reset between runs; start each from an empty one.
tasks.matching { it.name == "runGameTestServer" }.configureEach {
    doFirst { delete(layout.projectDirectory.dir("runs/gametest/world")) }
}


tasks.jar {
    from(files(rootProject.file("LICENSE"), rootProject.file("LICENSE.LESSER"))) { rename { "${it}_$modId" } }
}

// Forge 1.20.1's convention tag namespace is `forge`, not `c`.
extra["convention_namespace"] = "forge"
apply(from = rootProject.file("../Golem-Core/gradle/mod/run-toolchain.gradle.kts"))
apply(from = rootProject.file("../Golem-Core/gradle/mod/harness-spec.gradle.kts"))
extra["loader"] = "forge"
// 1.20.1 reads the plural data-pack folders (the GameTest structure).
apply(from = rootProject.file("../Golem-Core/gradle/mod/legacy-recipes.gradle.kts"))
apply(from = rootProject.file("../Golem-Core/gradle/mod/legacy-assets.gradle.kts"))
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
