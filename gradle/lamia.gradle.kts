// Shared by the three loader buildscripts, applied after they set:
//
//   bundle.nest        the loader's Jar-in-Jar configuration ("include" on Fabric, "jarJar" on NeoForge/Forge)
//   bundle.devRuntime  optional extra dev-runtime configuration for plain libraries (blank where `implementation`
//                      reaches the game as it is)

val nestConfiguration = findProperty("bundle.nest")?.toString() ?: error("lamia.gradle.kts needs extra[\"bundle.nest\"]")
val devRuntimeConfiguration = findProperty("bundle.devRuntime")?.toString()?.takeIf { it.isNotBlank() }

// The layout engine. Non-transitive: its one dependency, fastutil, ships with Minecraft on every node.
val taffy = "dev.vfyjxf:taffy:1.1.5"

dependencies {
    add("implementation", taffy) { isTransitive = false }
    add(nestConfiguration, taffy) { isTransitive = false }
    devRuntimeConfiguration?.let { add(it, taffy) { isTransitive = false } }

    // The game supplies fastutil at runtime. Tests ask for 1.20.1's, the oldest any node ships; NeoForge and Forge
    // nodes resolve it, Fabric's Loom pins its own newer one.
    add("testRuntimeOnly", "it.unimi.dsi:fastutil:8.5.9")
    add("testImplementation", "org.junit.jupiter:junit-jupiter:5.11.4")
    add("testRuntimeOnly", "org.junit.platform:junit-platform-launcher")
}

tasks.named<Test>("test") {
    useJUnitPlatform()
    dependsOn(tasks.named("stonecutterGenerateTest"))
    testLogging { events("failed", "skipped") }
}

// The engine packages must stay free of Minecraft, loader and Golem Core types so plain JUnit can cover them.
val headlessPackages = listOf("engine", "style", "layout", "paint", "svg", "sync")
val forbiddenImport = Regex("""^\s*import\s+(static\s+)?(net\.minecraft|com\.mojang|net\.fabricmc|net\.neoforged|net\.minecraftforge|dev\.golem)\.""")

val checkHeadless = tasks.register("checkHeadlessEngine") {
    group = "verification"
    description = "Fails if the headless packages (engine, style, layout, paint, svg, sync) import Minecraft, loader or Golem Core types."
    val roots = headlessPackages.map { rootProject.file("src/main/java/dev/lamia/ui/$it") }
    inputs.files(roots.map { fileTree(it) })
    doLast {
        val hits = roots.flatMap { root ->
            root.walkTopDown().filter { it.isFile && it.extension == "java" }.flatMap { file ->
                file.readLines().withIndex().filter { forbiddenImport.containsMatchIn(it.value) }
                    .map { "${file.relativeTo(rootProject.projectDir)}:${it.index + 1}: ${it.value.trim()}" }
            }.toList()
        }
        if (hits.isNotEmpty()) throw GradleException("Headless engine imports game types:\n" + hits.joinToString("\n"))
        logger.lifecycle("checkHeadlessEngine: ${roots.sumOf { r -> r.walkTopDown().count { it.extension == "java" } }} files clean")
    }
}
tasks.named("compileJava") { dependsOn(checkHeadless) }
