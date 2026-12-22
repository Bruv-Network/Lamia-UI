package dev.lamia.ui.element;

import dev.lamia.ui.engine.Element;
import dev.lamia.ui.engine.Observable;
import dev.lamia.ui.style.PseudoState;
import java.util.function.Consumer;
import net.minecraft.network.chat.Component;

/** A checkbox: a box and a label, {@code :checked} when on. A click or Enter/Space flips it. */
public class Toggle extends Element {

    private final Observable<Boolean> value;
    private final Label label;
    private Consumer<Boolean> onChange = on -> {};

    public Toggle(Component text, boolean initial) {
        super("toggle");
        this.value = Observable.of(initial);
        this.label = new Label(text);
        focusable(true);
        add(new Element().addClass("box"), label);
        onClick(() -> {
            value.set(!value.get());
            onChange.accept(value.get());
        });
        bind(value, on -> setState(PseudoState.CHECKED, on));
    }

    /** Runs when the player flips the toggle; setting {@link #value()} from code does not call it. */
    public Toggle onChange(Consumer<Boolean> onChange) {
        this.onChange = onChange;
        return this;
    }

    public Toggle(String literal, boolean initial) {
        this(Component.literal(literal), initial);
    }

    public Observable<Boolean> value() {
        return value;
    }

    public Label label() {
        return label;
    }

    @Override
    protected boolean observesPlacement() {
        return getClass() != Toggle.class;
    }
}
