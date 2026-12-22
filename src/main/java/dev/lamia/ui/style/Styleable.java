package dev.lamia.ui.style;

/** What a selector matches against. Implemented by elements; tests use stubs. */
public interface Styleable {

    /** The element type name, such as {@code button}; matched by type selectors. */
    String styleType();

    /** Null when the element has no id. */
    String styleId();

    boolean hasStyleClass(String name);

    boolean hasState(PseudoState state);

    /** All style classes for indexed rule lookup, or null to fall back to scanning every rule. */
    default Iterable<String> styleClasses() {
        return null;
    }

    /** Bitmask of active {@link PseudoState} ordinals, or -1 to fall back to {@link #hasState}. */
    default int stateMask() {
        return -1;
    }

    /** Null at the root. */
    Styleable styleParent();
}
