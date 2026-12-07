package dev.lamia.ui.style;

import java.util.List;

/**
 * Computes an element's style from an ordered list of stylesheets plus its inline declarations. A declaration
 * outranks another by importance, then origin, then selector specificity, then source order.
 */
public final class Cascade {

    public record Sheet(Stylesheet sheet, Origin origin) {}

    /** A rule that matched an element, kept for the inspector. */
    public record Match(Stylesheet sheet, Stylesheet.Rule rule, Origin origin) {}

    private static final long IMPORTANT = 1L << 62;

    private final List<Sheet> sheets;

    public Cascade(List<Sheet> sheets) {
        this.sheets = List.copyOf(sheets);
    }

    public List<Sheet> sheets() {
        return sheets;
    }

    public ComputedStyle compute(Styleable element, List<Declaration> inline, List<Declaration> animated,
                                 ComputedStyle parent, List<Match> matches) {
        List<Property<?>> all = Properties.all();
        Object[] values = new Object[all.size()];
        long[] ranks = new long[all.size()];
        long order = 0;
        for (Sheet sheet : sheets) {
            for (Stylesheet.Rule rule : sheet.sheet().rules()) {
                order++;
                if (!rule.selector().matches(element)) continue;
                if (matches != null) matches.add(new Match(sheet.sheet(), rule, sheet.origin()));
                for (Declaration declaration : rule.declarations()) {
                    offer(values, ranks, declaration, sheet.origin(), rule.selector().specificity(), order);
                }
            }
        }
        for (Declaration declaration : inline) offer(values, ranks, declaration, Origin.INLINE, 0, ++order);
        for (Declaration declaration : animated) offer(values, ranks, declaration, Origin.ANIMATION, 0, ++order);
        ComputedStyle inherited = parent == null ? ComputedStyle.INITIAL : parent;
        boolean[] important = new boolean[all.size()];
        boolean[] declared = new boolean[all.size()];
        for (Property<?> property : all) {
            int i = property.index();
            important[i] = (ranks[i] & IMPORTANT) != 0;
            declared[i] = ranks[i] != 0;
            if (ranks[i] != 0) continue;
            values[i] = property.inherited() ? inherited.get(property) : property.initial();
        }
        return new ComputedStyle(values, important, declared);
    }

    /** The {@code @keyframes} block of that name; a later sheet's wins, as a later rule does. */
    public Keyframes keyframes(String name) {
        for (int i = sheets.size() - 1; i >= 0; i--) {
            Keyframes found = sheets.get(i).sheet().keyframes().get(name);
            if (found != null) return found;
        }
        return null;
    }

    /** Rank layout: bit 62 important, bits 58-61 origin, bits 38-57 specificity, low 38 bits source order. */
    private static void offer(Object[] values, long[] ranks, Declaration declaration, Origin origin, int specificity, long order) {
        long rank = (declaration.important() ? IMPORTANT : 0L)
                | ((long) (origin.ordinal() + 1) << 58)
                | ((long) specificity << 38)
                | order;
        int i = declaration.property().index();
        if (rank >= ranks[i]) {
            ranks[i] = rank;
            values[i] = declaration.value();
        }
    }
}
