package dev.lamia.ui.engine;

import java.util.function.Consumer;
import java.util.function.Predicate;
import java.util.function.Supplier;

/**
 * Drag and drop of a value between elements of one UI. A primary press on a source that moves past
 * {@link #THRESHOLD} pixels starts a drag: the source turns {@code :dragging}, a ghost follows the pointer, and the
 * nearest target under it that accepts the value turns {@code :drag-over}. Releasing there drops it; Escape or a
 * release anywhere else cancels. The drag replaces the press's own drag events and click.
 */
public final class DragDrop {

    /** Pixels the pointer moves before a press on a source becomes a drag, so a click stays a click. */
    public static final float THRESHOLD = 4F;

    record Source(Supplier<?> value, Supplier<Element> ghost) {}

    record Target(Predicate<Object> accepts, Consumer<Object> drop) {}

    static final Attribute<Source> SOURCE = new Attribute<>("drag-source");
    static final Attribute<Target> TARGET = new Attribute<>("drop-target");

    private DragDrop() {}

    /**
     * Makes {@code element} draggable, carrying {@code value()} as read when the drag starts; a null value starts no
     * drag. The ghost is the element itself, translucent.
     */
    public static <S extends Element> S source(S element, Supplier<?> value) {
        return source(element, value, null);
    }

    /** As {@link #source(Element, Supplier)}, with {@code ghost} built per drag and drawn at the pointer instead. */
    public static <S extends Element> S source(S element, Supplier<?> value, Supplier<Element> ghost) {
        return element.attribute(SOURCE, new Source(value, ghost));
    }

    /** Lets {@code element} take a dragged value of {@code type} that {@code accepts} allows. */
    public static <S extends Element, T> S target(S element, Class<T> type, Predicate<? super T> accepts,
                                                 Consumer<? super T> drop) {
        return element.attribute(TARGET, new Target(
                value -> type.isInstance(value) && accepts.test(type.cast(value)),
                value -> drop.accept(type.cast(value))));
    }

    /** As {@link #target(Element, Class, Predicate, Consumer)}, taking every value of {@code type}. */
    public static <S extends Element, T> S target(S element, Class<T> type, Consumer<? super T> drop) {
        return target(element, type, value -> true, drop);
    }
}
