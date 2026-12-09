package dev.lamia.ui.engine;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import dev.lamia.ui.style.PseudoState;
import dev.lamia.ui.style.Stylesheet;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.Test;

class DragDropTest {

    /** Root 100x100 holding three 20x20 cells in a row: a source, a target for strings, a target for numbers. */
    private Element source, words, numbers;
    private Ui ui;
    private final List<String> log = new ArrayList<>();

    private void build() {
        source = new Element().addClass("cell").onClick(() -> log.add("click"));
        words = new Element().addClass("cell");
        numbers = new Element().addClass("cell");
        DragDrop.source(source, () -> "apple");
        DragDrop.target(words, String.class, value -> log.add("drop " + value));
        DragDrop.target(numbers, Integer.class, value -> log.add("number " + value));
        for (EventType<DragEvent> type : List.of(EventType.DRAG_START, EventType.DRAG_ENTER, EventType.DRAG_LEAVE,
                EventType.DRAG_END)) {
            for (Element e : List.of(source, words, numbers)) {
                e.on(type, event -> log.add(type + (type == EventType.DRAG_END ? " " + event.dropped() : "")));
            }
        }
        ui = new Ui(new Element().add(source, words, numbers));
        ui.stylesheet(Stylesheet.parse("t", """
                box { align-items: flex-start; }
                .cell { width: 20; height: 20; }
                """).sheet());
        ui.resize(100, 100);
        ui.update();
    }

    @Test
    void aDragCarriesItsValueToATargetThatAcceptsIt() {
        build();
        Input input = ui.input();
        input.pointerDown(5, 5, 0, 0, false);
        input.pointerDrag(15, 5, 0, 0, 10, 0);
        assertTrue(source.hasState(PseudoState.DRAGGING));
        assertEquals("apple", input.dragged());
        input.pointerDrag(25, 5, 0, 0, 10, 0);
        assertTrue(words.hasState(PseudoState.DRAG_OVER));
        input.pointerUp(25, 5, 0, 0);
        assertEquals(List.of("drag-start", "drag-enter", "drop apple", "drag-end true"), log);
        assertFalse(source.hasState(PseudoState.DRAGGING));
        assertFalse(words.hasState(PseudoState.DRAG_OVER));
        assertNull(input.dragged());
    }

    @Test
    void aTargetForAnotherTypeIsPassedOverAndTheDragCancels() {
        build();
        Input input = ui.input();
        input.pointerDown(5, 5, 0, 0, false);
        input.pointerDrag(45, 5, 0, 0, 40, 0);
        assertFalse(numbers.hasState(PseudoState.DRAG_OVER));
        input.pointerUp(45, 5, 0, 0);
        assertEquals(List.of("drag-start", "drag-end false"), log);
    }

    @Test
    void aSmallMoveIsStillAClick() {
        build();
        Input input = ui.input();
        input.pointerDown(5, 5, 0, 0, false);
        input.pointerDrag(7, 5, 0, 0, 2, 0);
        input.pointerUp(7, 5, 0, 0);
        assertEquals(List.of("click"), log);
    }

    @Test
    void escapeCancelsAndSwallowsTheRelease() {
        build();
        Input input = ui.input();
        input.pointerDown(5, 5, 0, 0, false);
        input.pointerDrag(25, 5, 0, 0, 20, 0);
        assertTrue(input.keyDown(Key.ESCAPE, 256, 0, Key.Shortcut.NONE));
        assertTrue(input.pointerUp(25, 5, 0, 0));
        assertEquals(List.of("drag-start", "drag-enter", "drag-end false"), log);
        assertFalse(words.hasState(PseudoState.DRAG_OVER));
    }

    @Test
    void aModalLayerTakesThePointerAndKeepsTabInside() {
        build();
        source.focusable(true);
        Element ok = new Element().focusable(true).style("width: 10; height: 10");
        Element cancel = new Element().focusable(true).style("width: 10; height: 10");
        Ui.Layer modal = ui.openModal(new Element().add(ok, cancel));
        ui.update();
        assertSame(modal.content().parent(), ui.elementAt(25, 50), "the backdrop stops the search");
        assertEquals(List.of(ok, cancel), ui.input().focusOrder());
        modal.close();
        assertEquals(List.of(source), ui.input().focusOrder());
    }
}
