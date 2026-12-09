package dev.lamia.ui.engine;

/** A step of a drag and drop: the dragged value, the pointer, and on {@code drag-end} whether a target took it. */
public final class DragEvent extends UiEvent {

    private final Object value;
    private final float x, y;
    private final boolean dropped;

    public DragEvent(EventType<DragEvent> type, Object value, float x, float y, boolean dropped) {
        super(type);
        this.value = value;
        this.x = x;
        this.y = y;
        this.dropped = dropped;
    }

    public Object value() {
        return value;
    }

    public float x() {
        return x;
    }

    public float y() {
        return y;
    }

    public boolean dropped() {
        return dropped;
    }
}
