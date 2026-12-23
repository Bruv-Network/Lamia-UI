package dev.lamia.ui.host;

import dev.golem.core.client.ClientResourceReloads;
import dev.golem.core.client.ClientTicks;
import dev.lamia.ui.LamiaUI;
import dev.lamia.ui.menu.MenuNetwork;
import net.minecraft.client.Minecraft;

/** Client start-up shared by every loader. */
public final class LamiaClient {

    private LamiaClient() {}

    public static void init() {
        ClientResourceReloads.register(LamiaUI.MOD_ID, "stylesheets", StylesheetLoader::reload);
        ClientResourceReloads.register(LamiaUI.MOD_ID, "svg", SvgTextures::reload);
        Inspector.register();
        MenuNetwork.client();
        ClientTicks.onEndTick(() -> MenuNetwork.flush(Minecraft.getInstance().player));
    }
}
