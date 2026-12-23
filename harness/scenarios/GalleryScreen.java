import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import dev.golem.harness.api.*;

/**
 * Opens the gallery with its key and checks positive signals: the theme and gallery sheets loaded, the layout
 * geometry, the live tick label, and every control driven by real mouse and key events. Closing and reopening must
 * leave one binding. The screenshots are the real check for drawing; look at them.
 */
public class GalleryScreen implements Scenario {

    public void run(Client c) throws Exception {
        c.markLog();
        c.waitInWorld(60_000);
        if (query(c).get("lamia_screen").getAsBoolean()) {
            c.key("escape");
            c.waitTicks(5);
        }
        JsonObject before = query(c);
        Expect.that(before.get("default_theme").getAsBoolean(), "the default theme loaded: " + before);
        Expect.that(before.get("stylesheets").getAsInt() >= 2, "default and gallery sheets loaded: " + before);

        c.key("key.lamiaui.gallery");
        c.waitTicks(10);
        JsonObject tree = query(c);
        Expect.that(tree.get("lamia_screen").getAsBoolean(), "the gallery screen opened: " + tree);

        JsonObject panel = node(tree, "box.panel.gallery");
        Expect.equal(220, panel.get("w").getAsInt(), "panel width from gallery.lss");
        JsonObject title = node(tree, "label.title");
        Expect.that(title.get("x").getAsInt() == panel.get("x").getAsInt() + 7, "panel padding 7 from the theme: " + title);
        int swatchWidth = node(tree, "box.swatch").get("w").getAsInt();
        Expect.that(swatchWidth == 66 || swatchWidth == 67, "three swatches share 206 px less two 3 px gaps: " + swatchWidth);
        Expect.that(node(tree, "label.paragraph").get("h").getAsInt() > 9, "the paragraph wraps to more than one line");

        String tick = node(tree, "label.ticker").get("text").getAsString();
        c.waitTicks(5);
        String later = node(query(c), "label.ticker").get("text").getAsString();
        Expect.that(!tick.equals(later), "the bound label follows its observable: " + tick + " -> " + later);
        c.screenshot("gallery");

        motion(c);
        controls(c);
        textPage(c);
        gaugePage(c);
        c.clickWidget("Canvas");
        c.waitTicks(5);
        Expect.equal(96, node(query(c), "image#picture").get("w").getAsInt(), "an SVG image takes the size it was given");
        c.screenshot("canvas");

        c.key("escape");
        c.waitTicks(5);
        Expect.equal(0, query(c).get("tick_subscribers").getAsInt(), "closing the screen ends its bindings");
        c.key("key.lamiaui.gallery");
        c.waitTicks(10);
        Expect.equal(1, query(c).get("tick_subscribers").getAsInt(), "a reopened gallery holds one binding, not one per open");
        c.key("escape");
        Expect.logCleanSinceMark(c, "/(ERROR|FATAL)[]]");
    }

    /** Rounded shapes draw through Golem Core's shader, keyframes advance with the clock and hover transitions run. */
    private void motion(Client c) throws Exception {
        JsonObject tree = query(c);
        long draws = tree.get("shape_draws").getAsLong();
        Expect.that(draws > 0, "rounded shapes drew through GuiShapes: " + draws);
        Expect.that(tree.get("animating").getAsBoolean(), "infinite keyframe animations keep the UI animating");
        float before = node(tree, "box.pulse").get("opacity").getAsFloat();
        c.waitTicks(7);
        JsonObject later = query(c);
        float after = node(later, "box.pulse").get("opacity").getAsFloat();
        Expect.that(Math.abs(before - after) > 0.01F, "the pulse's keyframes advance: " + before + " -> " + after);
        Expect.that(later.get("shape_draws").getAsLong() > draws, "shapes draw every frame");

        JsonObject grows = node(tree, "box.grows");
        Expect.equal(1F, grows.get("scale").getAsFloat(), "the hover box starts at scale 1");
        c.mouseMove(grows.get("x").getAsInt() + 10, grows.get("y").getAsInt() + 10);
        c.waitTicks(10);
        float scale = node(query(c), "box.grows").get("scale").getAsFloat();
        Expect.that(Math.abs(scale - 1.3F) < 0.01F, "the hover transition ends at scale 1.3: " + scale);
        c.screenshot("motion");
        c.mouseMove(2, 2);
        c.waitTicks(10);
        Expect.equal(1F, node(query(c), "box.grows").get("scale").getAsFloat(), "leaving reverses the transition");
    }

