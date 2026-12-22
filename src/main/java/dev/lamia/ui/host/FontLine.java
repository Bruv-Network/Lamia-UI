package dev.lamia.ui.host;

import dev.golem.core.gui.FormattedTexts;
import dev.golem.core.render.GuiShapes;
import dev.lamia.ui.paint.TextLine;
import dev.lamia.ui.style.StylesheetRegistry;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;
import net.minecraft.client.Minecraft;
import net.minecraft.client.StringSplitter;
import net.minecraft.client.gui.Font;
import net.minecraft.locale.Language;
import net.minecraft.network.chat.FormattedText;
import net.minecraft.network.chat.Style;
import net.minecraft.util.FormattedCharSequence;
import net.minecraft.util.FormattedCharSink;
import net.minecraft.util.Mth;

/** A line of vanilla text with its formatting, measured with the client font. */
public record FontLine(FormattedCharSequence text, int width) implements TextLine {

    private static final int ASCII_FIRST = 0x20, ASCII_LAST = 0x7E, ASCII_COUNT = ASCII_LAST - ASCII_FIRST + 1;
    private static final ThreadLocal<SingleAsciiFinder> FINDER = ThreadLocal.withInitial(SingleAsciiFinder::new);
    private static volatile AsciiCache asciiCache;

    /** Draws this line into a shape batch, using the direct CharSequence path for ASCII slices. */
    void draw(GuiShapes.Batch batch, Font font, int x, int y, int color, boolean shadow) {
        if (text instanceof AsciiSlice slice) {
            batch.text(font, slice.text, slice.start, slice.end, slice.style, x, y, color, shadow);
        } else {
            batch.text(font, text, x, y, color, shadow);
        }
    }

    /** Splits at word boundaries to fit {@code maxWidth}; an infinite width keeps explicit line breaks only. */
    public static List<FontLine> wrap(Font font, FormattedText text, float maxWidth) {
        int limit = Float.isInfinite(maxWidth) ? Integer.MAX_VALUE : Math.max(1, (int) Math.floor(maxWidth));
        if (!Language.getInstance().isDefaultRightToLeft()) {
            SingleAsciiFinder finder = findPlainAscii(text);
            if (finder != null) {
                return finder.chunk == null ? List.of() : wrapAscii(finder.chunk, finder.style, asciiWidths(font, finder.style), limit);
            }
        }
        List<FormattedCharSequence> split = font.split(text, limit);
        List<FontLine> lines = new ArrayList<>(split.size());
        for (int i = 0, n = split.size(); i < n; i++) {
            FormattedCharSequence line = split.get(i);
            lines.add(new FontLine(line, font.width(line)));
        }
        return lines;
    }

    /** The widest run between spaces: text's min-content width, below which wrapping would break words. */
    public static int widestWord(Font font, FormattedText text) {
        SingleAsciiFinder finder = findPlainAscii(text);
        if (finder != null) {
            return finder.chunk == null ? 0 : widestWordAscii(finder.chunk, asciiWidths(font, finder.style));
        }
        int[] widest = {0, 0};
        FormattedTexts.visit(text, (style, chunk) -> {
            int start = 0;
            int len = chunk.length();
            for (int i = 0; i <= len; i++) {
                boolean end = i == len;
                if (!end && !Character.isWhitespace(chunk.charAt(i))) continue;
                if (i > start) widest[1] += wordWidth(font, chunk, start, i, style);
                if (!end) {
                    widest[0] = Math.max(widest[0], widest[1]);
                    widest[1] = 0;
                }
                start = i + 1;
            }
            return Optional.empty();
        }, Style.EMPTY);
        return Math.max(widest[0], widest[1]);
    }

    /** Word-wraps a printable ASCII run matching {@link StringSplitter#splitLines} without bidi reordering. */
    static List<FontLine> wrapAscii(String chunk, Style style, float[] widths, int limit) {
        float maxWidth = Math.max(limit, 1.0F);
        int len = chunk.length();
        List<FontLine> lines = null;
        int start = 0;
        while (start < len) {
            boolean hadNonZero = false;
            float width = 0F;
            int lastSpace = -1;
            float widthAtLastSpace = 0F;
            int lineBreak = -1;
            float lineWidth = 0F;
            for (int i = start; i < len; i++) {
                char c = chunk.charAt(i);
                float cw = widths[c - ASCII_FIRST];
                float nextWidth = width + cw;
                if (!hadNonZero || nextWidth <= maxWidth) {
                    if (c == ' ') {
                        lastSpace = i;
                        widthAtLastSpace = width;
                    }
                    width = nextWidth;
                    hadNonZero |= cw != 0.0F;
                } else {
                    if (c == ' ') {
                        lineBreak = i;
                        lineWidth = width;
                    } else if (lastSpace != -1) {
                        lineBreak = lastSpace;
                        lineWidth = widthAtLastSpace;
                    } else {
                        lineBreak = i;
                        lineWidth = width;
                    }
                    break;
                }
            }
            if (lineBreak == -1) {
                FontLine line = new FontLine(new AsciiSlice(chunk, start, len, style), Mth.ceil(width));
                if (lines == null) return List.of(line);
                lines.add(line);
                break;
            }
            if (lines == null) lines = new ArrayList<>(4);
            lines.add(new FontLine(new AsciiSlice(chunk, start, lineBreak, style), Mth.ceil(lineWidth)));
            start = chunk.charAt(lineBreak) == ' ' ? lineBreak + 1 : lineBreak;
        }
        return lines == null ? List.of() : lines;
    }

