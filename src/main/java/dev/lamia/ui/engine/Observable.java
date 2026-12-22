package dev.lamia.ui.engine;

import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.function.Consumer;
import java.util.function.Function;

/** A value that notifies subscribers when it changes. Single-threaded: the client render thread. */
public class Observable<T> {

    private T value;
    private final List<Consumer<? super T>> listeners = new ArrayList<>();
    private Consumer<? super T>[] snapshot;

    public Observable(T initial) {
        this.value = initial;
    }

    public static <T> Observable<T> of(T initial) {
        return new Observable<>(initial);
    }

    public T get() {
        return value;
    }

    /**
     * Notifies subscribers only when the new value differs by {@code equals}. A listener that sets a newer value
     * ends this round: the nested call has already told everyone the newer one.
     */
    @SuppressWarnings("unchecked")
    public void set(T next) {
        if (Objects.equals(value, next)) return;
        value = next;
        int n = listeners.size();
        if (n == 0) return;
        if (n == 1) {
            listeners.get(0).accept(next);
            return;
        }
        Consumer<? super T>[] copy = snapshot;
        if (copy == null) {
            copy = listeners.toArray(new Consumer[n]);
            snapshot = copy;
        }
        for (Consumer<? super T> listener : copy) {
            if (value != next) return;
            listener.accept(next);
        }
    }

    /** Calls {@code listener} now with the current value and on every change until unsubscribed. */
    public Subscription subscribe(Consumer<? super T> listener) {
        beforeSubscribe();
        listeners.add(listener);
        snapshot = null;
        listener.accept(value);
        return () -> {
            if (listeners.remove(listener)) {
                snapshot = null;
                afterUnsubscribe();
            }
        };
    }

    public int subscriberCount() {
        return listeners.size();
    }

    protected void beforeSubscribe() {}

    protected void afterUnsubscribe() {}

    /**
     * A derived value. It follows this one through a single upstream subscription held while it has subscribers,
     * and reads afresh when the first one arrives.
     */
    public <R> Observable<R> map(Function<? super T, ? extends R> mapper) {
        Observable<T> source = this;
        return new Observable<>(mapper.apply(value)) {
            private Subscription upstream;

            @Override
            protected void beforeSubscribe() {
                if (upstream == null) upstream = source.subscribe(v -> set(mapper.apply(v)));
            }

            @Override
            protected void afterUnsubscribe() {
                if (subscriberCount() == 0 && upstream != null) {
                    upstream.close();
                    upstream = null;
                }
            }

            @Override
            public R get() {
                return upstream == null ? mapper.apply(source.get()) : super.get();
            }
        };
    }
}
