package dev.lamia.ui;

import dev.golem.core.platform.ModEntry;
import dev.golem.core.platform.Platform;
import dev.lamia.ui.menu.MenuNetwork;

/** Common start-up, run by Golem Core in the same phases on every loader: the menu payloads. */
public final class LamiaEntry implements ModEntry {

    @Override
    public void declare() {
        LamiaUI.LOG.info("Lamia UI initializing on {}", Platform.name());
        MenuNetwork.declare();
    }
}
