package dev.lamia.ui.gametest;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import com.mojang.blaze3d.platform.InputConstants;
import dev.golem.core.client.ClientRegistrations;
import dev.golem.core.client.ClientTicks;
import dev.golem.core.client.KeyMappings;
import dev.golem.core.client.UseInput;
import dev.golem.core.harness.HarnessQueryRegistry;
import dev.golem.core.render.GuiShapes;
import dev.golem.core.render.OffscreenGui;
import dev.golem.core.render.TextQuads;
import dev.lamia.ui.LamiaUI;
import dev.lamia.ui.element.Button;
import dev.lamia.ui.element.Label;
import dev.lamia.ui.engine.Element;
import dev.lamia.ui.engine.Observable;
import dev.lamia.ui.host.LamiaHud;
import dev.lamia.ui.host.WorldPanel;
import net.minecraft.network.chat.Component;
import net.minecraft.world.phys.Vec3;

/**
 * Trees outside screens for development and harness runs: a HUD (F9 shows it) with a button under the crosshair, and
 * the demo machine's world panel. The {@code lamiaui_world} query reports both.
 */
final class DemoHud {

    private static final Observable<Integer> PRESSES = Observable.of(0);
    private static boolean shown;
    private static LamiaHud hud;

    private DemoHud() {}

    static void register(Observable<Component> ticks) {
        KeyMappings.Mapping key = KeyMappings.register(LamiaUI.MOD_ID, "key.lamiaui.hud", InputConstants.KEY_F9, "dev");
        ClientTicks.onEndTick(() -> {
            while (key.consumeClick()) shown = !shown;
        });
        hud = LamiaHud.add(LamiaUI.MOD_ID, "demo_hud", () -> tree(ticks)).stylesheet("lamiaui:demo_hud").shownWhen(() -> shown);
        ClientRegistrations.renderers(r -> r.blockEntity(DemoRegistry.MACHINE_ENTITY.get(), context -> new DemoPanel.Renderer()));
        HarnessQueryRegistry.register("lamiaui_world", (minecraft, params) -> query());
    }

    private static Element tree(Observable<Component> ticks) {
        Element info = new Element().addClass("panel", "hud-info").add(new Label("Lamia HUD").addClass("title"),
                new Label("").bindText(ticks), new Element().addClass("hud-pill"));
        Element centre = new Element().addClass("hud-centre").add(
                new Button("HUD button", () -> PRESSES.set(PRESSES.get() + 1)).id("hud-button"),
                new Label("").bindText(PRESSES.map(n -> Component.literal("HUD presses " + n))).addClass("hud-count"));
        return new Element().addClass("hud-root").add(info, centre);
    }

    private static JsonObject query() {
        JsonObject out = new JsonObject();
        out.addProperty("hud_shown", hud.isShown());
        out.addProperty("hud_presses", PRESSES.get());
        Element hovered = hud.isShown() ? hud.ui().input().hovered() : null;
        out.addProperty("hud_hovered", hovered == null ? null : hovered.toString());
        out.addProperty("use_taken", UseInput.consumedClicks());
        out.addProperty("glyphs_dropped", TextQuads.dropped());
        out.addProperty("shape_draws", GuiShapes.draws());
        out.addProperty("offscreen_drawn", OffscreenGui.drawn());
        DemoPanel demo = DemoPanel.any();
        if (demo == null) return out;
        WorldPanel panel = demo.panel;
        JsonObject world = new JsonObject();
        world.addProperty("presses", demo.presses.get());
        world.addProperty("scroll", demo.list.scroll());
        Element over = panel.ui().input().hovered();
        world.addProperty("hovered", over == null ? null : over.toString());
        JsonObject targets = new JsonObject();
        for (String id : new String[]{"count", "rows", "canvas"}) {
            Element element = find(panel.ui().root(), id);
            if (element == null) continue;
            Vec3 at = panel.worldPoint(element.x() + element.width() / 2F, element.y() + element.height() / 2F);
            JsonArray xyz = new JsonArray();
            xyz.add(at.x);
            xyz.add(at.y);
            xyz.add(at.z);
            targets.add(id, xyz);
        }
        world.add("targets", targets);
        out.add("panel", world);
        return out;
    }

    private static Element find(Element element, String id) {
        if (id.equals(element.id())) return element;
        for (Element child : element.children()) {
            Element found = find(child, id);
            if (found != null) return found;
        }
        return null;
    }
}
