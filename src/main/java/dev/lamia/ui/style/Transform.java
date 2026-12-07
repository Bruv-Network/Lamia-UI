package dev.lamia.ui.style;

import java.util.List;
import java.util.Locale;

/**
 * A 2D transform about the element's centre: translate, then uniform scale and rotation in degrees. Functions in a
 * stylesheet compose in written order as in CSS; any mix of translate, uniform scale and rotate reduces to this form.
 */
public record Transform(float translateX, float translateY, float scale, float rotation) {

    public static final Transform NONE = new Transform(0F, 0F, 1F, 0F);

    public boolean isIdentity() {
        return equals(NONE);
    }

    /** Component-wise, so a rotation of 0 to 360 degrees turns once. */
    public Transform lerp(Transform to, float t) {
        return new Transform(translateX + (to.translateX - translateX) * t, translateY + (to.translateY - translateY) * t,
                scale + (to.scale - scale) * t, rotation + (to.rotation - rotation) * t);
    }

    /** Composes as the matrix [[a, -b, tx], [b, a, ty]], where a + bi is scale times the rotation. */
    static Transform parse(List<Token> tokens) {
        if (tokens.size() == 1 && tokens.get(0).isIdent("none")) return NONE;
        double a = 1, b = 0, tx = 0, ty = 0, degrees = 0;
        for (Token token : tokens) {
            if (token.kind() != Token.Kind.FUNCTION) throw new IllegalArgumentException("expected a transform function");
            List<List<Token>> args = token.args();
            switch (token.text().toLowerCase(Locale.ROOT)) {
                case "translate" -> {
                    arity(args, 1, 2, "translate(x[, y])");
                    double dx = number(args, 0, "px"), dy = args.size() > 1 ? number(args, 1, "px") : 0;
                    tx += a * dx - b * dy;
                    ty += b * dx + a * dy;
                }
                case "scale" -> {
                    arity(args, 1, 1, "scale(factor); non-uniform scale is not supported");
                    double k = number(args, 0, "");
                    a *= k;
                    b *= k;
                    if (k < 0) degrees += 180;
                }
                case "rotate" -> {
                    arity(args, 1, 1, "rotate(angle)");
                    double written = number(args, 0, "deg");
                    degrees += written;
                    double angle = Math.toRadians(written);
                    double cos = Math.cos(angle), sin = Math.sin(angle);
                    double na = a * cos - b * sin;
                    b = a * sin + b * cos;
                    a = na;
                }
                default -> throw new IllegalArgumentException("unknown transform '" + token.text() + "'");
            }
        }
        float scale = (float) Math.hypot(a, b);
        // The written angles, not the matrix's: atan2 would fold rotate(360deg) to 0 and 270 to -90, and a
        // transition between them would turn the wrong way or not at all.
        float rotation = scale == 0F ? 0F : (float) degrees;
        return new Transform(round(tx), round(ty), round(scale), round(rotation));
    }

    /** Drops float noise from the trigonometry so a plain list round-trips to exact values. */
    private static float round(double value) {
        return (float) (Math.rint(value * 1e4) / 1e4) + 0F;
    }

    private static void arity(List<List<Token>> args, int min, int max, String usage) {
        if (args.size() < min || args.size() > max) throw new IllegalArgumentException(usage);
    }

    private static float number(List<List<Token>> args, int index, String unit) {
        if (args.get(index).size() != 1) throw new IllegalArgumentException("each argument is one number");
        Token token = args.get(index).get(0);
        if (token.kind() != Token.Kind.NUMBER || !(token.unit().isEmpty() || token.unit().equals(unit)))
            throw new IllegalArgumentException("expected a number in " + (unit.isEmpty() ? "no unit" : unit));
        return token.number();
    }
}
