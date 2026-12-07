package dev.lamia.ui.engine;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import dev.lamia.ui.RecordingPainter;
import dev.lamia.ui.style.Length;
import dev.lamia.ui.style.Properties;
import dev.lamia.ui.style.Stylesheet;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.Test;

class LayerTest {

    private static Ui ui(Element root) {
        Ui ui = new Ui(root);
        ui.stylesheet(Stylesheet.parse("t", """
                .clip { overflow: hidden; width: 40; height: 40; background: #ff0000; }
                .popup { position: absolute; width: 50; height: 30; background: #00ff00; }
                """).sheet());
        ui.resize(200, 100);
        ui.update();
        return ui;
    }

    @Test
    void aLayerEscapesClippingPaintsLastAndIsHitFirst() {
        Element owner = new Element().addClass("owner").style("width: 10; height: 10");
        Element clip = new Element().addClass("clip").add(owner);
        Element root = new Element().add(clip);
        Ui ui = ui(root);
        Element popup = new Element().addClass("popup");
        popup.style(Properties.LEFT, Length.px(20));
        popup.style(Properties.TOP, Length.px(20));
        ui.openLayer(popup, owner, null);
        ui.update();
        assertEquals(20, popup.x());
        assertEquals(50, popup.width());
        assertSame(popup, ui.elementAt(60, 30), "outside the clipping box, the popup still hits");
        assertSame(clip, ui.elementAt(30, 10), "the layer's own root lets presses through");
        RecordingPainter painter = new RecordingPainter();
        ui.paint(painter);
        String last = painter.calls.get(painter.calls.size() - 1);
        assertTrue(last.startsWith("fill 20,20,70,50"), "the popup paints after the tree: " + painter.calls);
    }

    @Test
    void aPressOutsideTheLayerAndItsOwnerDismissesIt() {
        Element owner = new Element().style("width: 10; height: 10");
        Element other = new Element().style("width: 10; height: 10");
        Ui ui = ui(new Element().add(owner, other));
        List<String> dismissed = new ArrayList<>();
        Element popup = new Element().addClass("popup").style("left: 100; top: 50");
        Ui.Layer[] layer = new Ui.Layer[1];
        layer[0] = ui.openLayer(popup, owner, () -> {
            dismissed.add("outside");
            layer[0].close();
        });
        ui.update();
        ui.input().pointerDown(110, 60, 0, 0, false);
        ui.input().pointerUp(110, 60, 0, 0);
        assertTrue(dismissed.isEmpty(), "a press inside the popup keeps it");
        ui.input().pointerDown(5, 5, 0, 0, false);
        ui.input().pointerUp(5, 5, 0, 0);
        assertTrue(dismissed.isEmpty(), "a press on the owner keeps it, so the owner can toggle it");
        ui.input().pointerDown(15, 5, 0, 0, false);
        assertEquals(List.of("outside"), dismissed);
        assertFalse(layer[0].isOpen());
        assertEquals(null, popup.ui(), "a closed layer detaches its content");
    }

    @Test
    void closingTheUiClosesItsLayers() {
        Ui ui = ui(new Element());
        Ui.Layer layer = ui.openLayer(new Element().addClass("popup"), null, null);
        ui.close();
        assertFalse(layer.isOpen());
        assertTrue(ui.layers().isEmpty());
    }

    @Test
    void aPressThatClosesItsOwnLayerKeepsTheReleaseAndTheOwnersFocus() {
        Element owner = new Element().style("width: 10; height: 10");
        owner.focusable(true);
        Ui ui = ui(new Element().add(owner));
        owner.focus();
        Element row = new Element().addClass("popup").style("left: 100; top: 50");
        Ui.Layer[] layer = new Ui.Layer[1];
        row.on(EventType.POINTER_DOWN, e -> layer[0].close());
        layer[0] = ui.openLayer(row, owner, null);
        ui.update();
        assertTrue(ui.input().pointerDown(110, 60, 0, 0, false));
        assertTrue(owner.isFocused(), "pressing a popup row keeps the owner focused");
        assertTrue(ui.input().pointerUp(110, 60, 0, 0), "the release of a press Lamia used stays with Lamia");
        assertFalse(ui.input().pointerUp(110, 60, 0, 0), "a second release was never pressed here");
    }
}
