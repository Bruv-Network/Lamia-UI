package dev.lamia.ui.engine;

import java.util.ArrayDeque;
import java.util.Deque;
import java.util.function.Predicate;

/**
 * The editing state of a text input: text, caret and selection anchor, vanilla's word jumps and character rules,
 * and undo history. A multi-line editor keeps {@code \n} and knows its lines; a single-line one drops line breaks
 * as vanilla's EditBox does. A run of typed characters undoes as one step.
 */
public final class TextEditor {

    private static final int HISTORY = 100;

    private final boolean multiline;
    private String text = "";
    private int cursor, anchor;
    private int maxLength;
    private Predicate<String> filter = t -> true;
    private final Deque<State> undo = new ArrayDeque<>();
    private final Deque<State> redo = new ArrayDeque<>();
    private boolean typing;

    private record State(String text, int cursor, int anchor) {}

    public TextEditor(boolean multiline, int maxLength) {
        this.multiline = multiline;
        this.maxLength = maxLength;
    }

    public String text() {
        return text;
    }

    public int cursor() {
        return cursor;
    }

    public int anchor() {
        return anchor;
    }

    public int selectionStart() {
        return Math.min(cursor, anchor);
    }

    public int selectionEnd() {
        return Math.max(cursor, anchor);
    }

    public boolean hasSelection() {
        return cursor != anchor;
    }

    public String selected() {
        return text.substring(selectionStart(), selectionEnd());
    }

    public int maxLength() {
        return maxLength;
    }

    /** Cuts the text to fit at once. */
    public void maxLength(int maxLength) {
        this.maxLength = maxLength;
        if (text.length() > maxLength) replaceAll(text.substring(0, maxLength));
    }

    public void filter(Predicate<String> filter) {
        this.filter = filter;
    }

    /** Sets the text from outside, such as a bound value: the caret goes to the end and the history starts over. */
    public void replaceAll(String next) {
        String clean = fit(next);
        if (clean.equals(text)) return;
        text = clean;
        cursor = anchor = text.length();
        undo.clear();
        redo.clear();
        typing = false;
    }

    /**
     * Takes the text a value listener rewrote an edit to, as part of that edit: no history step of its own, and the
     * caret at the end.
     */
    public void adopt(String rewritten) {
        text = fit(rewritten);
        cursor = anchor = text.length();
        typing = false;
    }

    private String fit(String raw) {
        String clean = clean(raw);
        return clean.length() > maxLength ? clean.substring(0, maxLength) : clean;
    }

    /** Replaces the selection with {@code inserted}, cut to fit; false when the filter refuses the result. */
    public boolean insert(String inserted) {
        String clean = clean(inserted);
        int start = selectionStart(), end = selectionEnd();
        int room = maxLength - (text.length() - (end - start));
        if (room < clean.length()) clean = clean.substring(0, Math.max(0, room));
        String next = text.substring(0, start) + clean + text.substring(end);
        if (!filter.test(next)) return false;
        boolean run = clean.length() == 1 && start == end && !Character.isWhitespace(clean.charAt(0));
        if (!next.equals(text)) record(run);
        text = next;
        cursor = anchor = start + clean.length();
        return true;
    }

    public void moveTo(int position, boolean select) {
        cursor = Math.max(0, Math.min(text.length(), position));
        if (!select) anchor = cursor;
        typing = false;
    }

    public void select(int from, int to) {
        anchor = Math.max(0, Math.min(text.length(), from));
        cursor = Math.max(0, Math.min(text.length(), to));
        typing = false;
    }

    public void selectAll() {
        select(0, text.length());
    }

    /** Left or right a character or, with {@code word}, a word; a plain move off a selection lands on its edge. */
    public void step(int direction, boolean word, boolean select) {
        if (word) moveTo(TextEdits.wordStep(text, cursor, direction), select);
        else if (hasSelection() && !select) moveTo(direction < 0 ? selectionStart() : selectionEnd(), false);
        else moveTo(cursor + direction, select);
    }

    /** Deletes the selection, or back or forward a character or word. */
    public void delete(int direction, boolean word) {
        int before = anchor;
        if (!hasSelection()) {
            int target = word ? TextEdits.wordStep(text, cursor, direction) : cursor + direction;
            anchor = Math.max(0, Math.min(text.length(), target));
        }
        typing = false;
        if (!insert("")) anchor = before;
    }

    public boolean undo() {
        if (undo.isEmpty()) return false;
        redo.push(new State(text, cursor, anchor));
        restore(undo.pop());
        return true;
    }

    public boolean redo() {
        if (redo.isEmpty()) return false;
        undo.push(new State(text, cursor, anchor));
        restore(redo.pop());
        return true;
    }

    public int lineCount() {
        int lines = 1;
        for (int i = 0; i < text.length(); i++) if (text.charAt(i) == '\n') lines++;
        return lines;
    }

    public int lineOf(int index) {
        int line = 0;
        for (int i = 0; i < Math.min(index, text.length()); i++) if (text.charAt(i) == '\n') line++;
        return line;
    }

    public int lineStart(int line) {
        int start = 0;
        for (int l = 0; l < line; l++) {
            int next = text.indexOf('\n', start);
            if (next < 0) return text.length();
            start = next + 1;
        }
        return start;
    }

    public int lineEnd(int line) {
        int end = text.indexOf('\n', lineStart(line));
        return end < 0 ? text.length() : end;
    }

    public String line(int line) {
        return text.substring(lineStart(line), lineEnd(line));
    }

    private void restore(State state) {
        text = state.text;
        cursor = state.cursor;
        anchor = state.anchor;
        typing = false;
    }

    /** Saves the state before an edit, unless it continues a run of typing. */
    private void record(boolean run) {
        if (!(run && typing)) {
            undo.push(new State(text, cursor, anchor));
            while (undo.size() > HISTORY) undo.removeLast();
        }
        redo.clear();
        typing = run;
    }

    private String clean(String raw) {
        if (!multiline) return TextEdits.allowed(raw);
        String unified = raw.replace("\r\n", "\n").replace('\r', '\n').replace("\t", "    ");
        String[] lines = unified.split("\n", -1);
        StringBuilder out = new StringBuilder(unified.length());
        for (int i = 0; i < lines.length; i++) {
            if (i > 0) out.append('\n');
            out.append(TextEdits.allowed(lines[i]));
        }
        return out.toString();
    }
}
