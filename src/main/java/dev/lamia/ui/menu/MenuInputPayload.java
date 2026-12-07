package dev.lamia.ui.menu;

import dev.golem.core.Ids;
import dev.golem.core.net.GolemCodec;
import dev.golem.core.net.GolemPayload;
import dev.lamia.ui.LamiaUI;
import dev.lamia.ui.sync.SyncTable;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.resources.Identifier;

/**
 * Client to server: the player's writes and actions on an open Lamia menu, in the order they were made, with the
 * client's {@link SyncTable#signature()} so input meant for differently declared entries is refused.
 */
public record MenuInputPayload(int containerId, int signature, List<SyncTable.Input> inputs) implements GolemPayload {

    /** One flush; more waits for the next client tick. */
    static final int MAX_INPUTS = 256;

    public static final GolemCodec<MenuInputPayload> CODEC = GolemCodec.of(MenuInputPayload.class,
            Ids.of(LamiaUI.MOD_ID, "menu_input"),
            (payload, buffer) -> {
                buffer.writeVarInt(payload.containerId);
                buffer.writeInt(payload.signature);
                buffer.writeVarInt(payload.inputs.size());
                for (SyncTable.Input input : payload.inputs) {
                    buffer.writeBoolean(input.action());
                    buffer.writeVarInt(input.index());
                    buffer.writeVarInt(input.seq());
                    buffer.writeByteArray(input.data());
                }
            },
            buffer -> {
                int containerId = buffer.readVarInt();
                int signature = buffer.readInt();
                int count = MenuSyncPayload.readCount(buffer.readVarInt(), MAX_INPUTS);
                List<SyncTable.Input> inputs = new ArrayList<>(count);
                for (int i = 0; i < count; i++) {
                    inputs.add(new SyncTable.Input(buffer.readBoolean(), buffer.readVarInt(), buffer.readVarInt(),
                            buffer.readByteArray(SyncTable.MAX_VALUE_BYTES)));
                }
                return new MenuInputPayload(containerId, signature, inputs);
            });

    @Override
    public Identifier id() {
        return CODEC.id();
    }
}
