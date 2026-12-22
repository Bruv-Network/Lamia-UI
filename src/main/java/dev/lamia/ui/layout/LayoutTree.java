package dev.lamia.ui.layout;

import dev.lamia.ui.style.ComputedStyle;
import dev.vfyjxf.taffy.geometry.FloatRect;
import dev.vfyjxf.taffy.geometry.FloatSize;
import dev.vfyjxf.taffy.geometry.TaffySize;
import dev.vfyjxf.taffy.style.AvailableSpace;
import dev.vfyjxf.taffy.style.TaffyStyle;
import dev.vfyjxf.taffy.tree.Layout;
import dev.vfyjxf.taffy.tree.NodeId;
import dev.vfyjxf.taffy.tree.TaffyTree;
import dev.vfyjxf.taffy.util.MeasureFunc;
import java.util.List;

/**
 * One layout engine instance per UI. Nodes mirror the element tree; taffy is reached only from this package, so
 * the engine can be swapped without touching elements. Positions are rounded to whole GUI pixels.
 */
public final class LayoutTree {

    /** {@code -Dlamia.layout.incremental=false} lays out with taffy's own cache, to tell a suspected bug apart. */
    private final TaffyTree tree = Boolean.parseBoolean(System.getProperty("lamia.layout.incremental", "true"))
            ? new IncrementalTree() : new TaffyTree();

    public LayoutTree() {
        tree.enableRounding();
    }

    public Node create() {
        return new Node(tree.newLeaf(new TaffyStyle()));
    }

    /** Lays out the subtree under {@code root} into a viewport of the given size. */
    public void compute(Node root, float width, float height) {
        tree.computeLayout(root.id, TaffySize.of(AvailableSpace.definite(width), AvailableSpace.definite(height)));
    }

    public final class Node {

        private final NodeId id;

        private Node(NodeId id) {
            this.id = id;
        }

        public void setStyle(ComputedStyle style) {
            tree.setStyle(id, TaffyStyles.from(style));
        }

        /** Null makes the node an ordinary container again. */
        public void setMeasure(Measure measure) {
            tree.setMeasureFunc(id, measure == null ? null : adapt(measure));
        }

        /** Content changed size (text edited); the next {@link #compute} measures again. */
        public void markDirty() {
            if (tree instanceof IncrementalTree incremental) incremental.markContentChanged(id);
            else tree.markDirty(id);
        }

        public void setChildren(List<Node> children) {
            NodeId[] ids = new NodeId[children.size()];
            for (int i = 0; i < ids.length; i++) ids[i] = children.get(i).id;
            tree.setChildren(id, ids);
        }

        /** Whether this node or one below it has a new layout since {@link #placed}. */
        public boolean moved() {
            return tree.needsVisit(id);
        }

        /** Everything under this node has been placed from its current layout. */
        public void placed() {
            tree.acknowledgeSubtree(id);
        }

        public void remove() {
            tree.remove(id);
        }

        public Box box() {
            Layout layout = tree.getLayout(id);
            return new Box(layout.location().x, layout.location().y, layout.size().width, layout.size().height,
                    insets(layout.margin()), insets(layout.border()), insets(layout.padding()),
                    layout.contentSize().width, layout.contentSize().height);
        }
    }

    private static final float[] ZERO_INSETS = {0F, 0F, 0F, 0F};

    private static float[] insets(FloatRect rect) {
        if (rect.top == 0F && rect.right == 0F && rect.bottom == 0F && rect.left == 0F) return ZERO_INSETS;
        return new float[] {rect.top, rect.right, rect.bottom, rect.left};
    }

    private static MeasureFunc adapt(Measure measure) {
        return (known, available) -> {
            Measure.Size size = measure.measure(known.width, known.height, space(available.width), space(available.height));
            return new FloatSize(size.width(), size.height());
        };
    }

    private static float space(AvailableSpace space) {
        if (space.isDefinite()) return space.getValue();
        return space.isMaxContent() ? Float.POSITIVE_INFINITY : 0F;
    }
}
