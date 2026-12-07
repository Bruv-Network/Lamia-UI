// One recipe viewer in the dev client, to check what Golem Core's viewer plugins read from Lamia screens:
// `-Pviewer=jei` (the default), `rei`, `emi` (1.20.1 and 1.21.1 only) or `none`. Never compiled against or shipped.
// NeoForge and obfuscated Fabric get the jars in the run's mods folder, where the loader maps them (and REI's and
// EMI's mixins apply); unobfuscated Fabric puts them on the run class path; Forge maps them through modRuntimeOnly.
fun propOrNull(name: String): String? = (findProperty(name) as String?)?.takeIf { it.isNotBlank() }

val node = project.name
val loader = node.substringAfter('-')
val mc = node.substringBefore('-')
val obfuscated = mc.substringBefore('.').toInt() < 26
val viewer = propOrNull("viewer") ?: "jei"

repositories {
    maven("https://maven.blamejared.com") { name = "BlameJared" }
    exclusiveContent {
        forRepository { maven("https://maven.shedaniel.me") { name = "Shedaniel" } }
        filter {
            includeGroup("me.shedaniel")
            includeGroup("me.shedaniel.cloth")
            includeGroup("dev.architectury")
        }
    }
    exclusiveContent {
        forRepository { maven("https://api.modrinth.com/maven") { name = "Modrinth" } }
        filter { includeGroup("maven.modrinth") }
    }
}

val coordinates = buildList {
    val jeiMc = propOrNull("deps.jei_mc")
    when (viewer) {
        "jei" -> if (jeiMc != null) {
            propOrNull("deps.jei")?.let { add("mezz.jei:jei-$jeiMc-$loader:$it") }
            propOrNull("deps.jei_config")?.let { add("net.mezzdev.config:mezz_config-$jeiMc-$loader:$it") }
            propOrNull("deps.jei_config_gui")?.let { add("net.mezzdev.config:mezz_config_gui-$jeiMc-$loader:$it") }
        }
        "rei" -> {
            propOrNull("deps.rei")?.let { add("me.shedaniel:RoughlyEnoughItems-$loader:$it") }
            propOrNull("deps.rei_cloth")?.let { add("me.shedaniel.cloth:cloth-config-$loader:$it") }
            propOrNull("deps.rei_architectury")?.let { add("dev.architectury:architectury-$loader:$it") }
        }
        "emi" -> propOrNull("deps.emi")?.let { add("maven.modrinth:emi:$it") }
        "none" -> {}
        else -> throw GradleException("viewer must be jei, rei, emi or none, not '$viewer'")
    }
}
if (viewer != "none" && coordinates.isEmpty()) logger.warn("dev-viewers: $node has no $viewer build; the client runs without one")

val devMods: Configuration by configurations.creating
val modsDir = layout.projectDirectory.dir("runs/client/mods")
dependencies {
    for (c in coordinates) {
        when {
            loader == "forge" -> "modRuntimeOnly"(c) { isTransitive = false }
            loader == "fabric" && !obfuscated -> "localRuntime"(c) { isTransitive = false }
            else -> devMods(c) { isTransitive = false }
        }
    }
}
val syncDevMods = tasks.register("syncDevMods") {
    inputs.files(devMods)
    outputs.dir(modsDir)
    doLast { project.sync { from(devMods); into(modsDir) } }
}
tasks.matching { it.name == "runClient" || it.name == "prepareClientRun" }.configureEach { dependsOn(syncDevMods) }
logger.info("dev-viewers: $node runs with ${coordinates.ifEmpty { listOf("no viewer") }}")
