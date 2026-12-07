package dev.lamia.ui.element;

import dev.lamia.ui.engine.Attribute;
import dev.lamia.ui.engine.Element;
import dev.lamia.ui.engine.EventType;
import dev.lamia.ui.engine.Key;
import dev.lamia.ui.engine.KeyboardEvent;
import dev.lamia.ui.engine.Observable;
import dev.lamia.ui.engine.PointerEvent;
import dev.lamia.ui.style.Keywords;
import dev.lamia.ui.style.Length;
import dev.lamia.ui.style.Properties;
import dev.lamia.ui.style.PseudoState;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.function.Consumer;
import java.util.function.Function;
import java.util.function.Supplier;
import java.util.function.ToIntFunction;
import net.minecraft.network.chat.Component;

/**
 * A scrolling list that only builds the rows in view: a pool of row elements is rebound to items as it scrolls, so
 * lists of thousands cost the same as a screenful. Rows are one fixed height, or each item's own height when the list
 * is built with a height function ({@link #refreshHeights()} after a height changes). The selected row has
 * {@code :checked}. A click picks an item; a double click or Enter activates it. The wheel scrolls one row per notch.
 */
public class ListView<T> extends Element {

    /** Fills a pooled row with an item; called again only when the row's item, index or width changes. */
    @FunctionalInterface
    public interface Binder<T> {
        void bind(Element row, T item, int index);
    }

    private static final Attribute<Integer> INDEX = new Attribute<>("list-index");

    /** Fixed row height, or 0 when {@link #heightOf} gives each item's. */
    private final int rowHeight;
    private final ToIntFunction<T> heightOf;
    /** Item tops in pixels, one more than the items: the last is the total height. */
    private long[] tops = {0};
    private final Supplier<Element> rowFactory;
    private final Binder<T> binder;
    private final Viewport viewport = new Viewport();
    private final Scrollbar bar = new Scrollbar(this::scrollTo);
    private final List<Element> rows = new ArrayList<>();
    private final List<Object> bound = new ArrayList<>();
    private final Observable<T> selection = Observable.of(null);
    private List<T> items = List.of();
    private float scroll;
    private Consumer<T> onPick = item -> {};
    private Consumer<T> onActivate = item -> {};
    private boolean pickOnPress;
    private int pendingReveal = -1;

    public ListView(int rowHeight, Supplier<Element> rowFactory, Binder<T> binder) {
        this(rowHeight, null, rowFactory, binder);
    }

    /** Rows as tall as {@code heightOf} says for each item, at least one pixel. */
    public ListView(ToIntFunction<T> heightOf, Supplier<Element> rowFactory, Binder<T> binder) {
        this(0, heightOf, rowFactory, binder);
    }

    private ListView(int rowHeight, ToIntFunction<T> heightOf, Supplier<Element> rowFactory, Binder<T> binder) {
        super("list");
        this.rowHeight = rowHeight;
        this.heightOf = heightOf;
        this.rowFactory = rowFactory;
        this.binder = binder;
        focusable(true);
        add(viewport, bar);
        bind(selection, s -> refreshRows());
        on(EventType.SCROLL, e -> {
            if (maxScroll() <= 0F) return;
            scrollTo(scroll - e.dy() * height(indexAt(scroll)));
            e.consume();
        });
        on(EventType.KEY_DOWN, this::key);
    }

    /** Rows of one label, for lists of text. */
    public static <T> ListView<T> ofText(int rowHeight, Function<T, Component> text) {
        return new ListView<>(rowHeight, () -> new Element("row").add(new Label("").style("white-space: nowrap")),
                (row, item, index) -> ((Label) row.children().get(0)).text(text.apply(item)));
    }

    public List<T> items() {
        return items;
    }

    /** Replaces the items, keeping the scroll position where it still fits. */
    public ListView<T> items(List<T> items) {
        this.items = List.copyOf(items);
        bound.replaceAll(o -> null);
        refreshHeights();
        return this;
    }

    /** Measures every item's height again, for a list built with a height function. */
    public void refreshHeights() {
        tops = new long[items.size() + 1];
        for (int i = 0; i < items.size(); i++) tops[i + 1] = tops[i] + height(i);
        bound.replaceAll(o -> null);
        scrollTo(scroll);
    }

    private int height(int index) {
        if (rowHeight > 0 || index < 0 || index >= items.size()) return Math.max(1, rowHeight);
        return Math.max(1, heightOf.applyAsInt(items.get(index)));
    }

    /** The item whose row covers pixel {@code y} of the content, clamped to the list. */
    private int indexAt(float y) {
        int lo = 0, hi = items.size() - 1;
        while (lo < hi) {
            int mid = (lo + hi + 1) >>> 1;
            if (tops[mid] <= y) lo = mid;
            else hi = mid - 1;
        }
        return Math.max(0, lo);
    }

    public Observable<T> selection() {
        return selection;
    }

    public ListView<T> onPick(Consumer<T> onPick) {
        this.onPick = onPick;
        return this;
    }

