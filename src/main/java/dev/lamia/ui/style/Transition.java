package dev.lamia.ui.style;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/**
 * One entry of the {@code transition} property: which property (null for {@code all}), its duration and delay in
 * seconds and its easing. The syntax is CSS's: {@code transition: opacity 0.2s ease-out, background 150ms}.
 */
public record Transition(Property<?> property, float duration, Easing easing, float delay) {

    public boolean covers(Property<?> other) {
        return property == null || property == other;
    }

    static List<Transition> parseList(List<Token> tokens) {
        if (tokens.size() == 1 && tokens.get(0).isIdent("none")) return List.of();
        List<Transition> out = new ArrayList<>();
        for (List<Token> part : Values.splitCommas(tokens)) out.addAll(parse(part));
        return List.copyOf(out);
    }

    /** A shorthand name such as {@code padding} expands to one entry per longhand. */
    private static List<Transition> parse(List<Token> tokens) {
        List<Property<?>> properties = null;
        Easing easing = Easing.EASE;
        float duration = 0F, delay = 0F;
        int times = 0;
        for (Token token : tokens) {
            if (Values.isTime(token)) {
                if (times == 0) duration = Values.seconds(token);
                else if (times == 1) delay = Values.seconds(token);
                else throw new IllegalArgumentException("a transition takes at most two times");
                times++;
            } else if (Easing.isEasing(token)) {
                easing = Easing.parse(token);
            } else if (token.kind() == Token.Kind.IDENT && properties == null) {
                properties = token.isIdent("all") ? Collections.singletonList(null) : Properties.expand(token.text());
            } else {
                throw new IllegalArgumentException("unexpected '" + token + "' in transition");
            }
        }
        if (duration < 0F) throw new IllegalArgumentException("a duration cannot be negative");
        if (properties == null) properties = Collections.singletonList(null);
        List<Transition> out = new ArrayList<>();
        for (Property<?> property : properties) out.add(new Transition(property, duration, easing, delay));
        return out;
    }
}