    private void controls(Client c) throws Exception {
        c.clickWidget("Press me");
        c.waitTicks(2);
        Expect.equal("Pressed 1 times", labelStartingWith(query(c), "Pressed"), "a click presses the button");
        c.clickWidget("Disabled");
        c.waitTicks(2);
        Expect.equal("Pressed 1 times", labelStartingWith(query(c), "Pressed"), "a disabled button ignores clicks");

        c.clickWidget("Toggle me");
        c.waitTicks(2);
        Expect.that(node(query(c), "toggle").get("checked").getAsBoolean(), "a click ticks the toggle");

        JsonObject slider = c.widget("Volume");
        c.click(slider.get("x").getAsInt() + 2, slider.get("center_y").getAsInt());
        c.waitTicks(2);
        Expect.that(c.widget("Volume: 0%") != null, "pressing the slider's left end sets 0%: " + c.widget("Volume"));

        c.clickWidget("Type here");
        c.type("hello");
        c.key("backspace");
        c.waitTicks(2);
        JsonObject typed = query(c);
        Expect.equal("hell", node(typed, "textfield").get("value").getAsString(), "typing and Backspace edit");
        Expect.equal("Echo: hell", labelStartingWith(typed, "Echo"), "a label bound to the field's value follows it");

        c.key("tab");
        c.waitTicks(2);
        Expect.that(query(c).get("focused").getAsString().startsWith("list"), "Tab moves focus on to the list");

        JsonObject firstRow = c.widget("Item 1");
        c.mouseMove(firstRow.get("center_x").getAsInt(), firstRow.get("center_y").getAsInt());
        c.scroll(-3);
        c.waitTicks(2);
        JsonObject list = node(query(c), "list.items");
        Expect.that(list.get("scroll").getAsFloat() >= 36F, "three notches scroll three 12 px rows: " + list);
        c.clickWidget("Item 5");
        c.waitTicks(2);
        Expect.equal("Item 5", node(query(c), "list.items").get("selected").getAsString(), "a click selects a row");

        c.mouseMove(c.widget("Press me").get("center_x").getAsInt(), c.widget("Press me").get("center_y").getAsInt());
        c.waitTicks(3);
        c.screenshot("controls");
    }

    /** The second tab: a multi-line area and two dropdowns, whose lists open in a popup layer. */
    private void textPage(Client c) throws Exception {
        c.clickWidget("Text & choice");
        c.waitTicks(3);
        Expect.equal(1, node(query(c), "tabview.gallery-tabs").get("selected").getAsInt(), "a click selects the tab");

        c.clickWidget("textarea");
        c.type("first");
        c.key("enter");
        c.type("second");
        c.waitTicks(2);
        JsonObject typed = query(c);
        Expect.equal("first\nsecond", node(typed, "textarea").get("value").getAsString(), "Enter breaks the line");
        Expect.equal("2 lines", labelStartingWith(typed, "2 lines"), "a label follows the area's value");
        Expect.that(typed.get("viewer_text_focused").getAsBoolean(), "the screen tells recipe viewers a text input has focus");
        Expect.equal("ViewerFocusBox", typed.get("focused_listener").getAsString(), "REI's focused-child check sees an EditBox");

        c.clickWidget("dropdown Red");
        c.waitTicks(3);
        JsonObject open = query(c);
        Expect.equal(1, open.get("layers").getAsInt(), "the list opens in a layer");
        Expect.that(node(open, "dropdown.colour").get("open").getAsBoolean(), "the dropdown reports itself open");
        c.screenshot("dropdown");
        c.clickWidget("Blue");
        c.waitTicks(3);
        JsonObject picked = query(c);
        Expect.equal(0, picked.get("layers").getAsInt(), "picking a row closes the list");
        Expect.equal("Blue", node(picked, "dropdown.colour").get("value").getAsString(), "the pick becomes the value");
        Expect.equal("Picked Blue", labelStartingWith(picked, "Picked"), "a label follows the dropdown's value");

        c.clickWidget("dropdown Blue");
        c.waitTicks(3);
        c.click(3, 3);
        c.waitTicks(3);
        Expect.equal(0, query(c).get("layers").getAsInt(), "a press outside closes the list");
        Expect.equal("Blue", node(query(c), "dropdown.colour").get("value").getAsString(), "and keeps the value");
        c.screenshot("text");
    }

