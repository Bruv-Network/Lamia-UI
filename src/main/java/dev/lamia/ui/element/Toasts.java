package dev.lamia.ui.element;

import dev.lamia.ui.engine.Attribute;
import dev.lamia.ui.engine.Element;
import dev.lamia.ui.engine.Ui;
import dev.lamia.ui.style.AnimationSpec;
import dev.lamia.ui.style.Easing;
import dev.lamia.ui.style.Keyframes;
import dev.lamia.ui.style.Properties;
import net.minecraft.network.chat.Component;

/**
 * Short notices stacked in a {@code toasts} column of an overlay layer, which the pointer passes through. Each
 * {@code toast} carries its kind as a class ({@code info}, {@code success}, {@code warning} and {@code error} are
 * themed), fades in, stays, fades out and is removed.
 */
public final class Toasts {

    public static final float SECONDS = 4F;

    private static final Attribute<Ui.Layer> LAYER = new Attribute<>("toasts");
    private static final Keyframes FADE = Keyframes.of("toast")
            .at(0F, Properties.OPACITY, 0F).at(0.06F, Properties.OPACITY, 1F)
            .at(0.88F, Properties.OPACITY, 1F).at(1F, Properties.OPACITY, 0F);

    private Toasts() {}

    public static Element show(Ui ui, Component text) {
        return show(ui, text, "info", SECONDS);
    }

    public static Element show(Ui ui, Component text, String kind, float seconds) {
        Ui.Layer layer = ui.root().attribute(LAYER);
        if (layer == null || !layer.isOpen()) {
            layer = ui.openOverlay(new Element("toasts"));
            ui.root().attribute(LAYER, layer);
        }
        Element column = layer.content();
        Element toast = new Element("toast").addClass(kind).add(new Label(text));
        column.add(toast);
        Ui.Layer shown = layer;
        toast.animate(FADE, AnimationSpec.of("toast", seconds).easing(Easing.LINEAR), () -> {
            column.remove(toast);
            if (column.children().isEmpty()) {
                shown.close();
                ui.root().attribute(LAYER, null);
            }
        });
        return toast;
    }
}
