import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import dev.golem.harness.api.*;

/**
 * The draw bench (gametest's Bench) through every backend the client carries; rows go to standard output and the client
 * log (LAMIA-BENCH). ORG_GRADLE_PROJECT_bench=gemrender adds GemRender's canvas on 1.21.1 NeoForge; frame times need
 * `up --show`, as a minimised window runs at 10 fps. BENCH_COUNTS, _SHAPES, _BACKENDS and _FRAMES narrow a run.
 */
public class DrawBench implements Scenario {

    public void run(Client c) throws Exception {
        c.waitInWorld(60_000);
        String fps = c.setOption("max_fps", "260"), vsync = c.setOption("vsync", "false");
        String inactive = c.setOption("inactivity_fps", "minimized");
        try {
            JsonObject start = new JsonObject();
            start.addProperty("start", true);
            start.addProperty("counts", System.getenv().getOrDefault("BENCH_COUNTS", "500,2000"));
            start.addProperty("shapes", System.getenv().getOrDefault("BENCH_SHAPES", ""));
            start.addProperty("backends", System.getenv().getOrDefault("BENCH_BACKENDS", ""));
            start.addProperty("frames", System.getenv().getOrDefault("BENCH_FRAMES", "45"));
            JsonObject state = c.query("lamiaui_bench", start);
            System.out.println(c.node() + ": backends " + state.get("backends"));
            long deadline = System.currentTimeMillis() + 20 * 60_000L;
            while (state.get("running").getAsBoolean()) {
                Expect.that(System.currentTimeMillis() < deadline, "the bench finishes within 20 minutes: " + state);
                c.waitTicks(40);
                state = c.query("lamiaui_bench", new JsonObject());
            }
            Expect.that(state.get("cases").getAsInt() == state.getAsJsonArray("results").size(), "every case reported: " + state);
            for (JsonElement row : state.getAsJsonArray("results")) System.out.println(c.node() + " " + row);
            c.screenshot("bench-done");
            c.key("escape");
        } finally {
            c.setOption("max_fps", fps);
            c.setOption("vsync", vsync);
            if (!"none".equals(inactive)) c.setOption("inactivity_fps", inactive);
        }
    }
}
