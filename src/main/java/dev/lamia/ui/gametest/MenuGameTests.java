package dev.lamia.ui.gametest;

import dev.golem.core.gametest.GameTestHelpers;
import dev.golem.core.gametest.GameTests;
import dev.golem.core.gui.Menus;
import dev.golem.core.registry.Entities;
import dev.lamia.ui.LamiaUI;
import dev.lamia.ui.menu.MenuInputPayload;
import dev.lamia.ui.menu.MenuNetwork;
import dev.lamia.ui.menu.UiMenu;
import dev.lamia.ui.menu.Uis;
import dev.lamia.ui.sync.SyncTable;
import dev.lamia.ui.sync.ValueCodec;
import java.io.IOException;
import java.util.List;
import java.util.function.BiConsumer;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.phys.Vec3;

/**
 * The menu sync protocol on a real server with a mock player whose connection keeps what it is sent: the opening
 * snapshot, a payload only when a value changed, and the server's checks on client input. Declared while mods
 * construct, from {@link DemoEntry}.
 */
public final class MenuGameTests {

    private static final BlockPos MACHINE = new BlockPos(0, 1, 0);
    private static final String SYNC = "lamiaui:menu_sync";
    private static final String FIELDS = "golemcore:block_fields";
    private static final String ENTITY_FIELDS = "golemcore:entity_fields";

    public static final GameTests.Suite TESTS = GameTests.suite(LamiaUI.MOD_ID);

    static {
        TESTS.function("menu_opens_with_a_snapshot", 40, 2, () -> MenuGameTests::opensWithASnapshot);
        TESTS.function("menu_sends_only_changes", 40, 2, () -> MenuGameTests::sendsOnlyChanges);
        TESTS.function("menu_checks_client_input", 40, 2, () -> MenuGameTests::checksClientInput);
        TESTS.function("block_fields_save_and_sync", 100, 2, () -> MenuGameTests::blockFieldsSaveAndSync);
        TESTS.function("ui_factory_answers_requests", 40, 2, () -> MenuGameTests::uiFactoryAnswersRequests);
        TESTS.function("ui_factory_fluid_slot_fills", 40, 2, () -> MenuGameTests::fluidSlotFills);
        TESTS.function("entity_fields_save_and_sync", 100, 2, () -> MenuGameTests::entityFieldsSaveAndSync);
        TESTS.function("ui_factory_entity", 40, 2, () -> MenuGameTests::uiFactoryEntity);
        GameTests.register(TESTS);
    }

    public MenuGameTests() {}

    /** Loads the class, declaring the suite; called while mods construct. */
    public static void init() {}

    private record Open(GameTestHelpers.MockServerPlayer mock, DemoMachineEntity machine, DemoMenu menu) {}

    private static Open open(GameTestHelper helper) {
        helper.setBlock(MACHINE, DemoRegistry.MACHINE.get().defaultBlockState());
        DemoMachineEntity machine = GameTestHelpers.blockEntity(helper, MACHINE, DemoMachineEntity.class);
        GameTestHelpers.MockServerPlayer mock = GameTestHelpers.mockServerPlayer(helper);
        ServerPlayer player = mock.player();
        // The menu stays valid only within reach of its block.
        player.setPos(Vec3.atCenterOf(helper.absolutePos(MACHINE).above()));
        Menus.openWithPos(player, machine, helper.absolutePos(MACHINE));
        if (!(player.containerMenu instanceof DemoMenu menu)) throw new AssertionError("no demo menu: " + player.containerMenu);
        return new Open(mock, machine, menu);
    }

    public static void opensWithASnapshot(GameTestHelper helper) {
        Open open = open(helper);
        GameTestHelpers.Outbound sent = open.mock.drainOutbound();
        GameTestHelpers.menuOpening(helper, sent.packets());
        int payloads = GameTestHelpers.golemPayloads(sent, SYNC);
        helper.assertTrue(payloads == 1, "one snapshot payload while the menu opens: " + payloads);
        open.menu.broadcastChanges();
        payloads = GameTestHelpers.golemPayloads(open.mock.drainOutbound(), SYNC);
        helper.assertTrue(payloads == 0, "the next tick resends nothing: " + payloads);
        open.mock.close();
        helper.succeed();
    }

