package dev.lamia.ui.gametest;

//? if neoforge {
import dev.golem.core.gametest.GameTests;
import dev.golem.core.platform.ModEntries;
import dev.lamia.ui.LamiaUI;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.fml.event.lifecycle.FMLConstructModEvent;
import net.neoforged.neoforge.event.RegisterGameTestsEvent;

/** Starts the demo machine's entry on both sides and hands the loader its GameTests. Found by annotation, so release jars hold no call to it. */
@EventBusSubscriber(modid = LamiaUI.MOD_ID)
public final class DemoSetup {

    private DemoSetup() {}

    @SubscribeEvent
    public static void construct(FMLConstructModEvent event) {
        ModEntries.start(new DemoEntry());
    }

    @SubscribeEvent
    public static void gameTests(RegisterGameTestsEvent event) {
        GameTests.register(event, MenuGameTests.TESTS);
    }
}
//?} elif forge {
/*import dev.golem.core.gametest.GameTests;
import dev.golem.core.platform.ModEntries;
import dev.lamia.ui.LamiaUI;
import net.minecraftforge.event.RegisterGameTestsEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.event.lifecycle.FMLConstructModEvent;

/^* Starts the demo machine's entry on both sides and hands the loader its GameTests. Found by annotation, so release jars hold no call to it. ^/
@Mod.EventBusSubscriber(modid = LamiaUI.MOD_ID, bus = Mod.EventBusSubscriber.Bus.MOD)
public final class DemoSetup {

    private DemoSetup() {}

    @SubscribeEvent
    public static void construct(FMLConstructModEvent event) {
        ModEntries.start(new DemoEntry());
    }

    @SubscribeEvent
    public static void gameTests(RegisterGameTestsEvent event) {
        GameTests.register(event, MenuGameTests.TESTS);
    }
}
*///?}
