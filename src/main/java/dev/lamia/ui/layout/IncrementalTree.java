package dev.lamia.ui.layout;

import dev.vfyjxf.taffy.geometry.FloatSize;
import dev.vfyjxf.taffy.geometry.TaffySize;
import dev.vfyjxf.taffy.style.AvailableSpace;
import dev.vfyjxf.taffy.tree.Layout;
import dev.vfyjxf.taffy.tree.LayoutComputer;
import dev.vfyjxf.taffy.tree.LayoutInput;
import dev.vfyjxf.taffy.tree.LayoutOutput;
import dev.vfyjxf.taffy.tree.NodeId;
import dev.vfyjxf.taffy.tree.RunMode;
import dev.vfyjxf.taffy.tree.TaffyTree;
import dev.vfyjxf.taffy.util.MeasureFunc;
import dev.vfyjxf.taffy.util.RoundLayout;
import java.util.ArrayDeque;
import java.util.Arrays;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.PriorityQueue;
import java.util.Set;

/**
 * Taffy's tree, laid out incrementally. A node whose content changed is asked again what its cache answered, and only
 * if an answer differs is its parent asked, so a label in a fixed-width card lays out the card, not the page. Taffy
 * kept one size per kind of query, which a container asking at several widths a pass evicted every time.
 */
final class IncrementalTree extends TaffyTree {

    /** Taffy's kinds of size query: which dimensions are known, and which available spaces are min-content. */
    private static final int SLOTS = 9;
    /** Sizes kept per kind: a card in the stress grid is asked five to eight of one kind each pass. */
    private static final int DEPTH = 8;

    private final Map<NodeId, Cache> caches = new HashMap<>();
    private final Set<NodeId> changed = new HashSet<>();
    /** Nodes given a different unrounded layout since the last rounding. */
    private final Set<NodeId> moved = new HashSet<>();
    /** The inputs of the {@code computeChildLayout} calls under way, innermost first: a store is for the first. */
    private final ArrayDeque<LayoutInput> inputs = new ArrayDeque<>();

    void markContentChanged(NodeId node) {
        changed.add(node);
    }

    @Override
    public void computeLayoutWithMeasure(NodeId root, TaffySize<AvailableSpace> available, MeasureFunc measure) {
        Computer computer = new Computer(measure);
        settle(computer);
        computer.computeLayout(root, available);
        if (roundingEnabled()) round();
        moved.clear();
    }

    /** Rounds each changed subtree as taffy rounds all: pixels depend only on a node's and its ancestors' layouts. */
    @SuppressWarnings("deprecation")
    private void round() {
        if (moved.isEmpty()) return;
        for (NodeId node : moved) {
            if (!containsNode(node)) continue;
            float x = 0F, y = 0F;
            boolean covered = false;
            for (NodeId at = getParent(node); at != null && !covered; at = getParent(at)) {
                covered = moved.contains(at);
                Layout layout = getUnroundedLayout(at);
                x += layout.location().x;
                y += layout.location().y;
            }
            if (!covered) RoundLayout.roundLayout(this, node, x, y);
        }
    }

    /** New children are rounded under their new parent whether or not their own layout changed. */
    @Override
    public void setChildren(NodeId parent, NodeId... children) {
        super.setChildren(parent, children);
        for (NodeId child : children) moved.add(child);
    }

    @Override
    public void setUnroundedLayout(NodeId node, Layout layout) {
        if (!layout.equals(getUnroundedLayout(node))) moved.add(node);
        super.setUnroundedLayout(node, layout);
    }

