import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import dev.golem.harness.api.*;
import java.util.Arrays;

/**
 * Whichever recipe viewer the client runs (`-Pviewer=jei|rei|emi`) against the demo machine's Lamia screen: the
 * viewer keeps the panel clear (its own exclusion areas hold the panel), a click on the progress bar opens the demo
 * machine's recipe category in JEI and REI (EMI has no click areas), JEI offers the filter as a ghost target, and
 * an ingredient dragged from the viewer's list onto the filter lands there. REI's and EMI's drags do not start from the
 * harness's mouse even on vanilla screens, so for them a stack released at the filter goes through the viewer's own
 * registry of drop handlers instead.
 */
public class ViewerDrops implements Scenario {

    private static final int X = 0, Y = 101, Z = 4;

    public void run(Client c) throws Exception {
        c.markLog();
        Fixtures.platform(c, 0, 100, 0, 6);
        Fixtures.placeOnTop(c, "lamiaui:demo_machine", X, 100, Z);
        Fixtures.interact(c, X, Y, Z);
        c.waitScreen("DemoScreen", 5000);
        c.waitTicks(10);
        JsonObject tree = c.query("lamiaui", new JsonObject());
        String viewer = tree.get("jei").getAsBoolean() ? "jei" : tree.get("rei").getAsBoolean() ? "rei"
                : tree.get("emi").getAsBoolean() ? "emi" : null;
        Expect.that(viewer != null, "a recipe viewer runs in this client");
        JsonObject panel = node(tree, "box.panel.demo");
        JsonObject filter = node(tree, "box.filter");
        int[] panelRect = rect(panel), filterRect = rect(filter);

        {
            // REI and EMI load their plugins on a background reload that can end after the world opens.
            JsonObject seen = c.query(viewer + "_screens", new JsonObject());
            for (int tries = 0; !seen.has("areas") && tries < 40; tries++) {
                c.waitTicks(10);
                seen = c.query(viewer + "_screens", new JsonObject());
            }
            Expect.that(contains(seen.getAsJsonArray("areas"), panelRect),
                    viewer + " keeps the Lamia panel clear: " + seen.get("areas") + " vs " + Arrays.toString(panelRect));
            if (viewer.equals("jei")) {
                Expect.that(contains(seen.getAsJsonArray("targets"), filterRect),
                        "JEI offers the filter as a ghost target: " + seen.get("targets"));
            }
        }

        if (!viewer.equals("emi")) recipeArea(c, viewer, tree);

        int tx = filterRect[0] + 9, ty = filterRect[1] + 9;
        if (!viewer.equals("jei")) {
            JsonObject params = new JsonObject();
            params.addProperty("drop_x", tx);
            params.addProperty("drop_y", ty);
            JsonObject dropped = c.query(viewer + "_screens", params);
            c.waitTicks(3);
            Expect.equal("CONSUMED", dropped.get("result").getAsString(), viewer + " hands a drop on the filter to Lamia");
            Expect.equal("Filter: Cobblestone", filterLabel(c), "the dropped stack reached the filter");
            JsonObject miss = new JsonObject();
            miss.addProperty("drop_x", panelRect[0] + 2);
            miss.addProperty("drop_y", panelRect[1] + 2);
            Expect.equal("PASS", c.query(viewer + "_screens", miss).get("result").getAsString(), "a drop beside the filter is refused");
            c.key("escape");
            c.waitScreen("none", 5000);
            Expect.logCleanSinceMark(c, "/(ERROR|FATAL)[]]");
            return;
        }
        // 26.1 and later pass mouse movement (and so drags) to screens only while the window is active.
        if (!c.status().get("focused").getAsBoolean()) {
            System.out.println(c.node() + ": window inactive, JEI's ghost targets are checked but not a real drag");
            c.key("escape");
            c.waitScreen("none", 5000);
            return;
        }
        int width = node(tree, "box.demo-root").get("w").getAsInt(), height = node(tree, "box.demo-root").get("h").getAsInt();
        int[] from = findIngredient(c, viewer, width, height);
        Expect.that(from != null, "found an ingredient in " + viewer + "'s list");
        c.mouseMove(from[0], from[1]);
        c.waitTicks(2);
        c.keyDown("mouse.left");
        c.waitTicks(2);
        for (int step = 1; step <= 6; step++) {
            c.mouseMove(from[0] + (tx - from[0]) * step / 6, from[1] + (ty - from[1]) * step / 6);
            c.waitTicks(1);
        }
        c.waitTicks(2);
        c.screenshot("dragging");
        c.keyUp("mouse.left");
        c.waitTicks(4);
        String label = filterLabel(c);
        if (label.equals("Filter: none")) {
            // JEI also takes a click to pick an ingredient up and a click to put it down
            c.click(from[0], from[1]);
            c.waitTicks(2);
            c.click(tx, ty);
            c.waitTicks(4);
            label = filterLabel(c);
        }
        Expect.that(!label.equals("Filter: none"), "an ingredient dragged from " + viewer + " reached the filter: " + label);
        c.screenshot("dropped");
        Expect.that(c.screen().toString().contains("DemoScreen"), "the machine screen is still open");
        c.key("escape");
        c.waitScreen("none", 5000);
        Expect.logCleanSinceMark(c, "/(ERROR|FATAL)[]]");
    }

