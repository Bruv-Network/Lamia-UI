import com.google.gson.JsonObject;
import dev.golem.harness.api.*;
import java.awt.image.BufferedImage;
import java.nio.file.Path;
import javax.imageio.ImageIO;

/**
 * Lamia's batched fills, gradients and text against vanilla's: gametest's ParityScreen draws the same things with
 * vanilla on the left half and with Lamia's painter on the right, and every pixel of the two halves must match, again
 * after a resource reload has dropped the shaders and glyph sheets.
 */
public class DrawParity implements Scenario {

    public void run(Client c) throws Exception {
        c.waitInWorld(60_000);
        compare(c, "parity");
        JsonObject reload = new JsonObject();
        reload.addProperty("reload", true);
        int before = c.query("lamiaui_parity", reload).get("reloads").getAsInt();
        long deadline = System.currentTimeMillis() + 60_000;
        while (c.query("lamiaui_parity", new JsonObject()).get("reloads").getAsInt() == before) {
            Expect.that(System.currentTimeMillis() < deadline, "the resource reload finishes");
            c.waitTicks(10);
        }
        c.waitTicks(40);
        compare(c, "parity-reloaded");
    }

    private void compare(Client c, String name) throws Exception {
        JsonObject screen = c.query("lamiaui_parity", new JsonObject());
        c.waitTicks(5);
        Path shot = c.screenshot(name);
        long replayed = c.query("lamiaui_parity", new JsonObject()).get("text_replayed").getAsLong();
        c.key("escape");
        BufferedImage image = ImageIO.read(shot.toFile());
        int half = screen.get("gui_width").getAsInt() / 2 * screen.get("scale").getAsInt();
        Expect.that(half * 2 <= image.getWidth(), "the halves fit the frame: " + half + " in " + image.getWidth());
        int differing = 0, drawn = 0, firstX = -1, firstY = -1;
        for (int y = 0; y < image.getHeight(); y++) {
            for (int x = 0; x < half; x++) {
                int left = image.getRGB(x, y), right = image.getRGB(x + half, y);
                if (left != 0xFF404040) drawn++;
                if (left != right) {
                    if (differing++ == 0) {
                        firstX = x;
                        firstY = y;
                    }
                }
            }
        }
        System.out.println(c.node() + ": " + drawn + " drawn pixels, " + differing + " differ");
        Expect.that(drawn > 5000, "vanilla drew the parity content: " + drawn + " pixels");
        Expect.equal(0, differing, "pixels that differ between vanilla and Lamia (first at " + firstX + "," + firstY + ")");
        System.out.println(c.node() + ": " + replayed + " texts replayed from cached glyphs");
        Expect.that(replayed > 0, "Lamia's text is replayed from cached glyphs, not laid out by vanilla each time");
    }
}
