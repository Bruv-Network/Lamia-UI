package dev.lamia.ui.engine;

/** A typed character, after the platform's input method composed it. */
public final class CharEvent extends UiEvent {

    private final int codePoint, modifiers;

    public CharEvent(int codePoint, int modifiers) {
        super(EventType.CHAR);
        this.codePoint = codePoint;
        this.modifiers = modifiers;
    }

    public int codePoint() {
        return codePoint;
    }

    public int modifiers() {
        return modifiers;
    }
}
