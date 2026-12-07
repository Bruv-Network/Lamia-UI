package dev.lamia.ui.style;

import java.util.Locale;

/**
 * Interaction states matched by pseudo-classes. {@code :focus} is accepted as an alias of {@code :focused};
 * {@code :checked} marks a ticked toggle or a selected row.
 */
public enum PseudoState {
    HOVER, FOCUSED, DISABLED, ACTIVE, CHECKED;

    public String cssName() {
        return name().toLowerCase(Locale.ROOT);
    }

    static PseudoState byName(String name) {
        String key = name.toLowerCase(Locale.ROOT);
        if (key.equals("focus")) return FOCUSED;
        for (PseudoState state : values()) if (state.cssName().equals(key)) return state;
        return null;
    }
}
