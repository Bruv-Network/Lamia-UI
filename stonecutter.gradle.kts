plugins {
    id("dev.kikugie.stonecutter")
    // One ModDev for every node, as in Golem Core: two versions each install idea-ext and fail an IDE sync.
    id("net.neoforged.moddev") version "2.0.148" apply false
    id("net.neoforged.moddev.legacyforge") version "2.0.148" apply false
}

stonecutter active "26.1-neoforge" /* [SC] DO NOT EDIT */

tasks.register("chiseledBuild") {
    group = "build"
    description = "Builds every registered version/loader node."
    dependsOn(stonecutter.tasks.named("build"))
}

// Uploads every node's jar to Modrinth and CurseForge (Golem-Core/gradle/mod/publish.gradle.kts). Add
// -Ppublish.dryRun=true to build and log the uploads without making them.
tasks.register("publishAllMods") {
    group = "publishing"
    description = "Publishes every version/loader node to Modrinth and CurseForge."
    dependsOn(stonecutter.tasks.named("publishMods"))
}

stonecutter parameters {
    val loader = node.metadata.project.substringAfterLast('-')

    // Loader constants, used as `//? if fabric {` / `//? if forgelike {` in platform glue only.
    constants["fabric"] = loader == "fabric"
    constants["neoforge"] = loader == "neoforge"
    constants["forge"] = loader == "forge"
    constants["forgelike"] = loader == "neoforge" || loader == "forge"

    // Mechanical renames, written 26.1 -> other nodes. Each rule must be injective in both directions; everything
    // else goes through Golem Core's facades.
    replacements {
        regex(current.parsed < "1.21.11") {
            replace("\\bIdentifier\\b", "ResourceLocation", "\\bResourceLocation\\b", "Identifier")
        }
        string(current.parsed < "26.1") {
            // Delimited: the bare name also occurs inside other identifiers.
            replace("GuiGraphicsExtractor ", "GuiGraphics ")
            replace("GuiGraphicsExtractor;", "GuiGraphics;")
        }
        // 26.2 moved screens to Gui; a forward rule, the 26.2 spelling is absent below it.
        string(current.parsed >= "26.2") {
            replace("minecraft.setScreen(", "minecraft.gui.setScreen(")
            replace("minecraft.screen", "minecraft.gui.screen()")
        }
        // 26.4 commands take vanilla's serializable argument types and reject plain Brigadier ones, as Golem Core's
        // rules handle for its own commands. A forward rule.
        string(current.parsed >= "26.4") {
            replace("StringArgumentType.greedyString(", "net.minecraft.commands.arguments.StringArgument.greedyString(")
        }
    }
}
