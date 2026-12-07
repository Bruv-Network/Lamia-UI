package dev.lamia.ui.host;

import dev.golem.core.gui.GuiDraw;
import dev.lamia.ui.engine.Attribute;
import dev.lamia.ui.engine.Element;
import java.util.List;
import java.util.Optional;
import java.util.function.Supplier;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.network.chat.Component;

/** Vanilla-drawn tooltips for elements: the deepest hovered element with lines wins. */
public final class Tooltips {

    public static final Attribute<Supplier<List<Component>>> LINES = new Attribute<>("tooltip");

    private Tooltips() {}

    public static <E extends Element> E set(E element, Component... lines) {
        List<Component> fixed = List.of(lines);
        element.attribute(LINES, () -> fixed);
        return element;
    }

    /** Lines read each frame, for text that follows state. */
    public static <E extends Element> E set(E element, Supplier<List<Component>> lines) {
        element.attribute(LINES, lines);
        return element;
    }

    static void draw(GuiGraphicsExtractor graphics, Font font, Element hovered, int mouseX, int mouseY) {
        for (Element e = hovered; e != null; e = e.parent()) {
            Supplier<List<Component>> lines = e.attribute(LINES);
            if (lines == null) continue;
            List<Component> shown = lines.get();
            if (!shown.isEmpty()) GuiDraw.tooltip(graphics, font, shown, Optional.empty(), mouseX, mouseY);
            return;
        }
    }
}
