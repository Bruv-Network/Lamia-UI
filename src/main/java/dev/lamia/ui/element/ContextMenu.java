package dev.lamia.ui.element;

import dev.lamia.ui.engine.Element;
import dev.lamia.ui.engine.EventType;
import dev.lamia.ui.engine.KeyboardEvent;
import dev.lamia.ui.engine.Ui;
import dev.lamia.ui.style.Keywords;
import dev.lamia.ui.style.Length;
import dev.lamia.ui.style.Properties;
import dev.lamia.ui.style.PseudoState;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Supplier;
import net.minecraft.network.chat.Component;

/**
 * A {@code menu} of actions in a popup layer at the pointer, kept on screen, with separators and submenus that open
 * beside their row on hover or Right. Up and Down move the {@code :checked} row, Enter runs it, Left and Escape close a
 * level. Running an item or pressing outside every open level closes the whole menu.
 */
public class ContextMenu extends Element {

    private record Entry(Element row, Runnable action, ContextMenu submenu) {}

    private final List<Entry> entries = new ArrayList<>();
    private ContextMenu parentMenu, openSubmenu;
    private Ui.Layer layer;
    private Element restoreFocus;
    private int highlighted = -1;

    public ContextMenu() {
        super("menu");
        focusable(true);
        style(Properties.POSITION, Keywords.Position.ABSOLUTE);
        on(EventType.KEY_DOWN, this::key);
    }

    /** Opens {@code menu()}, built afresh each time, where {@code element} is right-clicked. */
    public static <S extends Element> S onRightClick(S element, Supplier<ContextMenu> menu) {
        return element.on(EventType.POINTER_DOWN, e -> {
            if (e.button() != 1) return;
            menu.get().open(element, e.x(), e.y());
            e.consume();
        });
    }

    public ContextMenu item(Component text, Runnable action) {
        return item(text, action, true);
    }

    public ContextMenu item(Component text, Runnable action, boolean enabled) {
        return entry(new Element("menu-item").add(new Label(text)).disabled(!enabled), action, null);
    }

    public ContextMenu submenu(Component text, ContextMenu submenu) {
        submenu.parentMenu = this;
        return entry(new Element("menu-item").add(new Label(text), new Label(">").addClass("arrow")), null, submenu);
    }

    public ContextMenu separator() {
        add(new Element("menu-separator"));
        return this;
    }

    private ContextMenu entry(Element row, Runnable action, ContextMenu submenu) {
        int index = entries.size();
        entries.add(new Entry(row, action, submenu));
        row.on(EventType.ENTER, e -> {
            focus();
            highlight(index);
            if (submenu != null && row.isEnabled()) openSubmenu(false);
            else closeSubmenu();
        });
        row.onClick(() -> activate(index));
        add(row);
        return this;
    }

    public boolean isOpen() {
        return layer != null && layer.isOpen();
    }

    /** Opens at {@code x, y} in {@code owner}'s UI, moved left or up as needed to stay on screen. */
    public void open(Element owner, float x, float y) {
        Ui ui = owner.ui();
        if (ui == null || isOpen()) return;
        style(Properties.LEFT, Length.px(x));
        style(Properties.TOP, Length.px(y));
        if (parentMenu == null) {
            restoreFocus = ui.input().focused();
            layer = ui.openLayer(this, null, () -> {
                if (!withinOpenLevel(ui.input().hovered())) closeAll();
            });
        } else {
            layer = ui.openLayer(this, owner, null);
        }
        highlighted = -1;
        focus();
    }

    /** Closes this level and the levels it opened. */
    public void close() {
        closeSubmenu();
        if (layer != null) layer.close();
        layer = null;
        highlight(-1);
        if (parentMenu == null && restoreFocus != null && restoreFocus.ui() != null) restoreFocus.focus();
        restoreFocus = null;
    }

    private void closeAll() {
        ContextMenu root = this;
        while (root.parentMenu != null) root = root.parentMenu;
        root.close();
    }

    private boolean withinOpenLevel(Element element) {
        for (ContextMenu level = this; level != null && level.isOpen(); level = level.openSubmenu) {
            for (Element e = element; e != null; e = e.parent()) if (e == level) return true;
        }
        return false;
    }

    private void activate(int index) {
        Entry entry = entries.get(index);
        if (!entry.row.isEnabled()) return;
        if (entry.submenu != null) {
            highlight(index);
            openSubmenu(true);
            return;
        }
        closeAll();
        entry.action.run();
    }

    private void openSubmenu(boolean byKeyboard) {
        ContextMenu submenu = entries.get(highlighted).submenu;
        if (openSubmenu == submenu && submenu.isOpen()) {
            if (byKeyboard) submenu.enter();
            return;
        }
        closeSubmenu();
        openSubmenu = submenu;
        Element row = entries.get(highlighted).row;
        submenu.open(row, x() + width(), row.y() - 1);
        if (byKeyboard) submenu.enter();
        else focus();
    }

    private void enter() {
        focus();
        highlight(-1);
        step(1);
    }

    private void closeSubmenu() {
        if (openSubmenu != null) openSubmenu.close();
        openSubmenu = null;
    }

    private void highlight(int index) {
        if (highlighted >= 0 && highlighted < entries.size()) entries.get(highlighted).row.setState(PseudoState.CHECKED, false);
        highlighted = index;
        if (index >= 0) entries.get(index).row.setState(PseudoState.CHECKED, true);
    }

    private void step(int direction) {
        int start = highlighted >= 0 ? highlighted : direction > 0 ? -1 : entries.size();
        for (int i = 1; i <= entries.size(); i++) {
            int index = Math.floorMod(start + direction * i, entries.size());
            if (entries.get(index).row.isEnabled()) {
                highlight(index);
                return;
            }
        }
    }

    private void key(KeyboardEvent e) {
        switch (e.key()) {
            case UP -> step(-1);
            case DOWN -> step(1);
            case ENTER, SPACE -> {
                if (highlighted >= 0) activate(highlighted);
            }
            case RIGHT -> {
                if (highlighted >= 0 && entries.get(highlighted).submenu != null) openSubmenu(true);
            }
            case LEFT -> {
                if (parentMenu == null) return;
                back();
            }
            case ESCAPE -> back();
            default -> {
                return;
            }
        }
        e.consume();
    }

    /** Closes this level, handing the keys back to the level that opened it. */
    private void back() {
        ContextMenu parent = parentMenu;
        close();
        if (parent == null) return;
        parent.openSubmenu = null;
        parent.focus();
    }

    /** Keeps the menu on screen: a submenu flips to its parent's left, anything else shifts left or up. */
    @Override
    protected void onPlaced() {
        Ui ui = ui();
        if (ui == null) return;
        float screenWidth = ui.root().width(), screenHeight = ui.root().height();
        if (x() + width() > screenWidth) {
            int left = parentMenu != null ? parentMenu.x() - width() : (int) screenWidth - width();
            style(Properties.LEFT, Length.px(Math.max(0, left)));
        }
        if (y() + height() > screenHeight) style(Properties.TOP, Length.px(Math.max(0, (int) screenHeight - height())));
    }

    @Override
    protected void onDetach() {
        closeSubmenu();
    }
}
