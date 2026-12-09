import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import dev.golem.harness.api.*;

/**
 * The UI factory: the demo machine's block UI (its charge followed through the block's synced field, a request
 * answered, a water bucket emptied into its fluid slot, an action), an entity UI on a pig whose petting count is a
 * saved, synced entity field (it must survive the client losing and regaining the pig), then the player and held-item
 * UIs, each opened by {@code /lamiaui_demo}.
 */
public class FactoryUis implements Scenario {

    private static final int Y = 100;

    public void run(Client c) throws Exception {
        c.waitInWorld(60_000);
        c.markLog();
        Fixtures.platform(c, 0, Y, 0, 4);
        c.cmd("fill -3 " + (Y + 1) + " -3 3 " + (Y + 4) + " 3 minecraft:air");
        Fixtures.setBlock(c, 0, Y + 1, 0, "lamiaui:demo_machine");
        Fixtures.giveOnly(c, "minecraft:water_bucket", 1);
        c.teleport(0.5, Y + 1, -1.5);
        c.waitTicks(5);

        c.cmd("lamiaui_demo block 0 " + (Y + 1) + " 0");
        c.waitTicks(10);
        int charge = number(labelStartingWith(query(c), "Charge"));
        c.waitTicks(10);
        int later = number(labelStartingWith(query(c), "Charge"));
        Expect.that(later != charge, "the label follows the machine's synced charge: " + charge + " -> " + later);

        c.clickWidget("Twice 21");
        c.waitTicks(4);
        Expect.equal("Answer 42", labelStartingWith(query(c), "Answer"), "the server answers the request");

        int bucket = -1;
        JsonObject screen = c.screen();
        for (JsonElement slot : screen.getAsJsonArray("slots")) {
            if (slot.toString().contains("water_bucket")) bucket = slot.getAsJsonObject().get("index").getAsInt();
        }
        Expect.that(bucket >= 0, "the water bucket is in a slot");
        c.clickSlot(bucket);
        c.waitTicks(2);
        c.clickWidget("fluid slot");
        c.waitTicks(4);
        float filled = fluid(query(c));
        Expect.that(Math.abs(filled - 0.25F) < 0.001F, "a bucket fills a quarter of the 4000 mB tank: " + filled);
        Expect.that(c.screen().getAsJsonObject("carried").toString().contains("minecraft:bucket"), "the cursor holds an empty bucket");
        c.screenshot("block-ui");

        c.clickWidget("Reset charge");
        c.waitTicks(3);
        Expect.that(number(labelStartingWith(query(c), "Charge")) < 20, "the action resets the charge");
        c.key("escape");
        c.waitTicks(3);

        c.cmd("lamiaui_demo player Demo");
        c.waitTicks(8);
        c.clickWidget("Describe");
        c.waitTicks(4);
        Expect.that(labelStartingWith(query(c), "Hello").startsWith("Hello "), "the player UI answers");
        c.screenshot("player-ui");
        c.key("escape");
        c.waitTicks(3);

        c.cmd("kill @e[type=minecraft:pig]");
        c.cmd("summon minecraft:pig 2 " + (Y + 1) + " 0 {NoAI:1b}");
        c.waitTicks(5);
        c.cmd("lamiaui_demo entity @e[type=minecraft:pig,limit=1,sort=nearest]");
        c.waitTicks(8);
        Expect.equal("Pets 0", node(query(c), "pets"), "a new pig has not been petted");
        c.clickWidget("Pet");
        c.waitTicks(2);
        c.clickWidget("Pet");
        c.waitTicks(4);
        Expect.equal("Pets 2", node(query(c), "pets"), "the synced entity field follows the action");
        c.screenshot("entity-ui");
        c.key("escape");
        c.waitTicks(3);
        // Far enough that the client drops the pig; coming back, it learns the count again when tracking starts.
        c.teleport(2000.5, Y + 1, 0.5);
        c.waitTicks(60);
        c.teleport(0.5, Y + 1, -1.5);
        c.waitTicks(60);
        c.cmd("lamiaui_demo entity @e[type=minecraft:pig,limit=1,sort=nearest]");
        c.waitTicks(8);
        Expect.equal("Pets 2", node(query(c), "pets"), "a client that starts tracking the pig again gets its fields");
        c.key("escape");
        c.waitTicks(3);
        c.cmd("kill @e[type=minecraft:pig]");

        Fixtures.giveOnly(c, "minecraft:diamond", 1);
        c.waitTicks(2);
        c.cmd("lamiaui_demo item");
        c.waitTicks(8);
        c.clickWidget("Describe");
        c.waitTicks(4);
        Expect.equal("Diamond", node(query(c), "answer"), "the item UI describes the held stack");
        c.key("escape");
        Expect.logCleanSinceMark(c, "/(ERROR|FATAL)[]]");
    }

    private static JsonObject query(Client c) {
        return c.query("lamiaui", new JsonObject());
    }

    private static int number(String label) {
        return Integer.parseInt(label.substring(label.lastIndexOf(' ') + 1));
    }

    private static float fluid(JsonObject tree) {
        for (JsonElement node : tree.getAsJsonArray("nodes")) {
            if (node.getAsJsonObject().get("element").getAsString().startsWith("fluid#tank")) return node.getAsJsonObject().get("value").getAsFloat();
        }
        throw new AssertionError("no tank in " + tree);
    }

    private static String node(JsonObject tree, String id) {
        for (JsonElement node : tree.getAsJsonArray("nodes")) {
            JsonObject n = node.getAsJsonObject();
            if (n.get("element").getAsString().startsWith("label#" + id) && n.has("text")) return n.get("text").getAsString();
        }
        throw new AssertionError("no label " + id);
    }

    private static String labelStartingWith(JsonObject tree, String prefix) {
        for (JsonElement node : tree.getAsJsonArray("nodes")) {
            JsonObject n = node.getAsJsonObject();
            if (n.has("text") && n.get("text").getAsString().startsWith(prefix)) return n.get("text").getAsString();
        }
        throw new AssertionError("no label starting with " + prefix);
    }
}
