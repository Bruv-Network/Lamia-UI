import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import dev.golem.harness.api.*;

/**
 * The widget stress benchmark (gametest's Stress): a scrolling grid of cards made of Lamia's controls, under each
 * workload, timed per frame. Rows go to standard output and the client log (LAMIA-STRESS). Frame times need
 * `up --show`; STRESS_CARDS, STRESS_MODES, STRESS_WARMUP and STRESS_FRAMES narrow or lengthen a run.
 */
public class UiStress implements Scenario {

    public void run(Client c) throws Exception {
        c.waitInWorld(60_000);
        String fps = c.setOption("max_fps", "260"), vsync = c.setOption("vsync", "false");
        String inactive = c.setOption("inactivity_fps", "minimized");
        try {
            JsonObject start = new JsonObject();
            start.addProperty("start", true);
            start.addProperty("cards", System.getenv().getOrDefault("STRESS_CARDS", "0,50,200"));
            start.addProperty("modes", System.getenv().getOrDefault("STRESS_MODES", "static,ticking,single,animated,hover,scroll,all"));
            start.addProperty("warmup", Integer.parseInt(System.getenv().getOrDefault("STRESS_WARMUP", "30")));
            start.addProperty("frames", Integer.parseInt(System.getenv().getOrDefault("STRESS_FRAMES", "90")));
            JsonObject state = c.query("lamiaui_stress", start);
            long deadline = System.currentTimeMillis() + 30 * 60_000L;
            while (state.get("running").getAsBoolean()) {
                Expect.that(System.currentTimeMillis() < deadline, "the stress run finishes within 30 minutes: " + state);
                c.waitTicks(20);
                state = c.query("lamiaui_stress", new JsonObject());
            }
            Expect.equal(state.get("cases").getAsInt(), state.getAsJsonArray("results").size(), "every case reported");
            for (JsonElement row : state.getAsJsonArray("results")) System.out.println(c.node() + " " + row);
            c.screenshot("stress-last");
            c.key("escape");
        } finally {
            c.setOption("max_fps", fps);
            c.setOption("vsync", vsync);
            if (!"none".equals(inactive)) c.setOption("inactivity_fps", inactive);
        }
    }
}
