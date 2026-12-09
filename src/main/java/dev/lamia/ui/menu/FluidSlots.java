package dev.lamia.ui.menu;

import dev.golem.core.fluid.FluidCompat;
import dev.golem.core.fluid.FluidView;
import dev.golem.core.world.ItemStacks;
import dev.lamia.ui.sync.SyncTable;
import dev.lamia.ui.sync.ValueCodec;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.material.Fluid;
import net.minecraft.world.level.material.Fluids;

/**
 * A machine tank the player fills and empties with whatever fluid container is on the cursor, as with a slot: a
 * bucket, a bottle, any item with a fluid handler. Declare it in a {@link UiMenu}; the client's {@code FluidSlot} shows
 * it and sends the click. The server moves fluid only as both the tank and the container allow.
 */
public final class FluidSlots {

    /** The machine's side: what it holds and how it takes and gives fluid, in mB. */
    public interface Tank {
        FluidAmount contents();

        long capacity();

        long fill(Fluid fluid, long mb, boolean simulate);

        long drain(long mb, boolean simulate);
    }

    /** What the client binds to: the synced contents, the click, the capacity. */
    public record Binding(SyncTable.SyncedValue<FluidAmount> contents, SyncTable.SyncAction<ValueCodec.Unit> click, long capacity) {}

    private FluidSlots() {}

    public static Binding declare(UiMenu menu, String name, Tank tank) {
        SyncTable.SyncedValue<FluidAmount> contents = menu.value(name, FluidAmount.CODEC, tank::contents, FluidAmount.EMPTY);
        SyncTable.SyncAction<ValueCodec.Unit> click = menu.action(name + "_click", ValueCodec.NONE, unit -> click(menu, tank));
        return new Binding(contents, click, tank.capacity());
    }

    /** Empties the carried container into the tank, or fills it from the tank when it holds nothing. */
    private static void click(UiMenu menu, Tank tank) {
        ItemStack carried = menu.getCarried();
        if (carried.isEmpty()) return;
        FluidView item = FluidCompat.findItem(ItemStacks.copyWithCount(carried, 1));
        if (item == null || item.tanks() == 0) return;
        Fluid held = item.fluid(0);
        if (held != Fluids.EMPTY && item.amount(0) > 0) {
            long moved = tank.fill(held, item.extract(held, item.amount(0), true), true);
            if (moved <= 0) return;
            tank.fill(held, item.extract(held, moved, false), false);
        } else {
            FluidAmount stored = tank.contents();
            if (stored.isEmpty()) return;
            long moved = item.insert(stored.fluid(), tank.drain(stored.mb(), true), true);
            if (moved <= 0) return;
            item.insert(stored.fluid(), tank.drain(moved, false), false);
        }
        replaceOne(menu, carried, item.container());
    }

    private static void replaceOne(UiMenu menu, ItemStack carried, ItemStack result) {
        if (carried.getCount() == 1) {
            menu.setCarried(result);
            return;
        }
        carried.shrink(1);
        ItemStacks.giveOrDrop(menu.player(), result);
    }
}