    /** The third tab: fluid and energy gauges and the 3D scene, turned by dragging. */
    private void gaugePage(Client c) throws Exception {
        c.clickWidget("Gauges & 3D");
        c.waitTicks(5);
        JsonObject tree = query(c);
        float lava = 0F;
        for (JsonElement n : tree.getAsJsonArray("nodes")) {
            String name = n.getAsJsonObject().get("element").getAsString();
            if (name.startsWith("fluid.horizontal")) lava = n.getAsJsonObject().get("value").getAsFloat();
        }
        Expect.that(Math.abs(lava - 0.625F) < 0.001F, "2500 of 4000 mB fills five eighths: " + lava);
        Expect.equal(44, node(tree, "canvas#dial").get("w").getAsInt(), "the vector dial is laid out from gallery.lss");
        Expect.equal(96, node(tree, "canvas.graph").get("w").getAsInt(), "the line graph is laid out from gallery.lss");
        JsonObject before = query(c);
        c.waitTicks(2);
        JsonObject after = query(c);
        long shapes = after.get("shape_draws").getAsLong() - before.get("shape_draws").getAsLong();
        long batches = after.get("shape_batches").getAsLong() - before.get("shape_batches").getAsLong();
        Expect.that(shapes > 40, "the dial, pie and graph draw their lines and arcs every frame: " + shapes);
        Expect.that(shapes >= 5 * batches, "shapes in a row draw as one batch: " + shapes + " shapes in " + batches + " batches");

        JsonObject scene = node(tree, "scene");
        int cx = scene.get("x").getAsInt() + scene.get("w").getAsInt() / 2, cy = scene.get("y").getAsInt() + scene.get("h").getAsInt() / 2;
        c.mouseMove(cx, cy);
        c.waitTicks(3);
        JsonObject hovered = node(query(c), "scene");
        Expect.that(!hovered.get("hovered").isJsonNull(), "the block under the pointer is picked: " + hovered);
        float yaw = hovered.get("yaw").getAsFloat();
        // 26.1 and later pass mouse movement (and so drags) to screens only while the window is active.
        if (!c.status().get("focused").getAsBoolean()) {
            System.out.println(c.node() + ": window inactive, the scene drag is not checked");
            c.screenshot("gauges");
            return;
        }
        c.keyDown("mouse.left");
        c.waitTicks(1);
        c.mouseMove(cx + 30, cy);
        c.waitTicks(2);
        c.keyUp("mouse.left");
        c.waitTicks(2);
        float turned = node(query(c), "scene").get("yaw").getAsFloat();
        Expect.that(Math.abs(turned - yaw) > 5F, "dragging turns the scene: " + yaw + " -> " + turned);
        c.screenshot("gauges");
    }

    private static JsonObject query(Client c) {
        return c.query("lamiaui", new JsonObject());
    }

    /** The first node whose type, id and classes are {@code element}, whatever its pseudo-states. */
    private static JsonObject node(JsonObject tree, String element) {
        JsonArray nodes = tree.getAsJsonArray("nodes");
        for (JsonElement node : nodes) {
            String name = node.getAsJsonObject().get("element").getAsString();
            int colon = name.indexOf(':');
            if ((colon < 0 ? name : name.substring(0, colon)).equals(element)) return node.getAsJsonObject();
        }
        throw new AssertionError("no " + element + " in " + nodes);
    }

    private static String labelStartingWith(JsonObject tree, String prefix) {
        for (JsonElement node : tree.getAsJsonArray("nodes")) {
            JsonObject n = node.getAsJsonObject();
            if (n.has("text") && n.get("text").getAsString().startsWith(prefix)) return n.get("text").getAsString();
        }
        throw new AssertionError("no label starting with " + prefix);
    }
}
