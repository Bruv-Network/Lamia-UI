package dev.lamia.ui.element;

import dev.lamia.ui.engine.Element;
import dev.lamia.ui.host.GuiPainter;
import dev.lamia.ui.paint.Painter;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;

/**
 * Free drawing with vanilla's GUI graphics inside the content box, for content no element models, such as a
 * globe. Clipping and transforms from ancestors are already applied. Input arrives through ordinary listeners.
 */
public class Canvas extends Element {

    @FunctionalInterface
    public interface Drawing {
        void draw(GuiGraphicsExtractor graphics, Font font, int x, int y, int width, int height);
    }

    private final Drawing drawing;

    public Canvas(Drawing drawing) {
        super("canvas");
        this.drawing = drawing;
    }

    @Override
    protected void paintContent(Painter painter, int x, int y, int width, int height) {
        if (painter instanceof GuiPainter gui) drawing.draw(gui.graphics(), gui.font(), x, y, width, height);
    }
}
