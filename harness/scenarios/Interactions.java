import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import dev.golem.harness.api.*;

/**
 * The gallery's Actions page, driven by real input: a right-click menu and its submenu by mouse and by keys, each
 * dialog (the backdrop must swallow a click behind it), a toast, and a fruit card dragged into a bin. The screenshots
 * are the check for drawing: the open submenu, the dimmed confirm dialog, the toast and the drag ghost.
 */
public class Interactions implements Scenario {

    public void run(Client c) throws Exception {
        c.waitInWorld(60_000);
        c.markLog();
        if (query(c).get("lamia_screen").getAsBoolean()) {
            c.key("escape");
            c.waitTicks(5);
        }
        c.key("key.lamiaui.gallery");
        c.waitTicks(10);
        c.clickWidget("Actions");
        c.waitTicks(3);

        JsonObject target = c.widget("card Right-click me");
        c.click(target.get("center_x").getAsInt(), target.get("center_y").getAsInt(), 1);
        c.waitTicks(3);
        Expect.that(c.widget("menu Say hi") != null, "a right click opens the menu");
        JsonObject colour = c.widget("menu Colour");
        c.mouseMove(colour.get("center_x").getAsInt(), colour.get("center_y").getAsInt());
        c.waitTicks(3);
        Expect.that(c.widget("menu Red") != null, "hovering a submenu row opens it");
        c.screenshot("submenu");
        c.clickWidget("menu Red");
        c.waitTicks(2);
        Expect.equal("Colour Red", result(c), "a submenu item runs");
        Expect.equal(0, query(c).get("layers").getAsInt(), "running an item closes every level");

        c.click(target.get("center_x").getAsInt(), target.get("center_y").getAsInt(), 1);
        c.waitTicks(3);
        c.key("down");
        c.key("enter");
        c.waitTicks(2);
        Expect.equal("Said hi", result(c), "Down and Enter run the first item");

        JsonObject toast = c.widget("Toast");
        c.clickWidget("Confirm");
        c.waitTicks(3);
        c.screenshot("confirm");
        c.click(toast.get("center_x").getAsInt(), toast.get("center_y").getAsInt());
        c.waitTicks(2);
        Expect.equal(1, query(c).get("layers").getAsInt(), "a click behind the dialog leaves it open");
        Expect.equal("Said hi", result(c), "the button behind the dialog did not run");
        c.clickWidget("Cancel");
        c.waitTicks(2);
        Expect.equal("Cancelled", result(c), "Cancel closes and says so");

        c.clickWidget("Rename");
        c.waitTicks(3);
        for (int i = 0; i < 5; i++) c.key("backspace");
        c.type("Alex");
        c.key("enter");
        c.waitTicks(2);
        Expect.equal("Named Alex", result(c), "the prompt's field has focus and Enter submits it");

        c.clickWidget("Choose");
        c.waitTicks(3);
        c.type("cher");
        c.waitTicks(2);
        c.clickWidget("Cherry");
        c.waitTicks(2);
        Expect.equal("Chose Cherry", result(c), "typing filters the choices and a click picks one");

        c.clickWidget("Message");
        c.waitTicks(3);
        c.key("escape");
        c.waitTicks(2);
        Expect.equal(0, query(c).get("layers").getAsInt(), "Escape closes the dialog");
        Expect.that(query(c).get("lamia_screen").getAsBoolean(), "and leaves the screen open");

        c.clickWidget("Toast");
        c.waitTicks(10);
        Expect.that(has(query(c), "toast.success"), "a toast is shown");
        c.screenshot("toast");

        // 26.1 and later pass mouse movement (and so drags) to screens only while the window is active.
        if (!c.status().get("focused").getAsBoolean()) {
            System.out.println(c.node() + ": window inactive, the drag is not checked");
        } else {
            JsonObject apple = c.widget("card Apple");
            JsonObject basket = c.widget("bin Basket");
            int fx = apple.get("center_x").getAsInt(), fy = apple.get("center_y").getAsInt();
            int tx = basket.get("center_x").getAsInt(), ty = basket.get("center_y").getAsInt();
            c.mouseMove(fx, fy);
            c.waitTicks(1);
            c.keyDown("mouse.left");
            c.waitTicks(1);
            for (int step = 1; step <= 6; step++) {
                c.mouseMove(fx + (tx - fx) * step / 6, fy + (ty - fy) * step / 6);
                c.waitTicks(1);
            }
            c.waitTicks(2);
            Expect.that(dragOver(query(c)), "the basket lights up under the dragged card");
            c.screenshot("dragging");
            c.keyUp("mouse.left");
            c.waitTicks(2);
            Expect.equal("Dropped Apple in Basket", result(c), "releasing over the basket drops the card's value");
        }
        c.key("escape");
        Expect.logCleanSinceMark(c, "/(ERROR|FATAL)[]]");
    }

    private static JsonObject query(Client c) {
        return c.query("lamiaui", new JsonObject());
    }

    private static String result(Client c) {
        for (JsonElement node : query(c).getAsJsonArray("nodes")) {
            JsonObject n = node.getAsJsonObject();
            if (n.get("element").getAsString().startsWith("label#result")) return n.get("text").getAsString();
        }
        throw new AssertionError("no result label");
    }

    private static boolean has(JsonObject tree, String element) {
        for (JsonElement node : tree.getAsJsonArray("nodes")) {
            if (node.getAsJsonObject().get("element").getAsString().startsWith(element)) return true;
        }
        return false;
    }

    private static boolean dragOver(JsonObject tree) {
        for (JsonElement node : tree.getAsJsonArray("nodes")) {
            JsonObject n = node.getAsJsonObject();
            if (n.get("element").getAsString().startsWith("box.bin") && n.get("drag_over").getAsBoolean()) return true;
        }
        return false;
    }
}
