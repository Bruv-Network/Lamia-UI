package dev.lamia.ui.sync;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CompletableFuture;
import org.junit.jupiter.api.Test;

/** A server and a client table joined by plain lists, standing in for the network. */
class SyncTableTest {

    enum Mode { OFF, ON, AUTO }

    /** The server's model of a machine. */
    static final class Machine {
        int progress;
        int speed = 5;
        Mode mode = Mode.OFF;
        final List<String> log = new ArrayList<>();
    }

    private final Machine machine = new Machine();
    private final SyncTable server = declare(new SyncTable(SyncTable.Side.SERVER), machine);
    private final SyncTable client = declare(new SyncTable(SyncTable.Side.CLIENT), new Machine());

    private static SyncTable declare(SyncTable table, Machine m) {
        table.value("progress", ValueCodec.INT, () -> m.progress, 0);
        table.writable("speed", ValueCodec.INT, () -> m.speed, v -> m.speed = v, v -> v >= 1 && v <= 10, 1);
        table.writable("mode", ValueCodec.enumOf(Mode.class), () -> m.mode, v -> m.mode = v, v -> v != Mode.AUTO, Mode.OFF);
        table.action("reset", ValueCodec.NONE, unit -> m.log.add("reset"));
        table.action("note", ValueCodec.STRING, text -> m.log.add(text));
        return table;
    }

    @SuppressWarnings("unchecked")
    private <T> SyncTable.SyncedValue<T> clientValue(int index) {
        return (SyncTable.SyncedValue<T>) client.values().get(index);
    }

    private void tick() {
        client.receive(server.collect());
    }

    private int send() {
        return server.receiveInput(client.drainInput(256));
    }

    @Test
    void theFirstTickSendsEverythingThenOnlyChanges() {
        assertEquals(3, server.collect().size());
        assertEquals(0, server.collect().size());
        machine.progress = 40;
        List<SyncTable.Change> changes = server.collect();
        assertEquals(1, changes.size());
        assertEquals(0, changes.get(0).index());
        server.resendAll();
        assertEquals(3, server.collect().size());
    }

    @Test
    void clientsSeeServerValues() {
        machine.progress = 12;
        machine.mode = Mode.ON;
        tick();
        assertEquals(12, (int) this.<Integer>clientValue(0).get());
        assertEquals(Mode.ON, this.<Mode>clientValue(2).get());
        assertEquals(server.signature(), client.signature());
    }

    @Test
    void acceptedWritesApplyOnTheServerAndRejectedOnesAreCorrected() {
        tick();
        SyncTable.SyncedValue<Integer> speed = clientValue(1);
        speed.set(8);
        assertEquals(8, (int) speed.get(), "the client shows its own change at once");
        assertEquals(0, send());
        assertEquals(8, machine.speed);

        speed.set(50);
        assertEquals(1, send(), "the validator refuses 50");
        assertEquals(8, machine.speed);
        tick();
        assertEquals(8, (int) speed.get(), "the server's value comes back and replaces the refused one");
    }

    @Test
    void aStaleEchoDoesNotUndoANewerLocalWrite() {
        tick();
        SyncTable.SyncedValue<Integer> speed = clientValue(1);
        speed.set(3);
        send();
        speed.set(4);
        tick();
        assertEquals(4, (int) speed.get(), "the echo of 3 is older than the pending 4");
        send();
        tick();
        assertEquals(4, (int) speed.get());
        assertEquals(4, machine.speed);
    }

    @Test
    void writesCoalesceAndActionsKeepTheirOrder() {
        SyncTable.SyncedValue<Integer> speed = clientValue(1);
        for (int i = 1; i <= 9; i++) speed.set(i);
        SyncTable.SyncAction<String> note = noteAction();
        note.send("first");
        speed.set(2);
        note.send("second");
        List<SyncTable.Input> inputs = client.drainInput(256);
        assertEquals(4, inputs.size(), "nine writes collapse to one; the write after an action is kept apart");
        assertEquals(0, server.receiveInput(inputs));
        assertEquals(List.of("first", "second"), machine.log);
        assertEquals(2, machine.speed);
    }

