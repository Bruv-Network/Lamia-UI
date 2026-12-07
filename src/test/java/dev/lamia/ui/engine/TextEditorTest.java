package dev.lamia.ui.engine;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

class TextEditorTest {

    private static TextEditor typed(boolean multiline, String text) {
        TextEditor editor = new TextEditor(multiline, 100);
        for (char c : text.toCharArray()) editor.insert(String.valueOf(c));
        return editor;
    }

    @Test
    void aRunOfTypingUndoesAsOneStepAndSpacesSplitRuns() {
        TextEditor editor = typed(false, "hello world");
        assertTrue(editor.undo());
        assertEquals("hello ", editor.text());
        assertTrue(editor.undo());
        assertEquals("hello", editor.text());
        assertTrue(editor.undo());
        assertEquals("", editor.text());
        assertFalse(editor.undo());
        assertTrue(editor.redo());
        assertTrue(editor.redo());
        assertEquals("hello ", editor.text());
        editor.insert("!");
        assertFalse(editor.redo(), "a new edit clears the redo history");
    }

    @Test
    void singleLineDropsLineBreaksAndMultiLineKeepsThem() {
        TextEditor single = new TextEditor(false, 100);
        single.insert("a\nb\tc");
        assertEquals("abc", single.text());
        TextEditor multi = new TextEditor(true, 100);
        multi.insert("a\r\nb\tc\n§d");
        assertEquals("a\nb    c\nd", multi.text());
        assertEquals(3, multi.lineCount());
        assertEquals("b    c", multi.line(1));
        assertEquals(2, multi.lineStart(1));
        assertEquals(8, multi.lineEnd(1));
        assertEquals(2, multi.lineOf(multi.text().length()));
    }

    @Test
    void wordStepsCrossLineBreaksAndSelectionEdgesWin() {
        TextEditor editor = typed(true, "one two");
        editor.insert("\nthree");
        editor.step(-1, true, false);
        assertEquals(8, editor.cursor(), "back a word lands on the start of 'three'");
        editor.step(-1, true, true);
        assertEquals(4, editor.cursor(), "the line break is a gap");
        assertEquals("two\n", editor.selected());
        editor.step(1, false, false);
        assertEquals(8, editor.cursor(), "a plain move off a selection lands on its far edge");
    }

    @Test
    void maxLengthAndFilterBoundEdits() {
        TextEditor editor = new TextEditor(false, 5);
        editor.insert("abcdefg");
        assertEquals("abcde", editor.text());
        editor.filter(t -> !t.contains("x"));
        editor.selectAll();
        assertFalse(editor.insert("x"));
        assertEquals("abcde", editor.text());
        editor.delete(-1, false);
        assertEquals("", editor.text());
    }
}
