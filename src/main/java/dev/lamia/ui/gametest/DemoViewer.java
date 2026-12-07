package dev.lamia.ui.gametest;

import dev.golem.core.viewer.Role;
import dev.golem.core.viewer.SlotLayout;
import dev.golem.core.viewer.ViewerCategory;
import dev.golem.core.viewer.ViewerPlugin;
import dev.golem.core.viewer.ViewerType;
import java.util.List;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

/**
 * The demo machine's one recipe for recipe viewers, given to them through Golem Core's {@code ViewerPlugins}: the demo
 * screen's progress bar is a click area for it.
 */
public final class DemoViewer implements ViewerPlugin {

    public static final DemoViewer INSTANCE = new DemoViewer();
    public static final ViewerType<Move> MACHINE = ViewerType.create("lamiaui", "demo_machine", Move.class);

    public record Move(ItemStack input, ItemStack output) {}

    private DemoViewer() {}

    @Override
    public void categories(Categories registration) {
        registration.add(new ViewerCategory<>(MACHINE, Component.translatable("container.lamiaui.demo_machine"),
                new ItemStack(DemoRegistry.MACHINE_ITEM.get()), 60, 20) {
            @Override
            public void setRecipe(SlotLayout builder, Move recipe) {
                builder.addSlot(Role.INPUT, 1, 1).addItemStack(recipe.input()).setStandardSlotBackground();
                builder.addSlot(Role.OUTPUT, 41, 1).addItemStack(recipe.output()).setStandardSlotBackground();
            }
        });
    }

    @Override
    public void recipes(Recipes registration) {
        registration.add(MACHINE, List.of(new Move(new ItemStack(Items.COBBLESTONE), new ItemStack(Items.COBBLESTONE))));
    }
}
