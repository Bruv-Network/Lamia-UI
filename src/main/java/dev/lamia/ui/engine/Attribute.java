package dev.lamia.ui.engine;

/** A typed key for data hung on an element, such as the host's tooltip lines. Identity is the instance. */
public final class Attribute<T> {

    private final String name;

    public Attribute(String name) {
        this.name = name;
    }

    @Override
    public String toString() {
        return name;
    }
}
