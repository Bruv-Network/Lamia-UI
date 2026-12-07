package dev.lamia.ui.host;

import dev.golem.core.Ids;
import dev.golem.core.gui.GuiDraw;
import dev.golem.core.render.GuiShapes;
import dev.lamia.ui.element.Canvas;
import dev.lamia.ui.paint.TextLine;
import dev.lamia.ui.style.Colors;
import java.util.ArrayDeque;
import java.util.Deque;
import java.util.HashMap;
import java.util.Map;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.resources.Identifier;
import net.minecraft.world.item.ItemStack;

/** Paints through Golem Core's {@link GuiDraw}, so one call shape renders the same on every node. */
public final class GuiPainter implements ClientPainter {

    private static final Map<String, Identifier> TEXTURES = new HashMap<>();

    private final GuiGraphicsExtractor graphics;
    private final Font font;
    private final Deque<Float> opacities = new ArrayDeque<>();
    private float opacity = 1F;

    public GuiPainter(GuiGraphicsExtractor graphics, Font font) {
        this.graphics = graphics;
        this.font = font;
    }

    public GuiGraphicsExtractor graphics() {
        return graphics;
    }

    public Font font() {
        return font;
    }

    @Override
    public void item(ItemStack stack, int x, int y, boolean decorations) {
        GuiDraw.item(graphics, stack, x, y);
        if (decorations) GuiDraw.itemDecorations(graphics, font, stack, x, y);
    }

    @Override
    public void gui(int x, int y, int width, int height, Canvas.Drawing drawing) {
        drawing.draw(graphics, font, x, y, width, height);
    }

    @Override
    public void fill(int x0, int y0, int x1, int y1, int argb) {
        int color = Colors.multiplyAlpha(argb, opacity);
        if (Colors.alpha(color) == 0 || x1 <= x0 || y1 <= y0) return;
        GuiDraw.fill(graphics, x0, y0, x1, y1, color);
    }

    @Override
    public void gradient(int x0, int y0, int x1, int y1, int top, int bottom) {
        if (x1 <= x0 || y1 <= y0) return;
        GuiDraw.fillGradient(graphics, x0, y0, x1, y1, Colors.multiplyAlpha(top, opacity), Colors.multiplyAlpha(bottom, opacity));
    }

    @Override
    public void roundedRect(float x0, float y0, float x1, float y1, float[] radii, int top, int bottom, float strokeWidth,
                            int strokeColor) {
        GuiShapes.roundedRect(graphics, x0, y0, x1, y1, radii, Colors.multiplyAlpha(top, opacity),
                Colors.multiplyAlpha(bottom, opacity), strokeWidth, Colors.multiplyAlpha(strokeColor, opacity));
    }

    @Override
    public void texture(String texture, int x, int y, int width, int height, float u, float v, float uw, float vh,
                        int texWidth, int texHeight, int tint) {
        if (width <= 0 || height <= 0) return;
        Identifier id = TEXTURES.computeIfAbsent(texture, Ids::parse);
        GuiDraw.blitUv(graphics, id, x, y, width, height, u / texWidth, v / texHeight, (u + uw) / texWidth,
                (v + vh) / texHeight, texWidth, texHeight, false, Colors.multiplyAlpha(tint, opacity));
    }

    /** Below alpha 4 vanilla's legacy text rule would draw the text opaque, so faded-out text is skipped instead. */
    @Override
    public void text(TextLine line, int x, int y, int argb, boolean shadow) {
        int color = Colors.multiplyAlpha(argb, opacity);
        if (Colors.alpha(color) < 4) return;
        GuiDraw.text(graphics, font, ((FontLine) line).text(), x, y, color, shadow);
    }

    @Override
    public void pushClip(int x0, int y0, int x1, int y1) {
        GuiDraw.pushClip(graphics, x0, y0, x1, y1);
    }

    @Override
    public void popClip() {
        GuiDraw.popClip(graphics);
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
        opacities.push(opacity);
        opacity *= factor;
    }

    @Override
    public void popOpacity() {
        opacity = opacities.pop();
    }
}
