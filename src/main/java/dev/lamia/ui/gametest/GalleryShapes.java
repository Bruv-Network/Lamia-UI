package dev.lamia.ui.gametest;

import dev.lamia.ui.element.Canvas;
import dev.lamia.ui.engine.Element;
import dev.lamia.ui.engine.Observable;
import dev.lamia.ui.paint.Painter;
import java.util.function.Supplier;

/** Painter lines and arcs for the gallery and demo panel: a dial, a pie with a share over half, a moving graph. */
final class GalleryShapes {

    private static final float TAU = (float) (Math.PI * 2);
    /** The dial runs clockwise from lower left to lower right, three quarters of a turn. */
    private static final float DIAL_START = TAU * 3F / 8F, DIAL_SWEEP = TAU * 3F / 4F;
    private static final float[] SHARES = {0.55F, 0.2F, 0.15F, 0.1F};
    private static final int[] SHARE_COLOURS = {0xFF4FC3F7, 0xFFFFB74D, 0xFF81C784, 0xFFE57373};

    static final String PICTURE = "lamiaui:svg/gallery.svg";
    private static final float[] SOFT = {6F, 6F, 6F, 6F}, LEAF = {12F, 2F, 12F, 2F};

    private GalleryShapes() {}

    /**
     * What the painter draws beyond boxes, lines and arcs, over {@code cells} squares of the height: an SVG, dashes that
     * run, triangles and quads, a masked checkerboard, the same turned, and a mask in a mask.
     */
    static Canvas extras(int cells) {
        return new Canvas((painter, x, y, w, h) -> {
            float run = System.currentTimeMillis() % 60_000 / 100F;
            for (int i = 0; i < cells; i++) extra(painter, i, x + i * (h + 4), y, h, run);
        });
    }

    private static void extra(Painter painter, int which, int x, int y, int size, float run) {
        float right = x + size, bottom = y + size, half = size / 2F;
        switch (which) {
            case 0 -> painter.svg(PICTURE, x, y, size, size, 0xFFFFFFFF);
            case 1 -> {
                painter.dashed(x, y + 1F, right, y + 1F, 1.5F, size / 6F, size / 9F, run, 0xFFFFB74D);
                painter.dashed(right - 1F, y, right - 1F, bottom, 1.5F, size / 6F, size / 9F, run, 0xFFFFB74D);
                painter.dashed(x, bottom, right, y, 1.5F, size / 10F, size / 10F, -run, 0xFFE0E0E0);
            }
            case 2 -> {
                painter.triangle(x, bottom, x + half, y, right, bottom, 0xFF81C784);
                painter.triangle(x + half, y + half, x + half * 1.5F, bottom, x + half / 2F, bottom, 0xFF263238);
                painter.quad(right - half / 2F, y, right, y + half / 3F, right - half / 4F, y + half,
                        right - half * 0.8F, y + half / 2F, 0xFFE57373);
            }
            case 3 -> {
                painter.pushMask(x, y, right, bottom, SOFT);
                board(painter, x, y, size);
                painter.popMask();
            }
            case 4 -> {
                painter.pushTransform(0F, 0F, 0.75F, run / 20F, x + half, y + half);
                painter.pushMask(x, y, right, bottom, LEAF);
                board(painter, x, y, size);
                painter.popMask();
                painter.popTransform();
            }
            default -> {
                painter.pushMask(x, y, x + half, bottom, SOFT);
                painter.pushTransform(0F, 0F, 0.8F, 0F, x + half, y + half);
                painter.pushMask(x, y, right, bottom, new float[] {half, half, half, half});
                painter.fill(x, y, x + size, y + size, 0xFF3C44AA);
                painter.svg(PICTURE, x, y, size, size, 0xFFFFFFFF);
                painter.popMask();
                painter.popTransform();
                painter.fill(x, y, x + (int) half, y + 3, 0xFFFFD83D);
                painter.popMask();
            }
        }
    }

