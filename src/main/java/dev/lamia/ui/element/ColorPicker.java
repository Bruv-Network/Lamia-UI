package dev.lamia.ui.element;

import dev.lamia.ui.engine.Element;
import dev.lamia.ui.engine.EventType;
import dev.lamia.ui.engine.Observable;
import dev.lamia.ui.engine.PointerEvent;
import dev.lamia.ui.paint.Painter;
import java.util.Locale;
import java.util.function.BiConsumer;

/**
 * An ARGB colour chosen on a saturation and value square, a hue bar and an alpha bar, or typed as hex
 * ({@code RRGGBB} or {@code AARRGGBB}), with a {@code swatch} of the result. Press or drag on a bar to set it. The hue
 * is kept while the colour is grey, so dragging back out of grey returns to it.
 */
public class ColorPicker extends Element {

    /** Columns the square and bars are painted in; enough that the steps do not show at their usual size. */
    private static final int STEPS = 32;

    private final Observable<Integer> value;
    private final TextField hex = new TextField();
    private float hue, saturation, brightness, alpha;
    private boolean writing;

    public ColorPicker(int initial) {
        super("colorpicker");
        this.value = Observable.of(initial);
        Element square = area("square", this::paintSquare, (x, y) -> {
            saturation = x;
            brightness = 1F - y;
        });
        Element hueBar = area("hue", this::paintHue, (x, y) -> hue = y);
        Element alphaBar = area("alpha", this::paintAlpha, (x, y) -> alpha = x);
        Element swatch = new Element() {
            @Override
            protected void paintContent(Painter painter, int x, int y, int width, int height) {
                checkers(painter, x, y, width, height);
                painter.fill(x, y, x + width, y + height, value.get());
            }
        }.addClass("swatch");
        hex.maxLength(8).filter(text -> text.chars().allMatch(c -> Character.digit(c, 16) >= 0));
        hex.onSubmit(this::typed);
        add(new Element().addClass("picker-top").add(square, hueBar), alphaBar,
                new Element().addClass("picker-bottom").add(swatch, hex));
        bind(value, argb -> {
            if (!writing) read(argb);
            hex.value().set(String.format(Locale.ROOT, "%08X", argb));
        });
    }

    public Observable<Integer> value() {
        return value;
    }

    private Element area(String name, Painting painting, BiConsumer<Float, Float> set) {
        Element area = new Element() {
            @Override
            protected void paintContent(Painter painter, int x, int y, int width, int height) {
                painting.paint(painter, x, y, width, height);
            }
        }.addClass(name);
        area.on(EventType.POINTER_DOWN, e -> pick(area, e, set));
        area.on(EventType.DRAG, e -> pick(area, e, set));
        return area;
    }

    @FunctionalInterface
    private interface Painting {
        void paint(Painter painter, int x, int y, int width, int height);
    }

    private void pick(Element area, PointerEvent e, BiConsumer<Float, Float> set) {
        if (area.width() <= 0 || area.height() <= 0) return;
        set.accept(clamp((e.x() - area.x()) / area.width()), clamp((e.y() - area.y()) / area.height()));
        writing = true;
        value.set(write());
        writing = false;
        e.consume();
    }

    private void typed(String text) {
        if (text.length() != 6 && text.length() != 8) return;
        int argb = (int) Long.parseLong(text, 16);
        value.set(text.length() == 6 ? 0xFF000000 | argb : argb);
    }

    private void read(int argb) {
        float r = (argb >> 16 & 0xFF) / 255F, g = (argb >> 8 & 0xFF) / 255F, b = (argb & 0xFF) / 255F;
        float max = Math.max(r, Math.max(g, b)), min = Math.min(r, Math.min(g, b)), delta = max - min;
        if (delta > 0F) {
            float h = max == r ? (g - b) / delta : max == g ? 2F + (b - r) / delta : 4F + (r - g) / delta;
            hue = ((h / 6F) % 1F + 1F) % 1F;
        }
        saturation = max == 0F ? 0F : delta / max;
        brightness = max;
        alpha = (argb >>> 24) / 255F;
    }