    /** Settles changed nodes deepest first, so a parent is judged after every changed child below it. */
    private void settle(Computer computer) {
        if (changed.isEmpty()) return;
        if (changed.size() == 1) {
            NodeId node = changed.iterator().next();
            changed.clear();
            if (!containsNode(node)) return;
            for (NodeId at = node; at != null; at = getParent(at)) {
                if (settles(at, computer)) break;
            }
            return;
        }
        PriorityQueue<Settling> queue = new PriorityQueue<>(changed.size(), Comparator.comparingInt(Settling::depth).reversed());
        for (NodeId node : changed) {
            if (containsNode(node)) queue.add(new Settling(node, depth(node)));
        }
        changed.clear();
        Set<NodeId> done = new HashSet<>();
        while (!queue.isEmpty()) {
            Settling next = queue.poll();
            if (!done.add(next.node()) || settles(next.node(), computer)) continue;
            NodeId parent = getParent(next.node());
            if (parent != null) queue.add(new Settling(parent, next.depth() - 1));
        }
    }

    private record Settling(NodeId node, int depth) {}

    private int depth(NodeId node) {
        int depth = 0;
        for (NodeId at = getParent(node); at != null; at = getParent(at)) depth++;
        return depth;
    }

    /**
     * Asks the node again what its cache answered, its final layout last so its children end where that puts them.
     * False when an answer differs; true otherwise, including when the node cannot tell and dirties its ancestors.
     */
    private boolean settles(NodeId node, Computer computer) {
        Cache old = caches.remove(node);
        if (old == null) return true;
        if (old.lossy) {
            NodeId parent = getParent(node);
            if (parent != null) markDirty(parent);
            return true;
        }
        for (int i = 0; i < old.sizeCount; i++) {
            Entry entry = old.sizes[i];
            FloatSize size = computer.computeChildLayout(node, entry.input()).size();
            if (Float.compare(size.width, entry.width()) != 0 || Float.compare(size.height, entry.height()) != 0) {
                return false;
            }
        }
        return old.layoutQuery == null || old.layout.equals(computer.computeChildLayout(node, old.layoutQuery.input()));
    }

    @Override
    public LayoutOutput getCacheEntry(NodeId node, FloatSize known, TaffySize<AvailableSpace> available, RunMode mode) {
        Cache cache = caches.get(node);
        return cache == null ? null : cache.get(known, available, mode);
    }

    @Override
    public void storeCacheEntry(NodeId node, FloatSize known, TaffySize<AvailableSpace> available, RunMode mode,
                                LayoutOutput output) {
        caches.computeIfAbsent(node, n -> new Cache()).store(known, available, mode, output, inputs.peek());
    }

    @Override
    public void clearCache(NodeId node) {
        caches.remove(node);
    }

    /** Clears the node and its ancestors up to one already clear, which, as in taffy, means the rest are too. */
    @Override
    public void markDirty(NodeId node) {
        for (NodeId at = node; at != null && caches.remove(at) != null; at = getParent(at)) {}
    }

    @Override
    public boolean isDirty(NodeId node) {
        return !caches.containsKey(node);
    }

    @Override
    public void remove(NodeId node) {
        super.remove(node);
        caches.remove(node);
        changed.remove(node);
        moved.remove(node);
    }

    @Override
    public void clear() {
        super.clear();
        caches.clear();
        changed.clear();
        moved.clear();
    }

    private final class Computer extends LayoutComputer {

        Computer(MeasureFunc measure) {
            super(IncrementalTree.this, measure);
        }

        @Override
        public LayoutOutput computeChildLayout(NodeId node, LayoutInput input) {
            inputs.push(input);
            try {
                return super.computeChildLayout(node, input);
            } finally {
                inputs.pop();
            }
        }
    }

    private record Entry(float knownWidth, float knownHeight, AvailableSpace availableWidth,
                         AvailableSpace availableHeight, float width, float height, LayoutInput input,
                         LayoutOutput sizeOutput, int slot) {

        /** Taffy's test: each known size equals the one asked or the one answered; a free axis had the same space. */
        boolean matches(float kw, float kh, TaffySize<AvailableSpace> available) {
            return (Float.compare(kw, knownWidth) == 0 || Float.compare(kw, width) == 0)
                    && (Float.compare(kh, knownHeight) == 0 || Float.compare(kh, height) == 0)
                    && (!Float.isNaN(kw) || availableWidth.isRoughlyEqual(available.width))
                    && (!Float.isNaN(kh) || availableHeight.isRoughlyEqual(available.height));
        }

        boolean sameQuery(Entry other) {
            return Float.compare(knownWidth, other.knownWidth) == 0
                    && Float.compare(knownHeight, other.knownHeight) == 0
                    && availableWidth.equals(other.availableWidth) && availableHeight.equals(other.availableHeight);
        }
    }

