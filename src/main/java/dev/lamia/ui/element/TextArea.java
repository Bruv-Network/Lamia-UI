package dev.lamia.ui.element;

import dev.lamia.ui.engine.CharEvent;
import dev.lamia.ui.engine.Element;
import dev.lamia.ui.engine.EventType;
import dev.lamia.ui.engine.Key;
import dev.lamia.ui.engine.KeyboardEvent;
import dev.lamia.ui.engine.Observable;
import dev.lamia.ui.engine.PointerEvent;
import dev.lamia.ui.engine.ScrollEvent;
import dev.lamia.ui.engine.TextEditor;
import dev.lamia.ui.engine.TextEdits;
import dev.lamia.ui.host.FontLine;
import dev.lamia.ui.host.HostInput;
import dev.lamia.ui.layout.Measure;
import dev.lamia.ui.paint.Painter;
import dev.lamia.ui.style.Colors;
import dev.lamia.ui.style.Properties;
import java.util.function.Predicate;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.Style;
import net.minecraft.util.FormattedCharSequence;

/**
 * A multi-line text input. Lines do not wrap; the view scrolls both ways to keep the caret in sight, and the wheel
 * scrolls three lines a notch, a sideways wheel four spaces. Keys follow a desktop editor: arrows, Home and End on the line
 * or with Control the whole text, Page Up and Down, word jumps, clipboard, undo and redo. Enter breaks the line;
 * Escape and Tab leave the area.
 */
public class TextArea extends Element {

    private static final int CARET_COLOR = 0xFFD0D0D0, SELECTION_COLOR = 0x800000FF;
    private static final long BLINK_MS = 300L;
    private static final int WHEEL_LINES = 3, MARGIN = 4;

    private final Observable<String> value;
    private final TextEditor editor = new TextEditor(true, Short.MAX_VALUE);
    private Component hint = Component.empty();
    private float scrollX, scrollY;
    /** The caret's x in pixels that Up and Down aim for, kept across short lines. */
    private int goalX = -1;
    private boolean followCaret;
    /** The text the widest line was measured for; lines are measured again only when it changes. */
    private String measured;
    private int widest;
    private long blinkStart;
    private boolean editing;

    public TextArea(String initial) {
        super("textarea");
        value = Observable.of(initial);
        editor.replaceAll(initial);
        focusable(true);
        bind(value, text -> {
            if (editing) return;
            editor.replaceAll(text);
            if (!editor.text().equals(text)) value.set(editor.text());
        });
        on(EventType.CHAR, (CharEvent e) -> {
            insert(Character.toString(e.codePoint()));
            e.consume();
        });
        on(EventType.KEY_DOWN, this::key);
        on(EventType.POINTER_DOWN, this::press);
        on(EventType.DRAG, (PointerEvent e) -> {
            if (e.button() != 0) return;
            editor.moveTo(indexAt(e.x(), e.y()), true);
            moved(true);
            e.consume();
        });
        on(EventType.SCROLL, this::wheel);
        on(EventType.FOCUS, e -> blinkStart = now());
    }

    public TextArea() {
        this("");
    }

    public Observable<String> value() {
        return value;
    }

    public TextArea hint(Component hint) {
        this.hint = hint;
        return this;
    }

    public TextArea maxLength(int maxLength) {
        editor.maxLength(maxLength);
        if (!editor.text().equals(value.get())) value.set(editor.text());
        return this;
    }

    /** Rejects any edit whose whole resulting text fails the test. */
    public TextArea filter(Predicate<String> filter) {
        editor.filter(filter);
        return this;
    }

    public int cursor() {
        return editor.cursor();
    }

    public String selected() {
        return editor.selected();
    }

    public float scrollY() {
        return scrollY;
    }

    /** Replaces the selection; line breaks are kept and tabs become four spaces. */
    public void insert(String text) {
        if (editor.insert(text)) publish();
    }

    @Override
    protected Measure measure() {
        return (knownWidth, knownHeight, availableWidth, availableHeight) -> new Measure.Size(
                Float.isNaN(knownWidth) ? 120F : knownWidth, Float.isNaN(knownHeight) ? font().lineHeight * 4F : knownHeight);
    }

