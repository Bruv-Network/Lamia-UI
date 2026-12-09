package dev.lamia.ui.element;

import dev.lamia.ui.engine.Element;
import dev.lamia.ui.engine.EventType;
import dev.lamia.ui.engine.Observable;
import dev.lamia.ui.style.Length;
import dev.lamia.ui.style.Properties;

/**
 * Two panes side by side (or stacked with {@code vertical}) and a {@code divider} between them that the player drags.
 * {@link #ratio()} is the first pane's share of the whole, kept within {@link #limits}.
 */
public class SplitView extends Element {

    private final Element first;
    private final Element divider = new Element("divider");
    private final boolean vertical;
    private final Observable<Float> ratio;
    private float min = 0.1F, max = 0.9F;

    public SplitView(Element first, Element second, boolean vertical, float initial) {
        super("split");
        this.first = first;
        this.vertical = vertical;
        this.ratio = Observable.of(initial);
        toggleClass("vertical", vertical);
        first.addClass("pane");
        second.addClass("pane", "rest");
        add(first, divider, second);
        divider.on(EventType.POINTER_DOWN, e -> e.consume());
        divider.on(EventType.DRAG, e -> {
            float size = vertical ? height() : width();
            if (size > 0F) ratio.set(clamp(ratio.get() + (vertical ? e.dy() : e.dx()) / size));
        });
        bind(ratio, r -> first.style(vertical ? Properties.HEIGHT : Properties.WIDTH, Length.percent(clamp(r) * 100F)));
    }

    public Observable<Float> ratio() {
        return ratio;
    }

    /** The first pane's smallest and largest share, 0 to 1. */
    public SplitView limits(float min, float max) {
        this.min = min;
        this.max = max;
        ratio.set(clamp(ratio.get()));
        return this;
    }

    public boolean isVertical() {
        return vertical;
    }

    private float clamp(float value) {
        return Math.max(min, Math.min(max, value));
    }
}
