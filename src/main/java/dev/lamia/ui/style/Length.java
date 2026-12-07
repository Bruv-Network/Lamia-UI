package dev.lamia.ui.style;

/** A CSS length: GUI pixels, a percentage of the containing block, or {@code auto}. */
public record Length(float value, Unit unit) {

    public enum Unit { PX, PERCENT, AUTO }

    public static final Length AUTO = new Length(0F, Unit.AUTO);
    public static final Length ZERO = new Length(0F, Unit.PX);

    public static Length px(float value) {
        return new Length(value, Unit.PX);
    }

    public static Length percent(float value) {
        return new Length(value, Unit.PERCENT);
    }

    public boolean isAuto() {
        return unit == Unit.AUTO;
    }

    /** Blends two lengths of the same unit; across units (px and %, or auto) the value switches halfway. */
    public Length lerp(Length to, float t) {
        if (unit != to.unit) return t < 0.5F ? this : to;
        return new Length(value + (to.value - value) * t, unit);
    }

    @Override
    public String toString() {
        return switch (unit) {
            case PX -> value + "px";
            case PERCENT -> value + "%";
            case AUTO -> "auto";
        };
    }
}
