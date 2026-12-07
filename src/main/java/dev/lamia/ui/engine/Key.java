package dev.lamia.ui.engine;

/**
 * Keys the engine and elements react to, independent of the platform's key codes (GLFW before 26.3, SDL from it).
 * The host maps the rest to {@link #OTHER} and keeps the raw code on the event.
 */
public enum Key {
    TAB, ENTER, SPACE, ESCAPE, BACKSPACE, DELETE, LEFT, RIGHT, UP, DOWN, HOME, END, PAGE_UP, PAGE_DOWN, OTHER;

    /** Modifier bits on key, character and pointer events. CONTROL is Command on macOS. */
    public static final int SHIFT = 1, CONTROL = 2, ALT = 4;

    /** Platform text shortcuts, resolved by the host so each platform keeps its own bindings. */
    public enum Shortcut { NONE, SELECT_ALL, COPY, PASTE, CUT, UNDO, REDO }
}
