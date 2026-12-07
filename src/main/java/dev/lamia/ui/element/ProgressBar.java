package dev.lamia.ui.element;

import dev.lamia.ui.engine.Element;
import dev.lamia.ui.engine.Observable;
import dev.lamia.ui.style.Length;
import dev.lamia.ui.style.Properties;

/**
 * A bar filled to a fraction from 0 to 1: a track with a {@code .fill} child sized to the fraction. It fills left to
 * right; with the {@code vertical} class it fills bottom to top.
 */
public class ProgressBar extends Element {

    private final Element fill = new Element().addClass("fill");
    private float fraction;

    public ProgressBar() {
        super("progress");
        add(fill);
    }

    /** Follows {@code value}, clamped to 0..1. */
    public ProgressBar bindFraction(Observable<? extends Number> value) {
        bind(value, v -> fraction(v.floatValue()));
        return this;
    }

    public float fraction() {
        return fraction;
    }

    public ProgressBar fraction(float fraction) {
        this.fraction = Math.max(0F, Math.min(1F, fraction));
        Length size = Length.percent(this.fraction * 100F);
        boolean vertical = hasStyleClass("vertical");
        fill.style(vertical ? Properties.HEIGHT : Properties.WIDTH, size);
        fill.clearStyle(vertical ? Properties.WIDTH : Properties.HEIGHT);
        return this;
    }
}
