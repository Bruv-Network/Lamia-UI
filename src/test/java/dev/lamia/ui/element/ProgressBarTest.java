package dev.lamia.ui.element;

import static org.junit.jupiter.api.Assertions.assertEquals;

import dev.lamia.ui.RecordingPainter;
import dev.lamia.ui.engine.Element;
import dev.lamia.ui.engine.Ui;
import dev.lamia.ui.style.Stylesheet;
import java.util.List;
import org.junit.jupiter.api.Test;

/** The bar paints its fill where a laid-out {@code .fill} child sized to the fraction would sit, without layout. */
class ProgressBarTest {

    private static final String CSS = """
            box { align-items: flex-start; }
            progress { width: 100; height: 8; padding: 1; background: #000000; }
            progress.vertical { width: 8; height: 52; }
            progress > .fill { background: #ff0000; }
            """;

    private static Ui ui(ProgressBar bar) {
        Ui ui = new Ui(new Element().add(bar));
        Stylesheet.Parsed parsed = Stylesheet.parse("t", CSS);
        assertEquals(List.of(), parsed.problems());
        ui.stylesheet(parsed.sheet());
        ui.resize(200, 200);
        ui.update();
        return ui;
    }

    private static List<String> paint(Ui ui) {
        RecordingPainter painter = new RecordingPainter();
        ui.paint(painter);
        return painter.calls;
    }

    @Test
    void fillsFromTheLeftToTheRoundedFraction() {
        ProgressBar bar = new ProgressBar().fraction(0.37F);
        Ui ui = ui(bar);
        // 37% of the 98-pixel content box is 36.26 pixels: layout would round the right edge to 37.
        assertEquals(List.of("fill 0,0,100,8 ff000000", "fill 1,1,37,7 ffff0000"), paint(ui));
    }

    @Test
    void verticalBarsFillFromTheBottom() {
        ProgressBar bar = new ProgressBar().addClass("vertical");
        bar.fraction(0.25F);
        Ui ui = ui(bar);
        // A quarter of the 50-pixel content box is 12.5 pixels; the top edge rounds from 38.5 up to 39.
        assertEquals(List.of("fill 0,0,8,52 ff000000", "fill 1,39,7,51 ffff0000"), paint(ui));
    }

    @Test
    void aNewFractionNeedsNoLayout() {
        ProgressBar bar = new ProgressBar().fraction(0.5F);
        Ui ui = ui(bar);
        int passes = ui.layoutPasses();
        bar.fraction(0.75F);
        ui.update();
        assertEquals(passes, ui.layoutPasses());
        assertEquals("fill 1,1,75,7 ffff0000", paint(ui).get(1));
    }
}
