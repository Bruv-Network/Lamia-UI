package dev.lamia.ui.element;

import dev.lamia.ui.engine.Element;
import dev.lamia.ui.host.ClientPainter;
import dev.lamia.ui.paint.Painter;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;

/**
 * Free drawing inside the content box, for content no element models, such as a globe or a dial. A {@link Painting}
 * draws with the painter's shapes, which a world panel draws as geometry; a {@link Drawing} draws with vanilla's GUI
 * graphics, which a world panel renders to a texture first. Clipping and transforms from ancestors are already
 * applied. Input arrives through ordinary listeners.
 */
public class Canvas extends Element {

    @FunctionalInterface
    public interface Drawing {
        void draw(GuiGraphicsExtractor graphics, Font font, int x, int y, int width, int height);
    }

    @FunctionalInterface
    public interface Painting {
        void paint(Painter painter, int x, int y, int width, int height);
    }

    private final Painting painting;

    public Canvas(Drawing drawing) {
        this((painter, x, y, width, height) -> {
            if (painter instanceof ClientPainter client) client.gui(x, y, width, height, drawing);
        });
    }

    public Canvas(Painting painting) {
        super("canvas");
        this.painting = painting;
    }

    @Override
    protected boolean observesPlacement() {
        return getClass() != Canvas.class;
    }

    @Override
    protected void paintContent(Painter painter, int x, int y, int width, int height) {
        painting.paint(painter, x, y, width, height);
    }
}