    @Test
    void malformedReadOnlyAndUnknownInputIsRefused() {
        List<SyncTable.Input> bad = List.of(
                new SyncTable.Input(false, 0, 1, ValueCodec.INT.encode(99)),
                new SyncTable.Input(false, 7, 1, ValueCodec.INT.encode(1)),
                new SyncTable.Input(false, 1, 1, new byte[] {1}),
                new SyncTable.Input(false, 2, 1, ValueCodec.STRING.encode("SIDEWAYS")),
                new SyncTable.Input(true, 5, 0, new byte[0]),
                new SyncTable.Input(true, 0, 0, new byte[] {9}));
        assertEquals(6, server.receiveInput(bad));
        assertEquals(0, machine.progress);
        assertEquals(5, machine.speed);
        assertEquals(List.of(), machine.log);
    }

    @Test
    void sidesAndReadOnlyValuesAreEnforced() {
        assertThrows(IllegalStateException.class, () -> this.<Integer>clientValue(0).set(3));
        assertThrows(IllegalStateException.class, client::collect);
        assertThrows(IllegalStateException.class, () -> server.receive(List.of()));
        SyncTable other = new SyncTable(SyncTable.Side.CLIENT);
        other.value("progress", ValueCodec.INT, () -> 0, 0);
        assertNotEquals(server.signature(), other.signature());
        assertTrue(ValueCodec.LONG.encode(1L).length == 8);
    }

    @SuppressWarnings("unchecked")
    private SyncTable.SyncAction<ValueCodec.Unit> resetAction() {
        return (SyncTable.SyncAction<ValueCodec.Unit>) client.actions().get(0);
    }

    @SuppressWarnings("unchecked")
    private SyncTable.SyncAction<String> noteAction() {
        return (SyncTable.SyncAction<String>) client.actions().get(1);
    }

    @Test
    void anActionSeesTheWritesQueuedBeforeIt() {
        tick();
        SyncTable.SyncedValue<Integer> speed = clientValue(1);
        machine.log.clear();
        SyncTable.SyncAction<ValueCodec.Unit> reset = resetAction();
        speed.set(7);
        reset.send(ValueCodec.Unit.UNIT);
        speed.set(9);
        List<SyncTable.Input> inputs = client.drainInput(256);
        assertEquals(List.of(false, true, false), inputs.stream().map(SyncTable.Input::action).toList());
    }

    @Test
    void aCappedDrainLeavesTheRestQueued() {
        SyncTable.SyncAction<String> note = noteAction();
        for (int i = 0; i < 5; i++) note.send("n" + i);
        assertEquals(3, client.drainInput(3).size());
        assertEquals(2, client.drainInput(3).size());
        assertEquals(0, client.drainInput(3).size());
    }

    @Test
    void oversizedValuesAreRefusedWhereTheyAreMade() {
        SyncTable table = new SyncTable(SyncTable.Side.SERVER);
        String huge = "x".repeat(SyncTable.MAX_VALUE_BYTES);
        table.value("text", ValueCodec.STRING, () -> huge, "");
        assertThrows(IllegalStateException.class, table::collect);
        assertThrows(IllegalArgumentException.class, () -> noteAction().send(huge));
    }

    @Test
    void requestsAreAnsweredInTheOrderTheyWereSent() throws Exception {
        SyncTable onServer = new SyncTable(SyncTable.Side.SERVER), onClient = new SyncTable(SyncTable.Side.CLIENT);
        onServer.request("twice", ValueCodec.INT, ValueCodec.INT, x -> x * 2);
        SyncTable.SyncRequest<Integer, Integer> twice = onClient.request("twice", ValueCodec.INT, ValueCodec.INT, x -> {
            throw new AssertionError("the client never runs the handler");
        });
        assertEquals(onServer.signature(), onClient.signature());
        CompletableFuture<Integer> first = twice.send(21), second = twice.send(5);
        assertEquals(0, onServer.receiveInput(onClient.drainInput(256)));
        assertFalse(first.isDone(), "nothing answers before the server's next values");
        onClient.receiveReplies(onServer.collectReplies());
        assertEquals(42, first.get());
        assertEquals(10, second.get());
        assertTrue(onServer.collectReplies().isEmpty(), "an answer goes out once");
    }
}
