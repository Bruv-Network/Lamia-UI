package dev.lamia.ui.element;

import dev.lamia.ui.engine.EventType;
import dev.lamia.ui.engine.Key;
import dev.lamia.ui.host.FontLine;
import dev.lamia.ui.paint.Painter;
import dev.lamia.ui.style.Length;
import dev.lamia.ui.style.Properties;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.network.chat.Style;
import net.minecraft.util.FormattedCharSequence;

/**
 * A text area for code: line numbers in a gutter, Tab indenting by four spaces, and each line coloured by a
 * {@link Highlighter}. {@link Highlighter#c} colours the keywords, strings, numbers and line comments of C-like text.
 */
public class CodeEditor extends TextArea {

    /** A run of characters {@code [start, end)} of one line in one colour. */
    public record Span(int start, int end, int color) {}

    /** Colours one line; spans may leave gaps, which take the text colour. */
    @FunctionalInterface
    public interface Highlighter {
        List<Span> spans(String line);

        /** Keywords, quoted strings, numbers and {@code //} comments, as most C-like languages and JSON write them. */
        static Highlighter c(Set<String> keywords) {
            return line -> {
                List<Span> out = new ArrayList<>();
                int i = 0;
                while (i < line.length()) {
                    char c = line.charAt(i);
                    if (c == '/' && i + 1 < line.length() && line.charAt(i + 1) == '/') {
                        out.add(new Span(i, line.length(), COMMENT));
                        break;
                    }
                    int end = i + 1;
                    if (c == '"' || c == '\'') {
                        while (end < line.length() && line.charAt(end) != c) end += line.charAt(end) == '\\' ? 2 : 1;
                        end = Math.min(line.length(), end + 1);
                        out.add(new Span(i, end, STRING));
                    } else if (Character.isDigit(c)) {
                        while (end < line.length() && (Character.isLetterOrDigit(line.charAt(end)) || line.charAt(end) == '.')) end++;
                        out.add(new Span(i, end, NUMBER));
                    } else if (Character.isJavaIdentifierStart(c)) {
                        while (end < line.length() && Character.isJavaIdentifierPart(line.charAt(end))) end++;
                        if (keywords.contains(line.substring(i, end))) out.add(new Span(i, end, KEYWORD));
                    }
                    i = end;
                }
                return out;
            };
        }
    }

    static final int KEYWORD = 0xFFCC7832, STRING = 0xFF6A8759, NUMBER = 0xFF6897BB, COMMENT = 0xFF808080;
    private static final int GUTTER = 22;

    private Highlighter highlighter = line -> List.of();

    public CodeEditor(String initial) {
        super(initial);
        addClass("code");
        style(Properties.PADDING_LEFT, Length.px(GUTTER + 3));
        onCapture(EventType.KEY_DOWN, e -> {
            if (e.key() != Key.TAB || e.shift()) return;
            insert("    ");
            e.consume();
        });
    }

    public CodeEditor highlighter(Highlighter highlighter) {
        this.highlighter = highlighter;
        return this;
    }

    @Override
    protected FormattedCharSequence styledLine(int index, String text) {
        List<Span> spans = highlighter.spans(text);
        if (spans.isEmpty()) return super.styledLine(index, text);
        List<FormattedCharSequence> parts = new ArrayList<>();
        int at = 0;
        for (Span span : spans) {
            int start = Math.max(at, Math.min(text.length(), span.start())), end = Math.min(text.length(), span.end());
            if (start > at) parts.add(FormattedCharSequence.forward(text.substring(at, start), Style.EMPTY));
            if (end > start) parts.add(FormattedCharSequence.forward(text.substring(start, end), Style.EMPTY.withColor(span.color() & 0xFFFFFF)));
            at = Math.max(at, end);
        }
        if (at < text.length()) parts.add(FormattedCharSequence.forward(text.substring(at), Style.EMPTY));
        return FormattedCharSequence.composite(parts);
    }

    /** Line numbers right-aligned in the gutter, scrolled with the text. */
    @Override
    protected void paintContent(Painter painter, int x, int y, int width, int height) {
        super.paintContent(painter, x, y, width, height);
        Font font = Minecraft.getInstance().font;
        int lineHeight = font.lineHeight, lines = value().get().split("\n", -1).length;
        int first = Math.max(0, (int) (scrollY() / lineHeight)), last = Math.min(lines - 1, (int) ((scrollY() + height) / lineHeight));
        painter.fill(x - GUTTER - 3, y, x - 3, y + height, 0x40000000);
        painter.pushClip(x - GUTTER - 3, y, x - 3, y + height);
        for (int line = first; line <= last; line++) {
            String number = Integer.toString(line + 1);
            FormattedCharSequence sequence = FormattedCharSequence.forward(number, Style.EMPTY);
            int ly = y + line * lineHeight - Math.round(scrollY());
            painter.text(new FontLine(sequence, font.width(sequence)), x - 5 - font.width(sequence), ly,
                    0xFF808080, false);
        }
        painter.popClip();
    }
}
