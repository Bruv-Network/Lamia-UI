package dev.lamia.ui.style;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/** Parsers for the value types shared by several properties. */
final class Values {

    private Values() {}

    static Token single(List<Token> tokens) {
        if (tokens.size() != 1) throw new IllegalArgumentException("expected one value, got " + tokens.size());
        return tokens.get(0);
    }

    static Length length(List<Token> tokens) {
        return length(single(tokens));
    }

    static Length length(Token token) {
        if (token.isIdent("auto")) return Length.AUTO;
        if (token.kind() == Token.Kind.NUMBER) {
            if (token.unit().equals("%")) return Length.percent(token.number());
            if (token.unit().isEmpty() || token.unit().equals("px")) return Length.px(token.number());
        }
        throw new IllegalArgumentException("expected a length, got '" + token + "'");
    }

    static float number(List<Token> tokens) {
        Token token = single(tokens);
        if (token.kind() != Token.Kind.NUMBER || !token.unit().isEmpty())
            throw new IllegalArgumentException("expected a plain number, got '" + token + "'");
        return token.number();
    }

    static int color(List<Token> tokens) {
        Token token = single(tokens);
        if (token.kind() == Token.Kind.FUNCTION && token.text().toLowerCase(Locale.ROOT).startsWith("rgb")) {
            List<List<Token>> args = token.args();
            if (args.size() != 3 && args.size() != 4) throw new IllegalArgumentException("rgb(r, g, b[, a])");
            float a = args.size() == 4 ? number(args.get(3)) : 1F;
            return Colors.rgb(number(args.get(0)), number(args.get(1)), number(args.get(2)), a);
        }
        Integer parsed = token.kind() == Token.Kind.HASH || token.kind() == Token.Kind.IDENT ? Colors.parse(token.text()) : null;
        if (parsed == null) throw new IllegalArgumentException("expected a colour, got '" + token + "'");
        return parsed;
    }

    static boolean isTime(Token token) {
        return token.kind() == Token.Kind.NUMBER && (token.unit().equals("s") || token.unit().equals("ms"));
    }

    static float seconds(Token token) {
        if (!isTime(token)) throw new IllegalArgumentException("expected a time in s or ms, got '" + token + "'");
        return token.unit().equals("ms") ? token.number() / 1000F : token.number();
    }

    /** The tokens between top-level commas; an empty part is an error. */
    static List<List<Token>> splitCommas(List<Token> tokens) {
        List<List<Token>> parts = new ArrayList<>();
        List<Token> current = new ArrayList<>();
        for (Token token : tokens) {
            if (token.kind() != Token.Kind.COMMA) {
                current.add(token);
                continue;
            }
            if (current.isEmpty()) throw new IllegalArgumentException("empty entry before ','");
            parts.add(current);
            current = new ArrayList<>();
        }
        if (current.isEmpty()) throw new IllegalArgumentException("empty entry after ','");
        parts.add(current);
        return parts;
    }

    static boolean bool(List<Token> tokens) {
        Token token = single(tokens);
        if (token.isIdent("true")) return true;
        if (token.isIdent("false")) return false;
        throw new IllegalArgumentException("expected true or false");
    }

    static <E extends Enum<E>> E keyword(Class<E> type, List<Token> tokens) {
        Token token = single(tokens);
        if (token.kind() == Token.Kind.IDENT) {
            String name = token.text().toUpperCase(Locale.ROOT).replace('-', '_');
            for (E constant : type.getEnumConstants()) if (constant.name().equals(name)) return constant;
        }
        throw new IllegalArgumentException("expected one of " + keywords(type) + ", got '" + token + "'");
    }

    private static String keywords(Class<? extends Enum<?>> type) {
        StringBuilder out = new StringBuilder();
        for (Enum<?> constant : type.getEnumConstants()) {
            if (out.length() > 0) out.append(", ");
            out.append(constant.name().toLowerCase(Locale.ROOT).replace('_', '-'));
        }
        return out.toString();
    }
}
