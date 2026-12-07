package dev.lamia.ui.element;

import dev.golem.core.gui.GuiDraw;
import dev.lamia.ui.engine.Element;
import dev.lamia.ui.host.GuiPainter;
import dev.lamia.ui.layout.Measure;
import dev.lamia.ui.paint.Painter;
import java.util.function.Supplier;
import net.minecraft.world.item.ItemStack;

/**
 * An item drawn at 16 px with its count and durability bar, not a slot: an icon on a button, a preview of a recipe
 * input. The stack is read each frame, so it may cycle or change with the machine.
 */
public class ItemView extends Element {

    private Supplier<ItemStack> stack;
    private boolean decorations = true;

    public ItemView(Supplier<ItemStack> stack) {
        super("item");
        this.stack = stack;
    }

    public ItemView(ItemStack stack) {
        this(() -> stack);
    }

    public ItemView stack(Supplier<ItemStack> stack) {
        this.stack = stack;
        return this;
    }

    public ItemView decorations(boolean decorations) {
        this.decorations = decorations;
        return this;
    }

    @Override
    protected Measure measure() {
        return (knownWidth, knownHeight, availableWidth, availableHeight) -> new Measure.Size(
                Float.isNaN(knownWidth) ? 16 : knownWidth, Float.isNaN(knownHeight) ? 16 : knownHeight);
    }

    @Override
    protected void paintContent(Painter painter, int x, int y, int width, int height) {
        ItemStack item = stack.get();
        if (item.isEmpty() || !(painter instanceof GuiPainter gui)) return;
        GuiDraw.item(gui.graphics(), item, x, y);
        if (decorations) GuiDraw.itemDecorations(gui.graphics(), gui.font(), item, x, y);
    }
}
