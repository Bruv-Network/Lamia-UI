package dev.lamia.ui.platform.forge;

//? if forge {
/*import dev.golem.core.platform.ModEntries;
import dev.golem.core.platform.Platform;
import dev.lamia.ui.LamiaEntry;
import dev.lamia.ui.LamiaUI;
import dev.lamia.ui.host.LamiaClient;
import net.minecraftforge.fml.common.Mod;

@Mod(LamiaUI.MOD_ID)
public final class ForgeInit {

    public ForgeInit() {
        ModEntries.start(new LamiaEntry());
        if (Platform.isClient()) LamiaClient.init();
    }
}
*///?}
