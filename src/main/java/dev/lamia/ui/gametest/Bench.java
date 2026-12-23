package dev.lamia.ui.gametest;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import com.sun.management.ThreadMXBean;
import dev.golem.core.harness.HarnessQueryRegistry;
import dev.lamia.ui.host.FontLine;
import dev.lamia.ui.host.GuiPainter;
import java.lang.management.ManagementFactory;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.network.chat.Component;
import net.minecraft.util.FormattedCharSequence;

/**
 * A draw benchmark: the same shapes at the same places through Lamia's painter and any other backend the dev client
 * carries (GemRender's canvas with {@code -Pbench=gemrender}). The query {@code lamiaui_bench} starts a run
 * ({@code start}, {@code counts}, {@code warmup}, {@code frames}, {@code shapes}, {@code backends}) and reports it.
 */
final class Bench {

    /** From {@code TRIANGLE} on only when asked for by name. */
    enum Shape { FILL, ROUNDED, LINE, ARC, TEXT, MIXED, TRIANGLE, DASHED, SVG, MASKED }

    /** Draws {@code count} of {@code shape} over a {@code width} by {@code height} screen, leaving nothing unsubmitted. */
    interface Backend {
        String name();

        void draw(GuiGraphicsExtractor graphics, Font font, Shape shape, int count, int width, int height);
    }

    static final String TEXT = "Bench 42";
    static final float ARC_SWEEP = 4.5F;
    private static final float[] RADII = {3F, 3F, 3F, 3F};
    private static final ThreadMXBean THREADS = (ThreadMXBean) ManagementFactory.getThreadMXBean();
    private static BenchScreen running;

    static final Backend LAMIA = new Backend() {
        @Override
        public String name() {
            return "lamia";
        }

        @Override
        public void draw(GuiGraphicsExtractor graphics, Font font, Shape shape, int count, int width, int height) {
            GuiPainter painter = new GuiPainter(graphics, font);
            FormattedCharSequence text = Component.literal(TEXT).getVisualOrderText();
            FontLine line = new FontLine(text, font.width(text));
            for (int i = 0; i < count; i++) {
                int x = x(i, width), y = y(i, height), c = color(i);
                switch (shape) {
                    case FILL -> painter.fill(x, y, x + 8, y + 6, c);
                    case ROUNDED -> painter.roundedRect(x, y, x + 10, y + 8, RADII, c, c, 0F, 0);
                    case LINE -> painter.line(x, y, x + 10, y + 7, 1.5F, false, c);
                    case ARC -> painter.arc(x + 6, y + 6, 6F, 4F, angle(i), ARC_SWEEP, c);
                    case TEXT -> painter.text(line, x, y, c, false);
                    case TRIANGLE -> painter.triangle(x, y + 8, x + 5, y, x + 10, y + 8, c);
                    case DASHED -> painter.dashed(x, y, x + 20, y + 7, 1.5F, 3F, 2F, 0F, c);
                    case SVG -> painter.svg(GalleryShapes.PICTURE, x, y, 16, 16, 0xFFFFFFFF);
                    case MASKED -> {
                        painter.pushMask(x, y, x + 10, y + 8, RADII);
                        painter.fill(x, y, x + 10, y + 8, c);
                        painter.popMask();
                    }
                    case MIXED -> {
                        painter.roundedRect(x, y, x + 20, y + 12, RADII, c, c, 0F, 0);
                        painter.text(line, x + 2, y + 2, 0xFFFFFFFF, false);
                        painter.line(x, y + 12, x + 20, y + 12, 1F, false, c);
                    }
                }
            }
            painter.flush();
        }
    };

    private Bench() {}

    static void register() {
        HarnessQueryRegistry.register("lamiaui_bench", Bench::query);
    }

    /** Item {@code i}'s top-left corner, scattered over the screen alike for every backend. */
    static int x(int i, int width) {
        return 2 + i * 53 % Math.max(1, width - 24);
    }

    static int y(int i, int height) {
        return 2 + i * 29 % Math.max(1, height - 16);
    }

    static int color(int i) {
        return 0xFF000000 | (i * 0x9E3779B9) >>> 8;
    }

    static float angle(int i) {
        return i * 0.7F;
    }

    static long allocated() {
        return THREADS.getCurrentThreadAllocatedBytes();
    }

    /** Lamia, then GemRender's canvas when this build carries it. */
    static List<Backend> backends() {
        List<Backend> out = new ArrayList<>(List.of(LAMIA));
        Class<?> gemrender;
        try {
            gemrender = Class.forName("dev.lamia.ui.gametest.GemRenderBench");
        } catch (ClassNotFoundException absent) {
            // Built without -Pbench=gemrender.
            return out;
        }
        try {
            out.add((Backend) gemrender.getDeclaredConstructor().newInstance());
        } catch (ReflectiveOperationException exception) {
            throw new IllegalStateException(exception);
        }
        return out;
    }

    private static JsonObject query(Minecraft minecraft, JsonObject params) {
        List<Backend> backends = backends();
        if (params.has("start")) {
            List<BenchScreen.Case> cases = new ArrayList<>();
            String counts = text(params, "counts", "500,2000"), only = text(params, "shapes", ""), from = text(params, "backends", "");
            for (Backend backend : backends) {
                if (!from.isEmpty() && !List.of(from.split(",")).contains(backend.name())) continue;
                for (String count : counts.split(",")) {
                    for (Shape shape : Shape.values()) {
                        String name = shape.name().toLowerCase(Locale.ROOT);
                        if (only.isEmpty() ? shape.compareTo(Shape.TRIANGLE) < 0 : List.of(only.split(",")).contains(name)) {
                            cases.add(new BenchScreen.Case(backend, shape, Integer.parseInt(count.trim())));
                        }
                    }
                }
            }
            running = new BenchScreen(cases, number(params, "warmup", 15), number(params, "frames", 45));
            minecraft.setScreen(running);
        }
        JsonObject out = new JsonObject();
        JsonArray names = new JsonArray();
        for (Backend backend : backends) names.add(backend.name());
        out.add("backends", names);
        out.addProperty("running", running != null && running.running());
        if (running != null) running.report(out);
        return out;
    }

    private static int number(JsonObject params, String key, int fallback) {
        return Integer.parseInt(text(params, key, String.valueOf(fallback)));
    }

    private static String text(JsonObject params, String key, String fallback) {
        return params.has(key) ? params.get(key).getAsString() : fallback;
    }
}
