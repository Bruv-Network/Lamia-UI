package dev.lamia.ui.gametest;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import dev.golem.core.client.ClientTicks;
import dev.golem.core.harness.HarnessQueryRegistry;
import dev.lamia.ui.element.Button;
import dev.lamia.ui.element.ItemView;
import dev.lamia.ui.element.Label;
import dev.lamia.ui.element.ProgressBar;
import dev.lamia.ui.element.ScrollView;
import dev.lamia.ui.element.Slider;
import dev.lamia.ui.element.Toggle;
import dev.lamia.ui.engine.Element;
import dev.lamia.ui.engine.Observable;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

/**
 * A widget stress benchmark: a scrolling grid of cards built from Lamia's own controls, run under a set of workloads,
 * each a fresh screen. The query {@code lamiaui_stress} starts a run ({@code start}, {@code cards}, {@code modes},
 * {@code warmup}, {@code frames}) and reports it; {@link StressScreen} times each frame.
 */
final class Stress {

    /**
     * Workloads: {@code static}, {@code ticking} (every title and bar), {@code single} (one title), {@code animated},
     * {@code hover}, {@code scroll}, {@code all}.
     */
    record Case(int cards, String mode) {
        boolean has(String workload) {
            return mode.equals(workload) || mode.equals("all");
        }
    }

    /** One card's bindings, which the ticking workload writes each frame. */
    record Card(Observable<Component> title, Observable<Double> progress) {}

    private static final Item[] ITEMS = {Items.DIAMOND, Items.IRON_INGOT, Items.REDSTONE, Items.OAK_LOG, Items.FURNACE,
            Items.WATER_BUCKET, Items.GOLDEN_APPLE, Items.COMPASS};
    private static final Set<String> MODES = Set.of("static", "ticking", "single", "animated", "hover", "scroll", "all");

    private static List<Case> cases = List.of();
    private static int index;
    private static JsonArray results = new JsonArray();
    private static StressScreen next;

    private Stress() {}

    static void register() {
        HarnessQueryRegistry.register("lamiaui_stress", Stress::query);
        ClientTicks.onEndTick(() -> {
            if (next == null) return;
            Minecraft minecraft = Minecraft.getInstance();
            minecraft.setScreen(next);
            next = null;
        });
    }

    /** The grid for {@code spec}: cards in a wrapping scroll view, their bindings in {@code cards}. */
    static Element build(Case spec, List<Card> cards, ScrollView scroll) {
        scroll.content().addClass("grid");
        for (int i = 0; i < spec.cards(); i++) {
            Card card = new Card(Observable.of(Component.literal("Card " + i)), Observable.of(i % 10 / 10D));
            cards.add(card);
            scroll.content().add(card(i, spec.has("animated"), card));
        }
        return new Element().addClass("stress-root").add(scroll);
    }

    private static Element card(int i, boolean animated, Card card) {
        Element dot = new Element().addClass("dot"), spin = new Element().addClass("spin");
        if (animated) {
            dot.addClass("pulse");
            spin.addClass("spinning");
        }
        Observable<Double> progress = card.progress();
        return new Element().addClass("card").add(
                new Element().addClass("head").add(dot, new Label("").bindText(card.title()).addClass("title"), spin),
                new ProgressBar().bindFraction(progress),
                new Element().addClass("buttons").add(new Button("Run", () -> {}), new Toggle("On", i % 2 == 0)),
                new Slider(i % 10 / 10D, v -> Component.literal(Math.round(v * 100) + "%")),
                new Element().addClass("foot").add(new ItemView(new ItemStack(ITEMS[i % ITEMS.length])),
                        GalleryShapes.dial(() -> progress.get().floatValue()).addClass("dial"),
                        new Label("Line " + i + " wraps across the card").addClass("note")));
    }

    /** Called by a finished screen: keeps its row and queues the next case's screen. */
    static void finished(JsonObject row) {
        results.add(row);
        if (++index < cases.size()) next = new StressScreen(cases.get(index));
    }

    private static JsonObject query(Minecraft minecraft, JsonObject params) {
        if (params.has("start")) {
            List<Case> list = new ArrayList<>();
            String cards = params.has("cards") ? params.get("cards").getAsString() : "50,200";
            String modes = params.has("modes") ? params.get("modes").getAsString() : String.join(",", List.of(
                    "static", "ticking", "single", "animated", "hover", "scroll", "all"));
            for (String count : cards.split(",")) {
                for (String mode : modes.split(",")) {
                    if (!MODES.contains(mode.trim())) throw new IllegalArgumentException("no stress mode " + mode);
                    list.add(new Case(Integer.parseInt(count.trim()), mode.trim()));
                }
            }
            StressScreen.warmup = params.has("warmup") ? params.get("warmup").getAsInt() : 30;
            StressScreen.frames = params.has("frames") ? params.get("frames").getAsInt() : 90;
            cases = list;
            index = 0;
            results = new JsonArray();
            next = new StressScreen(cases.get(0));
        }
        JsonObject out = new JsonObject();
        out.addProperty("running", index < cases.size() && !cases.isEmpty());
        out.addProperty("case", index);
        out.addProperty("cases", cases.size());
        out.add("results", results);
        return out;
    }
}
