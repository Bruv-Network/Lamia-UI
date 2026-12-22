package dev.lamia.ui.element;

import dev.lamia.ui.engine.Element;
import dev.lamia.ui.engine.EventType;
import dev.lamia.ui.engine.KeyboardEvent;
import dev.lamia.ui.engine.Observable;
import dev.lamia.ui.engine.PointerEvent;
import dev.lamia.ui.style.Properties;
import dev.lamia.ui.style.Transform;
import java.util.function.Function;
import net.minecraft.network.chat.Component;

/**
 * A horizontal slider over 0..1 with its value written on it, as vanilla's. The value follows the pointer while
 * dragged and arrow keys step it; {@link #onRelease} runs once a drag or key step ends, for work too heavy to do
 * on every change.
 */
public class Slider extends Element {

    private final Observable<Double> value;
    private final Function<Double, Component> text;
    private final Element thumb = new Element().addClass("thumb");
    private final Label label = new Label("");
    private double step = 0.01D;
    private Runnable onRelease = () -> {};
    private int thumbOffset = Integer.MIN_VALUE;

    public Slider(double initial, Function<Double, Component> text) {
        super("slider");
        this.value = Observable.of(clamp(initial));
        this.text = text;
        focusable(true);
        add(thumb, label);
        bind(value, v -> {
            label.text(text.apply(v));
            positionThumb();
        });
        on(EventType.POINTER_DOWN, (PointerEvent e) -> {
            if (e.button() != 0) return;
            setFromPointer(e.x());
            e.consume();
        });
        on(EventType.DRAG, (PointerEvent e) -> {
            if (e.button() != 0) return;
            setFromPointer(e.x());
            e.consume();
        });
        on(EventType.POINTER_UP, (PointerEvent e) -> {
            if (e.button() == 0) onRelease.run();
        });
        on(EventType.KEY_DOWN, this::key);
    }

    public Observable<Double> value() {
        return value;
    }

    /** The keyboard step, as a fraction of the range. */
    public Slider step(double step) {
        this.step = step;
        return this;
    }

    public Slider onRelease(Runnable onRelease) {
        this.onRelease = onRelease;
        return this;
    }

    public Label label() {
        return label;
    }

    @Override
    protected void onPlaced() {
        positionThumb();
    }

    /** Vanilla's mapping: the thumb's centre follows the pointer across the track less half a thumb each side. */
    private void setFromPointer(float pointerX) {
        float travel = width() - thumb.width();
        if (travel <= 0F) return;
        value.set(clamp((pointerX - x() - thumb.width() / 2F) / travel));
    }

    /** Truncated, as vanilla places the handle at {@code (int) (value * (width - 8))}. */
    private void positionThumb() {
        float travel = Math.max(0, width() - thumb.width());
        int offset = (int) (value.get() * travel);
        if (offset == thumbOffset) return;
        thumbOffset = offset;
        thumb.style(Properties.TRANSFORM, new Transform(offset, 0F, 1F, 0F));
    }

    private void key(KeyboardEvent e) {
        double next = switch (e.key()) {
            case LEFT, DOWN -> value.get() - step;
            case RIGHT, UP -> value.get() + step;
            case HOME -> 0D;
            case END -> 1D;
            default -> Double.NaN;
        };
        if (Double.isNaN(next)) return;
        value.set(clamp(next));
        onRelease.run();
        e.consume();
    }

    private static double clamp(double v) {
        return Math.max(0D, Math.min(1D, v));
    }
}