    @Override
    protected void paintContent(Painter painter, int x, int y, int width, int height) {
        Font font = font();
        int lineHeight = font.lineHeight;
        int color = computedStyle().get(Properties.COLOR);
        boolean shadow = computedStyle().get(Properties.TEXT_SHADOW);
        clampScroll(font, width, height);
        if (followCaret) revealCaret(font, width, height);
        painter.pushClip(x, y, x + width, y + height);
        String text = editor.text();
        if (text.isEmpty() && !isFocused()) {
            FormattedCharSequence hintText = hint.getVisualOrderText();
            painter.text(new FontLine(hintText, font.width(hintText)), x, y, computedStyle().get(Properties.HINT_COLOR), shadow);
            painter.popClip();
            return;
        }
        int first = Math.max(0, (int) (scrollY / lineHeight)), lines = editor.lineCount();
        int last = Math.min(lines - 1, (int) ((scrollY + height) / lineHeight));
        int sx = Math.round(scrollX), sy = Math.round(scrollY);
        int selStart = editor.selectionStart(), selEnd = editor.selectionEnd();
        for (int line = first; line <= last; line++) {
            int start = editor.lineStart(line);
            String content = editor.line(line);
            int ly = y + line * lineHeight - sy;
            FormattedCharSequence styled = styledLine(line, content);
            painter.text(new FontLine(styled, font.width(styled)), x - sx, ly, color, shadow);
            if (editor.hasSelection() && selStart <= start + content.length() && selEnd >= start) {
                int a = font.width(content.substring(0, Math.max(0, selStart - start))) - sx;
                int b = selEnd > start + content.length() ? font.width(content) + 4 - sx
                        : font.width(content.substring(0, selEnd - start)) - sx;
                painter.fill(x + a, ly - 1, x + b, ly + lineHeight - 1, SELECTION_COLOR);
            }
        }
        if (isFocused() && (now() - blinkStart) / BLINK_MS % 2 == 0) {
            int line = editor.lineOf(editor.cursor());
            String before = text.substring(editor.lineStart(line), editor.cursor());
            int cx = x + font.width(before) - sx, cy = y + line * lineHeight - sy;
            painter.fill(cx, cy - 1, cx + 1, cy + lineHeight, CARET_COLOR);
        }
        painter.popClip();
        float max = maxScrollY(font, height);
        if (max > 0F) {
            int thumb = Math.max(8, Math.round(height * height / (height + max)));
            int top = y + Math.round((height - thumb) * scrollY / max);
            painter.fill(x + width - 2, top, x + width, top + thumb, Colors.multiplyAlpha(computedStyle().get(Properties.HINT_COLOR), 0.8F));
        }
    }

    private void key(KeyboardEvent e) {
        switch (e.shortcut()) {
            case SELECT_ALL -> editor.selectAll();
            case COPY -> HostInput.setClipboard(selected());
            case CUT -> {
                HostInput.setClipboard(selected());
                insert("");
            }
            case PASTE -> insert(HostInput.clipboard());
            case UNDO -> {
                if (editor.undo()) publish();
            }
            case REDO -> {
                if (editor.redo()) publish();
            }
            default -> {
                if (!navigate(e)) return;
            }
        }
        e.consume();
    }

    /** False for the keys the area leaves to others: Escape and Tab. */
    private boolean navigate(KeyboardEvent e) {
        Font font = font();
        int visibleLines = Math.max(1, Math.round(box().innerHeight()) / font.lineHeight);
        switch (e.key()) {
            case LEFT -> horizontal(() -> editor.step(-1, e.control(), e.shift()));
            case RIGHT -> horizontal(() -> editor.step(1, e.control(), e.shift()));
            case UP -> vertical(font, -1, e.shift());
            case DOWN -> vertical(font, 1, e.shift());
            case PAGE_UP -> vertical(font, -visibleLines, e.shift());
            case PAGE_DOWN -> vertical(font, visibleLines, e.shift());
            case HOME -> horizontal(() -> editor.moveTo(e.control() ? 0 : editor.lineStart(editor.lineOf(editor.cursor())), e.shift()));
            case END -> horizontal(() -> editor.moveTo(e.control() ? editor.text().length()
                    : editor.lineEnd(editor.lineOf(editor.cursor())), e.shift()));
            case BACKSPACE -> {
                editor.delete(-1, e.control());
                publish();
            }
            case DELETE -> {
                editor.delete(1, e.control());
                publish();
            }
            case ENTER -> insert("\n");
            case ESCAPE, TAB -> {
                return false;
            }
            default -> {}
        }
        return true;
    }

