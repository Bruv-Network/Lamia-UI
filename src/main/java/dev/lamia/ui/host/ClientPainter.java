package dev.lamia.ui.host;

import dev.lamia.ui.element.Canvas;
import dev.lamia.ui.paint.Painter;
import net.minecraft.world.item.ItemStack;

/**
 * A painter that can also draw what only the game can: items, and free drawing with vanilla's GUI graphics. On a
 * screen both go straight to the GUI; in the world, items become models and GUI drawing is rendered to a texture.
 */
public interface ClientPainter extends Painter {

    void item(ItemStack stack, int x, int y, boolean decorations);

    /** Runs {@code drawing} for the box {@code x, y, width, height} in this painter's coordinates. */
    void gui(int x, int y, int width, int height, Canvas.Drawing drawing);
}
