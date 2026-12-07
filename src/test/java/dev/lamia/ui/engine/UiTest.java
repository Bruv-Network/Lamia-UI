package dev.lamia.ui.engine;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import dev.lamia.ui.RecordingPainter;
import dev.lamia.ui.layout.Measure;
import dev.lamia.ui.paint.Painter;
import dev.lamia.ui.style.PseudoState;
import dev.lamia.ui.style.Stylesheet;
import java.util.List;
import org.junit.jupiter.api.Test;

class UiTest {

    private static Ui ui(Element root, String css, float width, float height) {
        Ui ui = new Ui(root);
        if (css != null) {
            Stylesheet.Parsed parsed = Stylesheet.parse("t", css);
            assertEquals(List.of(), parsed.problems());
            ui.stylesheet(parsed.sheet());
        }
        ui.resize(width, height);
        ui.update();
        return ui;
    }

    private static String bounds(Element e) {
        return e.x() + "," + e.y() + " " + e.width() + "x" + e.height();
    }

    /** Sizes are border-box, as in Yoga and LDLib2: padding sits inside the declared height. */
    @Test
    void flexRowGrowsAndPercentagesResolveAgainstTheParent() {
        Element a = new Element().addClass("grow");
        Element b = new Element().addClass("grow");
        Element half = new Element().id("half");
        Element row = new Element().addClass("row").add(a, b);
        Element root = new Element().add(row, half);
        ui(root, """
                box { flex-direction: column; }
                .row { flex-direction: row; height: 20; padding: 5; gap: 10; }
                .grow { flex-grow: 1; }
                #half { width: 50%; height: 10; margin-left: 4; }
                """, 200, 100);
        assertEquals("0,0 200x20", bounds(row));
        assertEquals("5,5 90x10", bounds(a));
        assertEquals("105,5 90x10", bounds(b));
        assertEquals("4,20 100x10", bounds(half));
    }

    @Test
    void gridPlacesTracksAndSpans() {
        Element first = new Element();
        Element wide = new Element().addClass("wide");
        Element grid = new Element().addClass("grid").add(first, wide);
        ui(new Element().add(grid), """
                .grid { display: grid; width: 90; grid-template-columns: repeat(3, 1fr); grid-template-rows: 10px 10px; }
                .wide { grid-column: span 2; grid-row: 2; }
                """, 200, 100);
        assertEquals("0,0 30x10", bounds(first));
        assertEquals("0,10 60x10", bounds(wide));
    }

    @Test
    void measuredLeavesSizeFromContentAndRemeasureOnInvalidate() {
        class Fixed extends Element {
            int width = 30;

            @Override
            protected Measure measure() {
                return (kw, kh, aw, ah) -> new Measure.Size(width, 9);
            }

            void grow() {
                width = 50;
                invalidateMeasure();
            }
        }
        Fixed leaf = new Fixed();
        Ui ui = ui(new Element().add(leaf), "box { align-items: flex-start; }", 200, 100);
        assertEquals("0,0 30x9", bounds(leaf));
        int passes = ui.layoutPasses();
        ui.update();
        assertEquals(passes, ui.layoutPasses());
        leaf.grow();
        ui.update();
        assertEquals("0,0 50x9", bounds(leaf));
    }

    @Test
    void statesAndClassesRestyleOnTheNextUpdate() {
        Element button = new Element("button");
        Ui ui = ui(new Element().add(button), """
                box { align-items: flex-start; }
                button { width: 10; height: 10; }
                button:hover { width: 20; }
                """, 100, 100);
        assertEquals(10, button.width());
        button.setState(PseudoState.HOVER, true);
        ui.update();
        assertEquals(20, button.width());
    }

    @Test
    void paintsBackgroundsInZOrderAndClipsOverflow() {
        Element low = new Element().addClass("low");
        Element high = new Element().addClass("high");
        Element clip = new Element().addClass("clip").add(high, low);
        Ui ui = ui(new Element().add(clip), """
                box { align-items: flex-start; }
                .clip { overflow: hidden; width: 20; height: 20; border-width: 2; background: #000000; }
                .low { width: 5; height: 5; background: #ff0000; }
                .high { width: 5; height: 5; z-index: 1; background: #00ff00; opacity: 0.5; }
                """, 100, 100);
        RecordingPainter painter = new RecordingPainter();
        ui.paint(painter);
        assertEquals(List.of(
                "fill 0,0,20,20 ff000000",
                "clip 2,2,18,18",
                "fill 7,2,12,7 ffff0000",
                "opacity 0.5",
                "fill 2,2,7,7 ff00ff00",
                "unopacity",
                "unclip"), painter.calls);
    }

