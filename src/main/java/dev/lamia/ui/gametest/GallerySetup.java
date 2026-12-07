package dev.lamia.ui.gametest;

//? if neoforge {
import dev.lamia.ui.LamiaUI;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.fml.event.lifecycle.FMLConstructModEvent;

/** Registers the gallery on the client. Found by annotation, so release jars hold no call to it. */
@EventBusSubscriber(modid = LamiaUI.MOD_ID, value = Dist.CLIENT)
public final class GallerySetup {

    private GallerySetup() {}

    @SubscribeEvent
    public static void construct(FMLConstructModEvent event) {
        Gallery.register();
    }
}
//?} elif forge {
/*import dev.lamia.ui.LamiaUI;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.event.lifecycle.FMLConstructModEvent;

/^* Registers the gallery on the client. Found by annotation, so release jars hold no call to it. ^/
@Mod.EventBusSubscriber(modid = LamiaUI.MOD_ID, value = Dist.CLIENT, bus = Mod.EventBusSubscriber.Bus.MOD)
public final class GallerySetup {

    private GallerySetup() {}

    @SubscribeEvent
    public static void construct(FMLConstructModEvent event) {
        Gallery.register();
    }
}
*///?}