    /** Sizes newest first, capped at {@value #DEPTH} per kind, and the final layout. Lossy once it drops an answer. */
    private static final class Cache {
        private static final Entry[] EMPTY = new Entry[0];

        private Entry[] sizes = EMPTY;
        private int sizeCount;
        private Entry layoutQuery;
        private LayoutOutput layout;
        private boolean layoutLent, lossy;

        LayoutOutput get(FloatSize known, TaffySize<AvailableSpace> available, RunMode mode) {
            float kw = known.width, kh = known.height;
            if (mode == RunMode.PERFORM_LAYOUT) {
                return layoutQuery != null && layoutQuery.matches(kw, kh, available) ? layout : null;
            }
            for (int i = 0; i < sizeCount; i++) {
                Entry entry = sizes[i];
                if (entry.matches(kw, kh, available)) return entry.sizeOutput();
            }
            if (layoutQuery != null && layoutQuery.matches(kw, kh, available)) {
                layoutLent = true;
                return layoutQuery.sizeOutput();
            }
            return null;
        }

        void store(FloatSize known, TaffySize<AvailableSpace> available, RunMode mode, LayoutOutput output,
                   LayoutInput input) {
            int slot = slot(known.width, known.height, available.width, available.height);
            LayoutOutput sizeOutput = LayoutOutput.fromOuterSize(new FloatSize(output.size().width, output.size().height));
            Entry entry = new Entry(known.width, known.height, available.width, available.height,
                    output.size().width, output.size().height, input, sizeOutput, slot);
            lossy |= input == null || input.runMode() != mode;
            if (mode == RunMode.PERFORM_LAYOUT) {
                if (layoutQuery != null && !layoutQuery.sameQuery(entry)) lossy |= layoutLent;
                layoutQuery = entry;
                layout = output;
                layoutLent = false;
                return;
            }
            int slotStart = sizeCount;
            int inSlot = 0;
            int oldest = -1;
            for (int i = 0; i < sizeCount; i++) {
                Entry existing = sizes[i];
                int s = existing.slot();
                if (s < slot) continue;
                if (s > slot) {
                    if (slotStart == sizeCount) slotStart = i;
                    break;
                }
                if (slotStart == sizeCount) slotStart = i;
                if (existing.sameQuery(entry)) {
                    System.arraycopy(sizes, slotStart, sizes, slotStart + 1, i - slotStart);
                    sizes[slotStart] = entry;
                    return;
                }
                inSlot++;
                oldest = i;
            }
            if (inSlot >= DEPTH) {
                lossy = true;
                System.arraycopy(sizes, slotStart, sizes, slotStart + 1, oldest - slotStart);
                sizes[slotStart] = entry;
                return;
            }
            if (sizeCount == sizes.length) {
                sizes = sizes.length == 0 ? new Entry[4] : Arrays.copyOf(sizes, Math.min(SLOTS * DEPTH, sizes.length * 2));
            }
            System.arraycopy(sizes, slotStart, sizes, slotStart + 1, sizeCount - slotStart);
            sizes[slotStart] = entry;
            sizeCount++;
        }

        /** Taffy's slot for a size query, so kinds never crowd each other out. */
        private static int slot(float kw, float kh, AvailableSpace aw, AvailableSpace ah) {
            boolean width = !Float.isNaN(kw), height = !Float.isNaN(kh);
            if (width && height) return 0;
            if (width) return 1 + (ah.isMinContent() ? 1 : 0);
            if (height) return 3 + (aw.isMinContent() ? 1 : 0);
            boolean minWidth = aw.isMinContent();
            boolean minHeight = ah.isMinContent();
            if (!minWidth && !minHeight) return 5;
            if (!minWidth) return 6;
            return minHeight ? 8 : 7;
        }
    }
}
