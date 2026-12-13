package dev.lamia.ui.gametest;

import dev.golem.core.world.Compat;
import dev.golem.core.world.CompatSlot;
import dev.lamia.ui.menu.FluidAmount;
import dev.lamia.ui.menu.LamiaMenu;
import dev.lamia.ui.sync.SyncTable;
import dev.lamia.ui.sync.ValueCodec;
import net.minecraft.core.BlockPos;
import net.minecraft.world.Container;
import net.minecraft.world.SimpleContainer;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.ContainerLevelAccess;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.material.Fluids;

/**
 * The demo machine's menu: two machine slots and the player inventory, progress and running synced from the server
 * with a water tank and stored energy that follow the progress, speed set by the player within 1..10, a name of up to
 * 16 characters, and toggle and reset actions. Slot positions are placeholders; the screen lays them out.
 */
public class DemoMenu extends LamiaMenu {

    static final int MACHINE_SLOTS = 2;
    static final long TANK = 4000, ENERGY = 50_000;

    private final DemoMachineEntity machine;
    private final ContainerLevelAccess access;
    final SyncTable.SyncedValue<Integer> progress;
    final SyncTable.SyncedValue<Integer> speed;
    final SyncTable.SyncedValue<Boolean> running;
    final SyncTable.SyncedValue<FluidAmount> tank;
    final SyncTable.SyncedValue<Long> energy;
    final SyncTable.SyncedValue<String> name;
    final SyncTable.SyncAction<ValueCodec.Unit> toggle;
    final SyncTable.SyncAction<ValueCodec.Unit> reset;

    /** Client side, from the position the server sent. */
    public DemoMenu(int containerId, Inventory inventory, BlockPos pos) {
        this(containerId, inventory, null, ContainerLevelAccess.create(inventory.player.level(), pos));
    }

    /** Server side. */
    public DemoMenu(int containerId, Inventory inventory, DemoMachineEntity machine) {
        this(containerId, inventory, machine, ContainerLevelAccess.create(machine.getLevel(), machine.getBlockPos()));
    }

    private DemoMenu(int containerId, Inventory inventory, DemoMachineEntity machine, ContainerLevelAccess access) {
        super(DemoRegistry.MENU.get(), containerId, inventory);
        this.machine = machine;
        this.access = access;
        Container slots = machine != null ? machine : new SimpleContainer(MACHINE_SLOTS);
        addSlot(new CompatSlot(slots, DemoMachineEntity.INPUT, 0, 0, CompatSlot.Section.INPUT));
        addSlot(new CompatSlot(slots, DemoMachineEntity.OUTPUT, 0, 0, CompatSlot.Section.RESULT) {
            @Override
            public boolean mayPlace(ItemStack stack) {
                return false;
            }
        });
        Compat.addPlayerInventory(this::addSlot, inventory, 0, 0);

        progress = value("progress", ValueCodec.INT, () -> machine.progress, 0);
        speed = writable("speed", ValueCodec.INT, () -> machine.speed, v -> machine.speed = v,
                v -> v >= DemoMachineEntity.MIN_SPEED && v <= DemoMachineEntity.MAX_SPEED, 2);
        running = value("running", ValueCodec.BOOL, () -> machine.running, true);
        tank = value("tank", FluidAmount.CODEC,
                () -> new FluidAmount(Fluids.WATER, TANK * machine.progress / DemoMachineEntity.MAX_PROGRESS), FluidAmount.EMPTY);
        energy = value("energy", ValueCodec.LONG, () -> (long) ENERGY * (DemoMachineEntity.MAX_PROGRESS - machine.progress)
                / DemoMachineEntity.MAX_PROGRESS, 0L);
        name = writable("name", ValueCodec.STRING, () -> machine.name, v -> machine.name = v, v -> v.length() <= 16, "");
        toggle = action("toggle", ValueCodec.NONE, unit -> machine.toggle());
        reset = action("reset", ValueCodec.NONE, unit -> machine.reset());
    }

    @Override
    public boolean stillValid(Player player) {
        return stillValid(access, player, DemoRegistry.MACHINE.get());
    }

    /** Shift-click: machine slots to the player inventory, the inventory into the input slot. */
    @Override
    public ItemStack quickMoveStack(Player player, int index) {
        Slot slot = slots.get(index);
        if (!slot.hasItem()) return ItemStack.EMPTY;
        ItemStack stack = slot.getItem();
        ItemStack original = stack.copy();
        boolean moved = index < MACHINE_SLOTS
                ? moveItemStackTo(stack, MACHINE_SLOTS, slots.size(), true)
                : moveItemStackTo(stack, DemoMachineEntity.INPUT, DemoMachineEntity.INPUT + 1, false);
        if (!moved) return ItemStack.EMPTY;
        if (stack.isEmpty()) slot.set(ItemStack.EMPTY);
        else slot.setChanged();
        return original;
    }
}
