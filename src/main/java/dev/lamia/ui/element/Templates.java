package dev.lamia.ui.element;

import dev.lamia.ui.engine.Element;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Supplier;

/**
 * Named pieces of UI to reuse: a header, a machine's power row, a styled panel. Register one under an id and create a
 * fresh copy wherever it is needed; screens, the HUD and world panels share them, and markup will name them later.
 */
public final class Templates {

    private static final Map<String, Supplier<Element>> TEMPLATES = new ConcurrentHashMap<>();

    private Templates() {}

    public static void register(String id, Supplier<Element> template) {
        if (TEMPLATES.putIfAbsent(id, template) != null) throw new IllegalArgumentException("template " + id + " is registered twice");
    }

    public static boolean has(String id) {
        return TEMPLATES.containsKey(id);
    }

    /** A new element tree from the template, tagged with the template's id as a class. */
    public static Element create(String id) {
        Supplier<Element> template = TEMPLATES.get(id);
        if (template == null) throw new IllegalArgumentException("no template " + id);
        return template.get().addClass("template-" + id.replace(':', '-').replace('/', '-'));
    }
}
