package dev.lamia.ui.gametest;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import dev.golem.core.gui.CompatScreen;
import dev.golem.core.gui.GuiDraw;
import dev.lamia.ui.LamiaUI;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.network.chat.Component;
import org.lwjgl.opengl.GL11;

/**
 * Runs {@link Bench}'s cases in turn and keeps medians: {@code cpu_ms} to record and submit, {@code total_ms} until the
 * GPU has finished (it waits for the GPU on both sides), render-thread allocation and the frame interval. From 1.21.11
 * the GUI draws after the screen, so only the frame interval holds the drawing there.
 */
final class BenchScreen extends CompatScreen {

    record Case(Bench.Backend backend, Bench.Shape shape, int count) {}

    private final List<Case> cases;
    private final int warmup, frames;
    private final long[] cpu, total, alloc, interval;
    private final JsonArray results = new JsonArray();
    private int index, frame;
    private long lastStart;

    BenchScreen(List<Case> cases, int warmup, int frames) {
        super(Component.literal("Lamia UI draw bench"));
        this.cases = cases;
        this.warmup = warmup;
        this.frames = frames;
        cpu = new long[frames];
        total = new long[frames];
        alloc = new long[frames];
        interval = new long[frames];
    }

    boolean running() {
        return index < cases.size();
    }

    void report(JsonObject out) {
        out.addProperty("case", index);
        out.addProperty("cases", cases.size());
        out.add("results", results);
    }

    @Override
    protected boolean menuBackground() {
        return false;
    }

    @Override
    protected void extractForegroundCompat(GuiGraphicsExtractor graphics, int mouseX, int mouseY, float partialTick) {
        if (!running()) {
            GuiDraw.text(graphics, font, "Bench done: " + results.size() + " cases", 4, 4, 0xFFFFFFFF, true);
            return;
        }
        Case c = cases.get(index);
        GL11.glFinish();
        long start = System.nanoTime(), allocStart = Bench.allocated();
        c.backend().draw(graphics, font, c.shape(), c.count(), width, height);
        long submitted = System.nanoTime(), allocEnd = Bench.allocated();
        GL11.glFinish();
        long finished = System.nanoTime();
        int sample = frame - warmup;
        if (sample >= 0) {
            cpu[sample] = submitted - start;
            total[sample] = finished - start;
            alloc[sample] = allocEnd - allocStart;
            interval[sample] = start - lastStart;
        }
        lastStart = start;
        if (++frame < warmup + frames) return;
        JsonObject row = new JsonObject();
        row.addProperty("backend", c.backend().name());
        row.addProperty("shape", c.shape().name().toLowerCase(Locale.ROOT));
        row.addProperty("count", c.count());
        row.addProperty("cpu_ms", millis(percentile(cpu, 0.5)));
        row.addProperty("cpu_p90_ms", millis(percentile(cpu, 0.9)));
        row.addProperty("total_ms", millis(percentile(total, 0.5)));
        row.addProperty("total_p90_ms", millis(percentile(total, 0.9)));
        row.addProperty("frame_ms", millis(percentile(interval, 0.5)));
        row.addProperty("alloc_kb", Math.round(Arrays.stream(alloc).average().orElse(0) / 102.4) / 10.0);
        results.add(row);
        LamiaUI.LOG.info("LAMIA-BENCH {}", row);
        index++;
        frame = 0;
    }

    static long percentile(long[] values, double at) {
        long[] sorted = values.clone();
        Arrays.sort(sorted);
        return sorted[Math.min(sorted.length - 1, (int) (at * sorted.length))];
    }

    static double millis(long nanos) {
        return Math.round(nanos / 1000.0) / 1000.0;
    }
}
