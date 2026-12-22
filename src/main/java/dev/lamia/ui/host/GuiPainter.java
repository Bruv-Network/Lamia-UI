package dev.lamia.ui.host;

import dev.golem.core.gui.GuiDraw;
import dev.golem.core.render.GuiShapes;
import dev.lamia.ui.element.Canvas;
import dev.lamia.ui.paint.TextLine;
import dev.lamia.ui.style.Colors;
import java.util.Arrays;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.world.item.ItemStack;

/**
 * Paints through Golem Core, so one call shape renders the same on every node. Fills, text, textures, rounded shapes,
 * lines and arcs in a row share one {@link GuiShapes.Batch}, which draws the vanilla ones exactly as vanilla does; items,
 * canvases and clip changes, and {@link #flush}, draw it first.
 */
public final class GuiPainter implements ClientPainter {

    private final GuiGraphicsExtractor graphics;
    private final Font font;
    private final GuiShapes.Batch shapes;
    private float[] opacities = new float[8];
    private int opacityDepth;
    private float opacity = 1F;

    public GuiPainter(GuiGraphicsExtractor graphics, Font font) {
        this.graphics = graphics;
        this.font = font;
        this.shapes = GuiShapes.batch(graphics);
    }

    public GuiGraphicsExtractor graphics() {
        return graphics;
    }

    public Font font() {
        return font;
    }

    @Override
    public void item(ItemStack stack, int x, int y, boolean decorations) {
        flush();
        GuiDraw.item(graphics, stack, x, y);
        if (decorations) GuiDraw.itemDecorations(graphics, font, stack, x, y);
    }

    @Override
    public void gui(int x, int y, int width, int height, Canvas.Drawing drawing) {
        flush();
        drawing.draw(graphics, font, x, y, width, height);
    }

    @Override
    public void fill(int x0, int y0, int x1, int y1, int argb) {
        int color = Colors.multiplyAlpha(argb, opacity);
        if (Colors.alpha(color) == 0 || x1 <= x0 || y1 <= y0) return;
        shapes.fill(x0, y0, x1, y1, color);
    }

    @Override
    public void gradient(int x0, int y0, int x1, int y1, int top, int bottom) {
        if (x1 <= x0 || y1 <= y0) return;
        shapes.gradient(x0, y0, x1, y1, Colors.multiplyAlpha(top, opacity), Colors.multiplyAlpha(bottom, opacity));
    }

    @Override
    public void roundedRect(float x0, float y0, float x1, float y1, float[] radii, int top, int bottom, float strokeWidth,
                            int strokeColor) {
        shapes.roundedRect(x0, y0, x1, y1, radii, Colors.multiplyAlpha(top, opacity), Colors.multiplyAlpha(bottom, opacity),
                strokeWidth, Colors.multiplyAlpha(strokeColor, opacity));
    }

    @Override
    public void line(float x0, float y0, float x1, float y1, float width, boolean round, int argb) {
        shapes.line(x0, y0, x1, y1, width, round, Colors.multiplyAlpha(argb, opacity));
    }

    @Override
    public void arc(float cx, float cy, float outer, float inner, float start, float sweep, int argb) {
        shapes.arc(cx, cy, outer, inner, start, sweep, Colors.multiplyAlpha(argb, opacity));
    }

    @Override
    public void texture(String texture, int x, int y, int width, int height, float u, float v, float uw, float vh,
                        int texWidth, int texHeight, int tint) {
        if (width <= 0 || height <= 0) return;
        shapes.texture(texture, x, y, width, height, u / texWidth, v / texHeight, (u + uw) / texWidth, (v + vh) / texHeight,
                texWidth, texHeight, Colors.multiplyAlpha(tint, opacity));
    }

    /** Below alpha 4 vanilla's legacy text rule would draw the text opaque, so faded-out text is skipped instead. */
    @Override
    public void text(TextLine line, int x, int y, int argb, boolean shadow) {
        int color = Colors.multiplyAlpha(argb, opacity);
        if (Colors.alpha(color) < 4) return;
        ((FontLine) line).draw(shapes, font, x, y, color, shadow);
    }

    @Override
    public void pushClip(int x0, int y0, int x1, int y1) {
        flush();
        GuiDraw.pushClip(graphics, x0, y0, x1, y1);
    }

    @Override
    public void popClip() {
        flush();
        GuiDraw.popClip(graphics);
    }

    @Override
    public void flush() {
        shapes.end();
    }

    @Override
    public void pushTransform(float translateX, float translateY, float scale, float rotation, float pivotX, float pivotY) {
        GuiDraw.pushMatrix(graphics);
        GuiDraw.translate(graphics, translateX + pivotX, translateY + pivotY);
        if (rotation != 0F) GuiDraw.rotate(graphics, rotation);
        if (scale != 1F) GuiDraw.scale(graphics, scale, scale);
        GuiDraw.translate(graphics, -pivotX, -pivotY);
    }

    @Override
    public void popTransform() {
        GuiDraw.popMatrix(graphics);
    }

    @Override
    public void pushOpacity(float factor) {
        if (opacityDepth == opacities.length) opacities = Arrays.copyOf(opacities, opacityDepth * 2);
        opacities[opacityDepth++] = opacity;
        opacity *= factor;
    }

    @Override
    public void popOpacity() {
        opacity = opacities[--opacityDepth];
    }
}
