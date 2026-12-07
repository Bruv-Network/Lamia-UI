import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import dev.golem.harness.api.*;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Drives the demo machine's Lamia container screen like a player: vanilla slots sit under the Lamia slot elements,
 * items move by real clicks, server values reach the progress bar and button, actions and the client-writable speed
 * reach the server's block entity, and a finished item comes out by shift-click.
 */
public class DemoMachine implements Scenario {

    private static final int X = 0, Y = 101, Z = 2;
    private static final int INPUT = 0, OUTPUT = 1;

    public void run(Client c) throws Exception {
        c.markLog();
        Fixtures.platform(c, 0, 100, 0, 6);
        Fixtures.placeOnTop(c, "lamiaui:demo_machine", X, 100, Z);
        Expect.block(c, X, Y, Z, "lamiaui:demo_machine");
        Fixtures.give(c, "minecraft:cobblestone", 16);
        Fixtures.interact(c, X, Y, Z);
        c.waitScreen("DemoScreen", 5000);
        Expect.screenStaysOpen(c, "DemoScreen", 10);

        slotsSitUnderTheirElements(c);

        int stone = slotHolding(c, "minecraft:cobblestone");
        c.clickSlot(stone);
        c.clickSlot(INPUT);
        c.waitTicks(2);
        Expect.slotHolds(c, INPUT, "minecraft:cobblestone", 16);

        c.waitTicks(10);
        float bar = progressBar(c);
        Expect.that(bar > 0F && bar < 1F, "the synced progress bar moves: " + bar);
        float tank = nodeValue(c, "fluid");
        Expect.that(tank > 0F && tank < 1F, "the synced tank (a FluidAmount by registry name) follows the progress: " + tank);
        c.screenshot("running");

        name(c);

        c.clickWidget("Stop");
        c.waitTicks(5);
        Expect.that(!machineFlag(c, "running"), "the toggle action stops the server's machine");
        Expect.that(c.widget("Start") != null, "the button follows the synced running value");
        int stopped = machineInt(c, "progress");
        c.waitTicks(10);
        Expect.equal(stopped, machineInt(c, "progress"), "a stopped machine holds its progress");

        c.clickWidget("Reset");
        c.waitTicks(5);
        Expect.equal(0, machineInt(c, "progress"), "the reset action reaches the server");
        Expect.that(progressBar(c) == 0F, "and the bar follows");

        JsonObject slider = c.widget("Speed");
        c.click(slider.get("x").getAsInt() + slider.get("width").getAsInt() - 2, slider.get("center_y").getAsInt());
        c.waitTicks(5);
        Expect.equal(10, machineInt(c, "speed"), "the client-writable speed reaches the server");
        Expect.that(c.widget("Speed: 10") != null, "the slider shows the accepted speed");

        c.clickWidget("Start");
        c.waitTicks(40);
        JsonObject output = Expect.slotHolds(c, OUTPUT, "minecraft:cobblestone", -1);
        int made = output.get("count").getAsInt();
        Expect.that(made >= 2, "at speed 10 the machine finishes an item every 10 ticks: " + made);
        c.screenshot("output");

        c.clickWidget("Stop");
        c.waitTicks(5);
        c.slotClick(OUTPUT, 0, "QUICK_MOVE");
        c.waitTicks(2);
        Expect.slotEmpty(c, OUTPUT);

        c.key("escape");
        c.waitScreen("none", 5000);
        Expect.logCleanSinceMark(c, "/(ERROR|FATAL)[]]");
    }

