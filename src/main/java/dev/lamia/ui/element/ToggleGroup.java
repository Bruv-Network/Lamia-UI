package dev.lamia.ui.element;

import dev.lamia.ui.engine.Element;
import dev.lamia.ui.engine.EventType;
import dev.lamia.ui.engine.Key;
import dev.lamia.ui.engine.Observable;
import dev.lamia.ui.style.PseudoState;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Function;
import net.minecraft.network.chat.Component;

/** A row of {@code option}s of which one is chosen ({@code :checked}); a click chooses, Left and Right step. */
public class ToggleGroup<T> extends Element {

    private final List<T> options;
    private final List<Element> buttons = new ArrayList<>();
    private final Observable<T> value;

    public ToggleGroup(List<T> options, T initial, Function<T, Component> text) {
        super("togglegroup");
        this.options = List.copyOf(options);
        this.value = Observable.of(initial);
        focusable(true);
        for (T option : this.options) {
            Element button = new Element("option").add(new Label(text.apply(option)));
            button.onClick(() -> value.set(option));
            buttons.add(button);
            add(button);
        }
        bind(value, chosen -> {
            for (int i = 0; i < buttons.size(); i++) buttons.get(i).setState(PseudoState.CHECKED, this.options.get(i).equals(chosen));
        });
        on(EventType.KEY_DOWN, e -> {
            if (e.key() != Key.LEFT && e.key() != Key.RIGHT || this.options.isEmpty()) return;
            int index = Math.floorMod(this.options.indexOf(value.get()) + (e.key() == Key.LEFT ? -1 : 1), this.options.size());
            value.set(this.options.get(index));
            e.consume();
        });
    }

    public Observable<T> value() {
        return value;
    }

    public List<T> options() {
        return options;
    }
}
