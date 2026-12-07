package dev.lamia.ui.menu;

import dev.golem.core.Ids;
import dev.golem.core.net.GolemCodec;
import dev.golem.core.net.GolemPayload;
import dev.lamia.ui.LamiaUI;
import dev.lamia.ui.sync.SyncTable;
import io.netty.handler.codec.DecoderException;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.resources.Identifier;

/** Server to client: synced values of an open Lamia menu that changed this tick, at most {@link SyncTable#MAX_ENTRIES}. */
public record MenuSyncPayload(int containerId, int signature, List<SyncTable.Change> changes) implements GolemPayload {

    public static final GolemCodec<MenuSyncPayload> CODEC = GolemCodec.of(MenuSyncPayload.class,
            Ids.of(LamiaUI.MOD_ID, "menu_sync"),
            (payload, buffer) -> {
                buffer.writeVarInt(payload.containerId);
                buffer.writeInt(payload.signature);
                buffer.writeVarInt(payload.changes.size());
                for (SyncTable.Change change : payload.changes) {
                    buffer.writeVarInt(change.index());
                    buffer.writeVarInt(change.seq());
                    buffer.writeByteArray(change.data());
                }
            },
            buffer -> {
                int containerId = buffer.readVarInt();
                int signature = buffer.readInt();
                int count = readCount(buffer.readVarInt(), SyncTable.MAX_ENTRIES);
                List<SyncTable.Change> changes = new ArrayList<>(count);
                for (int i = 0; i < count; i++) {
                    changes.add(new SyncTable.Change(buffer.readVarInt(), buffer.readVarInt(),
                            buffer.readByteArray(SyncTable.MAX_VALUE_BYTES)));
                }
                return new MenuSyncPayload(containerId, signature, changes);
            });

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
