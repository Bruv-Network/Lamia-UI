package dev.lamia.ui.style;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import java.util.Set;
import org.junit.jupiter.api.Test;

class CascadeTest {

    record Node(String styleType, String styleId, Set<String> classes, Set<PseudoState> states, Node styleParent)
            implements Styleable {
        @Override
        public boolean hasStyleClass(String name) {
            return classes.contains(name);
        }

        @Override
        public boolean hasState(PseudoState state) {
            return states.contains(state);
        }
    }

    private static final Node ROOT = new Node("box", "root", Set.of("panel"), Set.of(), null);
    private static final Node ROW = new Node("box", null, Set.of("row"), Set.of(), ROOT);
    private static final Node BUTTON = new Node("button", "ok", Set.of("primary"), Set.of(PseudoState.HOVER), ROW);

    private static Stylesheet sheet(String text) {
        Stylesheet.Parsed parsed = Stylesheet.parse("t", text);
        assertEquals(List.of(), parsed.problems());
        return parsed.sheet();
    }

    @Test
    void selectorsMatchDescendantChildAndStates() {
        assertTrue(Selector.parse(".panel button").matches(BUTTON));
        assertFalse(Selector.parse(".panel > button").matches(BUTTON));
        assertTrue(Selector.parse(".row > button:hover").matches(BUTTON));
        assertFalse(Selector.parse("button:disabled").matches(BUTTON));
        assertTrue(Selector.parse("#root .row #ok.primary").matches(BUTTON));
        assertTrue(Selector.parse("*").matches(ROOT));
    }

    @Test
    void specificityThenOrderDecide() {
        assertEquals(10101, Selector.parse("#a .b c").specificity());
        Cascade cascade = new Cascade(List.of(new Cascade.Sheet(sheet("""
                #ok { width: 30; }
                button.primary { width: 20; }
                button { width: 10; height: 5; }
                button { height: 6; }
                """), Origin.STYLESHEET)));
        ComputedStyle style = cascade.compute(BUTTON, List.of(), List.of(), null, null);
        assertEquals(Length.px(30F), style.get(Properties.WIDTH));
        assertEquals(Length.px(6F), style.get(Properties.HEIGHT));
    }

    @Test
    void repeatsCountTowardSpecificityAndTwoIdsMatchNothing() {
        assertEquals(200, Selector.parse(".a.a").specificity());
        assertEquals(20000, Selector.parse("#ok#ok").specificity());
        assertTrue(Selector.parse("#ok#ok").matches(BUTTON));
        assertFalse(Selector.parse("#ok#other").matches(BUTTON));
        Cascade cascade = new Cascade(List.of(new Cascade.Sheet(sheet("""
                .primary.primary { width: 2; }
                .primary { width: 1; }
                """), Origin.STYLESHEET)));
        assertEquals(Length.px(2F), cascade.compute(BUTTON, List.of(), List.of(), null, null).get(Properties.WIDTH));
    }

    @Test
    void originAndImportanceOutrankSpecificity() {
        Cascade cascade = new Cascade(List.of(
                new Cascade.Sheet(sheet("button { width: 1 !important; color: #111111 !important; }"), Origin.DEFAULT),
                new Cascade.Sheet(sheet("#ok.primary { width: 2; height: 2; color: #222222 !important; }"), Origin.STYLESHEET)));
        List<Declaration> inline = Properties.declarations("height", "3", false);
        ComputedStyle style = cascade.compute(BUTTON, inline, List.of(), null, null);
        assertEquals(Length.px(1F), style.get(Properties.WIDTH));
        assertEquals(Length.px(3F), style.get(Properties.HEIGHT));
        assertEquals(0xFF222222, style.get(Properties.COLOR));
    }

    @Test
    void inheritedPropertiesFlowDownOthersReset() {
        Cascade cascade = new Cascade(List.of(new Cascade.Sheet(sheet(".row { color: #00ff00; width: 50; }"), Origin.STYLESHEET)));
        ComputedStyle row = cascade.compute(ROW, List.of(), List.of(), null, null);
        ComputedStyle button = cascade.compute(BUTTON, List.of(), List.of(), row, null);
        assertEquals(0xFF00FF00, button.get(Properties.COLOR));
        assertEquals(Length.AUTO, button.get(Properties.WIDTH));
        assertEquals(ComputedStyle.Change.LAYOUT, row.changeFrom(button));
    }
}
