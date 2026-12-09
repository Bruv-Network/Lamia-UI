// A second backend for the dev-only draw bench (gametest's Bench): `-Pbench=gemrender` compiles src/bench-gemrender
// and runs GemRender in the client, on a node that names its CurseForge file in `bench.gemrender`. Only 1.21.1 NeoForge
// does: GemRender's canvas ships for no other node, and the rest ignore the flag. Applied after
// dev-viewers.gradle.kts, whose devMods it joins.
fun propOrNull(name: String): String? = (findProperty(name) as String?)?.takeIf { it.isNotBlank() }

val gemrender = propOrNull("bench.gemrender")
if (propOrNull("bench") == "gemrender" && gemrender != null) {
    repositories {
        exclusiveContent {
            forRepository { maven("https://cursemaven.com") { name = "CurseMaven" } }
            filter { includeGroup("curse.maven") }
        }
    }
    val coordinates = "curse.maven:gemrender-1735539:$gemrender"
    the<SourceSetContainer>()["main"].java.srcDir(rootProject.file("src/bench-gemrender/java"))
    dependencies {
        "compileOnly"(coordinates)
        "devMods"(coordinates) { isTransitive = false }
    }
    logger.lifecycle("bench: ${project.name} carries GemRender file $gemrender")
}