    public static void sendsOnlyChanges(GameTestHelper helper) {
        Open open = open(helper);
        open.mock.drainOutbound();
        open.menu.broadcastChanges();
        helper.assertTrue(GameTestHelpers.golemPayloads(open.mock.drainOutbound(), SYNC) == 0, "no payload without a change");
        open.machine.progress = 50;
        open.menu.broadcastChanges();
        helper.assertTrue(GameTestHelpers.golemPayloads(open.mock.drainOutbound(), SYNC) == 1, "a payload for the new progress");
        open.mock.close();
        helper.succeed();
    }

    /** Writes pass the server's check, actions run, and input for other declarations or a closed menu is dropped. */
    public static void checksClientInput(GameTestHelper helper) {
        Open open = open(helper);
        ServerPlayer player = open.mock.player();
        DemoMenu menu = open.menu;
        int signature = menu.sync().signature();
        int[] seq = {0};
        BiConsumer<Integer, Integer> speed = (sig, value) -> MenuNetwork.receive(new MenuInputPayload(
                menu.containerId, sig, List.of(new SyncTable.Input(false, menu.speed.index(), ++seq[0], ValueCodec.INT.encode(value)))), player);

        speed.accept(signature, DemoMachineEntity.MAX_SPEED + 1);
        helper.assertTrue(open.machine.speed == 2, "a speed over the maximum is refused: " + open.machine.speed);
        speed.accept(signature, 5);
        helper.assertTrue(open.machine.speed == 5, "a speed in range is applied: " + open.machine.speed);
        speed.accept(signature + 1, 7);
        helper.assertTrue(open.machine.speed == 5, "input for other declarations is dropped: " + open.machine.speed);

        MenuNetwork.receive(new MenuInputPayload(menu.containerId, signature, List.of(new SyncTable.Input(true,
                menu.toggle.index(), ++seq[0], ValueCodec.NONE.encode(ValueCodec.Unit.UNIT)))), player);
        helper.assertTrue(!open.machine.running, "the toggle action runs on the server");
        MenuNetwork.receive(new MenuInputPayload(menu.containerId, signature, List.of(new SyncTable.Input(false,
                menu.name.index(), ++seq[0], ValueCodec.STRING.encode("a name far too long to keep")))), player);
        helper.assertTrue(open.machine.name.isEmpty(), "a name over 16 characters is refused: " + open.machine.name);

        player.closeContainer();
        speed.accept(signature, 9);
        helper.assertTrue(open.machine.speed == 5, "input after the menu closed is dropped: " + open.machine.speed);
        open.mock.close();
        helper.succeed();
    }

    /** Declared fields come back from a save, and a changed synced field reaches a player near the block. */
    public static void blockFieldsSaveAndSync(GameTestHelper helper) {
        helper.setBlock(MACHINE, DemoRegistry.MACHINE.get().defaultBlockState());
        DemoMachineEntity machine = GameTestHelpers.blockEntity(helper, MACHINE, DemoMachineEntity.class);
        machine.water.set(250L);
        DemoMachineEntity copy = new DemoMachineEntity(machine.getBlockPos(), machine.getBlockState());
        machine.copyPersistentDataTo(copy);
        helper.assertTrue(copy.water.get() == 250L, "a saved field loads back: " + copy.water.get());
        GameTestHelpers.MockServerPlayer mock = GameTestHelpers.mockServerPlayer(helper);
        mock.player().setPos(Vec3.atCenterOf(helper.absolutePos(MACHINE).above()));
        helper.succeedWhen(() -> {
            helper.assertTrue(GameTestHelpers.golemPayloads(mock.drainOutbound(), FIELDS) > 0, "a block_fields payload arrives");
            mock.close();
        });
    }

    /** A factory UI on a block: its request comes back answered with the next values. */
    public static void uiFactoryAnswersRequests(GameTestHelper helper) {
        UiMenu menu = openFactory(helper);
        DemoUis.Block block = menu.state();
        ServerPlayer player = (ServerPlayer) menu.player();
        MenuNetwork.receive(new MenuInputPayload(menu.containerId, menu.sync().signature(), List.of(
                new SyncTable.Input(true, block.twice().index(), 7, ValueCodec.INT.encode(21)))), player);
        List<SyncTable.Change> replies = menu.sync().collectReplies();
        helper.assertTrue(replies.size() == 1 && replies.get(0).seq() == 7, "one answer to request 7: " + replies);
        try {
            helper.assertTrue(ValueCodec.INT.decode(replies.get(0).data()) == 42, "twice 21 is 42");
        } catch (IOException e) {
            throw new AssertionError("unreadable answer", e);
        }
        player.closeContainer();
        helper.succeed();
    }

