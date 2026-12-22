package dev.lamia.ui.style;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collection;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Computes an element's style from an ordered list of stylesheets plus its inline declarations. A declaration
 * outranks another by importance, then origin, then selector specificity, then source order.
 */
public final class Cascade {

    public record Sheet(Stylesheet sheet, Origin origin) {}

    /** A rule that matched an element, kept for the inspector. */
    public record Match(Stylesheet sheet, Stylesheet.Rule rule, Origin origin) {}

    private static final long IMPORTANT = 1L << 62;
    private static final ThreadLocal<long[]> SCRATCH_RANKS = ThreadLocal.withInitial(() -> new long[Properties.ARRAY.length]);

    private record IndexedRule(Sheet sheet, Stylesheet.Rule rule, Selector selector, Declaration[] declarations,
                               long baseRank) {}

    private final List<Sheet> sheets;
    private final IndexedRule[] allRules;
    private final Map<String, IndexedRule[]> byId;
    private final Map<String, IndexedRule[]> byClass;
    private final Map<String, IndexedRule[]> byType;
    private final IndexedRule[] universal;
    private final Selector.Compound[][] ancestorByState;
    private final long ruleCount;

    public Cascade(List<Sheet> sheets) {
        this.sheets = List.copyOf(sheets);
        List<IndexedRule> all = new ArrayList<>();
        Map<String, List<IndexedRule>> ids = new HashMap<>();
        Map<String, List<IndexedRule>> classes = new HashMap<>();
        Map<String, List<IndexedRule>> types = new HashMap<>();
        List<IndexedRule> any = new ArrayList<>();
        int stateCount = PseudoState.values().length;
        @SuppressWarnings("unchecked")
        List<Selector.Compound>[] byState = new List[stateCount];
        long order = 0;
        for (Sheet sheet : this.sheets) {
            long originBits = (long) (sheet.origin().ordinal() + 1) << 58;
            for (Stylesheet.Rule rule : sheet.sheet().rules()) {
                order++;
                Selector selector = rule.selector();
                long baseRank = originBits | ((long) selector.specificity() << 38) | order;
                IndexedRule indexed = new IndexedRule(sheet, rule, selector,
                        rule.declarations().toArray(Declaration[]::new), baseRank);
                all.add(indexed);
                Selector.Compound[] compounds = selector.allCompounds();
                for (int i = 0; i < compounds.length - 1; i++) {
                    Selector.Compound ancestor = compounds[i];
                    int mask = ancestor.stateMask();
                    if (mask == 0) continue;
                    for (int s = 0; s < stateCount; s++) {
                        if ((mask & (1 << s)) == 0) continue;
                        if (byState[s] == null) byState[s] = new ArrayList<>();
                        byState[s].add(ancestor);
                    }
                }
                Selector.Compound subject = selector.subject();
                String id = subject.firstId();
                String cls = subject.firstClass();
                if (id != null) ids.computeIfAbsent(id, k -> new ArrayList<>()).add(indexed);
                else if (cls != null) classes.computeIfAbsent(cls, k -> new ArrayList<>()).add(indexed);
                else if (subject.type() != null) types.computeIfAbsent(subject.type(), k -> new ArrayList<>()).add(indexed);
                else any.add(indexed);
            }
        }
        this.allRules = all.toArray(IndexedRule[]::new);
        this.byId = freeze(ids);
        this.byClass = freeze(classes);
        this.byType = freeze(types);
        this.universal = any.toArray(IndexedRule[]::new);
        this.ancestorByState = new Selector.Compound[stateCount][];
        for (int s = 0; s < stateCount; s++) {
            this.ancestorByState[s] = byState[s] == null ? null : byState[s].toArray(Selector.Compound[]::new);
        }
        this.ruleCount = order;
    }

