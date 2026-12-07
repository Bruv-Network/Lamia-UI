package dev.lamia.ui.style;

import java.util.ArrayList;
import java.util.List;

/**
 * One token of a declaration value. A function keeps its arguments split at top-level commas, so
 * {@code sprite(a, 16, 16)} is one token with three argument lists.
 */
public record Token(Kind kind, String text, float number, String unit, List<List<Token>> args) {

    public enum Kind { IDENT, NUMBER, HASH, STRING, FUNCTION, COMMA, SLASH }

    public static List<Token> tokenize(String value) {
        return new Reader(value).readUntil((char) 0);
    }

    public boolean isIdent(String name) {
        return kind == Kind.IDENT && text.equalsIgnoreCase(name);
    }

    @Override
    public String toString() {
        return switch (kind) {
            case NUMBER -> text + unit;
            case FUNCTION -> text + args;
            default -> text;
        };
    }

    private static final class Reader {
        private final String src;
        private int pos;

        Reader(String src) {
            this.src = src;
        }

        List<Token> readUntil(char close) {
            List<Token> out = new ArrayList<>();
            while (pos < src.length()) {
                char c = src.charAt(pos);
                if (c == close) return out;
                if (Character.isWhitespace(c)) {
                    pos++;
                } else if (c == ',') {
                    pos++;
                    out.add(new Token(Kind.COMMA, ",", 0F, "", List.of()));
                } else if (c == '/') {
                    pos++;
                    out.add(new Token(Kind.SLASH, "/", 0F, "", List.of()));
                } else if (c == '"' || c == '\'') {
                    out.add(string(c));
                } else if (c == '#') {
                    int start = pos++;
                    while (pos < src.length() && Character.isLetterOrDigit(src.charAt(pos))) pos++;
                    out.add(new Token(Kind.HASH, src.substring(start, pos), 0F, "", List.of()));
                } else if (Character.isDigit(c) || ((c == '-' || c == '+' || c == '.') && startsNumber())) {
                    out.add(number());
                } else {
                    out.add(word());
                }
            }
            if (close != 0) throw new IllegalArgumentException("missing ')'");
            return out;
        }

        private boolean startsNumber() {
            int next = pos + 1;
            if (next >= src.length()) return false;
            char n = src.charAt(next);
            return Character.isDigit(n) || (n == '.' && next + 1 < src.length() && Character.isDigit(src.charAt(next + 1)));
        }

        private Token string(char quote) {
            int start = ++pos;
            while (pos < src.length() && src.charAt(pos) != quote) pos++;
            if (pos >= src.length()) throw new IllegalArgumentException("unterminated string");
            String text = src.substring(start, pos++);
            return new Token(Kind.STRING, text, 0F, "", List.of());
        }

        private Token number() {
            int start = pos++;
            while (pos < src.length() && (Character.isDigit(src.charAt(pos)) || src.charAt(pos) == '.')) pos++;
            String digits = src.substring(start, pos);
            int unitStart = pos;
            while (pos < src.length() && (Character.isLetter(src.charAt(pos)) || src.charAt(pos) == '%')) pos++;
            if (pos < src.length() && ",)/".indexOf(src.charAt(pos)) < 0 && !Character.isWhitespace(src.charAt(pos)))
                throw new IllegalArgumentException("'" + src.substring(start, pos + 1) + "' needs a space after the number");
            float value;
            try {
                value = Float.parseFloat(digits);
            } catch (NumberFormatException e) {
                throw new IllegalArgumentException("bad number '" + digits + "'");
            }
            return new Token(Kind.NUMBER, digits, value, src.substring(unitStart, pos), List.of());
        }

        private Token word() {
            int start = pos;
            while (pos < src.length()) {
                char c = src.charAt(pos);
                if (Character.isWhitespace(c) || c == ',' || c == '(' || c == ')' || c == '"' || c == '\'') break;
                pos++;
            }
            if (pos == start) throw new IllegalArgumentException("unexpected '" + src.charAt(pos) + "'");
            String name = src.substring(start, pos);
            if (pos < src.length() && src.charAt(pos) == '(') {
                pos++;
                List<Token> inner = readUntil(')');
                pos++;
                return new Token(Kind.FUNCTION, name, 0F, "", splitArgs(inner));
            }
            return new Token(Kind.IDENT, name, 0F, "", List.of());
        }

        private static List<List<Token>> splitArgs(List<Token> inner) {
            List<List<Token>> args = new ArrayList<>();
            List<Token> current = new ArrayList<>();
            for (Token token : inner) {
                if (token.kind == Kind.COMMA) {
                    args.add(current);
                    current = new ArrayList<>();
                } else {
                    current.add(token);
                }
            }
            if (!current.isEmpty() || !args.isEmpty()) args.add(current);
            return args;
        }
    }
}
