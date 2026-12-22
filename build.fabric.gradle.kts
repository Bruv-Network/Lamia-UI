import net.fabricmc.loom.LoomGradleExtension
import net.fabricmc.loom.configuration.providers.minecraft.library.LibraryProcessor
import net.fabricmc.loom.configuration.providers.minecraft.library.LibraryProcessorManager
import net.fabricmc.loom.configuration.providers.minecraft.library.processors.LWJGL3UpgradeLibraryProcessor

plugins {
    id("java-library")
    id("maven-publish")
    id("dev.kikugie.loom-back-compat")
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
base.archivesName = "$modId-fabric"

java { toolchain.languageVersion = JavaLanguageVersion.of(javaVersion) }

sourceSets["main"].java {
    exclude("dev/lamia/ui/platform/neoforge/**", "dev/lamia/ui/platform/forge/**")
}

repositories {
    mavenCentral()
}

// Below 26.1 Minecraft is obfuscated: mod dependencies go through Loom's remapping configurations and need a
// Mojang mappings layer. 26.1+ is unobfuscated and Loom has no `mod*` configurations at all.
val obfuscated = mcVersion.substringBefore('.').toInt() < 26
val modCfg = if (obfuscated) "modImplementation" else "implementation"

// Loom upgrades LWJGL when Gradle runs on Java 19+; dev runs use the node's own Java, so keep vanilla's.
propOrNull("deps.lwjgl")?.let { pinned ->
    configurations.configureEach {
        resolutionStrategy.eachDependency { if (requested.group == "org.lwjgl") useVersion(pinned) }
    }
}

// A stale remap of the composite Golem Core jar is dropped, and a stale jar fails the build with the fix named.
extra["mc_version"] = mcVersion
apply(from = rootProject.file("../Golem-Core/gradle/mod/composite-freshness.gradle.kts"))

dependencies {
    "minecraft"("com.mojang:minecraft:${prop("deps.minecraft")}")
    if (obfuscated) "mappings"(loom.officialMojangMappings())
    modCfg("net.fabricmc:fabric-loader:${prop("deps.fabric_loader")}")
    modCfg("net.fabricmc.fabric-api:fabric-api:${prop("deps.fabric_api")}")
    modCfg("dev.golem:golemcore-fabric-$mcVersion:${prop("deps.golemcore")}+$mcVersion")
    "compileOnly"("org.jspecify:jspecify:1.0.0")
}

extra["java_version"] = javaVersion.toString()
extra["bundle.nest"] = "include"
apply(from = rootProject.file("gradle/lamia.gradle.kts"))
apply(from = rootProject.file("gradle/dev-viewers.gradle.kts"))

// Loom 1.16's LWJGL 3 upgrade check cannot parse 26.4's "3.4.3-mojang" and fails setup; 26.4 ships a current
// LWJGL, so the step has nothing to do there. Same workaround as Golem Core's Fabric script.
if (stonecutter.eval(mcVersion, ">=26.4")) {
    (loom as LoomGradleExtension).libraryProcessors.set(LibraryProcessorManager.DEFAULT_LIBRARY_PROCESSORS.map { factory ->
        LibraryProcessorManager.LibraryProcessorFactory { platform, context ->
            val processor = factory.apply(platform, context)
            if (processor !is LWJGL3UpgradeLibraryProcessor) processor
            else object : LibraryProcessor(platform, context) {
                override fun getApplicationResult() = ApplicationResult.DONT_APPLY
            }
        }
    })
}

loom {
    runs {
        named("client") {
            client()
            configName = "Lamia UI Fabric Client ($mcVersion)"
            ideConfigGenerated(true)
            runDir = "runs/client"
        }
        named("server") {
            server()
            configName = "Lamia UI Fabric Server ($mcVersion)"
            ideConfigGenerated(true)
            runDir = "runs/server"
        }
        // Headless menu-sync GameTests through Fabric API's runner: `gradlew :<node>-fabric:runGametest`.
        register("gametest") {
            server()
            configName = "Lamia UI Fabric GameTest ($mcVersion)"
            ideConfigGenerated(false)
            runDir = "runs/gametest"
            vmArg("-Dfabric-api.gametest")
            vmArg("-Dfabric-api.gametest.report-file=${project.file("runs/gametest/report.xml").absolutePath}")
        }
    }
}

val modProps = mapOf(
    "mod_id" to modId,
    "mod_name" to prop("mod.name"),
    "mod_version" to prop("mod.version"),
    "mod_author" to prop("mod.author"),
    "mod_license" to prop("mod.license"),
    "mod_description" to prop("mod.description").replace("\n", "\\n"),
    "minecraft_range" to prop("deps.minecraft_range"),
    "fabric_loader" to prop("deps.fabric_loader"),
    "golemcore_floor" to prop("deps.golemcore"),
    "java_version" to javaVersion.toString(),
    "pack_format_entry" to if (modern)
        "\"min_format\": ${prop("pack_format")}, \"max_format\": ${prop("pack_format")}"
    else
        "\"pack_format\": ${prop("pack_format")}",
)

tasks.processResources {
    inputs.properties(modProps)
    // 1.21.11's one pack.mcmeta cannot be valid for both its data and resource formats (see the NeoForge script).
    if (propOrNull("pack_format_data") != null) exclude("pack.mcmeta")
    filesMatching(listOf("fabric.mod.json", "pack.mcmeta")) { expand(modProps) }
    exclude("META-INF/mods.toml", "META-INF/neoforge.mods.toml")
    // Below 1.21.11 Fabric finds tests only through a fabric-gametest entrypoint's @GameTestGenerator, which Golem
    // Core provides. Appended by line so the source fabric.mod.json stays valid JSON.
    if (!modern) filesMatching("fabric.mod.json") {
        filter { line -> if (line.trim() == "\"entrypoints\": {")
            "$line\n        \"fabric-gametest\": [\"dev.golem.core.gametest.GolemTestGenerator\"]," else line }
    }
}

tasks.compileJava {
    dependsOn(tasks.named("stonecutterGenerate"))
    options.release = javaVersion
}
tasks.processResources { dependsOn(tasks.named("stonecutterGenerate")) }

// A GameTest world is never reset between runs; start each from an empty one.
tasks.matching { it.name == "runGametest" }.configureEach {
    doFirst { delete(layout.projectDirectory.dir("runs/gametest/world")) }
}


tasks.jar {
    from(files(rootProject.file("LICENSE"), rootProject.file("LICENSE.LESSER"))) { rename { "${it}_$modId" } }
}

apply(from = rootProject.file("../Golem-Core/gradle/mod/run-toolchain.gradle.kts"))
apply(from = rootProject.file("../Golem-Core/gradle/mod/harness-spec.gradle.kts"))
extra["loader"] = "fabric"
// 1.20.1 reads the plural data-pack folders (the GameTest structure).
apply(from = rootProject.file("../Golem-Core/gradle/mod/legacy-recipes.gradle.kts"))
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