    /**
     * The name field writes to the server; while it has focus, recipe-viewer hotkeys stay quiet. With a viewer
     * installed, 'u' over a stack opens its uses unless a text input has focus, so the same key is pressed both ways.
     */
    private static void name(Client c) {
        JsonObject mods = c.query("lamiaui", new JsonObject());
        // JEI, REI and EMI all open a stack's uses on 'u'.
        boolean jei = mods.get("jei").getAsBoolean() || mods.get("rei").getAsBoolean() || mods.get("emi").getAsBoolean();
        JsonObject stack = c.slot(INPUT);
        if (jei) {
            c.mouseMove(stack.get("x").getAsInt() + 8, stack.get("y").getAsInt() + 8);
            c.waitTicks(2);
            c.key("u");
            c.waitTicks(10);
            Expect.that(!c.screen().toString().contains("DemoScreen"), "with no text focus, the viewer's uses key opens: " + c.screen());
            c.key("escape");
            c.waitScreen("DemoScreen", 5000);
            c.waitTicks(5);
        }
        c.clickWidget("Name");
        c.type("Lamia");
        c.waitTicks(5);
        Expect.that(machineData(c).contains("Lamia"), "the client-writable name reaches the server: " + machineData(c));
        Expect.that(c.query("lamiaui", new JsonObject()).get("viewer_text_focused").getAsBoolean(),
                "the screen reports its text focus to viewers");
        if (jei) {
            c.mouseMove(stack.get("x").getAsInt() + 8, stack.get("y").getAsInt() + 8);
            c.waitTicks(2);
            c.key("u");
            c.waitTicks(10);
            Expect.that(c.screen().toString().contains("DemoScreen"), "while typing, the viewer's uses key stays quiet: " + c.screen());
        }
        JsonObject bar = null;
        for (JsonElement node : c.query("lamiaui", new JsonObject()).getAsJsonArray("nodes")) {
            if (node.getAsJsonObject().get("element").getAsString().startsWith("progress")) bar = node.getAsJsonObject();
        }
        c.click(bar.get("x").getAsInt() + 2, bar.get("y").getAsInt() + 2);
        c.waitTicks(2);
        Expect.that(!c.query("lamiaui", new JsonObject()).get("viewer_text_focused").getAsBoolean(), "a press elsewhere ends text focus");
    }

    private static float nodeValue(Client c, String prefix) {
        for (JsonElement node : c.query("lamiaui", new JsonObject()).getAsJsonArray("nodes")) {
            JsonObject n = node.getAsJsonObject();
            if (n.get("element").getAsString().startsWith(prefix)) return n.get("value").getAsFloat();
        }
        throw new AssertionError("no " + prefix);
    }

    /** Vanilla's own slot list (what clicks and recipe viewers use) against the Lamia slot elements. */
    private static void slotsSitUnderTheirElements(Client c) {
        JsonArray nodes = c.query("lamiaui", new JsonObject()).getAsJsonArray("nodes");
        int elements = 0;
        for (JsonElement node : nodes) if (node.getAsJsonObject().get("element").getAsString().startsWith("slot")) elements++;
        Expect.equal(38, elements, "two machine slots and the 36 player slots have elements");
        JsonObject first = null;
        for (JsonElement node : nodes) {
            if (node.getAsJsonObject().get("element").getAsString().startsWith("slot")) {
                first = node.getAsJsonObject();
                break;
            }
        }
        JsonObject input = c.slot(INPUT);
        Expect.equal(first.get("x").getAsInt() + 1, input.get("x").getAsInt(), "input slot x under its element");
        Expect.equal(first.get("y").getAsInt() + 1, input.get("y").getAsInt(), "input slot y under its element");
    }

    private static int slotHolding(Client c, String id) {
        for (JsonElement e : c.screen().getAsJsonArray("slots")) {
            JsonObject s = e.getAsJsonObject();
            if (s.get("index").getAsInt() > OUTPUT && !s.get("empty").getAsBoolean() && s.get("id").getAsString().equals(id)) {
                return s.get("index").getAsInt();
            }
        }
        throw new AssertionError("no " + id + " in the player slots");
    }

    private static float progressBar(Client c) {
        for (JsonElement node : c.query("lamiaui", new JsonObject()).getAsJsonArray("nodes")) {
            JsonObject n = node.getAsJsonObject();
            if (n.get("element").getAsString().startsWith("progress")) return n.get("value").getAsFloat();
        }
        throw new AssertionError("no progress bar");
    }

    private static String machineData(Client c) {
        return c.blockEntity(X, Y, Z).toString();
    }

    private static int machineInt(Client c, String key) {
        Matcher m = Pattern.compile(key + ":\\s*(-?\\d+)").matcher(machineData(c));
        if (!m.find()) throw new AssertionError("no " + key + " in " + machineData(c));
        return Integer.parseInt(m.group(1));
    }

    private static boolean machineFlag(Client c, String key) {
        Matcher m = Pattern.compile(key + ":\\s*(\\d)b").matcher(machineData(c));
        if (!m.find()) throw new AssertionError("no " + key + " in " + machineData(c));
        return m.group(1).equals("1");
    }
}
