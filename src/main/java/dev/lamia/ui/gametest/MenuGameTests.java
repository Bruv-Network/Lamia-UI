package dev.lamia.ui.gametest;

import dev.golem.core.gametest.GameTestHelpers;
import dev.golem.core.gametest.GameTests;
import dev.golem.core.gui.Menus;
import dev.lamia.ui.LamiaUI;
import dev.lamia.ui.menu.MenuInputPayload;
import dev.lamia.ui.menu.MenuNetwork;
import dev.lamia.ui.sync.SyncTable;
import dev.lamia.ui.sync.ValueCodec;
import java.util.List;
import java.util.function.BiConsumer;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.phys.Vec3;

/**
 * The menu sync protocol on a real server with a mock player whose connection keeps what it is sent: the opening
 * snapshot, a payload only when a value changed, and the server's checks on client input. Declared while mods
 * construct, from {@link DemoEntry}.
 */
public final class MenuGameTests {

    private static final BlockPos MACHINE = new BlockPos(0, 1, 0);
    private static final String SYNC = "lamiaui:menu_sync";

    public static final GameTests.Suite TESTS = GameTests.suite(LamiaUI.MOD_ID);

    static {
        TESTS.function("menu_opens_with_a_snapshot", 40, 2, () -> MenuGameTests::opensWithASnapshot);
        TESTS.function("menu_sends_only_changes", 40, 2, () -> MenuGameTests::sendsOnlyChanges);
        TESTS.function("menu_checks_client_input", 40, 2, () -> MenuGameTests::checksClientInput);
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
}
