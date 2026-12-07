package dev.lamia.ui.engine;

/** A kind of event and whether it bubbles. Identity is the instance; the name is for logs and the inspector. */
public final class EventType<E extends UiEvent> {

    public static final EventType<PointerEvent> POINTER_DOWN = new EventType<>("pointer-down", true);
    public static final EventType<PointerEvent> POINTER_UP = new EventType<>("pointer-up", true);
    /** Pointer moved with a button held, sent to the element the press began on. */
    public static final EventType<PointerEvent> DRAG = new EventType<>("drag", true);
    /** Press and release on the same element, or Enter/Space on the focused one. */
    public static final EventType<PointerEvent> CLICK = new EventType<>("click", true);
    public static final EventType<PointerEvent> ENTER = new EventType<>("enter", false);
    public static final EventType<PointerEvent> LEAVE = new EventType<>("leave", false);
    public static final EventType<ScrollEvent> SCROLL = new EventType<>("scroll", true);
    public static final EventType<KeyboardEvent> KEY_DOWN = new EventType<>("key-down", true);
    public static final EventType<KeyboardEvent> KEY_UP = new EventType<>("key-up", true);
    public static final EventType<CharEvent> CHAR = new EventType<>("char", true);
    public static final EventType<FocusEvent> FOCUS = new EventType<>("focus", false);
    public static final EventType<FocusEvent> BLUR = new EventType<>("blur", false);
    public static final EventType<AnimationEvent> TRANSITION_END = new EventType<>("transition-end", true);
    public static final EventType<AnimationEvent> ANIMATION_END = new EventType<>("animation-end", true);

    private final String name;
    private final boolean bubbles;

    public EventType(String name, boolean bubbles) {
        this.name = name;
        this.bubbles = bubbles;
    }

    public String name() {
        return name;
    }

    public boolean bubbles() {
        return bubbles;
    }

    @Override
    public String toString() {
        return name;
    }
}
