package dev.lamia.ui.sync;

import dev.lamia.ui.engine.Observable;
import java.io.IOException;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.concurrent.CompletableFuture;
import java.util.function.Consumer;
import java.util.function.Function;
import java.util.function.Predicate;
import java.util.function.Supplier;

/**
 * The values and actions a container menu shares between server and client. Both sides declare the same entries in
 * the same order, so an entry is addressed by its index; {@link #signature()} lets the client tell when they differ.
 *
 * <p>The server is authoritative. Each tick it sends the values that changed since it last sent them, everything
 * after {@link #resendAll()}. A writable value also takes changes from the client: the client shows its own change at
 * once and sends it with a sequence number; the server applies it only if the validator accepts it, and in every case
 * sends back its value with that number. The client ignores server values older than its latest write, so an echo
 * arriving mid-drag cannot snap a slider back. A request is an action whose answer comes back with the next values,
 * completing the client's future. Not thread-safe: each side uses one thread.
 */
public final class SyncTable {

    public enum Side { SERVER, CLIENT }

    /** One value's encoded size; a synced value is a number, flag or short text, never a bulk transfer. */
    public static final int MAX_VALUE_BYTES = 32 * 1024;
    /** Entries in one message; a larger snapshot goes out in several. */
    public static final int MAX_ENTRIES = 1024;

    /** A value travelling either way: its entry index, the write sequence it answers or carries, and its bytes. */
    public record Change(int index, int seq, byte[] data) {}

    /** A client message to the server, in the order the player caused them. */
    public record Input(boolean action, int index, int seq, byte[] data) {}

    private final Side side;
    private final List<SyncedValue<?>> values = new ArrayList<>();
    private final List<SyncAction<?>> actions = new ArrayList<>();
    private final List<Input> outbox = new ArrayList<>();
    private final List<Change> replies = new ArrayList<>();
    private int nextRequest;

    public SyncTable(Side side) {
        this.side = side;
    }

    public Side side() {
        return side;
    }

    /** A value the server reads from {@code source} each tick; {@code initial} is shown on the client until it arrives. */
    public <T> SyncedValue<T> value(String name, ValueCodec<T> codec, Supplier<T> source, T initial) {
        return add(new SyncedValue<>(this, values.size(), name, codec, source, null, null, initial));
    }

    /** A value the client may also change; the server applies a change through {@code apply} if {@code accept} allows. */
    public <T> SyncedValue<T> writable(String name, ValueCodec<T> codec, Supplier<T> source, Consumer<T> apply,
                                       Predicate<T> accept, T initial) {
        return add(new SyncedValue<>(this, values.size(), name, codec, source, apply, accept, initial));
    }

    /** A request the client sends; the server runs {@code handler} with its argument. */
    public <A> SyncAction<A> action(String name, ValueCodec<A> codec, Consumer<A> handler) {
        SyncAction<A> action = new SyncAction<>(this, actions.size(), name, codec, handler);
        actions.add(action);
        return action;
    }

    /** A request the client sends and the server answers: {@code handler}'s result completes the client's future. */
    public <A, R> SyncRequest<A, R> request(String name, ValueCodec<A> codec, ValueCodec<R> resultCodec,
                                            Function<A, R> handler) {
        SyncRequest<A, R> request = new SyncRequest<>(this, actions.size(), name, codec, resultCodec, handler);
        actions.add(request.action);
        return request;
    }

    private <T> SyncedValue<T> add(SyncedValue<T> value) {
        values.add(value);
        return value;
    }

    /** A hash of the declared names and kinds, equal on both sides when they declared the same entries. */
    public int signature() {
        int hash = 17;
        for (SyncedValue<?> v : values) hash = hash * 31 + (v.name() + (v.isWritable() ? "+w" : "")).hashCode();
        for (SyncAction<?> a : actions) hash = hash * 31 + ((a.answers == null ? "!" : "?") + a.name()).hashCode();
        return hash;
    }

    public List<SyncedValue<?>> values() {
        return List.copyOf(values);
    }

    public List<SyncAction<?>> actions() {
        return List.copyOf(actions);
    }

    /** The values that changed since last sent, each with the latest client write it answers. */
    public List<Change> collect() {
        requireSide(Side.SERVER);
        List<Change> out = new ArrayList<>();
        for (SyncedValue<?> value : values) {
            Change change = value.collect();
            if (change != null) out.add(change);
        }
        return out;
    }

