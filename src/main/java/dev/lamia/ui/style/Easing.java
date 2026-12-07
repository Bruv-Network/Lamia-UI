package dev.lamia.ui.style;

import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * A timing function mapping linear progress 0..1 to eased progress, as CSS's {@code transition-timing-function}:
 * the keywords, {@code cubic-bezier(x1, y1, x2, y2)} and {@code steps(n[, start|end])}.
 */
@FunctionalInterface
public interface Easing {

    Easing LINEAR = t -> t;
    Easing EASE = cubicBezier(0.25F, 0.1F, 0.25F, 1F);
    Easing EASE_IN = cubicBezier(0.42F, 0F, 1F, 1F);
    Easing EASE_OUT = cubicBezier(0F, 0F, 0.58F, 1F);
    Easing EASE_IN_OUT = cubicBezier(0.42F, 0F, 0.58F, 1F);
    Easing STEP_START = steps(1, true);
    Easing STEP_END = steps(1, false);

    float apply(float t);

    /** The CSS cubic Bézier from (0, 0) to (1, 1) through the two control points; x1 and x2 are clamped to 0..1. */
    static Easing cubicBezier(float x1, float y1, float x2, float y2) {
        return new Bezier(Math.max(0F, Math.min(1F, x1)), y1, Math.max(0F, Math.min(1F, x2)), y2);
    }

    /** {@code count} equal jumps; {@code jumpAtStart} makes the first jump happen at t = 0. */
    static Easing steps(int count, boolean jumpAtStart) {
        if (count < 1) throw new IllegalArgumentException("steps needs at least one step");
        return t -> {
            if (t >= 1F) return 1F;
            float step = (float) Math.floor(t * count) + (jumpAtStart ? 1 : 0);
            return Math.min(1F, Math.max(0F, step / count));
        };
    }

    static Easing parse(List<Token> tokens) {
        return parse(Values.single(tokens));
    }

    static Easing parse(Token token) {
        if (token.kind() == Token.Kind.IDENT) {
            Easing named = Named.BY_NAME.get(token.text().toLowerCase(Locale.ROOT));
            if (named == null) throw new IllegalArgumentException("unknown timing function '" + token.text() + "'");
            return named;
        }
        if (token.kind() != Token.Kind.FUNCTION) throw new IllegalArgumentException("expected a timing function");
        List<List<Token>> args = token.args();
        return switch (token.text().toLowerCase(Locale.ROOT)) {
            case "cubic-bezier" -> {
                if (args.size() != 4) throw new IllegalArgumentException("cubic-bezier(x1, y1, x2, y2)");
                yield cubicBezier(Values.number(args.get(0)), Values.number(args.get(1)),
                        Values.number(args.get(2)), Values.number(args.get(3)));
            }
            case "steps" -> {
                if (args.isEmpty() || args.size() > 2) throw new IllegalArgumentException("steps(count[, start|end])");
                boolean start = false;
                if (args.size() == 2) {
                    Token position = Values.single(args.get(1));
                    if (position.isIdent("start") || position.isIdent("jump-start")) start = true;
                    else if (!position.isIdent("end") && !position.isIdent("jump-end"))
                        throw new IllegalArgumentException("steps position is start or end");
                }
                yield steps(Math.round(Values.number(args.get(0))), start);
            }
            default -> throw new IllegalArgumentException("unknown timing function '" + token.text() + "'");
        };
    }

    /** Whether {@code token} names a timing function, so a shorthand can tell it from a property or animation name. */
    static boolean isEasing(Token token) {
        if (token.kind() == Token.Kind.IDENT) return Named.BY_NAME.containsKey(token.text().toLowerCase(Locale.ROOT));
        if (token.kind() != Token.Kind.FUNCTION) return false;
        String name = token.text().toLowerCase(Locale.ROOT);
        return name.equals("cubic-bezier") || name.equals("steps");
    }

    final class Named {
        static final Map<String, Easing> BY_NAME = Map.ofEntries(
                Map.entry("linear", LINEAR),
                Map.entry("ease", EASE),
                Map.entry("ease-in", EASE_IN),
                Map.entry("ease-out", EASE_OUT),
                Map.entry("ease-in-out", EASE_IN_OUT),
                Map.entry("step-start", STEP_START),
                Map.entry("step-end", STEP_END),
                Map.entry("ease-in-sine", cubicBezier(0.12F, 0F, 0.39F, 0F)),
                Map.entry("ease-out-sine", cubicBezier(0.61F, 1F, 0.88F, 1F)),
                Map.entry("ease-in-out-sine", cubicBezier(0.37F, 0F, 0.63F, 1F)),
                Map.entry("ease-in-quad", cubicBezier(0.11F, 0F, 0.5F, 0F)),
                Map.entry("ease-out-quad", cubicBezier(0.5F, 1F, 0.89F, 1F)),
                Map.entry("ease-in-out-quad", cubicBezier(0.45F, 0F, 0.55F, 1F)),
                Map.entry("ease-in-cubic", cubicBezier(0.32F, 0F, 0.67F, 0F)),
                Map.entry("ease-out-cubic", cubicBezier(0.33F, 1F, 0.68F, 1F)),
                Map.entry("ease-in-out-cubic", cubicBezier(0.65F, 0F, 0.35F, 1F)),
                Map.entry("ease-in-back", cubicBezier(0.36F, 0F, 0.66F, -0.56F)),
                Map.entry("ease-out-back", cubicBezier(0.34F, 1.56F, 0.64F, 1F)),
                Map.entry("ease-in-out-back", cubicBezier(0.68F, -0.6F, 0.32F, 1.6F)));

        private Named() {}
    }

    /** Solves x(s) = t for the curve parameter by Newton steps with a bisection fallback, then returns y(s). */
    record Bezier(float x1, float y1, float x2, float y2) implements Easing {
        @Override
        public float apply(float t) {
            if (t <= 0F) return 0F;
            if (t >= 1F) return 1F;
            double s = t;
            for (int i = 0; i < 8; i++) {
                double error = curve(s, x1, x2) - t;
                if (Math.abs(error) < 1e-6) return (float) curve(s, y1, y2);
                double slope = slope(s, x1, x2);
                if (Math.abs(slope) < 1e-6) break;
                s -= error / slope;
            }
            double lo = 0, hi = 1;
            s = t;
            for (int i = 0; i < 32; i++) {
                double x = curve(s, x1, x2);
                if (Math.abs(x - t) < 1e-6) break;
                if (x < t) lo = s;
                else hi = s;
                s = (lo + hi) / 2;
            }
            return (float) curve(s, y1, y2);
        }

        private static double curve(double s, double p1, double p2) {
            double u = 1 - s;
            return 3 * u * u * s * p1 + 3 * u * s * s * p2 + s * s * s;
        }

        private static double slope(double s, double p1, double p2) {
            double u = 1 - s;
            return 3 * u * u * p1 + 6 * u * s * (p2 - p1) + 3 * s * s * (1 - p2);
        }
    }
}
