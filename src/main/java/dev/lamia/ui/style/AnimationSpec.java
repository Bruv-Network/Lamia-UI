package dev.lamia.ui.style;

import java.util.ArrayList;
import java.util.List;

/**
 * One entry of the {@code animation} property, CSS's shorthand order-free:
 * {@code animation: pulse 1s ease-in-out 0.2s infinite alternate both}. Times are seconds; {@code iterations} may be
 * {@link Float#POSITIVE_INFINITY}.
 */
public record AnimationSpec(String name, float duration, Easing easing, float delay, float iterations,
                            Direction direction, Fill fill, boolean paused) {

    public enum Direction { NORMAL, REVERSE, ALTERNATE, ALTERNATE_REVERSE }

    /** Whether the first frame applies during the delay ({@code backwards}) and the last one after the end. */
    public enum Fill {
        NONE, FORWARDS, BACKWARDS, BOTH;

        public boolean forwards() {
            return this == FORWARDS || this == BOTH;
        }

        public boolean backwards() {
            return this == BACKWARDS || this == BOTH;
        }
    }

    public static AnimationSpec of(String name, float duration) {
        return new AnimationSpec(name, duration, Easing.EASE, 0F, 1F, Direction.NORMAL, Fill.NONE, false);
    }

    public AnimationSpec easing(Easing easing) {
        return new AnimationSpec(name, duration, easing, delay, iterations, direction, fill, paused);
    }

    public AnimationSpec delay(float delay) {
        return new AnimationSpec(name, duration, easing, delay, iterations, direction, fill, paused);
    }

    public AnimationSpec iterations(float iterations) {
        return new AnimationSpec(name, duration, easing, delay, iterations, direction, fill, paused);
    }

    public AnimationSpec direction(Direction direction) {
        return new AnimationSpec(name, duration, easing, delay, iterations, direction, fill, paused);
    }

    public AnimationSpec fill(Fill fill) {
        return new AnimationSpec(name, duration, easing, delay, iterations, direction, fill, paused);
    }

    static List<AnimationSpec> parseList(List<Token> tokens) {
        if (tokens.size() == 1 && tokens.get(0).isIdent("none")) return List.of();
        List<AnimationSpec> out = new ArrayList<>();
        for (List<Token> part : Values.splitCommas(tokens)) out.add(parse(part));
        return List.copyOf(out);
    }

    private static AnimationSpec parse(List<Token> tokens) {
        String name = null;
        float duration = 0F, delay = 0F, iterations = 1F;
        int times = 0;
        Easing easing = Easing.EASE;
        Direction direction = Direction.NORMAL;
        Fill fill = Fill.NONE;
        boolean paused = false;
        for (Token token : tokens) {
            if (Values.isTime(token)) {
                if (times == 0) duration = Values.seconds(token);
                else if (times == 1) delay = Values.seconds(token);
                else throw new IllegalArgumentException("an animation takes at most two times");
                times++;
            } else if (token.kind() == Token.Kind.NUMBER && token.unit().isEmpty()) {
                if (token.number() < 0F) throw new IllegalArgumentException("an iteration count cannot be negative");
                iterations = token.number();
            } else if (token.isIdent("infinite")) {
                iterations = Float.POSITIVE_INFINITY;
            } else if (Easing.isEasing(token)) {
                easing = Easing.parse(token);
            } else if (keyword(token, Direction.class) != null) {
                direction = keyword(token, Direction.class);
            } else if (keyword(token, Fill.class) != null && !token.isIdent("none")) {
                fill = keyword(token, Fill.class);
            } else if (token.isIdent("paused") || token.isIdent("running")) {
                paused = token.isIdent("paused");
            } else if ((token.kind() == Token.Kind.IDENT || token.kind() == Token.Kind.STRING) && name == null) {
                name = token.text();
            } else {
                throw new IllegalArgumentException("unexpected '" + token + "' in animation");
            }
        }
        if (name == null) throw new IllegalArgumentException("an animation needs a @keyframes name");
        if (duration < 0F) throw new IllegalArgumentException("a duration cannot be negative");
        return new AnimationSpec(name, duration, easing, delay, iterations, direction, fill, paused);
    }

    private static <E extends Enum<E>> E keyword(Token token, Class<E> type) {
        if (token.kind() != Token.Kind.IDENT) return null;
        try {
            return Values.keyword(type, List.of(token));
        } catch (IllegalArgumentException e) {
            return null;
        }
    }
}
