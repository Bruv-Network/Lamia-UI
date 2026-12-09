import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import dev.golem.harness.api.*;

/**
 * The gallery's Tools and Editors pages, driven by real input: a toggle group, a search box picking a match, tags added
 * and removed, a tree opened and a node chosen; then a colour picked on the square, code typed with Tab indenting and
 * an NBT value edited as SNBT. The screenshots are the check for drawing.
 */
public class Components implements Scenario {

    public void run(Client c) throws Exception {
        c.waitInWorld(60_000);
        c.markLog();
        if (query(c).get("lamia_screen").getAsBoolean()) {
            c.key("escape");
            c.waitTicks(5);
        }
        c.key("key.lamiaui.gallery");
        c.waitTicks(10);
        c.clickWidget("Tools");
        c.waitTicks(3);

        c.clickWidget("Middle");
        c.waitTicks(2);
        Expect.equal("Middle", node(query(c), "togglegroup").get("value").getAsString(), "a click chooses an option");

        c.clickWidget("Search...");
        c.type("ap");
        c.waitTicks(3);
        Expect.that(node(query(c), "search").get("open").getAsBoolean(), "typing opens the matches");
        c.key("enter");
        c.waitTicks(2);
        Expect.equal("Found Apple", labelStartingWith(query(c), "Found"), "Enter picks the first match");

        c.clickWidget("Add tag");
        c.type("red");
        c.key("enter");
        c.type("blue,");
        c.waitTicks(2);
        Expect.equal("red,blue", node(query(c), "tagfield").get("value").getAsString(), "Enter and a comma add tags");
        c.clickWidget("remove red");
        c.waitTicks(2);
        Expect.equal("blue", node(query(c), "tagfield").get("value").getAsString(), "a chip's cross removes it");

        c.clickWidget("arrow Blocks");
        c.waitTicks(2);
        Expect.that(c.widget("Stone") != null, "opening a branch shows its children");
        c.clickWidget("Stone");
        c.waitTicks(2);
        Expect.equal("Node Stone", labelStartingWith(query(c), "Node"), "a click selects a node");
        c.screenshot("tools");

        c.clickWidget("Editors");
        c.waitTicks(3);
        JsonObject square = c.widget("color square");
        c.click(square.get("x").getAsInt() + 1, square.get("y").getAsInt() + 1);
        c.waitTicks(2);
        long argb = Long.parseLong(node(query(c), "colorpicker").get("value").getAsString(), 16);
        Expect.that((argb >> 16 & 0xFF) >= 0xF0 && (argb >> 8 & 0xFF) >= 0xF0 && (argb & 0xFF) >= 0xF0,
                "the square's top left is white: " + Long.toHexString(argb));

        c.clickWidget("textarea");
        c.key("tab");
        c.type("y");
        c.waitTicks(2);
        String code = node(query(c), "textarea#code").get("value").getAsString();
        Expect.that(code.contains("    y"), "Tab indents and typing edits the code: " + code);

        c.clickWidget("arrow {3}");
        c.waitTicks(2);
        c.clickWidget("level: 3");
        c.waitTicks(2);
        c.clickWidget("Value (SNBT)");
        c.key("backspace");
        c.type("7");
        c.key("enter");
        c.waitTicks(2);
        String nbt = node(query(c), "nbteditor").get("value").getAsString();
        Expect.that(nbt.contains("level:7"), "Enter writes the typed SNBT over the selection: " + nbt);
        c.screenshot("editors");
        c.key("escape");
        Expect.logCleanSinceMark(c, "/(ERROR|FATAL)[]]");
    }

    private static JsonObject query(Client c) {
        return c.query("lamiaui", new JsonObject());
    }

    private static JsonObject node(JsonObject tree, String type) {
        for (JsonElement node : tree.getAsJsonArray("nodes")) {
            String name = node.getAsJsonObject().get("element").getAsString();
            if (name.equals(type) || name.startsWith(type + "#") || name.startsWith(type + ".") || name.startsWith(type + ":")) {
                if (node.getAsJsonObject().has("value") || node.getAsJsonObject().has("open")) return node.getAsJsonObject();
            }
        }
        throw new AssertionError("no " + type + " in " + tree.getAsJsonArray("nodes"));
    }

    private static String labelStartingWith(JsonObject tree, String prefix) {
        for (JsonElement node : tree.getAsJsonArray("nodes")) {
            JsonObject n = node.getAsJsonObject();
            if (n.has("text") && n.get("text").getAsString().startsWith(prefix)) return n.get("text").getAsString();
        }
        throw new AssertionError("no label starting with " + prefix);
    }
}
