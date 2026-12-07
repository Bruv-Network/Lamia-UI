package dev.lamia.ui.element;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import dev.lamia.ui.RecordingPainter;
import dev.lamia.ui.engine.Element;
import dev.lamia.ui.engine.Key;
import dev.lamia.ui.engine.Ui;
import dev.lamia.ui.paint.Background;
import dev.lamia.ui.style.Properties;
import dev.lamia.ui.style.PseudoState;
import dev.lamia.ui.style.Stylesheet;
import java.util.ArrayList;
import java.util.List;
import java.util.stream.IntStream;
import org.junit.jupiter.api.Test;

/** The scrolling elements, with rows made of plain elements so no client font is needed. */
class ElementsTest {

    private static final String THEME = """
            box { align-items: flex-start; }
            scroll, list { flex-direction: row; width: 100; height: 50; align-items: stretch; }
            viewport { flex-grow: 1; flex-direction: column; overflow: hidden; align-items: stretch; }
            scroll > viewport > .content { flex-shrink: 0; flex-direction: column; }
            scrollbar { width: 6; flex-shrink: 0; }
            scrollbar > .thumb { position: absolute; top: 0; left: 0; width: 6; height: 8; }
            """;

    private static Ui ui(Element content) {
        Ui ui = new Ui(new Element().add(content));
        ui.stylesheet(Stylesheet.parse("theme", THEME).sheet());
        ui.resize(200, 200);
        ui.update();
        return ui;
    }

    private static ListView<Integer> numbers(List<String> bindings) {
        ListView<Integer> list = new ListView<>(10, () -> new Element("row"),
                (row, item, index) -> bindings.add(item + "@" + index));
        list.items(IntStream.range(0, 1000).boxed().toList());
        return list;
    }

    @Test
    void aListBuildsOnlyTheRowsInView() {
        List<String> bindings = new ArrayList<>();
        ListView<Integer> list = numbers(bindings);
        Ui ui = ui(list);
        assertEquals(6, list.children().get(0).children().size(), "50 px of 10 px rows, plus one partly shown");
        assertEquals(List.of("0@0", "1@1", "2@2", "3@3", "4@4", "5@5"), bindings);
        assertTrue(ui.elementCount() < 20);

        bindings.clear();
        ui.input().scroll(10, 10, 0, -3);
        ui.update();
        assertEquals(30F, list.scroll());
        assertEquals(List.of("3@3", "4@4", "5@5", "6@6", "7@7", "8@8"), bindings);
        list.scrollTo(1_000_000);
        assertEquals(1000 * 10 - 50, list.scroll());
    }

    @Test
    void aListSelectsByClickAndKeyboardAndActivatesOnDoubleClick() {
        ListView<Integer> list = numbers(new ArrayList<>());
        List<Integer> activated = new ArrayList<>();
        list.onActivate(activated::add);
        Ui ui = ui(list);
        ui.input().pointerDown(10, 15, 0, 0, false);
        ui.input().pointerUp(10, 15, 0, 0);
        assertEquals(1, list.selection().get());
        ui.update();
        Element secondRow = list.children().get(0).children().get(1);
        assertTrue(secondRow.hasState(PseudoState.CHECKED));

        ui.input().pointerDown(10, 15, 0, 0, true);
        ui.input().pointerUp(10, 15, 0, 0);
        assertEquals(List.of(1), activated);

        ui.input().keyDown(Key.END, 0, 0, Key.Shortcut.NONE);
        ui.update();
        assertEquals(999, list.selection().get());
        assertEquals(1000 * 10 - 50, list.scroll(), "the selected row is scrolled into view");
        ui.input().keyDown(Key.ENTER, 0, 0, Key.Shortcut.NONE);
        assertEquals(List.of(1, 999), activated);
    }

