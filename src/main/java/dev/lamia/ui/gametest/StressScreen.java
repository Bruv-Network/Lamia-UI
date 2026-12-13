package dev.lamia.ui.gametest;

import com.google.gson.JsonObject;
import dev.lamia.ui.LamiaUI;
import dev.lamia.ui.element.ScrollView;
import dev.lamia.ui.host.GuiPainter;
import dev.lamia.ui.host.LamiaScreen;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.network.chat.Component;

/**
 * One {@link Stress} case: drives its workload, then times what a Lamia screen does each frame, {@code update_ms} for
 * restyling, animation, layout and placement and {@code paint_ms} for painting into the GUI, with the frame interval,
 * render-thread allocation and layout passes. Medians and 90th percentiles over the measured frames.
 */
final class StressScreen extends LamiaScreen {

    static int warmup = 30, frames = 90;

    private final Stress.Case spec;
    private final List<Stress.Card> cards;
    private final ScrollView scroll;
    private final long[] update = new long[frames], paint = new long[frames], interval = new long[frames];
    private final long[] alloc = new long[frames], passes = new long[frames];
    private int frame;
    private long lastStart;
    private boolean done;

    StressScreen(Stress.Case spec) {
        this(spec, new ArrayList<>(), new ScrollView());
    }

    private StressScreen(Stress.Case spec, List<Stress.Card> cards, ScrollView scroll) {
        super(Component.literal("Lamia UI stress"), Stress.build(spec, cards, scroll));
        this.spec = spec;
        this.cards = cards;
        this.scroll = scroll;
        ui.stylesheet("lamiaui:stress");
    }

    @Override
    protected boolean menuBackground() {
        return false;
    }

    @Override
    protected void extractForegroundCompat(GuiGraphicsExtractor graphics, int mouseX, int mouseY, float partialTick) {
        drive();
        long allocStart = Bench.allocated(), layouts = ui.layoutPasses();
        long start = System.nanoTime();
        ui.update();
        long updated = System.nanoTime();
        GuiPainter painter = new GuiPainter(graphics, font);
        ui.paintTree(painter);
        ui.paintLayers(painter);
        long painted = System.nanoTime();
        int sample = frame - warmup;
        if (!done && sample >= 0) {
            update[sample] = updated - start;
            paint[sample] = painted - updated;
            interval[sample] = start - lastStart;
            alloc[sample] = Bench.allocated() - allocStart;
            passes[sample] = ui.layoutPasses() - layouts;
        }
        lastStart = start;
        if (!done && ++frame == warmup + frames) {
            done = true;
            Stress.finished(row());
        }
    }

    /** The workload's change for this frame, made before the timed update as a game's ticking would make it. */
    private void drive() {
        if (spec.has("ticking")) {
            for (int i = 0; i < cards.size(); i++) {
                double value = (frame * 0.01 + i * 0.1) % 1D;
                cards.get(i).progress().set(value);
                cards.get(i).title().set(Component.literal("Card " + i + " " + Math.round(value * 100) + "%"));
            }
        }
        if (spec.has("single") && !cards.isEmpty()) cards.get(0).title().set(Component.literal("Card 0 " + "|".repeat(frame % 12)));
        if (spec.has("hover")) {
            ui.input().pointerMove(frame * 7 % Math.max(1, width), frame * 3 % Math.max(1, height));
        } else {
            ui.input().pointerMove(-1, -1);
        }
        if (spec.has("scroll")) scroll.scrollTo((Math.sin(frame * 0.05) * 0.5 + 0.5) * scroll.maxScroll());
    }

    private JsonObject row() {
        JsonObject row = new JsonObject();
        row.addProperty("cards", spec.cards());
        row.addProperty("mode", spec.mode());
        row.addProperty("elements", ui.elementCount());
        row.addProperty("update_ms", BenchScreen.millis(BenchScreen.percentile(update, 0.5)));
        row.addProperty("update_p90_ms", BenchScreen.millis(BenchScreen.percentile(update, 0.9)));
        row.addProperty("paint_ms", BenchScreen.millis(BenchScreen.percentile(paint, 0.5)));
        row.addProperty("paint_p90_ms", BenchScreen.millis(BenchScreen.percentile(paint, 0.9)));
        row.addProperty("frame_ms", BenchScreen.millis(BenchScreen.percentile(interval, 0.5)));
        row.addProperty("alloc_kb", Math.round(Arrays.stream(alloc).average().orElse(0) / 102.4) / 10.0);
        row.addProperty("layouts", Math.round(Arrays.stream(passes).average().orElse(0) * 100) / 100.0);
        LamiaUI.LOG.info("LAMIA-STRESS {}", row);
        return row;
    }
}
