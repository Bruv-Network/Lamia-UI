package dev.lamia.ui.gametest;

import com.mojang.serialization.Codec;
import dev.golem.core.data.BlockFields;
import dev.golem.core.data.CompatBlockEntity;
import dev.golem.core.data.DataIn;
import dev.golem.core.data.DataOut;
import dev.golem.core.data.Inventories;
import dev.golem.core.world.ItemStacks;
import dev.lamia.ui.menu.FluidAmount;
import dev.lamia.ui.menu.FluidSlots;
import net.minecraft.core.BlockPos;
import net.minecraft.core.NonNullList;
import net.minecraft.network.chat.Component;
import net.minecraft.world.Container;
import net.minecraft.world.ContainerHelper;
import net.minecraft.world.MenuProvider;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.material.Fluid;
import net.minecraft.world.level.material.Fluids;

/**
 * Moves one item from input to output each time progress fills. Progress grows by {@code speed} a tick while running,
 * so the screen has a server value, a player-set value and two actions to show. Charge and a water tank are declared
 * block fields, saved and synced by Golem Core, for the UI factory's demo.
 */
public class DemoMachineEntity extends CompatBlockEntity implements Container, MenuProvider {

    static final int INPUT = 0, OUTPUT = 1;
    static final int MAX_PROGRESS = 100, MIN_SPEED = 1, MAX_SPEED = 10;

    private final NonNullList<ItemStack> items = NonNullList.withSize(2, ItemStack.EMPTY);
    int progress;
    int speed = 2;
    boolean running = true;
    String name = "";
    final BlockFields.Field<Integer> charge = fields().add("charge", Codec.INT, 0).saved().synced();
    final BlockFields.Field<Long> water = fields().add("water", Codec.LONG, 0L).saved().synced();
    static final long TANK = 4000L;
    final FluidSlots.Tank tank = new FluidSlots.Tank() {
        @Override
        public FluidAmount contents() {
            return water.get() == 0L ? FluidAmount.EMPTY : new FluidAmount(Fluids.WATER, water.get());
        }

        @Override
        public long capacity() {
            return TANK;
        }

        @Override
        public long fill(Fluid fluid, long mb, boolean simulate) {
            long moved = fluid == Fluids.WATER ? Math.min(mb, TANK - water.get()) : 0L;
            if (!simulate) water.set(water.get() + moved);
            return moved;
        }

        @Override
        public long drain(long mb, boolean simulate) {
            long moved = Math.min(mb, water.get());
            if (!simulate) water.set(water.get() - moved);
            return moved;
        }
    };

    public DemoMachineEntity(BlockPos pos, BlockState state) {
        super(DemoRegistry.MACHINE_ENTITY.get(), pos, state);
    }

    public static void serverTick(Level level, BlockPos pos, BlockState state, DemoMachineEntity machine) {
        if (machine.running) machine.charge.set((machine.charge.get() + 1) % 1000);
        if (!machine.running || machine.items.get(INPUT).isEmpty()) return;
        machine.progress = Math.min(MAX_PROGRESS, machine.progress + machine.speed);
        if (machine.progress >= MAX_PROGRESS && machine.moveOne()) machine.progress = 0;
        machine.setChanged();
    }

    private boolean moveOne() {
        ItemStack input = items.get(INPUT), output = items.get(OUTPUT);
        if (!output.isEmpty() && (!ItemStacks.sameItemAndData(output, input) || output.getCount() >= output.getMaxStackSize())) {
            return false;
        }
        if (output.isEmpty()) items.set(OUTPUT, input.copyWithCount(1));
        else output.grow(1);
        input.shrink(1);
        return true;
    }

    void toggle() {
        running = !running;
        setChanged();
    }

    void reset() {
        progress = 0;
        setChanged();
    }

    @Override
    protected void saveData(DataOut out) {
        out.putInt("progress", progress);
        out.putInt("speed", speed);
        out.putBoolean("running", running);
        out.putString("name", name);
        Inventories.save(out, items, true);
    }

    @Override
    protected void loadData(DataIn in) {
        progress = in.getIntOr("progress", 0);
        speed = in.getIntOr("speed", 2);
        running = in.getBooleanOr("running", true);
        name = in.getStringOr("name", "");
        Inventories.load(in, items);
    }

    @Override
    public Component getDisplayName() {
        return Component.translatable("container.lamiaui.demo_machine");
    }

    @Override
    public AbstractContainerMenu createMenu(int containerId, Inventory inventory, Player player) {
        return new DemoMenu(containerId, inventory, this);
    }

    @Override
    public int getContainerSize() {
        return items.size();
    }

    @Override
    public boolean isEmpty() {
        return items.stream().allMatch(ItemStack::isEmpty);
    }

    @Override
    public ItemStack getItem(int slot) {
        return items.get(slot);
    }

    @Override
    public ItemStack removeItem(int slot, int amount) {
        ItemStack removed = ContainerHelper.removeItem(items, slot, amount);
        if (!removed.isEmpty()) setChanged();
        return removed;
    }

    @Override
    public ItemStack removeItemNoUpdate(int slot) {
        return ContainerHelper.takeItem(items, slot);
    }

    @Override
    public void setItem(int slot, ItemStack stack) {
        items.set(slot, stack);
        setChanged();
    }

    @Override
    public boolean stillValid(Player player) {
        return Container.stillValidBlockEntity(this, player);
    }

    @Override
    public void clearContent() {
        items.clear();
    }
}
