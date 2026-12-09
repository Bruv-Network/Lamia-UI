package dev.lamia.ui.gametest;

import dev.lamia.ui.element.Canvas;
import dev.lamia.ui.engine.Element;
import dev.lamia.ui.engine.Observable;
import java.util.function.Supplier;

/** Painter lines and arcs for the gallery and demo panel: a dial, a pie with a share over half, a moving graph. */
final class GalleryShapes {

    private static final float TAU = (float) (Math.PI * 2);
    /** The dial runs clockwise from lower left to lower right, three quarters of a turn. */
    private static final float DIAL_START = TAU * 3F / 8F, DIAL_SWEEP = TAU * 3F / 4F;
    private static final float[] SHARES = {0.55F, 0.2F, 0.15F, 0.1F};
    private static final int[] SHARE_COLOURS = {0xFF4FC3F7, 0xFFFFB74D, 0xFF81C784, 0xFFE57373};

    private GalleryShapes() {}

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
