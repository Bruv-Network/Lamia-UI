package dev.lamia.ui.menu;

import dev.golem.core.gui.CompatContainerMenu;
import dev.golem.core.net.GolemNetwork;
import dev.lamia.ui.LamiaUI;
import dev.lamia.ui.sync.SyncTable;
import dev.lamia.ui.sync.ValueCodec;
import java.util.List;
import java.util.function.Consumer;
import java.util.function.Function;
import java.util.function.Predicate;
import java.util.function.Supplier;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.MenuType;

/**
 * A container menu whose screen binds to synced values and sends actions. Declare values and actions in the
 * constructor, in the same order on both sides; the server's suppliers and handlers run on the server only, and the
 * client sees the values through {@link SyncTable.SyncedValue#observable()}. Slots stay vanilla's.
 *
 * <p>Changes go out once a tick from {@link #broadcastChanges()}, everything when vanilla sends the whole menu.
 */
public abstract class LamiaMenu extends CompatContainerMenu {

    private final Player player;
    private final SyncTable sync;
    private boolean signatureChecked;
    private boolean mismatched;
    private boolean synchronised;

    protected LamiaMenu(MenuType<?> type, int containerId, Inventory inventory) {
        super(type, containerId);
        this.player = inventory.player;
        this.sync = new SyncTable(player instanceof ServerPlayer ? SyncTable.Side.SERVER : SyncTable.Side.CLIENT);
    }

    public Player player() {
        return player;
    }

    public SyncTable sync() {
        return sync;
    }

    /** A value the server reads each tick; the client shows {@code initial} until the first one arrives. */
    protected <T> SyncTable.SyncedValue<T> value(String name, ValueCodec<T> codec, Supplier<T> source, T initial) {
        return sync.value(name, codec, source, initial);
    }

    /** A value the player may change too; the server applies a change only if {@code accept} allows it. */
    protected <T> SyncTable.SyncedValue<T> writable(String name, ValueCodec<T> codec, Supplier<T> source,
                                                    Consumer<T> apply, Predicate<T> accept, T initial) {
        return sync.writable(name, codec, source, apply, accept, initial);
    }

    /** A request the screen sends and the server answers: {@code handler} runs on the server, its result returns. */
    protected <A, R> SyncTable.SyncRequest<A, R> request(String name, ValueCodec<A> codec, ValueCodec<R> resultCodec,
                                                         Function<A, R> handler) {
        return sync.request(name, codec, resultCodec, handler);
    }

    /** A request the screen sends; {@code handler} runs on the server while the menu is still valid. */
    protected <A> SyncTable.SyncAction<A> action(String name, ValueCodec<A> codec, Consumer<A> handler) {
        return sync.action(name, codec, handler);
    }

    @Override
    public void broadcastChanges() {
        super.broadcastChanges();
        if (synchronised) sendChanges();
    }

    /**
     * Sends every value now, as vanilla sends the slots. Vanilla broadcasts once before this while it opens the menu;
     * that broadcast sends nothing, so the client gets one snapshot.
     */
    @Override
    public void sendAllDataToRemote() {
        super.sendAllDataToRemote();
        synchronised = true;
        sync.resendAll();
        sendChanges();
    }

    private void sendChanges() {
        if (!(player instanceof ServerPlayer server)) return;
        List<SyncTable.Change> changes = sync.collect(), replies = sync.collectReplies();
        int size = Math.max(changes.size(), replies.size());
        for (int from = 0; from < size; from += SyncTable.MAX_ENTRIES) {
            GolemNetwork.sendToPlayer(server, MenuSyncPayload.CODEC, new MenuSyncPayload(containerId, sync.signature(),
                    part(changes, from), part(replies, from)));
        }
    }

    private static List<SyncTable.Change> part(List<SyncTable.Change> all, int from) {
        return from >= all.size() ? List.of() : all.subList(from, Math.min(all.size(), from + SyncTable.MAX_ENTRIES));
    }

    /**
     * Client: sends the writes and actions made since the last flush. Runs once a client tick, and as the screen
     * closes so the close packet cannot overtake them. Sends nothing once the sides are known to disagree.
     */
    public void flushInput() {
        if (mismatched) return;
        List<SyncTable.Input> inputs = sync.drainInput(MenuInputPayload.MAX_INPUTS);
        if (!inputs.isEmpty()) {
            GolemNetwork.sendToServer(MenuInputPayload.CODEC, new MenuInputPayload(containerId, sync.signature(), inputs));
        }
    }

    void receive(MenuSyncPayload payload) {
        if (!signatureChecked) {
            signatureChecked = true;
            mismatched = payload.signature() != sync.signature();
            if (mismatched) {
                LamiaUI.LOG.error("{} declares different synced values on client and server; the screen is not synced",
                        getClass().getName());
            }
        }
        if (mismatched) return;
        sync.receive(payload.changes());
        sync.receiveReplies(payload.replies());
    }

    /** Server: input for a menu the player no longer has open, or one now invalid, is dropped. */
    void receive(ServerPlayer from, MenuInputPayload payload) {
        if (from.containerMenu != this || !stillValid(from) || payload.signature() != sync.signature()) return;
        int refused = sync.receiveInput(payload.inputs());
        if (refused > 0) LamiaUI.LOG.debug("Refused {} menu inputs from {}", refused, from.getName().getString());
    }
}
