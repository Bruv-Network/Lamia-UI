package dev.lamia.ui.engine;

import static org.junit.jupiter.api.Assertions.assertEquals;

import org.junit.jupiter.api.Test;

class TextEditsTest {

    @Test
    void textRulesFollowVanilla() {
        assertEquals("a b", TextEdits.allowed("a §b"));
        assertEquals(4, TextEdits.wordStep("one two", 0, 1));
        assertEquals(5, TextEdits.wordStep("one  two", 8, -1));
        assertEquals(0, TextEdits.wordStep("one two", 4, -1));
        assertEquals(3, TextEdits.wordEnd("one two", 1));
    }
}
