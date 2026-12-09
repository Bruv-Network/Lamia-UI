package dev.lamia.ui.element;

import dev.lamia.ui.engine.Element;
import dev.lamia.ui.engine.Ui;
import dev.lamia.ui.paint.Painter;
import dev.lamia.ui.style.Keywords;
import dev.lamia.ui.style.Length;
import dev.lamia.ui.style.Properties;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.function.Consumer;
import java.util.function.Function;
import java.util.function.Supplier;
import net.minecraft.network.chat.Component;

/**
 * Rows of named properties, each edited by the control that suits it: a toggle, a slider, a text field, a dropdown or a
 * colour swatch whose picker opens in a popup. Each property reads through a getter and writes through a setter as the
 * player edits; {@link #refresh} reads every getter again after the object changed elsewhere.
 */
public class PropertyInspector extends Element {

    private final List<Runnable> refreshers = new ArrayList<>();

    public PropertyInspector() {
        super("inspector");
    }

    public PropertyInspector toggle(String name, Supplier<Boolean> get, Consumer<Boolean> set) {
        Toggle toggle = new Toggle(Component.empty(), get.get()).onChange(set);
        return row(name, toggle, () -> toggle.value().set(get.get()));
    }

    /** A number from {@code min} to {@code max} in steps of {@code step}, shown with {@code format}. */
    public PropertyInspector number(String name, double min, double max, double step, String format, Supplier<Double> get,
                                    Consumer<Double> set) {
        Function<Double, Double> of = position -> min + Math.round(position * (max - min) / step) * step;
        Slider slider = new Slider((get.get() - min) / (max - min), position -> Component.literal(String.format(Locale.ROOT, format, of.apply(position))));
        slider.step(step / (max - min));
        slider.bind(slider.value(), position -> set.accept(of.apply(position)));
        return row(name, slider, () -> slider.value().set((get.get() - min) / (max - min)));
    }

    public PropertyInspector text(String name, Supplier<String> get, Consumer<String> set) {
        TextField field = new TextField(get.get());
        field.bind(field.value(), set);
        return row(name, field, () -> field.value().set(get.get()));
    }

    public <T> PropertyInspector choice(String name, List<T> options, Function<T, Component> text, Supplier<T> get,
                                        Consumer<T> set) {
        Dropdown<T> dropdown = new Dropdown<>(options, get.get(), text);
        dropdown.bind(dropdown.value(), set);
        return row(name, dropdown, () -> dropdown.value().set(get.get()));
    }

    /** An ARGB colour: a swatch that opens a {@link ColorPicker} in a popup below it. */
    public PropertyInspector color(String name, Supplier<Integer> get, Consumer<Integer> set) {
        ColorPicker picker = new ColorPicker(get.get());
        picker.bind(picker.value(), set);
        Element swatch = new Element() {
            @Override
            protected void paintContent(Painter painter, int x, int y, int width, int height) {
                painter.fill(x, y, x + width, y + height, picker.value().get());
            }
        }.addClass("color-swatch");
        Ui.Layer[] layer = {null};
        swatch.onClick(() -> {
            if (layer[0] != null && layer[0].isOpen()) {
                layer[0].close();
                return;
            }
            Element popup = new Element("popup").addClass("color-popup").add(picker);
            popup.style(Properties.POSITION, Keywords.Position.ABSOLUTE);
            popup.style(Properties.LEFT, Length.px(swatch.x()));
            popup.style(Properties.TOP, Length.px(swatch.y() + swatch.height()));
            layer[0] = swatch.ui().openLayer(popup, swatch, () -> layer[0].close());
        });
        return row(name, swatch, () -> picker.value().set(get.get()));
    }

    /** Reads every property's getter again. */
    public void refresh() {
        refreshers.forEach(Runnable::run);
    }

    private PropertyInspector row(String name, Element editor, Runnable refresh) {
        editor.addClass("editor");
        add(new Element("property").add(new Label(name).addClass("name"), editor));
        refreshers.add(refresh);
        return this;
    }
}
