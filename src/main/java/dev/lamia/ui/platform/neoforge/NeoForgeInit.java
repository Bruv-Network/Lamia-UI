package dev.lamia.ui.platform.neoforge;

//? if neoforge {
import dev.golem.core.platform.ModEntries;
import dev.golem.core.platform.Platform;
import dev.lamia.ui.LamiaEntry;
import dev.lamia.ui.LamiaUI;
import dev.lamia.ui.host.LamiaClient;
import net.neoforged.fml.common.Mod;

@Mod(LamiaUI.MOD_ID)
public final class NeoForgeInit {

    public NeoForgeInit() {
        ModEntries.start(new LamiaEntry());
        if (Platform.isClient()) LamiaClient.init();
    }
}
//?}
