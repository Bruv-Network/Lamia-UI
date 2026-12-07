package dev.lamia.ui.engine;

/** A mouse event in GUI pixels. Buttons: 0 left, 1 right, 2 middle. {@code dx, dy} are set on drags. */
public final class PointerEvent extends UiEvent {

    private final float x, y, dx, dy;
    private final int button, modifiers, clicks;

    public PointerEvent(EventType<PointerEvent> type, float x, float y, int button, int modifiers, int clicks,
                        float dx, float dy) {
        super(type);
        this.x = x;
        this.y = y;
        this.button = button;
        this.modifiers = modifiers;
        this.clicks = clicks;
        this.dx = dx;
        this.dy = dy;
    }

    public float x() {
        return x;
    }

    public float y() {
        return y;
    }

    public int button() {
        return button;
    }

    public int modifiers() {
        return modifiers;
    }

    /** 2 for the second press of a double click; 0 when the click came from the keyboard. */
    public int clicks() {
        return clicks;
    }

    public float dx() {
        return dx;
    }

    public float dy() {
        return dy;
    }

    public boolean isPrimary() {
        return button == 0;
    }
}
