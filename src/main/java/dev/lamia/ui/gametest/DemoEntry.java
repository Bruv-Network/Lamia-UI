package dev.lamia.ui.gametest;

import dev.golem.core.platform.ModEntry;

/** Development start-up for the demo machine, on both sides; release jars drop it with this package. */
public final class DemoEntry implements ModEntry {

    @Override
    public void declare() {
        DemoRegistry.init();
        MenuGameTests.init();
        DemoUis.init();
    }
}
