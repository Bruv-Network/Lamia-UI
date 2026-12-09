package dev.lamia.ui.element;

import dev.lamia.ui.engine.Element;
import dev.lamia.ui.engine.EventType;
import dev.lamia.ui.engine.Key;
import dev.lamia.ui.engine.Observable;
import dev.lamia.ui.style.Length;
import dev.lamia.ui.style.Properties;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.function.Consumer;
import java.util.function.Function;
import net.minecraft.network.chat.Component;

/**
 * A tree of items as a virtualised list of rows, each indented by its depth with an {@code arrow} that opens or closes
 * a branch. Only the rows in view are built. Right opens the selected branch, Left closes it or moves to its parent.
 */
public class TreeList<T> extends Element {

    /** One visible row: the item, its depth and parent. */
    private record Node<T>(T item, int depth, T parent, boolean branch) {}

    private static final int INDENT = 10;

    private final Function<T, List<T>> children;
    private final Set<T> expanded = new HashSet<>();
    private final ListView<Node<T>> list;
    private final Observable<T> selection = Observable.of(null);
    private List<T> roots = List.of();

    public TreeList(int rowHeight, Function<T, List<T>> children, Function<T, Component> text) {
        super("tree");
        this.children = children;
        list = new ListView<>(rowHeight, this::row, (row, node, index) -> {
            row.style(Properties.PADDING_LEFT, Length.px(2 + node.depth() * INDENT));
            Label arrow = (Label) row.children().get(0);
            arrow.text(Component.literal(node.branch() ? expanded.contains(node.item()) ? "-" : "+" : ""));
            ((Label) row.children().get(1)).text(text.apply(node.item()));
        });
        list.onPick(node -> selection.set(node == null ? null : node.item()));
        add(list);
        on(EventType.KEY_DOWN, e -> {
            Node<T> node = list.selection().get();
            if (node == null) return;
            if (e.key() == Key.RIGHT && node.branch() && !expanded.contains(node.item())) {
                toggle(node.item());
                e.consume();
            } else if (e.key() == Key.LEFT) {
                if (expanded.contains(node.item())) toggle(node.item());
                else if (node.parent() != null) select(node.parent());
                e.consume();
            }
        });
    }

    private Element row() {
        Element row = new Element("row");
        Label arrow = new Label("").addClass("arrow");
        arrow.onClick(() -> {
            Node<T> node = list.itemOf(row);
            if (node != null && node.branch()) toggle(node.item());
        });
        return row.add(arrow, new Label(""));
    }

    public TreeList<T> roots(List<T> roots) {
        this.roots = List.copyOf(roots);
        rebuild();
        return this;
    }

    public Observable<T> selection() {
        return selection;
    }

    public TreeList<T> onActivate(Consumer<T> onActivate) {
        list.onActivate(node -> onActivate.accept(node.item()));
        return this;
    }

    public boolean isExpanded(T item) {
        return expanded.contains(item);
    }

    /** Opens a closed branch, closes an open one. */
    public void toggle(T item) {
        if (!expanded.remove(item)) expanded.add(item);
        rebuild();
    }

    /** Selects {@code item} if its row is shown. */
    public void select(T item) {
        for (Node<T> node : list.items()) {
            if (node.item().equals(item)) {
                list.selection().set(node);
                selection.set(item);
                return;
            }
        }
    }

    /** The rows in view order: each open branch followed by its children. */
    private void rebuild() {
        List<Node<T>> nodes = new ArrayList<>();
        for (T root : roots) flatten(root, null, 0, nodes);
        T selected = selection.get();
        list.items(nodes);
        if (selected != null) select(selected);
    }

    private void flatten(T item, T parent, int depth, List<Node<T>> out) {
        List<T> kids = children.apply(item);
        boolean branch = kids != null && !kids.isEmpty();
        out.add(new Node<>(item, depth, parent, branch));
        if (branch && expanded.contains(item)) for (T kid : kids) flatten(kid, item, depth + 1, out);
    }
}