    public ListView<T> onActivate(Consumer<T> onActivate) {
        this.onActivate = onActivate;
        return this;
    }

    public float scroll() {
        return scroll;
    }

    public float maxScroll() {
        return Math.max(0F, tops[items.size()] - viewport.innerHeight());
    }

    public void scrollTo(double y) {
        scroll = (float) Math.max(0D, Math.min(maxScroll(), y));
        refreshRows();
    }

    /** Picks rows as the button goes down, and activates on the second press of a double click, not on release. */
    public ListView<T> pickOnPress(boolean pickOnPress) {
        this.pickOnPress = pickOnPress;
        return this;
    }

    /** Scrolls the least distance that shows the item's row; before the first layout, once there is one. */
    public void reveal(int index) {
        if (viewport.innerHeight() <= 0F) {
            pendingReveal = index;
            return;
        }
        if (index < 0 || index >= items.size()) return;
        float top = tops[index], bottom = tops[index + 1];
        if (top < scroll) scrollTo(top);
        else if (bottom > scroll + viewport.innerHeight()) scrollTo(bottom - viewport.innerHeight());
    }

    /** The item a row shows, for row listeners and tests; null for a row past the end. */
    public T itemOf(Element row) {
        Integer index = row.attribute(INDEX);
        return index == null || index >= items.size() ? null : items.get(index);
    }

    @Override
    protected void onPlaced() {
        int needed = viewport.innerHeight() > 0F ? (int) Math.ceil(viewport.innerHeight() / shortestRow()) + 1 : 0;
        if (rowHeight == 0) needed = Math.min(needed, items.size() + 1);
        while (rows.size() < needed) addRow();
        while (rows.size() > needed) {
            viewport.remove(rows.remove(rows.size() - 1));
            bound.remove(bound.size() - 1);
        }
        scrollTo(scroll);
        if (pendingReveal >= 0 && viewport.innerHeight() > 0F) {
            int index = pendingReveal;
            pendingReveal = -1;
            reveal(index);
        }
    }

    private int shortestRow() {
        if (rowHeight > 0) return rowHeight;
        int least = Integer.MAX_VALUE;
        for (int i = 0; i < items.size(); i++) least = Math.min(least, height(i));
        return least == Integer.MAX_VALUE ? 1 : least;
    }

    private void addRow() {
        Element row = rowFactory.get();
        row.style(Properties.HEIGHT, Length.px(Math.max(1, rowHeight))).style(Properties.FLEX_SHRINK, 0F);
        row.on(EventType.POINTER_DOWN, (PointerEvent e) -> {
            if (pickOnPress) pick(row, e);
        });
        row.on(EventType.CLICK, (PointerEvent e) -> {
            if (!pickOnPress) pick(row, e);
        });
        rows.add(row);
        bound.add(null);
        viewport.add(row);
    }

    private void pick(Element row, PointerEvent e) {
        T item = itemOf(row);
        if (item == null || e.button() != 0) return;
        selection.set(item);
        onPick.accept(item);
        if (e.clicks() == 2) onActivate.accept(item);
        e.consume();
    }

    private void refreshRows() {
        int first = indexAt(scroll);
        viewport.offset(scroll - (first < items.size() ? tops[first] : 0));
        for (int i = 0; i < rows.size(); i++) {
            Element row = rows.get(i);
            int index = first + i;
            boolean present = index < items.size();
            row.style(Properties.VISIBILITY, present ? Keywords.Visibility.VISIBLE : Keywords.Visibility.HIDDEN);
            row.attribute(INDEX, index);
            if (!present) continue;
            if (rowHeight == 0) row.style(Properties.HEIGHT, Length.px(height(index)));
            if (row.width() == 0) continue; // not laid out yet; bound once it has its width
            T item = items.get(index);
            Object key = List.of(index, Objects.requireNonNullElse(item, ""), row.width());
            if (!key.equals(bound.get(i))) {
                binder.bind(row, item, index);
                bound.set(i, key);
            }
            row.setState(PseudoState.CHECKED, item != null && item.equals(selection.get()));
        }
        bar.update(scroll, maxScroll(), viewport.innerHeight());
    }

    private void key(KeyboardEvent e) {
        if (items.isEmpty()) return;
        int current = items.indexOf(selection.get());
        if (e.key() == Key.ENTER) {
            if (current < 0) return;
            onActivate.accept(items.get(current));
            e.consume();
            return;
        }
        float from = current < 0 ? scroll : tops[current], page = viewport.innerHeight();
        Integer target = switch (e.key()) {
            case UP -> current - 1;
            case DOWN -> current + 1;
            case PAGE_UP -> Math.min(current - 1, indexAt(from - page));
            case PAGE_DOWN -> Math.max(current + 1, indexAt(from + page));
            case HOME -> 0;
            case END -> items.size() - 1;
            default -> null;
        };
        if (target == null) return;
        e.consume();
        int next = Math.max(0, Math.min(items.size() - 1, target));
        selection.set(items.get(next));
        onPick.accept(items.get(next));
        reveal(next);
    }
}
