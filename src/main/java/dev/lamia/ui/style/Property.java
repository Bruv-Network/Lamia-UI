package dev.lamia.ui.style;

import java.util.List;

/**
 * A style property: its stylesheet name, initial value, inheritance, what a change invalidates and how two values
 * blend while animating.
 */
public final class Property<T> {

    public enum Effect { LAYOUT, PAINT }

    @FunctionalInterface
    public interface Parser<T> {
        /** Throws {@link IllegalArgumentException} with a readable message on a bad value. */
        T parse(List<Token> tokens);
    }

    /** The value {@code t} of the way from {@code from} to {@code to}; t may leave 0..1 under a springy easing. */
    @FunctionalInterface
    public interface Blend<T> {
        T blend(T from, T to, float t);
    }

    private final int index;
    private final String name;
    private final T initial;
    private final boolean inherited;
    private final Effect effect;
    private final Parser<T> parser;
    private final Blend<T> blend;

    Property(int index, String name, T initial, boolean inherited, Effect effect, Parser<T> parser, Blend<T> blend) {
        this.index = index;
        this.name = name;
        this.initial = initial;
        this.inherited = inherited;
        this.effect = effect;
        this.parser = parser;
        this.blend = blend;
    }

    public int index() {
        return index;
    }

    public String name() {
        return name;
    }

    public T initial() {
        return initial;
    }

    public boolean inherited() {
        return inherited;
    }

    public Effect effect() {
        return effect;
    }

    /** Whether values blend smoothly; others only switch, so a transition skips them as CSS does. */
    public boolean animatable() {
        return blend != null;
    }

    /** A discrete property switches halfway, as in a CSS keyframe animation. */
    @SuppressWarnings("unchecked")
    public T interpolate(Object from, Object to, float t) {
        if (blend == null) return (T) (t < 0.5F ? from : to);
        return blend.blend((T) from, (T) to, t);
    }

    public T parse(List<Token> tokens) {
        if (tokens.isEmpty()) throw new IllegalArgumentException("empty value");
        return parser.parse(tokens);
    }

    @Override
    public String toString() {
        return name;
    }
}
