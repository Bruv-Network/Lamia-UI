package dev.lamia.ui.host;

import dev.golem.core.client.ClientRegistrations;
import dev.lamia.ui.engine.Element;
import dev.lamia.ui.menu.UiMenu;
import dev.lamia.ui.menu.Uis;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Inventory;

/**
 * The client half of {@link Uis}: the tree each UI shows, built from its menu when it opens. Register while the mod
 * constructs on the client, under the UI's id, with the stylesheets the tree uses.
 */
public final class UiScreens {

    /** Builds a UI's tree from its open menu: bind to the menu's values, send its actions, place its slots. */
    @FunctionalInterface
    public interface Builder {
        Element build(UiMenu menu, Component title);
    }

    private record Entry(Builder builder, List<String> stylesheets) {}

    private static final Map<String, Entry> BUILDERS = new HashMap<>();
    private static boolean installed;

    private UiScreens() {}

    public static synchronized void register(String id, Builder builder, String... stylesheets) {
        if (BUILDERS.putIfAbsent(id, new Entry(builder, List.of(stylesheets))) != null) {
            throw new IllegalArgumentException("UI " + id + " has two screens");
        }
        if (installed) return;
        installed = true;
        ClientRegistrations.screens(screens -> screens.register(Uis.MENU.get(), UiScreens::screen));
    }

    private static LamiaContainerScreen<UiMenu> screen(UiMenu menu, Inventory inventory, Component title) {
        Entry entry = BUILDERS.get(menu.uiId());
        if (entry == null) throw new IllegalStateException("UI " + menu.uiId() + " has no screen on this client");
        LamiaContainerScreen<UiMenu> screen = new LamiaContainerScreen<>(menu, inventory, title, entry.builder().build(menu, title));
        entry.stylesheets().forEach(screen.ui()::stylesheet);
        return screen;
    }
}
