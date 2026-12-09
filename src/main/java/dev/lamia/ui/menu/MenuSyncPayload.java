package dev.lamia.ui.menu;

import dev.golem.core.Ids;
import dev.golem.core.net.GolemCodec;
import dev.golem.core.net.GolemPayload;
import dev.lamia.ui.LamiaUI;
import dev.lamia.ui.sync.SyncTable;
import io.netty.handler.codec.DecoderException;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.resources.Identifier;

/**
 * Server to client: synced values of an open Lamia menu that changed this tick and the answers to its requests, at most
 * {@link SyncTable#MAX_ENTRIES} of each.
 */
public record MenuSyncPayload(int containerId, int signature, List<SyncTable.Change> changes, List<SyncTable.Change> replies)
        implements GolemPayload {

    public static final GolemCodec<MenuSyncPayload> CODEC = GolemCodec.of(MenuSyncPayload.class,
            Ids.of(LamiaUI.MOD_ID, "menu_sync"),
            (payload, buffer) -> {
                buffer.writeVarInt(payload.containerId);
                buffer.writeInt(payload.signature);
                write(buffer, payload.changes);
                write(buffer, payload.replies);
            },
            buffer -> {
                int containerId = buffer.readVarInt();
                int signature = buffer.readInt();
                return new MenuSyncPayload(containerId, signature, read(buffer), read(buffer));
            });

    private static void write(FriendlyByteBuf buffer, List<SyncTable.Change> changes) {
        buffer.writeVarInt(changes.size());
        for (SyncTable.Change change : changes) {
            buffer.writeVarInt(change.index());
            buffer.writeVarInt(change.seq());
            buffer.writeByteArray(change.data());
        }
    }

    private static List<SyncTable.Change> read(FriendlyByteBuf buffer) {
        int count = readCount(buffer.readVarInt(), SyncTable.MAX_ENTRIES);
        List<SyncTable.Change> changes = new ArrayList<>(count);
        for (int i = 0; i < count; i++) {
            changes.add(new SyncTable.Change(buffer.readVarInt(), buffer.readVarInt(), buffer.readByteArray(SyncTable.MAX_VALUE_BYTES)));
        }
        return changes;
    }

    /** A count outside 0..max is a broken or hostile sender; the whole packet is refused. */
    static int readCount(int count, int max) {
        if (count < 0 || count > max) throw new DecoderException("menu payload with " + count + " entries, over " + max);
        return count;
    }

    @Override
    public Identifier id() {
        return CODEC.id();
    }
}