    /** Fills, a gradient, a disc and a line, so a mask cuts every kind of shape. */
    private static void board(Painter painter, int x, int y, int size) {
        int cell = Math.max(1, size / 4);
        painter.gradient(x, y, x + size, y + size, 0xFF3C44AA, 0xFFB02E26);
        for (int i = 0; i < 16; i++) {
            int left = x + i % 4 * cell, top = y + i / 4 * cell;
            if ((i + i / 4) % 2 == 0) painter.fill(left, top, left + cell, top + cell, 0x40FFFFFF);
        }
        painter.arc(x, y, size / 2F, 0F, 0F, TAU, 0xC0FFD83D);
        painter.line(x, y + size, x + size, y, 2F, false, 0xFFFFFFFF);
    }

    /** {@code level} runs from 0 to 4000 and drives the dial and the graph's phase. */
    static Element row(Observable<Long> level) {
        return new Element().addClass("vector-row").add(dial(() -> level.get() / 4000F).id("dial"),
                pie().addClass("pie"), graph(level).addClass("graph"));
    }

    /** A gauge for {@code value} from 0 to 1: track, value arc, eleven ticks, needle and hub. */
    static Canvas dial(Supplier<Float> value) {
        return new Canvas((painter, x, y, w, h) -> {
            float cx = x + w / 2F, cy = y + h / 2F, r = Math.min(w, h) / 2F - 1F, band = Math.max(2F, r / 5F);
            float fraction = Math.max(0F, Math.min(1F, value.get())), face = r - band - 1F;
            painter.arc(cx, cy, r, r - band, DIAL_START, DIAL_SWEEP, 0xFF3A3A3A);
            painter.arc(cx, cy, r, r - band, DIAL_START, DIAL_SWEEP * fraction, 0xFF4FC3F7);
            for (int i = 0; i <= 10; i++) {
                float a = DIAL_START + DIAL_SWEEP * i / 10F, cos = (float) Math.cos(a), sin = (float) Math.sin(a);
                float from = face - (i % 5 == 0 ? r / 4F : r / 8F);
                painter.line(cx + cos * from, cy + sin * from, cx + cos * face, cy + sin * face, 1F, false, 0xFFE0E0E0);
            }
            float a = DIAL_START + DIAL_SWEEP * fraction, reach = face - 1F;
            painter.line(cx, cy, cx + (float) Math.cos(a) * reach, cy + (float) Math.sin(a) * reach, 1.5F, true, 0xFFFF5252);
            painter.arc(cx, cy, Math.max(1.5F, r / 8F), 0F, 0F, TAU, 0xFFFFFFFF);
        });
    }

    private static Canvas pie() {
        return new Canvas((painter, x, y, w, h) -> {
            float cx = x + w / 2F, cy = y + h / 2F, r = Math.min(w, h) / 2F - 1F, start = -TAU / 4F;
            for (int i = 0; i < SHARES.length; i++) {
                painter.arc(cx, cy, r, 0F, start, SHARES[i] * TAU, SHARE_COLOURS[i]);
                start += SHARES[i] * TAU;
            }
        });
    }

    private static Canvas graph(Observable<Long> level) {
        return new Canvas((painter, x, y, w, h) -> {
            painter.roundedRect(x, y, x + w, y + h, new float[]{3F, 3F, 3F, 3F}, 0xFF202020, 0xFF202020, 1F, 0xFF555555);
            for (int i = 1; i < 4; i++) painter.line(x + 2F, y + h * i / 4F, x + w - 2F, y + h * i / 4F, 1F, false, 0x40FFFFFF);
            float[] xy = new float[64];
            float phase = level.get() / 400F;
            for (int i = 0; i < 32; i++) {
                float t = i / 31F;
                xy[i * 2] = x + 3F + t * (w - 6F);
                xy[i * 2 + 1] = y + h / 2F - (float) Math.sin(t * TAU * 1.5F + phase) * (h / 2F - 5F);
            }
            painter.polyline(xy, 1.5F, false, 0xFF81C784);
        });
    }
}
