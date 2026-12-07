package dev.lamia.ui.element;

import dev.lamia.ui.engine.Element;
import java.util.List;
import net.minecraft.world.inventory.Slot;

/**
 * Where a menu slot goes. The element draws the slot's background; the container screen moves the real vanilla
 * slot under it each frame, so vanilla draws the item, takes the clicks and drags, and recipe viewers see a slot.
 */
public class ItemSlot extends Element {

    private final Slot slot;

    public ItemSlot(Slot slot) {
        super("slot");
        this.slot = slot;
        passToHost(true);
    }

    public Slot slot() {
        return slot;
    }

    /** Slots in rows of {@code columns}, as an inventory grid; style it with {@code .slots}. */
    public static Element grid(List<Slot> slots, int columns) {
        Element grid = new Element().addClass("slots");
        grid.style("display: grid; grid-template-columns: repeat(" + columns + ", 18px)");
        for (Slot slot : slots) grid.add(new ItemSlot(slot));
        return grid;
    }
}