    @Test
    void aScrollViewClampsAndItsThumbTracksTheOffset() {
        ScrollView scroll = new ScrollView();
        for (int i = 0; i < 10; i++) scroll.content().add(new Element().style("height: 20"));
        Ui ui = ui(scroll);
        assertEquals(150F, scroll.maxScroll(), "200 px of content in a 50 px view");
        ui.input().scroll(10, 10, 0, -2);
        ui.update();
        assertEquals(20F, scroll.scroll());
        assertEquals(-20, scroll.content().y());
        scroll.scrollTo(-5);
        assertEquals(0F, scroll.scroll());

        Element bar = scroll.children().get(1);
        Element thumb = bar.children().get(0);
        assertEquals(32, thumb.height(), "vanilla never draws a list thumb shorter than 32 px");
        scroll.scrollTo(150);
        ui.update();
        float thumbTop = thumb.y() + thumb.computedStyle().get(Properties.TRANSFORM).translateY();
        assertEquals(bar.y() + bar.height() - thumb.height(), Math.round(thumbTop));
    }

    @Test
    void aScrollViewWithoutOverflowHidesItsBarAndLeavesTheWheel() {
        ScrollView scroll = new ScrollView();
        scroll.content().add(new Element().style("height: 20"));
        Ui ui = ui(scroll);
        assertEquals(0F, scroll.maxScroll());
        assertTrue(!ui.input().scroll(10, 10, 0, -1), "a view with nothing to scroll leaves the wheel to the host");
        assertTrue(!scroll.children().get(1).isShown());
        assertNull(ui.input().focused());
    }

    @Test
    void pickOnPressSelectsAsTheButtonGoesDownAndRevealWaitsForLayout() {
        ListView<Integer> list = numbers(new ArrayList<>());
        list.pickOnPress(true);
        List<Integer> activated = new ArrayList<>();
        list.onActivate(activated::add);
        list.reveal(40);
        Ui ui = ui(list);
        assertEquals(40 * 10 + 10 - 50, list.scroll(), "a reveal asked for before layout lands once there is one");

        float rowY = 40 * 10 - list.scroll() + 5;
        ui.input().pointerDown(10, rowY, 0, 0, false);
        assertEquals(40, list.selection().get(), "picked on press, before any release");
        ui.input().pointerUp(10, rowY, 0, 0);
        ui.input().pointerDown(10, rowY, 0, 0, true);
        assertEquals(List.of(40), activated);
    }

    /** Items 0..99 are 10 px tall when even and 30 px when odd: 2000 px in all. */
    @Test
    void aListWithItemHeightsPlacesRowsByTheirOwnHeight() {
        List<String> bindings = new ArrayList<>();
        ListView<Integer> list = new ListView<>(n -> n % 2 == 0 ? 10 : 30, () -> new Element("row"),
                (row, item, index) -> bindings.add(item + "@" + index));
        list.items(IntStream.range(0, 100).boxed().toList());
        Ui ui = ui(list);
        assertEquals(1950F, list.maxScroll(), "2000 px of rows in a 50 px view");
        Element viewport = list.children().get(0);
        assertEquals(30, viewport.children().get(1).height(), "an odd item's row is 30 px");
        list.scrollTo(45);
        ui.update();
        assertTrue(bindings.contains("2@2") && bindings.contains("3@3"), "item 2 starts at 40 px: " + bindings);
        assertEquals(-5, viewport.children().get(0).y() - viewport.y(), "the first row sits 5 px above the view");
        list.reveal(99);
        assertEquals(1950F, list.scroll(), "revealing the last item scrolls to its bottom");
    }

    @Test
    void fluentSettersReturnTheCallersType() {
        ScrollView scroll = new ScrollView().addClass("notes").style("height: 30").id("log");
        assertEquals("log", scroll.id());
        assertTrue(scroll.hasStyleClass("notes"));
    }

    @Test
    void aSpriteBarShowsWholePixelsFromItsEdge() {
        Background.Sprite gauge = new Background.Sprite("t", 256, 256, 176, 30, 16, 34, 0xFFFFFFFF);
        SpriteBar up = new SpriteBar(gauge, SpriteBar.Direction.UP).pixels(10);
        SpriteBar right = new SpriteBar(gauge, SpriteBar.Direction.RIGHT).pixels(99);
        Ui ui = ui(new Element().add(up, right));
        RecordingPainter painter = new RecordingPainter();
        ui.paint(painter);
        assertEquals(List.of("texture 0,24 16x10 uv 176,54 16x10", "texture 16,0 16x34 uv 176,30 16x34"), painter.calls);
        assertEquals(16, right.pixels(), "clamped to the region's width");
    }
}
