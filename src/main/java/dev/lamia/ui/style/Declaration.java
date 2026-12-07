package dev.lamia.ui.style;

/** One {@code property: value} pair after shorthand expansion. */
public record Declaration(Property<?> property, Object value, boolean important) {

    public static <T> Declaration of(Property<T> property, T value) {
        return new Declaration(property, value, false);
    }
}
