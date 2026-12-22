package dev.lamia.ui.engine;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

class TextBufferTest {

    @Test
    void formatsNumbersAndClocks() {
        TextBuffer buf = new TextBuffer(8);
        assertEquals("0", buf.clear().append(0L).toString());
        assertEquals("-42", buf.clear().append(-42L).toString());
        assertEquals("-9223372036854775808", buf.clear().append(Long.MIN_VALUE).toString());
        assertEquals("12.35", buf.clear().append(12.346, 2).toString());
        assertEquals("-0.05", buf.clear().append(-0.05, 2).toString());
        assertEquals("7", buf.clear().append(6.6, 0).toString());
        assertEquals("2:05", buf.clear().appendClock(125.0, false).toString());
        assertEquals("1:02:05.3", buf.clear().appendClock(3725.3, true).toString());
        assertTrue(buf.contentEquals("1:02:05.3"));
        assertFalse(buf.contentEquals("1:02:05.4"));
        buf.setLength(4);
        assertEquals("1:02", buf.toString());
    }
}
