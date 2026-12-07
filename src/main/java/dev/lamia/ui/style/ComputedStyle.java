package dev.lamia.ui.style;

import java.util.Arrays;
import java.util.List;

/** Resolved values for every property of one element, after cascade and inheritance. */
public final class ComputedStyle {

    public static final ComputedStyle INITIAL = initial();

    private final Object[] values;
    /** Properties whose winning declaration was {@code !important}, which keyframe animations leave alone. */
    private final boolean[] important;
    /** Properties some declaration set; the rest are inherited or initial. */
    private final boolean[] declared;

    ComputedStyle(Object[] values, boolean[] important, boolean[] declared) {
        this.values = values;
        this.important = important;
        this.declared = declared;
    }

    private static ComputedStyle initial() {
        List<Property<?>> all = Properties.all();
        Object[] values = new Object[all.size()];
        for (Property<?> property : all) values[property.index()] = property.initial();
        return new ComputedStyle(values, new boolean[all.size()], new boolean[all.size()]);
    }

    @SuppressWarnings("unchecked")
    public <T> T get(Property<T> property) {
        return (T) values[property.index()];
    }

    public boolean isImportant(Property<?> property) {
        return important[property.index()];
    }

    public boolean isDeclared(Property<?> property) {
        return declared[property.index()];
    }

    Object[] copyValues() {
        return values.clone();
    }

    ComputedStyle withValues(Object[] replaced) {
        return new ComputedStyle(replaced, important, declared);
    }

    /** Which kinds of work a change from {@code previous} to this style invalidates. */
    public Change changeFrom(ComputedStyle previous) {
        if (previous == null) return Change.LAYOUT;
        Change change = Change.NONE;
        for (Property<?> property : Properties.all()) {
            int i = property.index();
            if (values[i].equals(previous.values[i])) continue;
            if (property.effect() == Property.Effect.LAYOUT) return Change.LAYOUT;
            change = Change.PAINT;
        }
        return change;
    }

    public enum Change { NONE, PAINT, LAYOUT }

    /** Whether an inherited value differs, so children must cascade again. */
    public boolean inheritedDiffers(ComputedStyle previous) {
        if (previous == null) return true;
        for (Property<?> property : Properties.all()) {
            int i = property.index();
            if (property.inherited() && !values[i].equals(previous.values[i])) return true;
        }
        return false;
    }

    @Override
    public boolean equals(Object other) {
        return other instanceof ComputedStyle style && Arrays.equals(values, style.values);
    }

    @Override
    public int hashCode() {
        return Arrays.hashCode(values);
    }
}
