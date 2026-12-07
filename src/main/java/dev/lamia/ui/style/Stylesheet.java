package dev.lamia.ui.style;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * A parsed stylesheet. The syntax is CSS's rule form: {@code selector, selector { name: value [!important]; }}
 * with block comments, plus {@code @keyframes name { from {..} 50% {..} to {..} }}. Bad rules and declarations are
 * reported with their line and skipped.
 */
public record Stylesheet(String name, List<Rule> rules, Map<String, Keyframes> keyframes) {

    public Stylesheet(String name, List<Rule> rules) {
        this(name, rules, Map.of());
    }

    public record Rule(Selector selector, List<Declaration> declarations, int line) {}

    public record Problem(String source, int line, String message) {
        @Override
        public String toString() {
            return source + ":" + line + ": " + message;
        }
    }

    public record Parsed(Stylesheet sheet, List<Problem> problems) {}

    public static Parsed parse(String name, String text) {
        List<Rule> rules = new ArrayList<>();
        Map<String, Keyframes> keyframes = new LinkedHashMap<>();
        List<Problem> problems = new ArrayList<>();
        String src = stripComments(text);
        int pos = 0;
        while (true) {
            int open = src.indexOf('{', pos);
            if (open < 0) {
                if (!src.substring(pos).isBlank()) problems.add(new Problem(name, lineAt(src, pos), "text after the last rule"));
                break;
            }
            int close = src.indexOf('}', open);
            int nested = src.indexOf('{', open + 1);
            int selectorLine = lineAt(src, firstNonBlank(src, pos));
            String prelude = src.substring(pos, open).trim();
            if (prelude.startsWith("@")) {
                int end = matchingBrace(src, open);
                if (end < 0) {
                    problems.add(new Problem(name, selectorLine, "'" + prelude + "' is not closed with '}'"));
                    break;
                }
                String[] words = prelude.split("\\s+");
                if (words[0].equalsIgnoreCase("@keyframes") && words.length == 2) {
                    keyframes.put(words[1], Keyframes.parse(words[1], src.substring(open + 1, end), name,
                            lineAt(src, open + 1), problems));
                } else {
                    problems.add(new Problem(name, selectorLine, "unsupported rule '" + prelude + "'"));
                }
                pos = end + 1;
                continue;
            }
            if (close < 0) {
                problems.add(new Problem(name, selectorLine, "rule is not closed with '}'"));
                break;
            }
            if (nested >= 0 && nested < close) {
                problems.add(new Problem(name, lineAt(src, nested), "nested blocks are not supported"));
                int end = matchingBrace(src, open);
                if (end < 0) break;
                pos = end + 1;
                continue;
            }
            List<Selector> selectors;
            try {
                selectors = Selector.parseList(src.substring(pos, open));
            } catch (IllegalArgumentException e) {
                problems.add(new Problem(name, selectorLine, e.getMessage()));
                pos = close + 1;
                continue;
            }
            List<Declaration> declarations = body(name, src, open + 1, close, problems);
            for (Selector selector : selectors) rules.add(new Rule(selector, declarations, selectorLine));
            pos = close + 1;
        }
        return new Parsed(new Stylesheet(name, List.copyOf(rules), Map.copyOf(keyframes)), List.copyOf(problems));
    }

    /** Parses an inline declaration list such as {@code "width: 40; color: #fff"}. */
    public static List<Declaration> parseInline(String text) {
        List<Problem> problems = new ArrayList<>();
        List<Declaration> out = body("inline", text, 0, text.length(), problems);
        if (!problems.isEmpty()) throw new IllegalArgumentException(problems.get(0).message());
        return out;
    }

    private static List<Declaration> body(String name, String src, int from, int to, List<Problem> problems) {
        List<Declaration> out = new ArrayList<>();
        int start = from;
        int depth = 0;
        for (int i = from; i <= to; i++) {
            char c = i < to ? src.charAt(i) : ';';
            if (c == '(') depth++;
            else if (c == ')') depth--;
            else if (c == ';' && depth <= 0) {
                declaration(name, src, start, i, out, problems);
                start = i + 1;
                depth = 0;
            }
        }
        return List.copyOf(out);
    }

    private static void declaration(String name, String src, int from, int to, List<Declaration> out, List<Problem> problems) {
        String text = src.substring(from, to).trim();
        if (text.isEmpty()) return;
        int line = lineAt(src, firstNonBlank(src, from));
        int colon = text.indexOf(':');
        if (colon <= 0) {
            problems.add(new Problem(name, line, "expected 'name: value' but found '" + text + "'"));
            return;
        }
        String value = text.substring(colon + 1).trim();
        boolean important = value.endsWith("!important");
        if (important) value = value.substring(0, value.length() - "!important".length()).trim();
        try {
            out.addAll(Properties.declarations(text.substring(0, colon), value, important));
        } catch (IllegalArgumentException e) {
            problems.add(new Problem(name, line, text.substring(0, colon).trim() + ": " + e.getMessage()));
        }
    }

    /** Blanks comments but keeps their newlines, so line numbers stay right. */
    private static String stripComments(String text) {
        StringBuilder out = new StringBuilder(text.length());
        int i = 0;
        while (i < text.length()) {
            if (text.startsWith("/*", i)) {
                int end = text.indexOf("*/", i + 2);
                int stop = end < 0 ? text.length() : end + 2;
                for (int j = i; j < stop; j++) out.append(text.charAt(j) == '\n' ? '\n' : ' ');
                i = stop;
            } else {
                out.append(text.charAt(i++));
            }
        }
        return out.toString();
    }

    /** The '}' closing the '{' at {@code open}, counting nested braces; -1 if it is never closed. */
    private static int matchingBrace(String src, int open) {
        int depth = 0;
        for (int i = open; i < src.length(); i++) {
            char c = src.charAt(i);
            if (c == '{') depth++;
            else if (c == '}' && --depth == 0) return i;
        }
        return -1;
    }

    private static int firstNonBlank(String src, int from) {
        int pos = from;
        while (pos < src.length() && Character.isWhitespace(src.charAt(pos))) pos++;
        return Math.min(pos, Math.max(0, src.length() - 1));
    }

    private static int lineAt(String src, int pos) {
        int line = 1;
        for (int i = 0; i < pos && i < src.length(); i++) if (src.charAt(i) == '\n') line++;
        return line;
    }
}
