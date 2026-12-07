package dev.lamia.ui.element;

import dev.lamia.ui.engine.CharEvent;
import dev.lamia.ui.engine.Element;
import dev.lamia.ui.engine.EventType;
import dev.lamia.ui.engine.Key;
import dev.lamia.ui.engine.KeyboardEvent;
import dev.lamia.ui.engine.Observable;
import dev.lamia.ui.engine.PointerEvent;
import dev.lamia.ui.engine.TextEditor;
import dev.lamia.ui.engine.TextEdits;
import dev.lamia.ui.host.FontLine;
import dev.lamia.ui.host.HostInput;
import dev.lamia.ui.layout.Measure;
import dev.lamia.ui.paint.Painter;
import dev.lamia.ui.style.Properties;
import java.util.function.Consumer;
import java.util.function.Predicate;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.Style;
import net.minecraft.util.FormattedCharSequence;

/**
 * A single-line text field following vanilla's EditBox: caret and selection, word jumps with Control, clipboard
 * shortcuts, undo and redo, a hint while empty and unfocused, and horizontal scrolling that keeps the caret in view.
 * Text colour is {@code color}, the hint's {@code hint-color}.
 */
public class TextField extends Element {

    /** Vanilla's insert caret colour and blink half-period. */
    private static final int CARET_COLOR = 0xFFD0D0D0, SELECTION_COLOR = 0x800000FF;
    private static final long BLINK_MS = 300L;

    private final Observable<String> value;
    /** Vanilla's EditBox default length. */
    private final TextEditor editor = new TextEditor(false, 32);
    private Component hint = Component.empty();
    private Consumer<String> onSubmit = text -> {};
    private int offset;
    private long blinkStart;
    private boolean editing;

    public TextField(String initial) {
        super("textfield");
        this.value = Observable.of(initial);
        editor.replaceAll(initial);
        focusable(true);
        bind(value, text -> {
            if (editing) return;
            editor.replaceAll(text);
            if (!editor.text().equals(text)) value.set(editor.text());
        });
        on(EventType.CHAR, this::typed);
        on(EventType.KEY_DOWN, this::key);
        on(EventType.POINTER_DOWN, this::press);
        on(EventType.DRAG, (PointerEvent e) -> {
            if (e.button() != 0) return;
            editor.moveTo(indexAt(e.x()), true);
            e.consume();
        });
        on(EventType.FOCUS, e -> blinkStart = now());
    }

    public TextField() {
        this("");
    }

    public Observable<String> value() {
        return value;
    }

    public TextField hint(Component hint) {
        this.hint = hint;
        return this;
    }

    /** Cuts the text to the new length at once, as vanilla's {@code setMaxLength} does. */
    public TextField maxLength(int maxLength) {
        editor.maxLength(maxLength);
        if (!editor.text().equals(value.get())) value.set(editor.text());
        return this;
    }

    /** Rejects any edit whose result fails the test, as vanilla's EditBox filter does. */
    public TextField filter(Predicate<String> filter) {
        editor.filter(filter);
        return this;
    }

    /** Runs with the text when Enter is pressed. */
    public TextField onSubmit(Consumer<String> onSubmit) {
        this.onSubmit = onSubmit;
        return this;
    }

    public int cursor() {
        return editor.cursor();
    }

    public String selected() {
        return editor.selected();
    }

    /** Replaces the selection with {@code text}, cut to fit the maximum length. */
    public void insert(String text) {
        if (editor.insert(text)) publish();
    }

    @Override
    protected Measure measure() {
        return (knownWidth, knownHeight, availableWidth, availableHeight) ->
                new Measure.Size(Float.isNaN(knownWidth) ? 100F : knownWidth, font().lineHeight);
    }