    static int widestWordAscii(String chunk, float[] widths) {
        int widest = 0;
        float current = 0F;
        for (int i = 0, n = chunk.length(); i < n; i++) {
            char c = chunk.charAt(i);
            if (c == ' ') {
                int w = Mth.ceil(current);
                if (w > widest) widest = w;
                current = 0F;
            } else {
                current += widths[c - ASCII_FIRST];
            }
        }
        return Math.max(widest, Mth.ceil(current));
    }

    private static float[] asciiWidths(Font font, Style style) {
        int version = StylesheetRegistry.version();
        boolean unicode = forceUnicode();
        AsciiCache cache = asciiCache;
        if (cache == null || cache.font != font || cache.version != version || cache.unicode != unicode) {
            cache = new AsciiCache(font, version, unicode);
            asciiCache = cache;
        }
        if (!style.isBold() && style.getFont().equals(Style.EMPTY.getFont())) {
            float[] plain = cache.defaultPlain;
            if (plain == null) {
                plain = measureAsciiWidths(font, Style.EMPTY);
                cache.defaultPlain = plain;
            }
            return plain;
        }
        StyleKey key = new StyleKey(style.getFont(), style.isBold());
        return cache.tables.computeIfAbsent(key, k -> measureAsciiWidths(font, style));
    }

    private static float[] measureAsciiWidths(Font font, Style style) {
        StringSplitter splitter = font.getSplitter();
        float[] widths = new float[ASCII_COUNT];
        for (int c = ASCII_FIRST; c <= ASCII_LAST; c++) {
            int cp = c;
            widths[c - ASCII_FIRST] = splitter.stringWidth(sink -> sink.accept(0, style, cp));
        }
        return widths;
    }

    private static boolean forceUnicode() {
        Minecraft minecraft = Minecraft.getInstance();
        return minecraft != null && minecraft.options != null && minecraft.options.forceUnicodeFont().get();
    }

    private static boolean isPlainAscii(String chunk) {
        for (int i = 0, n = chunk.length(); i < n; i++) {
            char c = chunk.charAt(i);
            if (c < ASCII_FIRST || c > ASCII_LAST) return false;
        }
        return true;
    }

    private record StyleKey(Object font, boolean bold) {}

    private static final class AsciiCache {
        final Font font;
        final int version;
        final boolean unicode;
        final ConcurrentHashMap<StyleKey, float[]> tables = new ConcurrentHashMap<>();
        volatile float[] defaultPlain;

        AsciiCache(Font font, int version, boolean unicode) {
            this.font = font;
            this.version = version;
            this.unicode = unicode;
        }
    }

    private record AsciiSlice(String text, int start, int end, Style style) implements FormattedCharSequence {
        @Override
        public boolean accept(FormattedCharSink sink) {
            for (int i = start; i < end; i++) {
                if (!sink.accept(i - start, style, text.charAt(i))) return false;
            }
            return true;
        }
    }

    /** Finds a single printable ASCII run (no newlines, formatting codes or RTL), or rejects multi-run text. */
    private static final class SingleAsciiFinder implements FormattedText.StyledContentConsumer<Boolean> {
        Style style;
        String chunk;
        boolean rejected;

        void reset() {
            style = null;
            chunk = null;
            rejected = false;
        }

        @Override
        public Optional<Boolean> accept(Style runStyle, String runChunk) {
            if (runChunk.isEmpty()) return Optional.empty();
            if (chunk != null || !isPlainAscii(runChunk)) {
                rejected = true;
                return Optional.of(Boolean.TRUE);
            }
            style = runStyle;
            chunk = runChunk;
            return Optional.empty();
        }
    }

    private static SingleAsciiFinder findPlainAscii(FormattedText text) {
        SingleAsciiFinder finder = FINDER.get();
        finder.reset();
        FormattedTexts.visit(text, finder, Style.EMPTY);
        return finder.rejected ? null : finder;
    }

    private static int wordWidth(Font font, String chunk, int start, int end, Style style) {
        for (int k = start; k < end; k++) {
            char c = chunk.charAt(k);
            if (c >= Character.MIN_SURROGATE && c <= Character.MAX_SURROGATE) {
                return font.width(FormattedText.of(chunk.substring(start, end), style));
            }
        }
        return font.width(sink -> {
            for (int k = start; k < end; k++) {
                if (!sink.accept(k - start, style, chunk.charAt(k))) return false;
            }
            return true;
        });
    }

    @Override
    public String toString() {
        StringBuilder out = new StringBuilder();
        text.accept((index, style, codePoint) -> {
            out.appendCodePoint(codePoint);
            return true;
        });
        return out.toString();
    }
}