    /** Whether toggling {@code state} on {@code ancestor} can change which selectors match its descendants. */
    public boolean affectsDescendants(Styleable ancestor, PseudoState state) {
        Selector.Compound[] compounds = ancestorByState[state.ordinal()];
        if (compounds == null) return false;
        int bit = 1 << state.ordinal();
        for (Selector.Compound compound : compounds) {
            if (compound.matchesIgnoringState(ancestor, bit)) return true;
        }
        return false;
    }

    private static Map<String, IndexedRule[]> freeze(Map<String, List<IndexedRule>> source) {
        Map<String, IndexedRule[]> out = new HashMap<>(source.size() * 2);
        for (Map.Entry<String, List<IndexedRule>> entry : source.entrySet()) {
            out.put(entry.getKey(), entry.getValue().toArray(IndexedRule[]::new));
        }
        return out;
    }

    public List<Sheet> sheets() {
        return sheets;
    }

    public ComputedStyle compute(Styleable element, List<Declaration> inline, List<Declaration> animated,
                                 ComputedStyle parent, List<Match> matches) {
        return compute(element, (Collection<Declaration>) inline, animated, parent, matches);
    }

    public ComputedStyle compute(Styleable element, Collection<Declaration> inline, Collection<Declaration> animated,
                                 ComputedStyle parent, List<Match> matches) {
        Property<?>[] all = Properties.ARRAY;
        Object[] values = new Object[all.length];
        long[] ranks = SCRATCH_RANKS.get();
        Arrays.fill(ranks, 0L);

        Iterable<String> styleClasses = matches == null ? element.styleClasses() : null;
        if (styleClasses != null) {
            applyBucket(universal, element, values, ranks);
            String type = element.styleType();
            if (type != null) applyBucket(byType.get(type), element, values, ranks);
            for (String name : styleClasses) applyBucket(byClass.get(name), element, values, ranks);
            String id = element.styleId();
            if (id != null) applyBucket(byId.get(id), element, values, ranks);
        } else {
            for (IndexedRule indexed : allRules) {
                if (!indexed.selector.matches(element)) continue;
                if (matches != null) matches.add(new Match(indexed.sheet.sheet(), indexed.rule, indexed.sheet.origin()));
                for (Declaration declaration : indexed.declarations) offer(values, ranks, declaration, indexed.baseRank);
            }
        }

        long order = ruleCount;
        if (!inline.isEmpty()) {
            long originBits = (long) (Origin.INLINE.ordinal() + 1) << 58;
            for (Declaration declaration : inline) offer(values, ranks, declaration, originBits | ++order);
        }
        if (!animated.isEmpty()) {
            long originBits = (long) (Origin.ANIMATION.ordinal() + 1) << 58;
            for (Declaration declaration : animated) offer(values, ranks, declaration, originBits | ++order);
        }

        ComputedStyle inherited = parent == null ? ComputedStyle.INITIAL : parent;
        long importantBits = 0L;
        long declaredBits = 0L;
        for (int i = 0; i < all.length; i++) {
            long rank = ranks[i];
            if (rank != 0L) {
                long bit = 1L << i;
                declaredBits |= bit;
                if ((rank & IMPORTANT) != 0L) importantBits |= bit;
                continue;
            }
            Property<?> property = all[i];
            values[i] = property.inherited() ? inherited.get(property) : property.initial();
        }
        return new ComputedStyle(values, importantBits, declaredBits);
    }

    private static void applyBucket(IndexedRule[] bucket, Styleable element, Object[] values, long[] ranks) {
        if (bucket == null) return;
        for (IndexedRule indexed : bucket) {
            if (!indexed.selector.matches(element)) continue;
            for (Declaration declaration : indexed.declarations) offer(values, ranks, declaration, indexed.baseRank);
        }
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
    private static void offer(Object[] values, long[] ranks, Declaration declaration, long baseRank) {
        long rank = declaration.important() ? (IMPORTANT | baseRank) : baseRank;
        int i = declaration.property().index();
        if (rank >= ranks[i]) {
            ranks[i] = rank;
            values[i] = declaration.value();
        }
    }
}