    /** EMI has no click areas; JEI and REI open the demo machine's category from a click on its progress bar. */
    private static void recipeArea(Client c, String viewer, JsonObject tree) {
        JsonObject bar = node(tree, "progress");
        c.click(bar.get("x").getAsInt() + bar.get("w").getAsInt() / 2, bar.get("y").getAsInt() + bar.get("h").getAsInt() / 2);
        c.waitTicks(10);
        String opened = c.screen().toString();
        Expect.that(!opened.contains("DemoScreen"), viewer + " opens recipes from the progress bar: " + opened);
        c.screenshot("recipes");
        c.key("escape");
        c.waitScreen("DemoScreen", 5000);
        c.waitTicks(5);
    }

    /** Scans the right-hand side, where all three viewers put their list, for a cell the viewer reports an item in. */
    private static int[] findIngredient(Client c, String viewer, int width, int height) {
        for (int x = width - 10; x > width * 2 / 3; x -= 9) {
            for (int y = 40; y < height - 40; y += 9) {
                c.mouseMove(x, y);
                c.waitTicks(1);
                JsonObject under = c.query(viewer + "_screens", new JsonObject());
                if (under.has("under") && !under.get("under").getAsString().isEmpty()) return new int[] {x, y};
            }
        }
        return null;
    }

    private static String filterLabel(Client c) {
        for (JsonElement n : c.query("lamiaui", new JsonObject()).getAsJsonArray("nodes")) {
            JsonObject o = n.getAsJsonObject();
            if (o.has("text") && o.get("text").getAsString().startsWith("Filter:")) return o.get("text").getAsString();
        }
        throw new AssertionError("no filter label");
    }

    private static boolean contains(JsonArray areas, int[] r) {
        for (JsonElement e : areas) {
            JsonArray a = e.getAsJsonArray();
            if (a.get(0).getAsInt() <= r[0] && a.get(1).getAsInt() <= r[1] && a.get(0).getAsInt() + a.get(2).getAsInt() >= r[0] + r[2]
                    && a.get(1).getAsInt() + a.get(3).getAsInt() >= r[1] + r[3]) return true;
        }
        return false;
    }

    private static int[] rect(JsonObject node) {
        return new int[] {node.get("x").getAsInt(), node.get("y").getAsInt(), node.get("w").getAsInt(), node.get("h").getAsInt()};
    }

    private static JsonObject node(JsonObject tree, String element) {
        for (JsonElement node : tree.getAsJsonArray("nodes")) {
            String name = node.getAsJsonObject().get("element").getAsString();
            int colon = name.indexOf(':');
            if ((colon < 0 ? name : name.substring(0, colon)).equals(element)) return node.getAsJsonObject();
        }
        throw new AssertionError("no " + element);
    }
}
