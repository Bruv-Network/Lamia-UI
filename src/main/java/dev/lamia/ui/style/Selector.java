package dev.lamia.ui.style;

import java.util.ArrayList;
import java.util.EnumSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Objects;
import java.util.Set;

/**
 * A complex selector: compounds joined by descendant (space) or child ({@code >}) combinators. Specificity is
 * CSS's (ids, classes and pseudo-classes, types) packed into one int for comparison.
 */
public final class Selector {

    private final List<Compound> compounds;
    private final List<Boolean> childCombinators;
    private final Compound[] compoundArray;
    private final boolean[] childArray;
    private final int specificity;
    private final String text;

    public Selector(List<Compound> compounds, List<Boolean> childCombinators, int specificity, String text) {
        this.compounds = List.copyOf(compounds);
        this.childCombinators = List.copyOf(childCombinators);
        this.compoundArray = this.compounds.toArray(Compound[]::new);
        this.childArray = new boolean[this.childCombinators.size()];
        for (int i = 0; i < childArray.length; i++) childArray[i] = this.childCombinators.get(i);
        this.specificity = specificity;
        this.text = text;
    }

    public List<Compound> compounds() {
        return compounds;
    }

    public List<Boolean> childCombinators() {
        return childCombinators;
    }

    public int specificity() {
        return specificity;
    }

    public String text() {
        return text;
    }

    Compound subject() {
        return compoundArray[compoundArray.length - 1];
    }

    Compound[] allCompounds() {
        return compoundArray;
    }

    /**
     * {@code type#id.class:state}; null or empty parts are unconstrained. Two different ids match nothing. The counts
     * include repeats ({@code .a.a} is two classes), as CSS specificity does.
     */
    public static final class Compound {

        private final String type;
        private final Set<String> ids;
        private final Set<String> classes;
        private final Set<PseudoState> states;
        private final int idCount;
        private final int classCount;
        private final String[] idArray;
        private final String[] classArray;
        private final PseudoState[] stateArray;
        private final int stateMask;

        public Compound(String type, Set<String> ids, Set<String> classes, Set<PseudoState> states,
                        int idCount, int classCount) {
            this.type = type;
            this.ids = Set.copyOf(ids);
            this.classes = Set.copyOf(classes);
            this.states = states.isEmpty() ? Set.of() : EnumSet.copyOf(states);
            this.idCount = idCount;
            this.classCount = classCount;
            this.idArray = this.ids.toArray(String[]::new);
            this.classArray = this.classes.toArray(String[]::new);
            this.stateArray = this.states.toArray(PseudoState[]::new);
            int mask = 0;
            for (PseudoState state : stateArray) mask |= 1 << state.ordinal();
            this.stateMask = mask;
        }

        public String type() {
            return type;
        }

        public Set<String> ids() {
            return ids;
        }

        public Set<String> classes() {
            return classes;
        }

        public Set<PseudoState> states() {
            return states;
        }

        public int idCount() {
            return idCount;
        }

        public int classCount() {
            return classCount;
        }

        String firstId() {
            return idArray.length == 0 ? null : idArray[0];
        }

        String firstClass() {
            return classArray.length == 0 ? null : classArray[0];
        }

        int stateMask() {
            return stateMask;
        }

        boolean matchesIgnoringState(Styleable element, int ignoredBit) {
            int required = stateMask & ~ignoredBit;
            if (required != 0) {
                int mask = element.stateMask();
                if (mask >= 0) {
                    if ((mask & required) != required) return false;
                } else {
                    for (PseudoState state : stateArray) {
                        if ((1 << state.ordinal()) == ignoredBit) continue;
                        if (!element.hasState(state)) return false;
                    }
                }
            }
            if (type != null && !type.equals(element.styleType())) return false;
            if (idArray.length != 0) {
                String id = element.styleId();
                for (String req : idArray) if (!req.equals(id)) return false;
            }
            for (String name : classArray) if (!element.hasStyleClass(name)) return false;
            return true;
        }

        boolean matches(Styleable element) {
            if (stateMask != 0) {
                int mask = element.stateMask();
                if (mask >= 0) {
                    if ((mask & stateMask) != stateMask) return false;
                } else {
                    for (PseudoState state : stateArray) if (!element.hasState(state)) return false;
                }
            }
            if (type != null && !type.equals(element.styleType())) return false;
            if (idArray.length != 0) {
                String id = element.styleId();
                for (String required : idArray) if (!required.equals(id)) return false;
            }
            for (String name : classArray) if (!element.hasStyleClass(name)) return false;
            return true;
        }

        @Override
        public boolean equals(Object other) {
            return other instanceof Compound c && idCount == c.idCount && classCount == c.classCount
                    && Objects.equals(type, c.type) && ids.equals(c.ids) && classes.equals(c.classes)
                    && states.equals(c.states);
        }

        @Override
        public int hashCode() {
            return Objects.hash(type, ids, classes, states, idCount, classCount);
        }

        @Override
        public String toString() {
            return "Compound[type=" + type + ", ids=" + ids + ", classes=" + classes + ", states=" + states + "]";
        }
    }

    public boolean matches(Styleable element) {
        return matchFrom(compoundArray.length - 1, element);
    }

    private boolean matchFrom(int index, Styleable element) {
        if (!compoundArray[index].matches(element)) return false;
        if (index == 0) return true;
        boolean child = childArray[index - 1];
        Styleable ancestor = element.styleParent();
        if (child) return ancestor != null && matchFrom(index - 1, ancestor);
        for (; ancestor != null; ancestor = ancestor.styleParent()) {
            if (matchFrom(index - 1, ancestor)) return true;
        }
        return false;
    }

    @Override
    public boolean equals(Object other) {
        return other instanceof Selector s && specificity == s.specificity && compounds.equals(s.compounds)
                && childCombinators.equals(s.childCombinators) && Objects.equals(text, s.text);
    }

    @Override
    public int hashCode() {
        return Objects.hash(compounds, childCombinators, specificity, text);
    }

    @Override
    public String toString() {
        return text;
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
