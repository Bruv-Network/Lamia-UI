package dev.lamia.ui.gametest;

import com.wf.gemrender.ui.Canvas;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;

/**
 * {@link Bench}'s shapes through GemRender's canvas, which records a pass into one vertex arena and draws it in as few
 * calls as textures and clips allow. 1.21.1 NeoForge only, so this root is written against that version.
 */
final class GemRenderBench implements Bench.Backend {

    @Override
    public String name() {
        return "gemrender";
    }

    @Override
    public void draw(GuiGraphics graphics, Font font, Bench.Shape shape, int count, int width, int height) {
        Canvas canvas = Canvas.shared().begin(graphics);
        for (int i = 0; i < count; i++) {
            int x = Bench.x(i, width), y = Bench.y(i, height), c = Bench.color(i);
            switch (shape) {
                case FILL -> canvas.fill(x, y, x + 8, y + 6, c);
                case ROUNDED -> canvas.roundRect(x, y, x + 10, y + 8, 3F, c);
                case LINE -> canvas.line(x, y, x + 10, y + 7, 1.5F, c);
                case ARC -> canvas.arc(x + 6, y + 6, 5F, 2F, Bench.angle(i), Bench.ARC_SWEEP, c);
                case TEXT -> canvas.text(Bench.TEXT, x, y, c, false);
                case MIXED -> {
                    canvas.roundRect(x, y, x + 20, y + 12, 3F, c);
                    canvas.text(Bench.TEXT, x + 2, y + 2, 0xFFFFFFFF, false);
                    canvas.line(x, y + 12, x + 20, y + 12, 1F, c);
                }
            }
        }
        canvas.end();
    }
}
