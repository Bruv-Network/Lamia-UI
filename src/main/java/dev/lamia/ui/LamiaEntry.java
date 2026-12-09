package dev.lamia.ui;

import dev.golem.core.data.BlockFields;
import dev.golem.core.data.EntityFields;
import dev.golem.core.platform.ModEntry;
import dev.golem.core.platform.Platform;
import dev.lamia.ui.menu.MenuNetwork;
import dev.lamia.ui.menu.Uis;

/** Common start-up, run by Golem Core in the same phases on every loader: the menu payloads and the UI menu type. */
public final class LamiaEntry implements ModEntry {

    @Override
    public void declare() {
        LamiaUI.LOG.info("Lamia UI initializing on {}", Platform.name());
        MenuNetwork.declare();
        Uis.init();
        BlockFields.install();
        EntityFields.install();
    }
}
