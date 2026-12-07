package dev.lamia.ui.element;

import dev.lamia.ui.engine.Element;
import dev.lamia.ui.engine.EventType;
import dev.lamia.ui.engine.KeyboardEvent;
import dev.lamia.ui.engine.Observable;
import dev.lamia.ui.style.Keywords;
import dev.lamia.ui.style.Properties;
import dev.lamia.ui.style.PseudoState;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.network.chat.Component;

/**
 * Tabs over one page at a time: a {@code tabbar} of {@code tab} elements above a {@code pages} box. Pages that are not
 * selected keep their state with {@code display: none}. The selected tab is {@code :checked}; with a tab focused, Left
 * and Right move the selection. The first tab added is selected.
 */
public class TabView extends Element {

    private final Element bar = new Element("tabbar");
    private final Element pages = new Element("pages");
    private final List<Element> tabs = new ArrayList<>();
    /** Each page's own inline {@code display}, or null, put back when it is shown. */
    private final List<Keywords.Display> displays = new ArrayList<>();
    private final Observable<Integer> selected = Observable.of(-1);

    public TabView() {
        super("tabview");
        add(bar, pages);
        bind(selected, this::show);
    }

    /** Adds a tab titled {@code title} showing {@code page}. */
    public TabView tab(Component title, Element page) {
        return tab(new Label(title), page);
    }

    /** Adds a tab whose header holds {@code header}, such as an icon and a label. */
    public TabView tab(Element header, Element page) {
        int index = tabs.size();
        Element tab = new Element("tab").add(header);
        tab.focusable(true);
        tab.onClick(() -> select(index));
        tab.on(EventType.KEY_DOWN, (KeyboardEvent e) -> {
            int step = switch (e.key()) {
                case LEFT -> -1;
                case RIGHT -> 1;
                default -> 0;
            };
            if (step == 0 || tabs.size() < 2) return;
            int next = Math.floorMod(index + step, tabs.size());
            select(next);
            tabs.get(next).focus();
            e.consume();
        });
        tabs.add(tab);
        bar.add(tab);
        displays.add(page.inlineValue(Properties.DISPLAY));
        pages.add(page);
        if (selected.get() < 0) select(0);
        else show(selected.get());
        return this;
    }

    public Observable<Integer> selected() {
        return selected;
    }

    public void select(int index) {
        if (index < 0 || index >= tabs.size()) throw new IndexOutOfBoundsException(index);
        selected.set(index);
    }

    public List<Element> tabs() {
        return List.copyOf(tabs);
    }

    public Element page(int index) {
        return pages.children().get(index);
    }

    private void show(int index) {
        for (int i = 0; i < tabs.size(); i++) {
            tabs.get(i).setState(PseudoState.CHECKED, i == index);
            Element page = pages.children().get(i);
            Keywords.Display own = displays.get(i);
            if (i != index) page.style(Properties.DISPLAY, Keywords.Display.NONE);
            else if (own != null) page.style(Properties.DISPLAY, own);
            else page.clearStyle(Properties.DISPLAY);
        }
    }
}
