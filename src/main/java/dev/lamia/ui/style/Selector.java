package dev.lamia.ui.style;

import java.util.ArrayList;
import java.util.EnumSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

/**
 * A complex selector: compounds joined by descendant (space) or child ({@code >}) combinators. Specificity is
 * CSS's (ids, classes and pseudo-classes, types) packed into one int for comparison.
 */
public record Selector(List<Compound> compounds, List<Boolean> childCombinators, int specificity, String text) {

    /**
     * {@code type#id.class:state}; null or empty parts are unconstrained. Two different ids match nothing. The counts
     * include repeats ({@code .a.a} is two classes), as CSS specificity does.
     */
    public record Compound(String type, Set<String> ids, Set<String> classes, Set<PseudoState> states,
                           int idCount, int classCount) {

        boolean matches(Styleable element) {
            if (type != null && !type.equals(element.styleType())) return false;
            for (String id : ids) if (!id.equals(element.styleId())) return false;
            for (String name : classes) if (!element.hasStyleClass(name)) return false;
            for (PseudoState state : states) if (!element.hasState(state)) return false;
            return true;
        }
    }

    public boolean matches(Styleable element) {
        return matchFrom(compounds.size() - 1, element);
    }

    private boolean matchFrom(int index, Styleable element) {
        if (!compounds.get(index).matches(element)) return false;
        if (index == 0) return true;
        boolean child = childCombinators.get(index - 1);
        Styleable ancestor = element.styleParent();
        if (child) return ancestor != null && matchFrom(index - 1, ancestor);
        for (; ancestor != null; ancestor = ancestor.styleParent()) {
            if (matchFrom(index - 1, ancestor)) return true;
        }
        return false;
    }

    /** Parses a comma-separated selector list; throws {@link IllegalArgumentException} on bad syntax. */
    public static List<Selector> parseList(String text) {
        List<Selector> out = new ArrayList<>();
        for (String part : text.split(",", -1)) {
            String trimmed = part.trim();
            if (trimmed.isEmpty()) throw new IllegalArgumentException("empty selector in '" + text.trim() + "'");
            out.add(parse(trimmed));
        }
        return out;
    }

    public static Selector parse(String text) {
        List<Compound> compounds = new ArrayList<>();
        List<Boolean> combinators = new ArrayList<>();
        int ids = 0, classes = 0, types = 0;
        boolean pendingChild = false;
        int pos = 0;
        while (pos < text.length()) {
            char c = text.charAt(pos);
            if (Character.isWhitespace(c)) {
                pos++;
                continue;
            }
            if (c == '>') {
                if (compounds.isEmpty() || pendingChild) throw new IllegalArgumentException("misplaced '>' in '" + text + "'");
                pendingChild = true;
                pos++;
                continue;
            }
            if (!compounds.isEmpty()) combinators.add(pendingChild);
            pendingChild = false;
            int end = pos;
            while (end < text.length() && !Character.isWhitespace(text.charAt(end)) && text.charAt(end) != '>') end++;
            Compound compound = compound(text.substring(pos, end));
            compounds.add(compound);
            ids += compound.idCount;
            classes += compound.classCount;
            if (compound.type != null) types++;
            pos = end;
        }
        if (compounds.isEmpty() || pendingChild) throw new IllegalArgumentException("incomplete selector '" + text + "'");
        int specificity = Math.min(ids, 99) * 10000 + Math.min(classes, 99) * 100 + Math.min(types, 99);
        return new Selector(List.copyOf(compounds), List.copyOf(combinators), specificity, text);
    }

    private static Compound compound(String text) {
        String type = null;
        Set<String> ids = new LinkedHashSet<>();
        Set<String> classes = new LinkedHashSet<>();
        Set<PseudoState> states = EnumSet.noneOf(PseudoState.class);
        int idCount = 0, classCount = 0;
        int pos = 0;
        if (pos < text.length() && text.charAt(pos) == '*') {
            pos++;
        } else {
            int end = nameEnd(text, pos);
            if (end > pos) type = text.substring(pos, end);
            pos = end;
        }
        while (pos < text.length()) {
            char marker = text.charAt(pos++);
            int end = nameEnd(text, pos);
            if (end == pos) throw new IllegalArgumentException("expected a name after '" + marker + "' in '" + text + "'");
            String name = text.substring(pos, end);
            pos = end;
            switch (marker) {
                case '#' -> {
                    ids.add(name);
                    idCount++;
                }
                case '.' -> {
                    classes.add(name);
                    classCount++;
                }
                case ':' -> {
                    PseudoState state = PseudoState.byName(name);
                    if (state == null) throw new IllegalArgumentException("unknown pseudo-class ':" + name + "'");
                    states.add(state);
                    classCount++;
                }
                default -> throw new IllegalArgumentException("unexpected '" + marker + "' in '" + text + "'");
            }
        }
        return new Compound(type, Set.copyOf(ids), Set.copyOf(classes),
                states.isEmpty() ? Set.of() : EnumSet.copyOf(states), idCount, classCount);
    }

    private static int nameEnd(String text, int from) {
        int pos = from;
        while (pos < text.length()) {
            char c = text.charAt(pos);
            if (!(Character.isLetterOrDigit(c) || c == '-' || c == '_')) break;
            pos++;
        }
        return pos;
    }
}
