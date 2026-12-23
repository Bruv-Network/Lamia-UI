package dev.lamia.ui.paint;

import static org.junit.jupiter.api.Assertions.assertEquals;

import dev.lamia.ui.RecordingPainter;
import dev.lamia.ui.engine.Element;
import dev.lamia.ui.engine.Ui;
import java.util.List;
import org.junit.jupiter.api.Test;

class PainterTest {

    private static final float[] CORNER = {0F, 0F, 10F, 0F, 10F, 10F};

    @Test
    void polylineJoinsPointsWithRoundLines() {
        RecordingPainter painter = new RecordingPainter();
        painter.polyline(CORNER, 2F, false, 0xFFFFFFFF);
        assertEquals(List.of("line 0.0,0.0,10.0,0.0 w2.0 round ffffffff", "line 10.0,0.0,10.0,10.0 w2.0 round ffffffff"),
                painter.calls);
    }

    @Test
    void closedPolylineReturnsToTheStart() {
        RecordingPainter painter = new RecordingPainter();
        painter.polyline(CORNER, 2F, true, 0xFFFFFFFF);
        assertEquals(3, painter.calls.size());
        assertEquals("line 10.0,10.0,0.0,0.0 w2.0 round ffffffff", painter.calls.get(2));
    }

    @Test
    void dashesAlternateAndEndWithTheLine() {
        RecordingPainter painter = new RecordingPainter();
        painter.dashed(0F, 0F, 10F, 0F, 1F, 4F, 2F, 0F, 0xFFFFFFFF);
        assertEquals(List.of("line 0.0,0.0,4.0,0.0 w1.0 ffffffff", "line 6.0,0.0,10.0,0.0 w1.0 ffffffff"), painter.calls);
    }

    @Test
    void anOffsetRunsTheDashesAlongAndWrapsRound() {
        RecordingPainter one = new RecordingPainter(), round = new RecordingPainter();
        one.dashed(0F, 0F, 10F, 0F, 1F, 4F, 2F, 1F, 0xFFFFFFFF);
        round.dashed(0F, 0F, 10F, 0F, 1F, 4F, 2F, -5F, 0xFFFFFFFF);
        assertEquals("line 0.0,0.0,3.0,0.0 w1.0 ffffffff", one.calls.get(0));
        assertEquals("line 5.0,0.0,9.0,0.0 w1.0 ffffffff", one.calls.get(1));
        assertEquals(one.calls, round.calls);
    }

    @Test
    void dashesWithoutGapsAreOneLineAndWithoutLengthNone() {
        RecordingPainter painter = new RecordingPainter();
        painter.dashed(0F, 0F, 10F, 0F, 1F, 4F, 0F, 0F, 0xFFFFFFFF);
        painter.dashed(0F, 0F, 10F, 0F, 1F, 0F, 4F, 0F, 0xFFFFFFFF);
        painter.dashed(3F, 3F, 3F, 3F, 1F, 4F, 4F, 0F, 0xFFFFFFFF);
        assertEquals(1, painter.calls.size());
    }

    @Test
    void aTriangleIsAQuadWithItsLastCornerTwice() {
        RecordingPainter painter = new RecordingPainter();
        painter.triangle(0F, 0F, 4F, 0F, 0F, 4F, 0xFFFFFFFF);
        assertEquals(List.of("quad 0.0,0.0 4.0,0.0 0.0,4.0 0.0,4.0 ffffffff"), painter.calls);
    }

    @Test
    void uiFlushesAfterTheTreeAndAfterTheLayers() {
        Ui ui = new Ui(new Element());
        ui.resize(20, 20);
        ui.update();
        RecordingPainter painter = new RecordingPainter();
        ui.paint(painter);
        assertEquals(2, painter.flushes);
        ui.close();
        ui.paint(painter);
        assertEquals(2, painter.flushes, "a closed ui paints nothing and holds nothing back");
    }

    @Test
    void twoPointsCloseToOneLine() {
        RecordingPainter painter = new RecordingPainter();
        painter.polyline(new float[]{0F, 0F, 4F, 4F}, 1F, true, 0xFFFFFFFF);
        assertEquals(1, painter.calls.size());
    }
}
