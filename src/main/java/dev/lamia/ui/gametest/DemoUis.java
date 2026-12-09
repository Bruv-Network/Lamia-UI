package dev.lamia.ui.gametest;

import com.mojang.brigadier.arguments.StringArgumentType;
import com.mojang.serialization.Codec;
import dev.golem.core.command.CompatCommands;
import dev.golem.core.data.EntityFields;
import dev.golem.core.data.FieldValue;
import dev.lamia.ui.menu.FluidSlots;
import dev.lamia.ui.menu.Uis;
import dev.lamia.ui.sync.SyncTable;
import dev.lamia.ui.sync.ValueCodec;
import java.util.List;
import net.minecraft.commands.Commands;
import net.minecraft.commands.arguments.EntityArgument;
import net.minecraft.commands.arguments.coordinates.BlockPosArgument;
import net.minecraft.network.chat.Component;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.inventory.Slot;

/**
 * The UI factory's demos: one on the demo machine (its synced charge, a request the server answers, a fluid slot and
 * the machine's slots), one on any entity (petting it counts up a saved, synced entity field), one for the item in the
 * main hand, one for the player. {@code /lamiaui_demo block <pos>}, {@code entity <target>}, {@code item} and
 * {@code player} open them. Release jars drop this package.
 */
final class DemoUis {

    /** What the block UI's declaration makes, for its screen. */
    record Block(DemoMachineEntity machine, SyncTable.SyncRequest<Integer, Integer> twice,
                 SyncTable.SyncAction<ValueCodec.Unit> resetCharge, FluidSlots.Binding tank, List<Slot> machineSlots) {}

    /** What the entity UI's declaration makes; {@code pets} is null on a client that lost the entity. */
    record Pet(FieldValue<Integer> pets, SyncTable.SyncAction<ValueCodec.Unit> pet) {}

    /** What the item and player UIs' declarations make. */
    record Simple(SyncTable.SyncRequest<ValueCodec.Unit, String> describe) {}

    static final Uis.Ui<Uis.BlockContext> BLOCK = Uis.block("lamiaui:demo_block", (context, menu) -> {
        DemoMachineEntity machine = (DemoMachineEntity) context.blockEntity();
        SyncTable.SyncRequest<Integer, Integer> twice = menu.request("twice", ValueCodec.INT, ValueCodec.INT, x -> x * 2);
        SyncTable.SyncAction<ValueCodec.Unit> reset = menu.action("reset_charge", ValueCodec.NONE, unit -> machine.charge.set(0));
        FluidSlots.Binding tank = FluidSlots.declare(menu, "tank", machine.tank);
        List<Slot> slots = List.of(menu.slot(machine, DemoMachineEntity.INPUT), menu.slot(machine, DemoMachineEntity.OUTPUT));
        menu.playerInventory();
        menu.state(new Block(machine, twice, reset, tank, slots));
    });

    static final EntityFields.Key<Integer> PETS = EntityFields.declare("lamiaui", "demo_pets", Codec.INT, 0).saved().synced();

    static final Uis.Ui<Uis.EntityContext> ENTITY = Uis.entity("lamiaui:demo_entity", (context, menu) -> {
        FieldValue<Integer> pets = context.entity() == null ? null : PETS.of(context.entity());
        menu.state(new Pet(pets, menu.action("pet", ValueCodec.NONE, unit -> pets.set(pets.get() + 1))));
    });

    static final Uis.Ui<Uis.ItemContext> ITEM = Uis.item("lamiaui:demo_item", (context, menu) -> menu.state(new Simple(
            menu.request("describe", ValueCodec.NONE, ValueCodec.STRING, unit -> context.stack().getHoverName().getString()))));

    static final Uis.Ui<Uis.PlayerContext> PLAYER = Uis.player("lamiaui:demo_player", (context, menu) -> menu.state(new Simple(
            menu.request("describe", ValueCodec.NONE, ValueCodec.STRING, unit -> "Hello " + context.player().getName().getString()))));

    private DemoUis() {}

    /** Loads the class, registering the UIs, and declares the command; called while mods construct. */
    static void init() {
        CompatCommands.server(dispatcher -> dispatcher.register(Commands.literal("lamiaui_demo")
                .then(Commands.literal("block").then(Commands.argument("pos", BlockPosArgument.blockPos()).executes(ctx -> {
                    Uis.open(ctx.getSource().getPlayerOrException(), BLOCK, BlockPosArgument.getLoadedBlockPos(ctx, "pos"));
                    return 1;
                })))
                .then(Commands.literal("entity").then(Commands.argument("target", EntityArgument.entity()).executes(ctx -> {
                    Uis.open(ctx.getSource().getPlayerOrException(), ENTITY, EntityArgument.getEntity(ctx, "target"));
                    return 1;
                })))
                .then(Commands.literal("item").executes(ctx -> {
                    Uis.open(ctx.getSource().getPlayerOrException(), ITEM, InteractionHand.MAIN_HAND);
                    return 1;
                }))
                .then(Commands.literal("player").then(Commands.argument("title", StringArgumentType.greedyString()).executes(ctx -> {
                    Uis.open(ctx.getSource().getPlayerOrException(), PLAYER, Component.literal(StringArgumentType.getString(ctx, "title")));
                    return 1;
                })))));
    }
}
