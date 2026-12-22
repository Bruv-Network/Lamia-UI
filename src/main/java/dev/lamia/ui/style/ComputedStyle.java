package dev.lamia.ui.style;

import java.util.Arrays;
import java.util.Objects;

/** Resolved values for every property of one element, after cascade and inheritance. */
public final class ComputedStyle {

    public static final ComputedStyle INITIAL = initial();

    private final Object[] values;
    /** Up to two animated property overrides layered over {@link #values} without cloning the array. */
    private final int override0, override1;
    private final Object value0, value1;
    /** Properties whose winning declaration was {@code !important}, which keyframe animations leave alone. */
    private final long importantBits;
    /** Properties some declaration set; the rest are inherited or initial. */
    private final long declaredBits;

    ComputedStyle(Object[] values, long importantBits, long declaredBits) {
        this(values, -1, null, -1, null, importantBits, declaredBits);
    }

    private ComputedStyle(Object[] values, int override0, Object value0, int override1, Object value1,
                          long importantBits, long declaredBits) {
        this.values = values;
        this.override0 = override0;
        this.value0 = value0;
        this.override1 = override1;
        this.value1 = value1;
        this.importantBits = importantBits;
        this.declaredBits = declaredBits;
    }

    private static ComputedStyle initial() {
        Property<?>[] all = Properties.ARRAY;
        Object[] values = new Object[all.length];
        for (int i = 0; i < all.length; i++) values[i] = all[i].initial();
        return new ComputedStyle(values, 0L, 0L);
    }

    @SuppressWarnings("unchecked")
    public <T> T get(Property<T> property) {
        return (T) valueAt(property.index());
    }

    Object valueAt(int index) {
        if (index == override0) return value0;
        if (index == override1) return value1;
        return values[index];
    }

    public boolean isImportant(Property<?> property) {
        return (importantBits & (1L << property.index())) != 0L;
    }

    public boolean isDeclared(Property<?> property) {
        return (declaredBits & (1L << property.index())) != 0L;
    }

    Object[] copyValues() {
        Object[] copy = values.clone();
        if (override0 >= 0) copy[override0] = value0;
        if (override1 >= 0) copy[override1] = value1;
        return copy;
    }

    ComputedStyle withValues(Object[] replaced) {
        return new ComputedStyle(replaced, importantBits, declaredBits);
    }

    ComputedStyle withOverride(int index, Object value) {
        if (override0 < 0) return new ComputedStyle(values, index, value, -1, null, importantBits, declaredBits);
        if (override0 == index) return new ComputedStyle(values, index, value, override1, value1, importantBits, declaredBits);
        if (override1 < 0 || override1 == index) return new ComputedStyle(values, override0, value0, index, value, importantBits, declaredBits);
        Object[] copy = copyValues();
        copy[index] = value;
        return new ComputedStyle(copy, importantBits, declaredBits);
    }

    ComputedStyle withOverrides(int index0, Object val0, int index1, Object val1) {
        if (override0 < 0) return new ComputedStyle(values, index0, val0, index1, val1, importantBits, declaredBits);
        Object[] copy = copyValues();
        copy[index0] = val0;
        copy[index1] = val1;
        return new ComputedStyle(copy, importantBits, declaredBits);
    }

    /** Which kinds of work a change from {@code previous} to this style invalidates. */
    public Change changeFrom(ComputedStyle previous) {
        if (this == previous) return Change.NONE;
        if (previous == null) return Change.LAYOUT;
        Property<?>[] all = Properties.ARRAY;
        if (values == previous.values) {
            Change change = diffIndex(override0, previous, all, Change.NONE);
            if (change == Change.LAYOUT) return Change.LAYOUT;
            change = diffIndex(override1, previous, all, change);
            if (change == Change.LAYOUT) return Change.LAYOUT;
            change = diffIndex(previous.override0, previous, all, change);
            if (change == Change.LAYOUT) return Change.LAYOUT;
            return diffIndex(previous.override1, previous, all, change);
        }
        Change change = Change.NONE;
        if (override0 < 0 && previous.override0 < 0) {
            Object[] prev = previous.values;
            for (int i = 0; i < all.length; i++) {
                Object a = values[i], b = prev[i];
                if (a == b || a.equals(b)) continue;
                if (all[i].effect() == Property.Effect.LAYOUT) return Change.LAYOUT;
                change = Change.PAINT;
            }
            return change;
        }
        for (int i = 0; i < all.length; i++) {
            Object a = valueAt(i), b = previous.valueAt(i);
            if (a == b || a.equals(b)) continue;
            if (all[i].effect() == Property.Effect.LAYOUT) return Change.LAYOUT;
            change = Change.PAINT;
        }
        return change;
    }

    private Change diffIndex(int index, ComputedStyle previous, Property<?>[] all, Change current) {
        if (index < 0) return current;
        Object a = valueAt(index), b = previous.valueAt(index);
        if (a == b || a.equals(b)) return current;
        return all[index].effect() == Property.Effect.LAYOUT ? Change.LAYOUT : Change.PAINT;
    }

    public enum Change { NONE, PAINT, LAYOUT }

    /** Whether an inherited value differs, so children must cascade again. */
    public boolean inheritedDiffers(ComputedStyle previous) {
        if (this == previous) return false;
        if (previous == null) return true;
        if (values == previous.values) {
            return inheritedDiffAt(override0, previous) || inheritedDiffAt(override1, previous)
                    || inheritedDiffAt(previous.override0, previous) || inheritedDiffAt(previous.override1, previous);
        }
        for (Property<?> property : Properties.INHERITED) {
            int i = property.index();
            Object a = valueAt(i), b = previous.valueAt(i);
            if (a != b && !a.equals(b)) return true;
        }
        return false;
    }

    private boolean inheritedDiffAt(int index, ComputedStyle previous) {
        if (index < 0 || !Properties.ARRAY[index].inherited()) return false;
        Object a = valueAt(index), b = previous.valueAt(index);
        return a != b && !a.equals(b);
    }

    /** Whether any paint property that can alter an element's culling reach differs from {@code previous}. */
    public boolean reachDiffers(ComputedStyle previous) {
        if (this == previous) return false;
        if (previous == null) return true;
        if (valueAt(Properties.VISIBILITY.index()) != previous.valueAt(Properties.VISIBILITY.index())) return true;
        if (valueAt(Properties.TEXT_ALIGN.index()) != previous.valueAt(Properties.TEXT_ALIGN.index())) return true;
        float oa = (Float) valueAt(Properties.OPACITY.index());
        float ob = (Float) previous.valueAt(Properties.OPACITY.index());
        if ((oa > 0F) != (ob > 0F)) return true;
        Object ta = valueAt(Properties.TRANSFORM.index()), tb = previous.valueAt(Properties.TRANSFORM.index());
        return ta != tb && !ta.equals(tb);
    }

    @Override
    public boolean equals(Object other) {
        if (this == other) return true;
        if (!(other instanceof ComputedStyle style)) return false;
        if (override0 < 0 && style.override0 < 0) return Arrays.equals(values, style.values);
        for (int i = 0; i < values.length; i++) {
            if (!Objects.equals(valueAt(i), style.valueAt(i))) return false;
        }
        return true;
    }

    @Override
    public int hashCode() {
        if (override0 < 0) return Arrays.hashCode(values);
        int result = 1;
        for (int i = 0; i < values.length; i++) result = 31 * result + Objects.hashCode(valueAt(i));
        return result;
    }
}
