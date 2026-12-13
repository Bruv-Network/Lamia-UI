package dev.lamia.ui.host;

import dev.golem.core.gui.FormattedTexts;
import dev.lamia.ui.paint.TextLine;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import net.minecraft.client.gui.Font;
import net.minecraft.network.chat.FormattedText;
import net.minecraft.network.chat.Style;
import net.minecraft.util.FormattedCharSequence;

/** A line of vanilla text with its formatting, measured with the client font. */
public record FontLine(FormattedCharSequence text, int width) implements TextLine {

    /** Splits at word boundaries to fit {@code maxWidth}; an infinite width keeps explicit line breaks only. */
    public static List<FontLine> wrap(Font font, FormattedText text, float maxWidth) {
        int limit = Float.isInfinite(maxWidth) ? Integer.MAX_VALUE : Math.max(1, (int) Math.floor(maxWidth));
        List<FontLine> lines = new ArrayList<>();
        for (FormattedCharSequence line : font.split(text, limit)) lines.add(new FontLine(line, font.width(line)));
        return lines;
    }

    /** The widest run between spaces: text's min-content width, below which wrapping would break words. */
    public static int widestWord(Font font, FormattedText text) {
        int[] widest = {0, 0};
        FormattedTexts.visit(text, (style, chunk) -> {
            int start = 0;
            for (int i = 0; i <= chunk.length(); i++) {
                boolean end = i == chunk.length();
                if (!end && !Character.isWhitespace(chunk.charAt(i))) continue;
                if (i > start) widest[1] += font.width(FormattedText.of(chunk.substring(start, i), style));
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
