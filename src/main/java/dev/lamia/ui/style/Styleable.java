package dev.lamia.ui.style;

/** What a selector matches against. Implemented by elements; tests use stubs. */
public interface Styleable {

    /** The element type name, such as {@code button}; matched by type selectors. */
    String styleType();

    /** Null when the element has no id. */
    String styleId();

    boolean hasStyleClass(String name);

    boolean hasState(PseudoState state);

    /** Null at the root. */
    Styleable styleParent();
}