    /** Server: the answers to requests run since the last call, in order. */
    public List<Change> collectReplies() {
        requireSide(Side.SERVER);
        List<Change> out = List.copyOf(replies);
        replies.clear();
        return out;
    }

    /** Client: completes the futures of answered requests. */
    public void receiveReplies(List<Change> answers) {
        requireSide(Side.CLIENT);
        for (Change answer : answers) {
            if (answer.index() >= 0 && answer.index() < actions.size()) actions.get(answer.index()).answered(answer);
        }
    }

    /** Sends every value at the next {@link #collect()}, as when the menu opens or the client asks for a resync. */
    public void resendAll() {
        for (SyncedValue<?> value : values) value.forceResend();
    }

    /** Applies client input in order. Returns how many messages were refused: bad index, read-only, malformed or rejected. */
    public int receiveInput(List<Input> inputs) {
        requireSide(Side.SERVER);
        int refused = 0;
        for (Input input : inputs) {
            boolean ok = input.action() ? runAction(input) : applyWrite(input);
            if (!ok) refused++;
        }
        return refused;
    }

    private boolean applyWrite(Input input) {
        if (input.index() < 0 || input.index() >= values.size()) return false;
        return values.get(input.index()).receiveWrite(input.seq(), input.data());
    }

    private boolean runAction(Input input) {
        if (input.index() < 0 || input.index() >= actions.size()) return false;
        return actions.get(input.index()).receive(input.seq(), input.data());
    }

    /** Applies values from the server; ones older than a pending local write are skipped. */
    public void receive(List<Change> changes) {
        requireSide(Side.CLIENT);
        for (Change change : changes) {
            if (change.index() >= 0 && change.index() < values.size()) values.get(change.index()).receiveServer(change);
        }
    }

    /**
     * Up to {@code max} of the client's writes and actions, oldest first; the rest stay queued. A write replaces an
     * earlier write to the same value only when no action lies between them, so actions see the values they followed.
     */
    public List<Input> drainInput(int max) {
        List<Input> out = new ArrayList<>();
        for (Input input : outbox) {
            if (!input.action()) {
                for (int i = out.size() - 1; i >= 0 && !out.get(i).action(); i--) {
                    if (out.get(i).index() == input.index()) {
                        out.remove(i);
                        break;
                    }
                }
            }
            out.add(input);
        }
        outbox.clear();
        if (out.size() > max) {
            outbox.addAll(out.subList(max, out.size()));
            out = new ArrayList<>(out.subList(0, max));
        }
        return out;
    }

    void queue(Input input) {
        requireSide(Side.CLIENT);
        outbox.add(input);
    }

    void requireSide(Side expected) {
        if (side != expected) throw new IllegalStateException("only the " + expected + " side may do this");
    }

    /** One shared value. On the client {@link #observable()} is what elements bind to. */
    public static final class SyncedValue<T> {

        private final SyncTable table;
        private final int index;
        private final String name;
        private final ValueCodec<T> codec;
        private final Supplier<T> source;
        private final Consumer<T> apply;
        private final Predicate<T> accept;
        private final Observable<T> observable;
        private boolean sent;
        private T lastSent;
        private boolean forced;
        private int ackSeq;
        private int localSeq;

        SyncedValue(SyncTable table, int index, String name, ValueCodec<T> codec, Supplier<T> source, Consumer<T> apply,
                    Predicate<T> accept, T initial) {
            this.table = table;
            this.index = index;
            this.name = name;
            this.codec = codec;
            this.source = source;
            this.apply = apply;
            this.accept = accept;
            this.observable = Observable.of(initial);
        }

        public String name() {
            return name;
        }

        public int index() {
            return index;
        }

        public boolean isWritable() {
            return apply != null;
        }

        public T get() {
            return observable.get();
        }

        public Observable<T> observable() {
            return observable;
        }

        /** Client: shows {@code next} at once and sends it to the server. Only for writable values. */
        public void set(T next) {
            table.requireSide(Side.CLIENT);
            if (!isWritable()) throw new IllegalStateException(name + " is read-only on the client");
            if (Objects.equals(next, observable.get())) return;
            byte[] data = bounded(codec.encode(next));
            observable.set(next);
            table.queue(new Input(false, index, ++localSeq, data));
        }

        void forceResend() {
            forced = true;
        }

        Change collect() {
            T now = source.get();
            if (sent && !forced && Objects.equals(now, lastSent)) return null;
            byte[] data = bounded(codec.encode(now));
            sent = true;
            forced = false;
            lastSent = now;
            observable.set(now);
            return new Change(index, ackSeq, data);
        }

