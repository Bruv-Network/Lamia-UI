package dev.lamia.ui.menu;

import dev.golem.core.data.Tags;
import dev.golem.core.gui.Menus;
import dev.golem.core.registry.DeferredRegister;
import dev.golem.core.registry.Registrar;
import dev.golem.core.registry.RegistryObject;
import dev.lamia.ui.LamiaUI;
import java.util.HashMap;
import java.util.Map;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.MenuProvider;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.MenuType;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.BlockEntity;

/**
 * Container UIs without a menu class each: one for a block, one for an entity, one for the item in a hand, one for the
 * player alone.
 * Register a UI while the mod constructs with its id and a {@link Declaration}, which runs on both sides and declares
 * the menu's values, actions, requests and slots; open it on the server with {@link Ui#open}; build its tree on the
 * client with {@code UiScreens.register}. All of them share one menu type, opened with the UI's id and target.
 */
public final class Uis {

    /** What a UI's declaration knows about where it was opened. */
    public sealed interface Context permits BlockContext, EntityContext, ItemContext, PlayerContext {
        Player player();
    }

    /** A UI on the block at {@code pos}; {@code blockEntity} is null when the block has none. */
    public record BlockContext(Player player, Level level, BlockPos pos, BlockEntity blockEntity) implements Context {}

    /** A UI on {@code entity}; it closes when the entity is gone or out of reach. Null on a client that lost it. */
    public record EntityContext(Player player, Entity entity) implements Context {}

    /** A UI for the stack in {@code hand}; it closes when the hand no longer holds that item. */
    public record ItemContext(Player player, InteractionHand hand, ItemStack stack) implements Context {}

    /** A UI that belongs to nothing but the player: a command's, a key's. */
    public record PlayerContext(Player player) implements Context {}

    /** Declares a UI's menu on both sides, in the same order. */
    @FunctionalInterface
    public interface Declaration<C extends Context> {
        void declare(C context, UiMenu menu);
    }

    /** A registered UI. */
    public static final class Ui<C extends Context> {
        final String id;
        final Class<C> context;
        final Declaration<C> declaration;

        private Ui(String id, Class<C> context, Declaration<C> declaration) {
            this.id = id;
            this.context = context;
            this.declaration = declaration;
        }

        public String id() {
            return id;
        }

        void declare(Context context, UiMenu menu) {
            declaration.declare(this.context.cast(context), menu);
        }
    }

    private static final Map<String, Ui<?>> UIS = new HashMap<>();
    private static final Registrar REG = Registrar.of(DeferredRegister.createMenuTypes(LamiaUI.MOD_ID));
    public static final RegistryObject<MenuType<UiMenu>> MENU = REG.menu("ui", () -> Menus.typeWithTag(UiMenu::client));

    private Uis() {}

    /** Loading the class fills the register. */
    public static void init() {}

    public static Ui<BlockContext> block(String id, Declaration<BlockContext> declaration) {
        return register(new Ui<>(id, BlockContext.class, declaration));
    }

    public static Ui<EntityContext> entity(String id, Declaration<EntityContext> declaration) {
        return register(new Ui<>(id, EntityContext.class, declaration));
    }

    public static Ui<ItemContext> item(String id, Declaration<ItemContext> declaration) {
        return register(new Ui<>(id, ItemContext.class, declaration));
    }

    public static Ui<PlayerContext> player(String id, Declaration<PlayerContext> declaration) {
        return register(new Ui<>(id, PlayerContext.class, declaration));
    }

    private static synchronized <C extends Context> Ui<C> register(Ui<C> ui) {
        if (UIS.putIfAbsent(ui.id, ui) != null) throw new IllegalArgumentException("UI " + ui.id + " is registered twice");
        return ui;
    }

    static Ui<?> get(String id) {
        Ui<?> ui = UIS.get(id);
        if (ui == null) throw new IllegalArgumentException("no UI registered as " + id);
        return ui;
    }

    /** Opens {@code ui} on the block at {@code pos}, titled with the block's name. */
    public static void open(ServerPlayer player, Ui<BlockContext> ui, BlockPos pos) {
        Level level = player.level();
        BlockContext context = new BlockContext(player, level, pos, level.getBlockEntity(pos));
        CompoundTag data = tag(ui);
        data.putLong("pos", pos.asLong());
        open(player, ui, context, data, level.getBlockState(pos).getBlock().getName());
    }

    /** Opens {@code ui} on {@code entity}, titled with its name. */
    public static void open(ServerPlayer player, Ui<EntityContext> ui, Entity entity) {
        CompoundTag data = tag(ui);
        data.putInt("entity", entity.getId());
        open(player, ui, new EntityContext(player, entity), data, entity.getDisplayName());
    }

    /** Opens {@code ui} for the stack in {@code hand}, titled with its name. */
    public static void open(ServerPlayer player, Ui<ItemContext> ui, InteractionHand hand) {
        ItemStack stack = player.getItemInHand(hand);
        CompoundTag data = tag(ui);
        data.putBoolean("offhand", hand == InteractionHand.OFF_HAND);
        open(player, ui, new ItemContext(player, hand, stack), data, stack.getHoverName());
    }

    /** Opens {@code ui} for the player alone, titled {@code title}. */
    public static void open(ServerPlayer player, Ui<PlayerContext> ui, Component title) {
        open(player, ui, new PlayerContext(player), tag(ui), title);
    }

    private static CompoundTag tag(Ui<?> ui) {
        CompoundTag data = new CompoundTag();
        data.putString("ui", ui.id);
        return data;
    }

    private static void open(ServerPlayer player, Ui<?> ui, Context context, CompoundTag data, Component title) {
        Menus.openWithTag(player, new MenuProvider() {
            @Override
            public Component getDisplayName() {
                return title;
            }

            @Override
            public AbstractContainerMenu createMenu(int containerId, Inventory inventory, Player p) {
                return new UiMenu(containerId, inventory, ui, context);
            }
        }, data);
    }

    /** The context the client rebuilds from the opening tag. */
    static Context context(Ui<?> ui, Player player, CompoundTag data) {
        if (ui.context == BlockContext.class) {
            BlockPos pos = BlockPos.of(Tags.getLongOr(data, "pos", 0L));
            return new BlockContext(player, player.level(), pos, player.level().getBlockEntity(pos));
        }
        if (ui.context == EntityContext.class) {
            return new EntityContext(player, player.level().getEntity(Tags.getIntOr(data, "entity", -1)));
        }
        if (ui.context == ItemContext.class) {
            InteractionHand hand = Tags.getBooleanOr(data, "offhand", false) ? InteractionHand.OFF_HAND : InteractionHand.MAIN_HAND;
            return new ItemContext(player, hand, player.getItemInHand(hand));
        }
        return new PlayerContext(player);
    }
}