    private int write() {
        return Math.round(alpha * 255F) << 24 | rgb(hue, saturation, brightness);
    }

    /** HSV, each 0 to 1, as {@code RRGGBB}. */
    static int rgb(float h, float s, float v) {
        float sector = h * 6F;
        int i = (int) Math.floor(sector) % 6;
        float f = sector - (float) Math.floor(sector), p = v * (1F - s), q = v * (1F - f * s), t = v * (1F - (1F - f) * s);
        float r, g, b;
        switch (i) {
            case 0 -> { r = v; g = t; b = p; }
            case 1 -> { r = q; g = v; b = p; }
            case 2 -> { r = p; g = v; b = t; }
            case 3 -> { r = p; g = q; b = v; }
            case 4 -> { r = t; g = p; b = v; }
            default -> { r = v; g = p; b = q; }
        }
        return Math.round(r * 255F) << 16 | Math.round(g * 255F) << 8 | Math.round(b * 255F);
    }

    private void paintSquare(Painter painter, int x, int y, int width, int height) {
        for (int i = 0; i < STEPS; i++) {
            int x0 = x + width * i / STEPS, x1 = x + width * (i + 1) / STEPS;
            painter.gradient(x0, y, x1, y + height, 0xFF000000 | rgb(hue, (i + 0.5F) / STEPS, 1F), 0xFF000000);
        }
        marker(painter, x + Math.round(saturation * width), y + Math.round((1F - brightness) * height));
    }

    private void paintHue(Painter painter, int x, int y, int width, int height) {
        for (int i = 0; i < STEPS; i++) {
            int y0 = y + height * i / STEPS, y1 = y + height * (i + 1) / STEPS;
            painter.gradient(x, y0, x + width, y1, 0xFF000000 | rgb((float) i / STEPS, 1F, 1F),
                    0xFF000000 | rgb((float) (i + 1) / STEPS, 1F, 1F));
        }
        int my = y + Math.round(hue * height);
        painter.fill(x - 1, my - 1, x + width + 1, my + 1, 0xFFFFFFFF);
    }

    private void paintAlpha(Painter painter, int x, int y, int width, int height) {
        checkers(painter, x, y, width, height);
        int rgb = rgb(hue, saturation, brightness);
        for (int i = 0; i < STEPS; i++) {
            int x0 = x + width * i / STEPS, x1 = x + width * (i + 1) / STEPS;
            painter.fill(x0, y, x1, y + height, Math.round((i + 0.5F) / STEPS * 255F) << 24 | rgb);
        }
        int mx = x + Math.round(alpha * width);
        painter.fill(mx - 1, y - 1, mx + 1, y + height + 1, 0xFFFFFFFF);
    }

    private static void marker(Painter painter, int x, int y) {
        painter.fill(x - 2, y - 2, x + 3, y - 1, 0xFFFFFFFF);
        painter.fill(x - 2, y + 2, x + 3, y + 3, 0xFFFFFFFF);
        painter.fill(x - 2, y - 1, x - 1, y + 2, 0xFFFFFFFF);
        painter.fill(x + 2, y - 1, x + 3, y + 2, 0xFFFFFFFF);
    }

    /** The grey and white checks that show through a translucent colour. */
    private static void checkers(Painter painter, int x, int y, int width, int height) {
        for (int cy = 0; cy < height; cy += 4) {
            for (int cx = 0; cx < width; cx += 4) {
                int color = (cx / 4 + cy / 4) % 2 == 0 ? 0xFFC0C0C0 : 0xFFFFFFFF;
                painter.fill(x + cx, y + cy, x + Math.min(width, cx + 4), y + Math.min(height, cy + 4), color);
            }
        }
    }

    private static float clamp(float value) {
        return Math.max(0F, Math.min(1F, value));
    }

    /** The hex text field, for a label beside it. */
    public TextField hexField() {
        return hex;
    }
}
