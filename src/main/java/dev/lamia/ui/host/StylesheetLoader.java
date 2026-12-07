package dev.lamia.ui.host;

import dev.lamia.ui.LamiaUI;
import dev.lamia.ui.style.Stylesheet;
import dev.lamia.ui.style.StylesheetRegistry;
import java.io.IOException;
import java.io.Reader;
import java.io.StringWriter;
import java.util.HashMap;
import java.util.Map;
import net.minecraft.client.Minecraft;
import net.minecraft.resources.Identifier;
import net.minecraft.server.packs.resources.Resource;

/**
 * Loads {@code assets/<namespace>/lamia/<path>.lss} from the resource packs, top pack winning, as stylesheet id
 * {@code namespace:path}. Lamia's own folder keeps LDLib2's {@code lss/} sheets out, and ours out of it.
 */
public final class StylesheetLoader {

    private static final String FOLDER = "lamia";
    private static final String EXTENSION = ".lss";

    private StylesheetLoader() {}

    public static void reload() {
        Map<Identifier, Resource> found = Minecraft.getInstance().getResourceManager()
                .listResources(FOLDER, id -> id.getPath().endsWith(EXTENSION));
        Map<String, Stylesheet> sheets = new HashMap<>();
        int problems = 0;
        for (Map.Entry<Identifier, Resource> entry : found.entrySet()) {
            Identifier file = entry.getKey();
            String path = file.getPath();
            String id = file.getNamespace() + ":" + path.substring(FOLDER.length() + 1, path.length() - EXTENSION.length());
            try (Reader reader = entry.getValue().openAsReader()) {
                StringWriter text = new StringWriter();
                reader.transferTo(text);
                Stylesheet.Parsed parsed = Stylesheet.parse(file.toString(), text.toString());
                for (Stylesheet.Problem problem : parsed.problems()) LamiaUI.LOG.warn("Stylesheet {}", problem);
                problems += parsed.problems().size();
                sheets.put(id, parsed.sheet());
            } catch (IOException e) {
                LamiaUI.LOG.error("Could not read stylesheet {}", file, e);
                problems++;
            }
        }
        StylesheetRegistry.replaceAll(sheets);
        LamiaUI.LOG.info("Loaded {} stylesheets with {} rules ({} problems); default theme {}",
                StylesheetRegistry.size(), StylesheetRegistry.ruleCount(), problems,
                StylesheetRegistry.get(StylesheetRegistry.DEFAULT_THEME).isPresent() ? "present" : "MISSING");
    }
}
