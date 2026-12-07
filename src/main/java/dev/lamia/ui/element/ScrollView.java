package dev.lamia.ui.element;

import dev.lamia.ui.engine.Element;
import dev.lamia.ui.engine.EventType;

/**
 * A vertically scrolling area: add children to {@link #content()}. The wheel scrolls by {@link #STEP} pixels a
 * notch; a scrollbar appears when the content is taller than the view.
 */
public class ScrollView extends Element {

    public static final float STEP = 10F;

    private final Viewport viewport = new Viewport();
    private final Element content = new Element().addClass("content");
    private final Scrollbar bar = new Scrollbar(this::scrollTo);
    private float scroll;

    public ScrollView() {
        super("scroll");
        viewport.add(content);
        add(viewport, bar);
        on(EventType.SCROLL, e -> {
            if (maxScroll() <= 0F) return;
            scrollTo(scroll - e.dy() * STEP);
            e.consume();
        });
    }

    public Element content() {
        return content;
    }

    public float scroll() {
        return scroll;
    }

    public float maxScroll() {
        return Math.max(0F, content.height() - viewport.innerHeight());
    }

    public void scrollTo(double y) {
        scroll = (float) Math.max(0D, Math.min(maxScroll(), y));
        viewport.offset(scroll);
        bar.update(scroll, maxScroll(), viewport.innerHeight());
    }

    @Override
    protected void onPlaced() {
        scrollTo(scroll);
    }
}
