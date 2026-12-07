package dev.lamia.ui.engine;

/** Focus moved to or from the target. {@code other} is the element on the far side of the move, or null. */
public final class FocusEvent extends UiEvent {

    private final Element other;
    private final boolean byKeyboard;

    public FocusEvent(EventType<FocusEvent> type, Element other, boolean byKeyboard) {
        super(type);
        this.other = other;
        this.byKeyboard = byKeyboard;
    }

    public Element other() {
        return other;
    }

    /** True when Tab moved focus, so a text field can select its contents as vanilla's do. */
    public boolean byKeyboard() {
        return byKeyboard;
    }
}