    private void horizontal(Runnable move) {
        move.run();
        goalX = -1;
        moved(true);
    }

    private void vertical(Font font, int lines, boolean select) {
        int line = editor.lineOf(editor.cursor());
        if (goalX < 0) goalX = font.width(editor.text().substring(editor.lineStart(line), editor.cursor()));
        int target = line + lines;
        if (target < 0) editor.moveTo(0, select);
        else if (target >= editor.lineCount()) editor.moveTo(editor.text().length(), select);
        else editor.moveTo(editor.lineStart(target) + columnAt(font, editor.line(target), goalX), select);
        moved(false);
    }

    private void press(PointerEvent e) {
        if (e.button() != 0) return;
        int at = indexAt(e.x(), e.y());
        if (e.clicks() == 2) {
            String text = editor.text();
            editor.select(TextEdits.wordStep(text, Math.min(at + 1, text.length()), -1), TextEdits.wordEnd(text, at));
        } else {
            editor.moveTo(at, (e.modifiers() & Key.SHIFT) != 0);
        }
        moved(true);
        e.consume();
    }

    private void wheel(ScrollEvent e) {
        Font font = font();
        float beforeX = scrollX, beforeY = scrollY;
        scrollX -= e.dx() * font.width("    ");
        scrollY -= e.dy() * WHEEL_LINES * font.lineHeight;
        followCaret = false;
        clampScroll(font, Math.round(box().innerWidth()), Math.round(box().innerHeight()));
        if (scrollX != beforeX || scrollY != beforeY) e.consume();
    }

    private void moved(boolean resetGoal) {
        if (resetGoal) goalX = -1;
        followCaret = true;
        blinkStart = now();
    }

    private void publish() {
        int caret = editor.cursor(), anchor = editor.anchor();
        editing = true;
        try {
            value.set(editor.text());
        } finally {
            editing = false;
        }
        if (!editor.text().equals(value.get())) editor.adopt(value.get());
        else if (editor.cursor() != caret || editor.anchor() != anchor) editor.select(anchor, caret);
        moved(true);
    }

    private void revealCaret(Font font, int width, int height) {
        followCaret = false;
        int line = editor.lineOf(editor.cursor());
        int caretX = font.width(editor.text().substring(editor.lineStart(line), editor.cursor()));
        int top = line * font.lineHeight, bottom = top + font.lineHeight;
        if (top < scrollY) scrollY = top;
        if (bottom > scrollY + height) scrollY = bottom - height;
        if (caretX - scrollX > width - MARGIN) scrollX = caretX - width + MARGIN;
        if (caretX - scrollX < 0) scrollX = Math.max(0, caretX - MARGIN);
        clampScroll(font, width, height);
    }

    private void clampScroll(Font font, int width, int height) {
        scrollY = Math.max(0F, Math.min(scrollY, maxScrollY(font, height)));
        if (!editor.text().equals(measured)) {
            measured = editor.text();
            widest = 0;
            for (String line : measured.split("\n", -1)) widest = Math.max(widest, font.width(line));
        }
        scrollX = Math.max(0F, Math.min(scrollX, Math.max(0, widest + MARGIN - width)));
    }

    private float maxScrollY(Font font, int height) {
        return Math.max(0F, editor.lineCount() * font.lineHeight - height);
    }

    /** The text index nearest a screen point: the line under it, then the closer side of a glyph. */
    private int indexAt(float screenX, float screenY) {
        Font font = font();
        float relY = screenY - (y() + box().contentTop()) + scrollY;
        int line = Math.max(0, Math.min(editor.lineCount() - 1, (int) Math.floor(relY / font.lineHeight)));
        float relX = screenX - (x() + box().contentLeft()) + scrollX;
        return editor.lineStart(line) + columnAt(font, editor.line(line), relX);
    }

    private static int columnAt(Font font, String line, float x) {
        for (int i = 0; i < line.length(); i++) {
            int mid = (font.width(line.substring(0, i)) + font.width(line.substring(0, i + 1))) / 2;
            if (x < mid) return i;
        }
        return line.length();
    }

    /** Line {@code index}'s text as drawn; a subclass colours it, keeping every character. */
    protected FormattedCharSequence styledLine(int index, String text) {
        return FormattedCharSequence.forward(text, Style.EMPTY);
    }

    private static Font font() {
        return Minecraft.getInstance().font;
    }

    private static long now() {
        return System.nanoTime() / 1_000_000L;
    }
}