    /** A water bucket on the cursor empties into the fluid slot's tank and comes back empty. */
    public static void fluidSlotFills(GameTestHelper helper) {
        UiMenu menu = openFactory(helper);
        DemoUis.Block block = menu.state();
        ServerPlayer player = (ServerPlayer) menu.player();
        menu.setCarried(new ItemStack(Items.WATER_BUCKET));
        MenuNetwork.receive(new MenuInputPayload(menu.containerId, menu.sync().signature(), List.of(new SyncTable.Input(true,
                block.tank().click().index(), 0, ValueCodec.NONE.encode(ValueCodec.Unit.UNIT)))), player);
        helper.assertTrue(block.machine().water.get() == 1000L, "a bucket fills 1000 mB: " + block.machine().water.get());
        helper.assertTrue(menu.getCarried().is(Items.BUCKET), "the cursor holds an empty bucket: " + menu.getCarried());
        player.closeContainer();
        helper.succeed();
    }

    /**
     * An entity field set on a pig loads back from its save; one set on a player reaches that player. Mock players
     * never start tracking entities, so the tracking path is the harness's to check.
     */
    public static void entityFieldsSaveAndSync(GameTestHelper helper) {
        Entity pig = helper.spawn(Entities.byId("minecraft:pig"), MACHINE);
        DemoUis.PETS.set(pig, 3);
        Entity copy = Entities.createDetached(Entities.byId("minecraft:pig"), helper.getLevel());
        GameTestHelpers.copyPersistentData(pig, copy);
        helper.assertTrue(DemoUis.PETS.get(copy) == 3, "a saved entity field loads back: " + DemoUis.PETS.get(copy));
        GameTestHelpers.MockServerPlayer mock = GameTestHelpers.mockServerPlayer(helper);
        DemoUis.PETS.set(mock.player(), 5);
        helper.succeedWhen(() -> {
            helper.assertTrue(GameTestHelpers.golemPayloads(mock.drainOutbound(), ENTITY_FIELDS) > 0,
                    "an entity_fields payload arrives");
            mock.close();
        });
    }

    /** A factory UI on an entity: its action changes the entity's field, and the UI closes once the entity is gone. */
    public static void uiFactoryEntity(GameTestHelper helper) {
        Entity pig = helper.spawn(Entities.byId("minecraft:pig"), MACHINE);
        ServerPlayer player = GameTestHelpers.mockServerPlayer(helper).player();
        player.setPos(pig.position());
        Uis.open(player, DemoUis.ENTITY, pig);
        if (!(player.containerMenu instanceof UiMenu menu)) throw new AssertionError("no factory menu: " + player.containerMenu);
        DemoUis.Pet pet = menu.state();
        MenuNetwork.receive(new MenuInputPayload(menu.containerId, menu.sync().signature(), List.of(new SyncTable.Input(true,
                pet.pet().index(), 0, ValueCodec.NONE.encode(ValueCodec.Unit.UNIT)))), player);
        helper.assertTrue(DemoUis.PETS.get(pig) == 1, "petting counts one: " + DemoUis.PETS.get(pig));
        helper.assertTrue(menu.stillValid(player), "valid beside the pig");
        pig.discard();
        helper.assertTrue(!menu.stillValid(player), "closed once the pig is gone");
        player.closeContainer();
        helper.succeed();
    }

    private static UiMenu openFactory(GameTestHelper helper) {
        helper.setBlock(MACHINE, DemoRegistry.MACHINE.get().defaultBlockState());
        ServerPlayer player = GameTestHelpers.mockServerPlayer(helper).player();
        player.setPos(Vec3.atCenterOf(helper.absolutePos(MACHINE).above()));
        Uis.open(player, DemoUis.BLOCK, helper.absolutePos(MACHINE));
        if (!(player.containerMenu instanceof UiMenu menu)) throw new AssertionError("no factory menu: " + player.containerMenu);
        return menu;
    }
}
