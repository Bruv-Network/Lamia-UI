import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import dev.golem.harness.api.*;

/**
 * Trees outside screens. The demo machine's world panel: drawn with its canvas and scene in offscreen textures, hovered
 * by the crosshair, its button clicked with the use key (which no longer places the block in hand) and its list
 * scrolled with the wheel. Then the demo HUD (F9): its centre button clicked the same way. The screenshots are the
 * check for drawing and clipping; look at them.
 */
public class WorldPanels implements Scenario {

    private static final int Y = 100;

    public void run(Client c) throws Exception {
        c.waitInWorld(60_000);
        c.markLog();
        Fixtures.platform(c, 0, Y, 0, 6);
        c.cmd("fill -4 " + (Y + 1) + " -4 4 " + (Y + 5) + " 4 minecraft:air");
        Fixtures.setBlock(c, 0, Y + 1, 0, "lamiaui:demo_machine");
        Fixtures.giveOnly(c, "minecraft:stone", 1);
        c.teleport(0.5, Y + 1, -1.8);
        c.lookAt(0.5, Y + 1.5, 0.0);
        c.waitTicks(10);

        JsonObject panel = world(c).getAsJsonObject("panel");
        Expect.that(panel != null, "the demo panel was drawn: " + world(c));
        Expect.that(!panel.get("hovered").isJsonNull(), "the crosshair hovers the panel: " + panel);
        Expect.equal(0L, world(c).get("glyphs_dropped").getAsLong(), "every glyph's sheet is known");
        long offscreen = world(c).get("offscreen_drawn").getAsLong();
        c.waitTicks(5);
        Expect.that(world(c).get("offscreen_drawn").getAsLong() > offscreen, "the canvas and scene draw into textures every frame");
        c.screenshot("panel");

        look(c, panel, "count");
        long taken = world(c).get("use_taken").getAsLong();
        c.use(1);
        c.waitTicks(4);
        JsonObject clicked = world(c);
        Expect.equal(1, clicked.getAsJsonObject("panel").get("presses").getAsInt(), "the use key presses Count");
        Expect.equal(taken + 1, clicked.get("use_taken").getAsLong(), "the click was taken from vanilla");
        Expect.that(c.block(0, Y + 1, -1).toString().contains("air"), "no stone was placed: " + c.block(0, Y + 1, -1));
        c.screenshot("panel-pressed");

        look(c, panel, "rows");
        c.scroll(-3);
        c.waitTicks(4);
        float scroll = world(c).getAsJsonObject("panel").get("scroll").getAsFloat();
        Expect.that(scroll >= 20F, "the wheel scrolls the list: " + scroll);
        c.screenshot("panel-scrolled");

        c.lookAt(0.5, Y + 6, -8);
        c.waitTicks(4);
        Expect.that(world(c).getAsJsonObject("panel").get("hovered").isJsonNull(), "looking away leaves the panel");

        c.key("key.lamiaui.hud");
        c.waitTicks(4);
        JsonObject hud = world(c);
        Expect.that(hud.get("hud_shown").getAsBoolean(), "F9 shows the demo HUD");
        Expect.that(!hud.get("hud_hovered").isJsonNull() && hud.get("hud_hovered").getAsString().contains("hud-button"),
                "the crosshair is over the HUD button: " + hud);
        c.use(1);
        c.waitTicks(4);
        Expect.equal(1, world(c).get("hud_presses").getAsInt(), "the use key presses the HUD button");
        c.screenshot("hud");
        c.key("key.lamiaui.hud");
        c.waitTicks(2);
        Expect.logCleanSinceMark(c, "/(ERROR|FATAL)[]]");
    }

    private static void look(Client c, JsonObject panel, String id) throws Exception {
        JsonArray at = panel.getAsJsonObject("targets").getAsJsonArray(id);
        c.lookAt(at.get(0).getAsDouble(), at.get(1).getAsDouble(), at.get(2).getAsDouble());
        c.waitTicks(3);
    }

    private static JsonObject world(Client c) {
        return c.query("lamiaui_world", new JsonObject());
    }
}
