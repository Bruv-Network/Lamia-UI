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

class InputTest {

    /** Root 100x100; .a and .b are 20x20 side by side at y 0, each holding a 10x10 .inner. */
    private Element root, a, b, innerA, innerB;
    private Ui ui;

    private void build() {
        innerA = new Element().addClass("inner");
        innerB = new Element().addClass("inner");
        a = new Element().addClass("cell").add(innerA);
        b = new Element().addClass("cell").add(innerB);
        root = new Element().add(a, b);
        ui = new Ui(root);
        ui.stylesheet(Stylesheet.parse("t", """
                box { align-items: flex-start; }
                .cell { width: 20; height: 20; }
                .inner { width: 10; height: 10; }
                """).sheet());
        ui.resize(100, 100);
        ui.update();
    }

    @Test
    void eventsCaptureDownThenBubbleUpAndStopWhereAsked() {
        build();
        List<String> order = new ArrayList<>();
        root.onCapture(EventType.POINTER_DOWN, e -> order.add("root capture"));
        a.onCapture(EventType.POINTER_DOWN, e -> order.add("a capture"));
        innerA.on(EventType.POINTER_DOWN, e -> order.add("inner " + e.phase()));
        a.on(EventType.POINTER_DOWN, e -> {
            order.add("a bubble, target " + (e.target() == innerA));
            e.stopPropagation();
        });
        root.on(EventType.POINTER_DOWN, e -> order.add("root bubble"));
        assertTrue(ui.input().pointerDown(5, 5, 0, 0, false));
        assertEquals(List.of("root capture", "a capture", "inner TARGET", "a bubble, target true"), order);
    }

    @Test
    void clicksGoToTheCommonAncestorOfPressAndRelease() {
        build();
        List<Element> clicked = new ArrayList<>();
        root.on(EventType.CLICK, e -> clicked.add(e.target()));
        ui.input().pointerDown(5, 5, 0, 0, false);
        ui.input().pointerUp(15, 15, 0, 0);
        ui.input().pointerDown(5, 5, 0, 0, true);
        ui.input().pointerUp(5, 5, 0, 0);
        ui.input().pointerDown(5, 5, 0, 0, false);
        ui.input().pointerUp(25, 5, 0, 0);
        assertEquals(List.of(a, innerA, root), clicked);
    }

    @Test
    void hoverAndActiveFollowThePointerChain() {
        build();
        ui.input().pointerMove(5, 5);
        assertTrue(innerA.hasState(PseudoState.HOVER) && a.hasState(PseudoState.HOVER) && root.hasState(PseudoState.HOVER));
        List<String> seen = new ArrayList<>();
        a.on(EventType.LEAVE, e -> seen.add("leave a"));
        b.on(EventType.ENTER, e -> seen.add("enter b"));
        innerA.on(EventType.LEAVE, e -> seen.add("leave inner"));
        ui.input().pointerMove(25, 5);
        assertEquals(List.of("leave inner", "leave a", "enter b"), seen);
        assertFalse(a.hasState(PseudoState.HOVER));
        assertTrue(root.hasState(PseudoState.HOVER));

        ui.input().pointerDown(25, 5, 0, 0, false);
        assertTrue(b.hasState(PseudoState.ACTIVE) && root.hasState(PseudoState.ACTIVE));
        ui.input().pointerUp(25, 5, 0, 0);
        assertFalse(b.hasState(PseudoState.ACTIVE));
    }

    @Test
    void dragsGoToWherePressBeganEvenOffIt() {
        build();
        List<String> drags = new ArrayList<>();
        innerA.on(EventType.DRAG, e -> drags.add(e.x() + "," + e.dx()));
        ui.input().pointerDown(5, 5, 0, 0, false);
        ui.input().pointerDrag(60, 60, 0, 0, 55F, 55F);
        assertFalse(ui.input().pointerDrag(60, 60, 1, 0, 1F, 1F));
        ui.input().pointerUp(60, 60, 0, 0);
        assertEquals(List.of("60.0,55.0"), drags);
        assertNull(ui.input().pressed());
    }

    @Test
    void tabCyclesFocusableElementsInHtmlOrder() {
        build();
        a.focusable(true);
        b.focusable(true).tabIndex(1);
        innerA.focusable(true);
        innerB.focusable(true).disabled(true);
        ui.update();
        assertEquals(List.of(b, a, innerA), ui.input().focusOrder());
        assertTrue(ui.input().keyDown(Key.TAB, 0, 0, Key.Shortcut.NONE));
        assertSame(b, ui.input().focused());
        assertTrue(b.hasState(PseudoState.FOCUSED));
        ui.input().keyDown(Key.TAB, 0, Key.SHIFT, Key.Shortcut.NONE);
        assertSame(innerA, ui.input().focused());
        assertFalse(b.isFocused());
    }

