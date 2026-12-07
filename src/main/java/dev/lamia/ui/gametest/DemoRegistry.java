package dev.lamia.ui.gametest;

import dev.golem.core.gui.Menus;
import dev.golem.core.registry.BlockEntities;
import dev.golem.core.registry.DeferredRegister;
import dev.golem.core.registry.Registrar;
import dev.golem.core.registry.RegistryObject;
import dev.lamia.ui.LamiaUI;
import net.minecraft.world.inventory.MenuType;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.level.block.entity.BlockEntityType;

/** The development demo machine's registrations; release jars drop this package. */
public final class DemoRegistry {

    private static final Registrar REG = Registrar.of(
            DeferredRegister.createBlocks(LamiaUI.MOD_ID),
            DeferredRegister.createItems(LamiaUI.MOD_ID),
            DeferredRegister.createBlockEntityTypes(LamiaUI.MOD_ID),
            DeferredRegister.createMenuTypes(LamiaUI.MOD_ID));

    public static final RegistryObject<DemoMachineBlock> MACHINE =
            REG.block("demo_machine", DemoMachineBlock::new, p -> p.strength(1.0F));
    public static final RegistryObject<BlockItem> MACHINE_ITEM = REG.blockItem(MACHINE);
    public static final RegistryObject<BlockEntityType<DemoMachineEntity>> MACHINE_ENTITY = REG.blockEntity("demo_machine",
            () -> BlockEntities.serverTicking(DemoMachineEntity::new, DemoMachineEntity::serverTick, MACHINE.get()));
    public static final RegistryObject<MenuType<DemoMenu>> MENU =
            REG.menu("demo_machine", () -> Menus.typeWithPos(DemoMenu::new));

    private DemoRegistry() {}

    /** Loading the class fills the registers. */
    static void init() {}
}
