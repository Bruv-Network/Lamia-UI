package dev.lamia.ui.engine;

import static org.junit.jupiter.api.Assertions.assertEquals;

import dev.lamia.ui.RecordingPainter;
import dev.lamia.ui.style.Stylesheet;
import java.util.List;
import org.junit.jupiter.api.Test;

/** Painting skips subtrees that reach nothing on screen or inside the clips above them. */
class CullingTest {

    private static final String CSS = """
            box { align-items: flex-start; flex-direction: column; }
            .clip { overflow: hidden; width: 40; height: 20; background: #000000; }
            .item { width: 30; height: 10; flex-shrink: 0; }
            .a { background: #ff0000; }
            .b { background: #00ff00; }
            .c { background: #0000ff; }
            .d { background: #ffffff; }
            """;

    private static Ui ui(Element root, String css) {
        Ui ui = new Ui(root);
        Stylesheet.Parsed parsed = Stylesheet.parse("t", css);
        assertEquals(List.of(), parsed.problems());
        ui.stylesheet(parsed.sheet());
        ui.resize(100, 100);
        ui.update();
        return ui;
    }

    private static List<String> fills(Ui ui) {
        RecordingPainter painter = new RecordingPainter();
        ui.paint(painter);
        return painter.calls.stream().filter(c -> c.startsWith("fill")).toList();
    }

    @Test
    void childrenPastAClipAreSkipped() {
        Element clip = new Element().addClass("clip").add(new Element().addClass("item", "a"),
                new Element().addClass("item", "b"), new Element().addClass("item", "c"), new Element().addClass("item", "d"));
        Ui ui = ui(new Element().add(clip), CSS);
        // The third row touches the clip's edge, within the margin kept for anti-aliasing; the fourth is past it.
        assertEquals(List.of("fill 0,0,40,20 ff000000", "fill 0,0,30,10 ffff0000", "fill 0,10,30,20 ff00ff00",
                "fill 0,20,30,30 ff0000ff"), fills(ui));
    }

    @Test
    void elementsPastTheViewportAreSkipped() {
        Element far = new Element().addClass("item", "a").style("position: absolute; left: 150; top: 0");
        Element near = new Element().addClass("item", "b");
        Ui ui = ui(new Element().add(near, far), CSS);
        assertEquals(List.of("fill 0,0,30,10 ff00ff00"), fills(ui));
    }

    @Test
    void aTransformBringingAnElementIntoViewKeepsIt() {
        Element moved = new Element().addClass("item", "a")
                .style("position: absolute; left: 150; top: 0; transform: translate(-140px, 0)");
        Ui ui = ui(new Element().add(moved), CSS);
        assertEquals(List.of("fill 150,0,180,10 ffff0000"), fills(ui), "drawn where the transform puts it");
    }

    @Test
    void scrollingBringsSkippedChildrenBack() {
        Element clip = new Element().addClass("clip").add(new Element().addClass("item", "a"),
                new Element().addClass("item", "b"), new Element().addClass("item", "c"));
        Ui ui = ui(new Element().add(clip), CSS);
        clip.setScroll(0F, 20F);
        ui.update();
        assertEquals(List.of("fill 0,0,40,20 ff000000", "fill 0,-10,30,0 ff00ff00", "fill 0,0,30,10 ff0000ff"), fills(ui),
                "the first row scrolled past the margin; the second touches the clip's edge");
    }

    @Test
    void aZIndexChangeReordersPainting() {
        Element a = new Element().addClass("item", "a"), b = new Element().addClass("item", "b");
        Ui ui = ui(new Element().add(a, b), CSS);
        assertEquals(List.of("fill 0,0,30,10 ffff0000", "fill 0,10,30,20 ff00ff00"), fills(ui));
        a.style("z-index: 1");
        ui.update();
        assertEquals(List.of("fill 0,10,30,20 ff00ff00", "fill 0,0,30,10 ffff0000"), fills(ui));
    }
}
