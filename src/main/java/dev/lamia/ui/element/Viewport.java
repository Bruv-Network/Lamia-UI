package dev.lamia.ui.element;

import dev.lamia.ui.engine.Element;

/** The clipped, scrolled area of a scroll view or list; the theme gives it {@code overflow: hidden}. */
final class Viewport extends Element {

    Viewport() {
        super("viewport");
    }

    void offset(float y) {
        setScroll(0F, y);
    }

    @Override
    protected boolean observesPlacement() {
        return getClass() != Viewport.class;
    }

    float innerHeight() {
        return box().innerHeight();
    }
}
