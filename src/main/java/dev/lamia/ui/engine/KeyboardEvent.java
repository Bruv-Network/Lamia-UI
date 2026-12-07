package dev.lamia.ui.engine;

/** A key press or release, sent to the focused element (or the root) and bubbling up. */
public final class KeyboardEvent extends UiEvent {

    private final Key key;
    private final int rawCode, modifiers;
    private final Key.Shortcut shortcut;

    public KeyboardEvent(EventType<KeyboardEvent> type, Key key, int rawCode, int modifiers, Key.Shortcut shortcut) {
        super(type);
        this.key = key;
        this.rawCode = rawCode;
        this.modifiers = modifiers;
        this.shortcut = shortcut;
    }

    public Key key() {
        return key;
    }

    /** The platform key code, for keys outside {@link Key}. */
    public int rawCode() {
        return rawCode;
    }

    public int modifiers() {
        return modifiers;
    }

    public boolean shift() {
        return (modifiers & Key.SHIFT) != 0;
    }

    public boolean control() {
        return (modifiers & Key.CONTROL) != 0;
    }

    public Key.Shortcut shortcut() {
        return shortcut;
    }
}
