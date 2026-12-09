package dev.lamia.ui.style;

import java.util.Locale;

/**
 * Interaction states matched by pseudo-classes. {@code :focus} is accepted as an alias of {@code :focused};
 * {@code :checked} marks a ticked toggle or a selected row; {@code :dragging} the source of a drag, {@code :drag-over} a
 * target under it that accepts the dragged value.
 */
public enum PseudoState {
    HOVER, FOCUSED, DISABLED, ACTIVE, CHECKED, DRAGGING, DRAG_OVER;

    public String cssName() {
        return name().toLowerCase(Locale.ROOT).replace('_', '-');
    }

    static PseudoState byName(String name) {
        String key = name.toLowerCase(Locale.ROOT);
        if (key.equals("focus")) return FOCUSED;
        for (PseudoState state : values()) if (state.cssName().equals(key)) return state;
        return null;
    }
}
