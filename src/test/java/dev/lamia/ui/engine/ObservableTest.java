package dev.lamia.ui.engine;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.Test;

class ObservableTest {

    @Test
    void mapRunsOncePerChangeAndReadsFreshWhenIdle() {
        Observable<Integer> source = Observable.of(1);
        int[] calls = {0};
        Observable<Integer> doubled = source.map(v -> {
            calls[0]++;
            return v * 2;
        });
        source.set(5);
        assertEquals(10, doubled.get());
        List<Integer> a = new ArrayList<>(), b = new ArrayList<>();
        Subscription first = doubled.subscribe(a::add);
        doubled.subscribe(b::add);
        calls[0] = 0;
        source.set(6);
        assertEquals(1, calls[0]);
        assertEquals(List.of(10, 12), a);
        assertEquals(List.of(10, 12), b);
        assertEquals(1, source.subscriberCount());
        first.close();
        assertEquals(1, source.subscriberCount());
    }

    @Test
    void aNestedSetEndsTheOuterRound() {
        Observable<Integer> value = Observable.of(0);
        List<Integer> late = new ArrayList<>();
        value.subscribe(v -> {
            if (v == 1) value.set(2);
        });
        value.subscribe(late::add);
        value.set(1);
        assertEquals(List.of(0, 2), late);
        assertEquals(2, value.get());
    }
}