    @Override
    protected void paintContent(Painter painter, int x, int y, int width, int height) {
        Font font = font();
        String text = value.get();
        int textY = y + (height - 8) / 2;
        int color = computedStyle().get(Properties.COLOR);
        boolean shadow = computedStyle().get(Properties.TEXT_SHADOW);
        // Vertically the whole field: a short field's content box is lower than a line of text.
        painter.pushClip(x, y(), x + width, y() + height());
        if (text.isEmpty() && !isFocused()) {
            FormattedCharSequence hintText = hint.getVisualOrderText();
            painter.text(new FontLine(hintText, font.width(hintText)), x, textY, computedStyle().get(Properties.HINT_COLOR), shadow);
        } else {
            scrollToCaret(font, text, width);
            painter.text(line(font, text), x - offset, textY, color, shadow);
            if (editor.hasSelection()) {
                int a = font.width(text.substring(0, editor.selectionStart())) - offset;
                int b = font.width(text.substring(0, editor.selectionEnd())) - offset;
                painter.fill(x + a, textY - 1, x + b, textY + font.lineHeight + 1, SELECTION_COLOR);
            }
            if (isFocused() && (now() - blinkStart) / BLINK_MS % 2 == 0) {
                int caretX = x + font.width(text.substring(0, editor.cursor())) - offset;
                if (editor.cursor() == text.length()) painter.text(line(font, "_"), caretX, textY, color, shadow);
                else painter.fill(caretX, textY - 1, caretX + 1, textY + font.lineHeight + 1, CARET_COLOR);
            }
        }
        painter.popClip();
    }

    private void scrollToCaret(Font font, String text, int width) {
        int caret = font.width(text.substring(0, editor.cursor()));
        if (caret - offset > width - 6) offset = caret - width + 6;
        if (caret - offset < 0) offset = caret;
        offset = Math.max(0, Math.min(offset, Math.max(0, font.width(text) - width + 6)));
    }

    private void typed(CharEvent e) {
        insert(Character.toString(e.codePoint()));
        e.consume();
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
                switch (e.key()) {
                    case LEFT -> editor.step(-1, e.control(), e.shift());
                    case RIGHT -> editor.step(1, e.control(), e.shift());
                    case HOME -> editor.moveTo(0, e.shift());
                    case END -> editor.moveTo(editor.text().length(), e.shift());
                    case BACKSPACE -> {
                        editor.delete(-1, e.control());
                        publish();
                    }
                    case DELETE -> {
                        editor.delete(1, e.control());
                        publish();
                    }
                    case ENTER -> onSubmit.accept(editor.text());
                    // A focused field keeps every other key, as vanilla's EditBox does: in a container screen 'E'
                    // would otherwise close it and the number keys move items. Escape and Tab still leave.
                    case ESCAPE, TAB -> {
                        return;
                    }
                    default -> {}
                }
            }
        }
        blinkStart = now();
        e.consume();
    }

    private void press(PointerEvent e) {
        if (e.button() != 0) return;
        int at = indexAt(e.x());
        if (e.clicks() == 2) {
            String text = editor.text();
            editor.select(TextEdits.wordStep(text, Math.min(at + 1, text.length()), -1), TextEdits.wordEnd(text, at));
        } else {
            editor.moveTo(at, (e.modifiers() & Key.SHIFT) != 0);
        }
        blinkStart = now();
        e.consume();
    }

    /** Stores the editor's text; a value listener may rewrite it, and the editor then follows the stored text. */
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
        blinkStart = now();
    }

    /** The text index nearest a screen x, rounding to the closer side of a glyph as a player expects. */
    private int indexAt(float screenX) {
        Font font = font();
        String text = value.get();
        float rel = screenX - (x() + box().contentLeft()) + offset;
        for (int i = 0; i < text.length(); i++) {
            int mid = (font.width(text.substring(0, i)) + font.width(text.substring(0, i + 1))) / 2;
            if (rel < mid) return i;
        }
        return text.length();
    }

    private static FontLine line(Font font, String text) {
        FormattedCharSequence sequence = FormattedCharSequence.forward(text, Style.EMPTY);
        return new FontLine(sequence, font.width(sequence));
    }

    private static Font font() {
        return Minecraft.getInstance().font;
    }

    public Component hint() {
        return hint;
    }

    private static long now() {
        return System.nanoTime() / 1_000_000L;
    }
}
