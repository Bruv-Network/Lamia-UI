package dev.lamia.ui.engine;

/** A wheel or trackpad scroll; positive {@code dy} is away from the user (up), as vanilla reports it. */
public final class ScrollEvent extends UiEvent {

    private final float x, y, dx, dy;

    public ScrollEvent(float x, float y, float dx, float dy) {
        super(EventType.SCROLL);
        this.x = x;
        this.y = y;
        this.dx = dx;
        this.dy = dy;
    }

    public float x() {
        return x;
    }

    public float y() {
        return y;
    }

    public float dx() {
        return dx;
    }

    public float dy() {
        return dy;
    }
}