    @Test
    void nineSliceCutsNineParts() {
        Element panel = new Element().addClass("panel");
        Ui ui = ui(new Element().add(panel), """
                box { align-items: flex-start; }
                .panel { width: 40; height: 30; background: nine-slice(lamiaui:p.png, 16, 16, 4); }
                """, 100, 100);
        RecordingPainter painter = new RecordingPainter();
        ui.paint(painter);
        assertEquals(List.of(
                "texture 0,0 4x4 uv 0,0 4x4",
                "texture 4,0 32x4 uv 4,0 8x4",
                "texture 36,0 4x4 uv 12,0 4x4",
                "texture 0,4 4x22 uv 0,4 4x8",
                "texture 4,4 32x22 uv 4,4 8x8",
                "texture 36,4 4x22 uv 12,4 4x8",
                "texture 0,26 4x4 uv 0,12 4x4",
                "texture 4,26 32x4 uv 4,12 8x4",
                "texture 36,26 4x4 uv 12,12 4x4"), painter.calls);
    }

    @Test
    void hitTestingFindsTheTopmostElementThroughTransforms() {
        Element under = new Element().addClass("cell");
        Element over = new Element().addClass("cell").addClass("over");
        Element spun = new Element().addClass("spun");
        Element root = new Element().add(new Element().addClass("stack").add(under, over), spun);
        Ui ui = ui(root, """
                box { align-items: flex-start; }
                .stack { width: 10; height: 10; }
                .cell { position: absolute; width: 10; height: 10; }
                .spun { width: 20; height: 4; transform: rotate(90deg); }
                """, 100, 100);
        assertSame(over, ui.elementAt(5, 5));
        assertEquals("10,0 20x4", bounds(spun));
        assertSame(spun, ui.elementAt(20, 9));
        assertSame(root, ui.elementAt(12, 1), "the unrotated box of the spun element no longer catches the point");
        assertNull(ui.elementAt(150, 1));
    }

    @Test
    void bindingsFollowAttachment() {
        Observable<String> text = Observable.of("a");
        StringBuilder seen = new StringBuilder();
        Element bound = new Element().bind(text, seen::append);
        Element root = new Element();
        new Ui(root);
        text.set("b");
        assertEquals("", seen.toString());
        root.add(bound);
        text.set("c");
        root.remove(bound);
        text.set("d");
        assertEquals("bc", seen.toString());
        assertEquals(0, text.subscriberCount());
    }

    @Test
    void addingAnExistingChildMovesItAndCyclesAreRefused() {
        Element a = new Element().id("a"), b = new Element().id("b"), c = new Element().id("c");
        Element parent = new Element().add(a, b, c);
        new Ui(parent);
        parent.add(a);
        assertEquals(List.of(b, c, a), parent.children());
        parent.insert(0, a);
        assertEquals(List.of(a, b, c), parent.children());
        parent.insert(2, a);
        assertEquals(List.of(b, a, c), parent.children());
        assertThrows(IllegalArgumentException.class, () -> a.add(a));
        assertThrows(IllegalArgumentException.class, () -> a.add(parent));
        assertThrows(IllegalArgumentException.class, () -> new Element().add(parent));
    }

    @Test
    void closingEndsBindingsAndReopeningRestoresThem() {
        Observable<String> text = Observable.of("a");
        StringBuilder seen = new StringBuilder();
        Element root = new Element().add(new Element().bind(text, seen::append));
        Ui ui = ui(root, null, 100, 100);
        ui.close();
        assertEquals(0, text.subscriberCount());
        text.set("b");
        ui.update();
        ui.paint(new RecordingPainter());
        ui.open();
        ui.open();
        assertEquals(1, text.subscriberCount());
        ui.resize(100, 100);
        ui.update();
        assertEquals("ab", seen.toString());
        assertEquals(100, root.width());
    }

    @Test
    void hitTestingStopsAtTheClipNotTheBorderBox() {
        Element spill = new Element().addClass("spill");
        Element panel = new Element().addClass("panel").add(spill);
        Ui ui = ui(new Element().add(panel), """
                box { align-items: flex-start; }
                .panel { overflow: hidden; width: 20; height: 20; border-width: 4; }
                .spill { width: 20; height: 20; margin-left: -4; }
                """, 100, 100);
        assertSame(panel, ui.elementAt(1, 10));
        assertSame(spill, ui.elementAt(6, 10));
    }

    @Test
    void findUsesSelectors() {
        Element target = new Element("label").addClass("title");
        Element root = new Element().add(new Element().addClass("header").add(target));
        assertSame(target, root.find(".header > label.title"));
        assertTrue(root.findAll("box").size() == 2);
    }

    @Test
    void contentPaintsInsideThePaddingBox() {
        class Probe extends Element {
            String seen;

            @Override
            protected void paintContent(Painter painter, int x, int y, int width, int height) {
                seen = x + "," + y + " " + width + "x" + height;
            }
        }
        Probe probe = new Probe();
        Ui ui = ui(new Element().add(probe), """
                box { align-items: flex-start; }
                box > box { width: 30; height: 20; padding: 3 4; border-width: 1; }
                """, 100, 100);
        ui.paint(new RecordingPainter());
        assertEquals("5,4 20x12", probe.seen);
    }
}
