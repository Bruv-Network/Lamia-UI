package dev.lamia.ui.element;

import dev.lamia.ui.engine.Element;
import dev.lamia.ui.engine.EventType;
import dev.lamia.ui.engine.Key;
import dev.lamia.ui.engine.KeyboardEvent;
import dev.lamia.ui.engine.Observable;
import dev.lamia.ui.engine.Ui;
import dev.lamia.ui.paint.Painter;
import dev.lamia.ui.style.Keywords;
import dev.lamia.ui.style.Length;
import dev.lamia.ui.style.Properties;
import dev.lamia.ui.style.PseudoState;
import java.util.List;
import java.util.function.Function;
import net.minecraft.network.chat.Component;

/**
 * A field showing one of several options; pressing it opens a {@code popup} list in a layer above the screen, below
 * the field or above it when there is no room. Picking a row, Enter, a press elsewhere or Escape closes it. Up and
 * Down step through the options, open or closed. The field is {@code :checked} while open.
 */
public class Dropdown<T> extends Element {

    private static final int ROW = 12, BORDER = 1;

    private final Observable<T> value;
    private final Function<T, Component> text;
    private final Label shown = new Label("");
    private List<T> options;
    private int maxRows = 6;
    private Ui.Layer layer;
    private ListView<T> list;

    public Dropdown(List<T> options, T initial, Function<T, Component> text) {
        super("dropdown");
        this.options = List.copyOf(options);
        this.text = text;
        this.value = Observable.of(initial);
        shown.style("white-space: nowrap; flex-grow: 1");
        add(shown);
        focusable(true);
        bind(value, v -> shown.text(v == null ? Component.empty() : text.apply(v)));
        onClick(() -> {
            if (isOpen()) close();
            else open();
        });
        on(EventType.KEY_DOWN, this::key);
    }

    public Observable<T> value() {
        return value;
    }

    public List<T> options() {
        return options;
    }

    public Dropdown<T> options(List<T> options) {
        this.options = List.copyOf(options);
        if (list != null) list.items(this.options);
        return this;
    }

    /** Rows shown before the list scrolls. */
    public Dropdown<T> maxRows(int maxRows) {
        this.maxRows = maxRows;
        return this;
    }

    public boolean isOpen() {
        return layer != null && layer.isOpen();
    }

    public void open() {
        if (isOpen() || ui() == null || options.isEmpty()) return;
        list = ListView.ofText(ROW, text);
        list.items(options).pickOnPress(true).onPick(item -> {
            value.set(item);
            close();
        });
        list.selection().set(value.get());
        list.focusable(false);
        Element popup = new Element("popup").add(list);
        popup.style(Properties.POSITION, Keywords.Position.ABSOLUTE);
        layer = ui().openLayer(popup, this, this::close);
        setState(PseudoState.CHECKED, true);
        place(popup);
        int index = options.indexOf(value.get());
        if (index >= 0) list.reveal(index);
    }

    public void close() {
        if (layer != null) layer.close();
        layer = null;
        list = null;
        setState(PseudoState.CHECKED, false);
    }

    @Override
    protected void onPlaced() {
        if (isOpen()) place(layer.content());
    }

    @Override
    protected void onDetach() {
        close();
    }

    /** Below the field, or above it when the list would leave the screen there. */
    private void place(Element popup) {
        int height = Math.min(options.size(), maxRows) * ROW + 2 * BORDER;
        float screen = ui().root().height();
        int top = y() + height() + height > screen && y() - height >= 0 ? y() - height : y() + height();
        popup.style(Properties.LEFT, Length.px(x()));
        popup.style(Properties.TOP, Length.px(top));
        popup.style(Properties.WIDTH, Length.px(width()));
        popup.style(Properties.HEIGHT, Length.px(height));
    }

    private void key(KeyboardEvent e) {
        switch (e.key()) {
            case UP, DOWN -> {
                if (options.isEmpty()) return;
                T current = isOpen() ? list.selection().get() : value.get();
                int index = Math.floorMod(options.indexOf(current) + (e.key() == Key.UP ? -1 : 1), options.size());
                if (isOpen()) {
                    list.selection().set(options.get(index));
                    list.reveal(index);
                } else {
                    value.set(options.get(index));
                }
                e.consume();
            }
            case ENTER -> {
                if (!isOpen()) return;
                if (list.selection().get() != null) value.set(list.selection().get());
                close();
                e.consume();
            }
            case ESCAPE -> {
                if (!isOpen()) return;
                close();
                e.consume();
            }
            default -> {}
        }
    }

    /** A small downward arrow at the right of the content box. */
    @Override
    protected void paintContent(Painter painter, int x, int y, int width, int height) {
        int color = computedStyle().get(Properties.COLOR);
        int cx = x + width - 4, cy = y + height / 2 - 1;
        for (int row = 0; row < 3; row++) painter.fill(cx - 2 + row, cy + row, cx + 3 - row, cy + row + 1, color);
    }
}