    @Test
    void pressingFocusesTheNearestFocusableAncestorAndEnterClicksIt() {
        build();
        a.focusable(true);
        int[] clicks = {0};
        a.onClick(() -> clicks[0]++);
        ui.input().pointerDown(5, 5, 0, 0, false);
        ui.input().pointerUp(5, 5, 0, 0);
        assertSame(a, ui.input().focused());
        assertEquals(1, clicks[0]);
        assertTrue(ui.input().keyDown(Key.ENTER, 0, 0, Key.Shortcut.NONE));
        assertEquals(2, clicks[0]);
        ui.input().pointerDown(50, 50, 0, 0, false);
        assertNull(ui.input().focused(), "pressing empty space clears focus");
        assertFalse(ui.input().keyDown(Key.ESCAPE, 0, 0, Key.Shortcut.NONE), "unused keys go back to the host");
    }

    @Test
    void disabledElementsGetNoPressAndDetachedOnesAreForgotten() {
        build();
        List<String> seen = new ArrayList<>();
        a.on(EventType.POINTER_DOWN, e -> seen.add("down"));
        a.disabled(true);
        assertFalse(ui.input().pointerDown(5, 5, 0, 0, false));
        assertEquals(List.of(), seen);

        b.focusable(true).focus();
        ui.input().pointerMove(25, 5);
        root.remove(b);
        assertNull(ui.input().focused());
        assertFalse(ui.input().hovered() == innerB);
    }

    @Test
    void scrollOffsetsMoveChildrenWithoutALayoutPass() {
        class Scroller extends Element {
            void scrollTo(float y) {
                setScroll(0F, y);
            }
        }
        Scroller scroller = new Scroller();
        Element child = new Element().style("width: 10; height: 10");
        scroller.add(child);
        Ui ui = new Ui(new Element().add(scroller));
        ui.resize(100, 100);
        ui.update();
        int passes = ui.layoutPasses();
        scroller.scrollTo(4F);
        ui.update();
        assertEquals(-4, child.y());
        assertEquals(passes, ui.layoutPasses());
    }

    @Test
    void changesMadeAfterPlacementSettleInTheSameUpdate() {
        Element follower = new Element().style("width: 10; height: 10");
        Element leader = new Element() {
            @Override
            protected void onPlaced() {
                follower.style("width: " + (width() + 5));
            }
        }.style("width: 20; height: 10");
        Ui ui = new Ui(new Element().style("align-items: flex-start").add(leader, follower));
        ui.resize(100, 100);
        ui.update();
        assertEquals(25, follower.width());
    }

    @Test
    void closingClearsHoverFocusAndActiveSoAReopenedTreeShowsNone() {
        build();
        a.focusable(true);
        ui.input().pointerDown(5, 5, 0, 0, false);
        assertTrue(a.isFocused() && a.hasState(PseudoState.HOVER) && root.hasState(PseudoState.ACTIVE));
        ui.close();
        ui.open();
        for (Element e : List.of(root, a, innerA)) {
            assertFalse(e.hasState(PseudoState.HOVER) || e.hasState(PseudoState.ACTIVE) || e.isFocused(), e.toString());
        }
        ui.update();
        ui.input().keyDown(Key.TAB, 0, 0, Key.Shortcut.NONE);
        assertEquals(1, List.of(root, a, b, innerA, innerB).stream().filter(Element::isFocused).count());
    }

    @Test
    void losingThePressedElementReleasesTheWholePressChain() {
        build();
        ui.input().pointerDown(5, 5, 0, 0, false);
        a.remove(innerA);
        assertFalse(a.hasState(PseudoState.ACTIVE) || root.hasState(PseudoState.ACTIVE));
        assertTrue(ui.input().pointerUp(5, 5, 0, 0), "the release of a press Lamia used stays with Lamia");
    }

    @Test
    void aPressLeftToTheHostKeepsItsDragAndReleaseThere() {
        build();
        assertFalse(ui.input().pointerDown(90, 90, 0, 0, false), "a press on the bare root goes to vanilla");
        assertFalse(ui.input().pointerDrag(91, 91, 0, 0, 1F, 1F));
        assertFalse(ui.input().pointerUp(91, 91, 0, 0));
    }

    @Test
    void keysStopReachingAFocusedElementOnceItIsDisabled() {
        build();
        List<Integer> typed = new ArrayList<>();
        a.focusable(true).on(EventType.CHAR, (CharEvent e) -> {
            typed.add(e.codePoint());
            e.consume();
        });
        a.focus();
        assertTrue(ui.input().charTyped('x', 0));
        a.disabled(true);
        assertFalse(ui.input().charTyped('y', 0), "the host gets the key instead");
        assertEquals(List.of((int) 'x'), typed);
        assertNull(ui.input().focused());
    }
}
