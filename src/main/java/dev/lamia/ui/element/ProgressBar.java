package dev.lamia.ui.element;

import dev.lamia.ui.engine.Element;
import dev.lamia.ui.engine.Observable;
import dev.lamia.ui.paint.Painter;
import dev.lamia.ui.style.ComputedStyle;
import dev.lamia.ui.style.Keywords;
import dev.lamia.ui.style.Properties;

/**
 * A bar filled to a fraction from 0 to 1. It fills left to right; with the {@code vertical} class it fills bottom to
 * top. The fill is styled as a {@code .fill} child but painted by the bar where layout would have put it, so a new
 * fraction is a repaint, not a layout pass: bars that move every tick no longer lay out the whole screen.
 */
public class ProgressBar extends Element {

    private final Element fill = new Element().addClass("fill").style(Properties.DISPLAY, Keywords.Display.NONE);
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
        return this;
    }

    @Override
    protected boolean observesPlacement() {
        return getClass() != ProgressBar.class;
    }

    /** The fill's background and opacity over the fraction of the content box, edges rounded as layout rounds them. */
    @Override
    protected void paintContent(Painter painter, int x, int y, int width, int height) {
        int x0 = x, y0 = y, x1 = x + width, y1 = y + height;
        if (hasStyleClass("vertical")) y0 = Math.round(y1 - fraction * height);
        else x1 = Math.round(x + fraction * width);
        ComputedStyle style = fill.computedStyle();
        float opacity = style.get(Properties.OPACITY);
        if (x1 <= x0 || y1 <= y0 || opacity <= 0F) return;
        if (opacity < 1F) painter.pushOpacity(opacity);
        style.get(Properties.BACKGROUND).paint(painter, x0, y0, x1 - x0, y1 - y0);
        if (opacity < 1F) painter.popOpacity();
    }
}
