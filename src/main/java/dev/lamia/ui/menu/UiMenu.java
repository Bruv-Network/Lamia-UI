package dev.lamia.ui.menu;

import dev.golem.core.data.Tags;
import dev.golem.core.world.Compat;
import dev.golem.core.world.CompatSlot;
import dev.lamia.ui.sync.SyncTable;
import dev.lamia.ui.sync.ValueCodec;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;
import java.util.function.Function;
import java.util.function.Predicate;
import java.util.function.Supplier;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.Container;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;

/**
 * The menu of a {@link Uis} UI, filled by its declaration on both sides: values, actions, requests and slots, all open
 * to the declaration. Machine slots and the player's inventory shift-click into each other. It stays open while its
 * block or entity is within reach, its hand holds the same item, or always for a player UI, unless {@link #validWhile}
 * says less.
 */
public class UiMenu extends LamiaMenu {

    /** How far the player may stand from a block UI's block or an entity UI's entity, in blocks. */
    private static final double REACH = 8D;

    private final Uis.Ui<?> ui;
    private final Uis.Context context;
    private final Inventory inventory;
    private final List<Slot> machineSlots = new ArrayList<>();
    private final List<Slot> playerSlots = new ArrayList<>();
    private Predicate<Player> validWhile = player -> true;
    private Object state;

    UiMenu(int containerId, Inventory inventory, Uis.Ui<?> ui, Uis.Context context) {
        super(Uis.MENU.get(), containerId, inventory);
        this.ui = ui;
        this.context = context;
        this.inventory = inventory;
        ui.declare(context, this);
    }

    static UiMenu client(int containerId, Inventory inventory, CompoundTag data) {
        Uis.Ui<?> ui = Uis.get(Tags.getStringOr(data, "ui", ""));
        return new UiMenu(containerId, inventory, ui, Uis.context(ui, inventory.player, data));
    }

    public String uiId() {
        return ui.id();
    }

    public Uis.Context context() {
        return context;
    }

    /** Keeps what the declaration made (its values, actions, slots) for the screen's builder to read back. */
    public void state(Object state) {
        this.state = state;
    }

    /** The declaration's {@link #state(Object)}, as the type the builder knows it is. */
    @SuppressWarnings("unchecked")
    public <S> S state() {
        return (S) state;
    }

    @Override
    public <T> SyncTable.SyncedValue<T> value(String name, ValueCodec<T> codec, Supplier<T> source, T initial) {
        return super.value(name, codec, source, initial);
    }

    @Override
    public <T> SyncTable.SyncedValue<T> writable(String name, ValueCodec<T> codec, Supplier<T> source, Consumer<T> apply,
                                                 Predicate<T> accept, T initial) {
        return super.writable(name, codec, source, apply, accept, initial);
    }

    @Override
    public <A> SyncTable.SyncAction<A> action(String name, ValueCodec<A> codec, Consumer<A> handler) {
        return super.action(name, codec, handler);
    }

    @Override
    public <A, R> SyncTable.SyncRequest<A, R> request(String name, ValueCodec<A> codec, ValueCodec<R> resultCodec,
                                                     Function<A, R> handler) {
        return super.request(name, codec, resultCodec, handler);
    }

    /** A slot of the machine's container; the screen places it under an {@code ItemSlot}. */
    public Slot slot(Container container, int index) {
        return slot(new CompatSlot(container, index, 0, 0, CompatSlot.Section.CONTAINER));
    }

    /** A machine slot of the declaration's own kind (an output that refuses items, a filtered input). */
    public Slot slot(Slot slot) {
        addSlot(slot);
        machineSlots.add(slot);
        return slot;
    }

    /** The player's 36 inventory slots, main rows first, then the hotbar. */
    public List<Slot> playerInventory() {
        if (playerSlots.isEmpty()) {
            Compat.addPlayerInventory(slot -> {
                addSlot(slot);
                playerSlots.add(slot);
            }, inventory, 0, 0);
        }
        return List.copyOf(playerSlots);
    }

    /** Closes the UI as soon as {@code condition} fails, on top of the context's own rule. */
    public void validWhile(Predicate<Player> condition) {
        this.validWhile = condition;
    }

    @Override
    public boolean stillValid(Player player) {
        if (!validWhile.test(player)) return false;
        if (context instanceof Uis.BlockContext block) {
            return (block.blockEntity() == null || !block.blockEntity().isRemoved())
                    && player.distanceToSqr(block.pos().getX() + 0.5D, block.pos().getY() + 0.5D, block.pos().getZ() + 0.5D)
                    <= REACH * REACH;
        }
        if (context instanceof Uis.EntityContext target) {
            return target.entity() == null || target.entity().isAlive() && player.distanceToSqr(target.entity()) <= REACH * REACH;
        }
        if (context instanceof Uis.ItemContext item) return ItemStack.isSameItem(player.getItemInHand(item.hand()), item.stack());
        return true;
    }

    /** Machine slots move to the player's inventory; the inventory's move into the first machine slot that takes them. */
    @Override
    public ItemStack quickMoveStack(Player player, int index) {
        Slot slot = slots.get(index);
        if (!slot.hasItem()) return ItemStack.EMPTY;
        ItemStack stack = slot.getItem();
        ItemStack original = stack.copy();
        boolean moved;
        if (machineSlots.contains(slot)) {
            moved = !playerSlots.isEmpty() && moveItemStackTo(stack, playerSlots.get(0).index,
                    playerSlots.get(playerSlots.size() - 1).index + 1, true);
        } else {
            moved = false;
            for (Slot target : machineSlots) {
                if (target.mayPlace(stack) && moveItemStackTo(stack, target.index, target.index + 1, false)) {
                    moved = true;
                    if (stack.isEmpty()) break;
                }
            }
        }
        if (!moved) return ItemStack.EMPTY;
        if (stack.isEmpty()) slot.set(ItemStack.EMPTY);
        else slot.setChanged();
        return original;
    }
}
