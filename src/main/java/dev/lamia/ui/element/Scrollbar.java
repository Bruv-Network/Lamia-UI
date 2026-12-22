package dev.lamia.ui.element;

import dev.lamia.ui.engine.Element;
import dev.lamia.ui.engine.EventType;
import dev.lamia.ui.style.Keywords;
import dev.lamia.ui.style.Length;
import dev.lamia.ui.style.Properties;
import dev.lamia.ui.style.Transform;
import java.util.function.DoubleConsumer;

/**
 * A vertical scrollbar: a track with a thumb sized to the visible share of the content. Dragging the thumb scrolls
 * in proportion; pressing the track pages towards the pointer. Takes no space when nothing overflows.
 */
public class Scrollbar extends Element {

    /** Vanilla's list thumb: at least 32 px, and at least 8 px short of the track. */
    private static final int MIN_THUMB = 32, TRACK_MARGIN = 8;

    private final Element thumb = new Element().addClass("thumb");
    private final DoubleConsumer onScroll;
    private float offset, max, page;
    private int thumbHeight;
    private float thumbOffset = Float.NaN;

    public Scrollbar(DoubleConsumer onScroll) {
        super("scrollbar");
        this.onScroll = onScroll;
        add(thumb);
        thumb.on(EventType.POINTER_DOWN, e -> e.consume());
        thumb.on(EventType.DRAG, e -> {
            float travel = height() - thumbHeight;
            if (travel > 0) onScroll.accept(offset + e.dy() * max / travel);
            e.consume();
        });
        on(EventType.POINTER_DOWN, e -> {
            if (e.target() != this) return;
            float thumbTop = y() + thumbTop();
            onScroll.accept(e.y() < thumbTop ? offset - page : offset + page);
            e.consume();
        });
    }

    /** {@code offset} of {@code max} pixels scrolled, with {@code page} pixels visible at once. */
    public void update(float offset, float max, float page) {
        this.offset = offset;
        this.max = max;
        this.page = page;
        boolean needed = max > 0F;
        style(Properties.DISPLAY, needed ? Keywords.Display.FLEX : Keywords.Display.NONE);
        if (!needed) return;
        int track = height();
        int size = clamp((int) (track * page / (page + max)), MIN_THUMB, track - TRACK_MARGIN);
        if (size != thumbHeight) {
            thumbHeight = Math.min(size, track);
            thumb.style(Properties.HEIGHT, Length.px(thumbHeight));
        }
        float top = thumbTop();
        if (top != thumbOffset) {
            thumbOffset = top;
            thumb.style(Properties.TRANSFORM, new Transform(0F, top, 1F, 0F));
        }
    }

    /** Mth.clamp's order: below the minimum wins even when the maximum is lower. */
    private static int clamp(int value, int min, int max) {
        return value < min ? min : Math.min(value, max);
    }

    @Override
    protected boolean observesPlacement() {
        return getClass() != Scrollbar.class;
    }

    private float thumbTop() {
        return max <= 0F ? 0F : Math.round((height() - thumbHeight) * offset / max);
    }
}
