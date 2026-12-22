package dev.lamia.ui.element;

import dev.lamia.ui.engine.Element;
import dev.lamia.ui.engine.Observable;
import net.minecraft.network.chat.Component;

/** A focusable push button holding a label. Enter or Space presses it while focused. */
public class Button extends Element {

    private final Label label;

    public Button(Component text, Runnable onPress) {
        super("button");
        this.label = new Label(text);
        focusable(true);
        add(label);
        if (onPress != null) onClick(onPress);
    }

    public Button(String literal, Runnable onPress) {
        this(Component.literal(literal), onPress);
    }

    public Label label() {
        return label;
    }

    public Button text(Component text) {
        label.text(text);
        return this;
    }

    public Button bindText(Observable<Component> text) {
        label.bindText(text);
        return this;
    }

    @Override
    protected boolean observesPlacement() {
        return getClass() != Button.class;
    }
}
