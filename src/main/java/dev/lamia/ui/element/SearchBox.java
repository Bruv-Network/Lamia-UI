package dev.lamia.ui.element;

import dev.lamia.ui.engine.Element;
import dev.lamia.ui.engine.EventType;
import dev.lamia.ui.engine.Key;
import dev.lamia.ui.engine.Ui;
import dev.lamia.ui.style.Keywords;
import dev.lamia.ui.style.Length;
import dev.lamia.ui.style.Properties;
import java.util.List;
import java.util.function.Consumer;
import java.util.function.Function;
import net.minecraft.network.chat.Component;

/**
 * A text field whose matches open in a {@code popup} list below it as the player types. Up and Down move through them,
 * Enter or a click picks one, Escape or a press elsewhere closes the list. The focus stays in the field.
 */
public class SearchBox<T> extends Element {

    private static final int ROW = 12, BORDER = 1;

    private final TextField field = new TextField();
    private final Function<String, List<T>> search;
    private final Function<T, Component> text;
    private Consumer<T> onPick = item -> {};
    private int maxRows = 8;
    private Ui.Layer layer;
    private ListView<T> list;

    public SearchBox(Function<String, List<T>> search, Function<T, Component> text) {
        super("search");
        this.search = search;
        this.text = text;
        field.hint(Component.translatable("gui.lamiaui.search")).style("flex-grow: 1");
        add(field);
        field.bind(field.value(), this::refresh);
        onCapture(EventType.KEY_DOWN, e -> {
            if (!isOpen()) return;
            switch (e.key()) {
                case UP, DOWN -> {
                    List<T> items = list.items();
                    int index = Math.floorMod(items.indexOf(list.selection().get()) + (e.key() == Key.UP ? -1 : 1), items.size());
                    list.selection().set(items.get(index));
                    list.reveal(index);
                    e.consume();
                }
                case ENTER -> {
                    T selected = list.selection().get();
                    if (selected != null) pick(selected);
                    e.consume();
                }
                case ESCAPE -> {
                    close();
                    e.consume();
                }
                default -> {}
            }
        });
    }

    public TextField field() {
        return field;
    }

    public SearchBox<T> onPick(Consumer<T> onPick) {
        this.onPick = onPick;
        return this;
    }

    /** Matches shown before the list scrolls. */
    public SearchBox<T> maxRows(int maxRows) {
        this.maxRows = maxRows;
        return this;
    }

    public boolean isOpen() {
        return layer != null && layer.isOpen();
    }

    /** The matches for {@code query}, or none (and the list closed) for a blank one. */
    private void refresh(String query) {
        List<T> matches = query.isBlank() || ui() == null ? List.of() : search.apply(query);
        if (matches.isEmpty()) {
            close();
            return;
        }
        if (!isOpen()) {
            list = ListView.ofText(ROW, text);
            list.pickOnPress(true).onPick(this::pick);
            list.focusable(false);
            Element popup = new Element("popup").add(list);
            popup.style(Properties.POSITION, Keywords.Position.ABSOLUTE);
            layer = ui().openLayer(popup, this, this::close);
        }
        list.items(matches);
        list.selection().set(matches.get(0));
        place(layer.content());
    }

    private void pick(T item) {
        close();
        onPick.accept(item);
    }

    public void close() {
        if (layer != null) layer.close();
        layer = null;
        list = null;
    }

    @Override
    protected void onPlaced() {
        if (isOpen()) place(layer.content());
    }

    @Override
    protected void onDetach() {
        close();
    }

    private void place(Element popup) {
        int rows = Math.min(list.items().size(), maxRows);
        popup.style(Properties.LEFT, Length.px(x()));
        popup.style(Properties.TOP, Length.px(y() + height()));
        popup.style(Properties.WIDTH, Length.px(width()));
        popup.style(Properties.HEIGHT, Length.px(rows * ROW + 2 * BORDER));
    }
}
