package dev.lamia.ui.menu;

import dev.golem.core.net.GolemNetwork;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Player;

/** Wires the menu payloads to the open menu on each side. */
public final class MenuNetwork {

    private MenuNetwork() {}

    /** Common start-up: both payloads, before registries fill. The client attaches its handler in {@link #client()}. */
    public static void declare() {
        GolemNetwork.declarePlayToClient(MenuSyncPayload.CODEC);
        GolemNetwork.registerPlayToServer(MenuInputPayload.CODEC, MenuNetwork::receive);
    }

    /** Server: input as it arrives from {@code player}, for the menu it names if that menu is still open. */
    public static void receive(MenuInputPayload payload, ServerPlayer player) {
        if (player.containerMenu instanceof LamiaMenu menu && menu.containerId == payload.containerId()) {
            menu.receive(player, payload);
        }
    }

    /** Client start-up: values arriving for the open menu. */
    public static void client() {
        GolemNetwork.registerPlayToClient(MenuSyncPayload.CODEC, (payload, context) -> {
            if (context.player().containerMenu instanceof LamiaMenu menu && menu.containerId == payload.containerId()) {
                menu.receive(payload);
            }
        });
    }

    /** Client tick: sends what the player did in an open Lamia menu. */
    public static void flush(Player player) {
        if (player != null && player.containerMenu instanceof LamiaMenu menu) menu.flushInput();
    }
}
