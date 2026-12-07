package dev.lamia.ui.style;

/** Where a declaration came from; later constants win. {@code !important} beats every non-important origin. */
public enum Origin {
    /** The built-in theme. */
    DEFAULT,
    STYLESHEET,
    /** Set on the element from Java. */
    INLINE,
    ANIMATION
}
