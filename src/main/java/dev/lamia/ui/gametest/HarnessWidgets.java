package dev.lamia.ui.gametest;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import dev.lamia.ui.element.Button;
import dev.lamia.ui.element.Dropdown;
import dev.lamia.ui.element.FluidSlot;
import dev.lamia.ui.element.Label;
import dev.lamia.ui.element.ListView;
import dev.lamia.ui.element.Slider;
import dev.lamia.ui.element.TextArea;
import dev.lamia.ui.element.TextField;
import dev.lamia.ui.element.Toggle;
import dev.lamia.ui.engine.Element;
import dev.lamia.ui.engine.Ui;
import dev.lamia.ui.host.LamiaContainerScreen;
import dev.lamia.ui.host.LamiaScreen;
import dev.lamia.ui.style.PseudoState;
import net.minecraft.client.gui.screens.Screen;

/**
 * Reports a Lamia screen's controls in the harness {@code screen} query's widget list, so scenarios can
 * {@code clickWidget} them by the text a player sees, as they do vanilla widgets.
 */
final class HarnessWidgets {

    private HarnessWidgets() {}

    static void add(Screen screen, JsonArray out) {
        Ui ui = screen instanceof LamiaScreen lamia ? lamia.ui() : screen instanceof LamiaContainerScreen<?> lamia ? lamia.ui() : null;
        if (ui == null) return;
        for (Ui.Layer layer : ui.layers()) if (layer.content() != null) walk(layer.content(), out);
        walk(ui.root(), out);
    }

    private static void walk(Element element, JsonArray out) {
        if (!element.isShown()) return;
        String message = message(element);
        if (message != null) {
            JsonObject w = new JsonObject();
            w.addProperty("class", "lamia:" + element.styleType());
            w.addProperty("x", element.x());
            w.addProperty("y", element.y());
            w.addProperty("width", element.width());
            w.addProperty("height", element.height());
            w.addProperty("center_x", element.x() + element.width() / 2);
            w.addProperty("center_y", element.y() + element.height() / 2);
            w.addProperty("message", message);
            w.addProperty("active", element.isEnabled());
            w.addProperty("visible", true);
            w.addProperty("focused", element.isFocused());
            w.addProperty("hovered", element.hasState(PseudoState.HOVER));
            if (element instanceof TextField field) w.addProperty("value", field.value().get());
            out.add(w);
        }
        for (Element child : element.children()) walk(child, out);
    }

    private static String message(Element element) {
        if (element instanceof Button button) return button.label().text().getString();
        if (element instanceof Toggle toggle) return toggle.label().text().getString();
        if (element instanceof Slider slider) return slider.label().text().getString();
        if (element instanceof TextField field) return field.hint().getString();
        if (element instanceof TextArea area) return "textarea";
        if (element instanceof Dropdown<?> dropdown && dropdown.children().get(0) instanceof Label label) return "dropdown " + label.text().getString();
        if (element.styleType().equals("tab") && element.children().get(0) instanceof Label label) return label.text().getString();
        if (element.styleType().equals("row") && element.parent() != null
                && element.parent().parent() instanceof ListView<?> list && list.itemOf(element) != null
                && element.children().get(element.children().size() - 1) instanceof Label label) {
            return label.text().getString();
        }
        if (element.styleType().equals("menu-item") && element.children().get(0) instanceof Label label) {
            return "menu " + label.text().getString();
        }
        if (element.hasStyleClass("card") && element.children().get(0) instanceof Label label) return "card " + label.text().getString();
        if (element.hasStyleClass("bin") && element.children().get(0) instanceof Label label) {
            return "bin " + label.text().getString().split(":")[0];
        }
        if (element.hasStyleClass("arrow") && element.parent() != null && !element.parent().styleType().equals("menu-item")
                && element.parent().children().get(1) instanceof Label label) {
            return "arrow " + label.text().getString();
        }
        if (element.styleType().equals("option") && element.children().get(0) instanceof Label label) return label.text().getString();
        if (element.hasStyleClass("remove") && element.parent() != null
                && element.parent().children().get(0) instanceof Label label) {
            return "remove " + label.text().getString();
        }
        if (element instanceof FluidSlot) return "fluid slot";
        if (element.styleType().equals("divider")) return "divider";
        for (String part : new String[]{"square", "hue", "alpha"}) {
            if (element.hasStyleClass(part) && within(element, "colorpicker")) return "color " + part;
        }
        return null;
    }

    private static boolean within(Element element, String type) {
        for (Element e = element.parent(); e != null; e = e.parent()) if (e.styleType().equals(type)) return true;
        return false;
    }
}
