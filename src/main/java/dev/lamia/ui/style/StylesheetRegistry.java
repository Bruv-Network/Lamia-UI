package dev.lamia.ui.style;

import java.util.Map;
import java.util.Optional;

/**
 * The stylesheets loaded from resource packs, by id ({@code namespace:path} without folder or extension). Replaced
 * whole on each resource reload; open UIs notice the version change and restyle.
 */
public final class StylesheetRegistry {

    /** The built-in theme, applied under every UI at {@link Origin#DEFAULT}. */
    public static final String DEFAULT_THEME = "lamiaui:default";

    private static volatile Map<String, Stylesheet> sheets = Map.of();
    private static volatile int version;

    private StylesheetRegistry() {}

    public static void replaceAll(Map<String, Stylesheet> loaded) {
        sheets = Map.copyOf(loaded);
        version++;
    }

    public static Optional<Stylesheet> get(String id) {
        return Optional.ofNullable(sheets.get(id));
    }

    public static int size() {
        return sheets.size();
    }

    public static int ruleCount() {
        return sheets.values().stream().mapToInt(sheet -> sheet.rules().size()).sum();
    }

    public static int version() {
        return version;
    }
}