        /** Fails at the sender, naming the value, rather than letting the receiver drop the connection. */
        private byte[] bounded(byte[] data) {
            if (data.length > MAX_VALUE_BYTES) {
                throw new IllegalStateException(name + " encodes to " + data.length + " bytes, over " + MAX_VALUE_BYTES);
            }
            return data;
        }

        /** Server: a write is answered with the server's value at the next collect, applied or not. */
        boolean receiveWrite(int seq, byte[] data) {
            if (!isWritable()) return false;
            ackSeq = Math.max(ackSeq, seq);
            forced = true;
            T value;
            try {
                value = codec.decode(data);
            } catch (IOException | IllegalArgumentException e) {
                return false;
            }
            if (!accept.test(value)) return false;
            apply.accept(value);
            return true;
        }

        void receiveServer(Change change) {
            if (isWritable() && change.seq() < localSeq) return;
            try {
                observable.set(codec.decode(change.data()));
            } catch (IOException e) {
                throw new IllegalStateException("server sent an unreadable " + name, e);
            }
        }
    }

    /** A named request from client to server. */
    public static final class SyncAction<A> {

        private final SyncTable table;
        private final int index;
        private final String name;
        private final ValueCodec<A> codec;
        private final Consumer<A> handler;
        /** For a request: runs the handler and encodes its answer. */
        private final Function<A, byte[]> answers;
        private final Map<Integer, Consumer<byte[]>> pending = new HashMap<>();

        SyncAction(SyncTable table, int index, String name, ValueCodec<A> codec, Consumer<A> handler) {
            this(table, index, name, codec, handler, null);
        }

        private SyncAction(SyncTable table, int index, String name, ValueCodec<A> codec, Consumer<A> handler,
                           Function<A, byte[]> answers) {
            this.table = table;
            this.index = index;
            this.name = name;
            this.codec = codec;
            this.handler = handler;
            this.answers = answers;
        }

        public String name() {
            return name;
        }

        public int index() {
            return index;
        }

        /** Client: sends the request with its argument. */
        public void send(A argument) {
            send(argument, 0);
        }

        private void send(A argument, int seq) {
            byte[] data = codec.encode(argument);
            if (data.length > MAX_VALUE_BYTES) {
                throw new IllegalArgumentException(name + " argument encodes to " + data.length + " bytes, over " + MAX_VALUE_BYTES);
            }
            table.queue(new Input(true, index, seq, data));
        }

        boolean receive(int seq, byte[] data) {
            A argument;
            try {
                argument = codec.decode(data);
            } catch (IOException | IllegalArgumentException e) {
                return false;
            }
            if (answers == null) {
                handler.accept(argument);
            } else {
                table.replies.add(new Change(index, seq, answers.apply(argument)));
            }
            return true;
        }

        void answered(Change answer) {
            Consumer<byte[]> waiting = pending.remove(answer.seq());
            if (waiting != null) waiting.accept(answer.data());
        }
    }

    /** A named request from client to server that the server answers. */
    public static final class SyncRequest<A, R> {

        private final SyncTable table;
        private final SyncAction<A> action;
        private final ValueCodec<R> resultCodec;

        private SyncRequest(SyncTable table, int index, String name, ValueCodec<A> codec, ValueCodec<R> resultCodec,
                            Function<A, R> handler) {
            this.table = table;
            this.resultCodec = resultCodec;
            this.action = new SyncAction<>(table, index, name, codec, null, argument -> {
                byte[] data = resultCodec.encode(handler.apply(argument));
                if (data.length > MAX_VALUE_BYTES) {
                    throw new IllegalStateException(name + " answer encodes to " + data.length + " bytes, over " + MAX_VALUE_BYTES);
                }
                return data;
            });
        }

        public String name() {
            return action.name();
        }

        public int index() {
            return action.index();
        }

        /** Client: asks the server; the future completes when the answer arrives, or fails if it cannot be read. */
        public CompletableFuture<R> send(A argument) {
            int seq = ++table.nextRequest;
            CompletableFuture<R> future = new CompletableFuture<>();
            action.pending.put(seq, data -> {
                try {
                    future.complete(resultCodec.decode(data));
                } catch (IOException | IllegalArgumentException e) {
                    future.completeExceptionally(e);
                }
            });
            action.send(argument, seq);
            return future;
        }
    }
}
