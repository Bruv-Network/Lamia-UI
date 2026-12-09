package dev.lamia.ui.element;

import dev.lamia.ui.engine.Element;
import dev.lamia.ui.engine.Observable;
import dev.lamia.ui.host.FontLine;
import dev.lamia.ui.layout.Measure;
import dev.lamia.ui.paint.Painter;
import dev.lamia.ui.style.Keywords;
import dev.lamia.ui.style.Properties;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.network.chat.Component;

/**
 * Text that wraps to its width unless {@code white-space: nowrap}. Colour, shadow and alignment come from style.
 *
 * Wrapped lines are kept per width; a new text that gives the latest answer to each kind of measure the layout caches
 * the same answer again leaves the layout as it was, as a counter usually does.
 */
public class Label extends Element {

    /** Widths whose wrapped lines are kept: min-content, max-content, the final width and one more. */
    private static final int WIDTHS = 4;

    private Component text;
    private final List<Wrapped> wrapped = new ArrayList<>(WIDTHS);
    private int widestWord = -1;
    private final Map<Kind, Answer> answers = new HashMap<>();

    private record Wrapped(float limit, List<FontLine> lines) {}

    /** Measure's inputs; a record compares NaN, a free dimension, as equal to itself. */
    private record Query(float knownWidth, float knownHeight, float availableWidth, float availableHeight) {}

    private record Answer(Query query, Measure.Size size) {}

    /** A query's kind: which sizes are known, and each available space as min-content, max-content or definite. */
    private record Kind(boolean knownWidth, boolean knownHeight, int availableWidth, int availableHeight) {
        static Kind of(Query query) {
            return new Kind(!Float.isNaN(query.knownWidth()), !Float.isNaN(query.knownHeight()),
                    space(query.availableWidth()), space(query.availableHeight()));
        }

        private static int space(float available) {
            return available == 0F ? 0 : Float.isInfinite(available) ? 1 : 2;
        }
    }

    public Label(Component text) {
        super("label");
        this.text = text;
    }

    public Label(String literal) {
        this(Component.literal(literal));
    }

    public static Label translatable(String key, Object... args) {
        return new Label(Component.translatable(key, args));
    }

    public Component text() {
        return text;
    }

    public Label text(Component text) {
        if (text.equals(this.text)) return this;
        this.text = text;
        wrapped.clear();
        widestWord = -1;
        if (answersHold()) {
            invalidateReach();
        } else {
            answers.clear();
            invalidateMeasure();
        }
        return this;
    }

    public Label bindText(Observable<Component> value) {
        bind(value, this::text);
        return this;
    }

    @Override
    protected void onResourcesReloaded() {
        wrapped.clear();
        widestWord = -1;
        answers.clear();
    }

    @Override
    protected Measure measure() {
        return (knownWidth, knownHeight, availableWidth, availableHeight) -> {
            Query query = new Query(knownWidth, knownHeight, availableWidth, availableHeight);
            Measure.Size size = answer(query);
            answers.put(Kind.of(query), new Answer(query, size));
            return size;
        };
    }

    /** Whether the current text gives every remembered measure the size it gave before. */
    private boolean answersHold() {
        if (answers.isEmpty()) return false;
        for (Answer a : answers.values()) {
            if (!answer(a.query()).equals(a.size())) return false;
        }
        return true;
    }

    private Measure.Size answer(Query query) {
        float width = Float.isNaN(query.knownWidth()) ? query.availableWidth() : query.knownWidth();
        if (width == 0F && wraps()) width = widestWord();
        List<FontLine> measured = layoutLines(width);
        int widest = 0;
        for (FontLine line : measured) widest = Math.max(widest, line.width());
        return new Measure.Size(Float.isNaN(query.knownWidth()) ? widest : query.knownWidth(),
                measured.size() * font().lineHeight);
    }

    @Override
    protected void paintContent(Painter painter, int x, int y, int width, int height) {
        List<FontLine> shown = layoutLines(width);
        int color = computedStyle().get(Properties.COLOR);
        boolean shadow = computedStyle().get(Properties.TEXT_SHADOW);
        int lineHeight = font().lineHeight;
        for (int i = 0; i < shown.size(); i++) {
            FontLine line = shown.get(i);
            painter.text(line, lineX(line, x, width), y + i * lineHeight, color, shadow);
        }
    }

    /** The lines as painted at the current box, which can run past it when they do not wrap. */
    @Override
    protected float[] contentReach(int x, int y, int width, int height) {
        List<FontLine> shown = layoutLines(width);
        if (shown.isEmpty()) return null;
        float left = Float.POSITIVE_INFINITY, right = Float.NEGATIVE_INFINITY;
        for (FontLine line : shown) {
            left = Math.min(left, lineX(line, x, width));
            right = Math.max(right, lineX(line, x, width) + line.width());
        }
        // A shadow falls one pixel right of and below the text.
        return new float[] {left, y, right + 1F, y + shown.size() * font().lineHeight + 1F};
    }

    private int lineX(FontLine line, int x, int width) {
        return switch (computedStyle().get(Properties.TEXT_ALIGN)) {
            case LEFT -> x;
            // As vanilla's centred strings: the half width rounds down, so an odd line sits a pixel right.
            case CENTER -> x + width / 2 - line.width() / 2;
            case RIGHT -> x + width - line.width();
        };
    }

    private boolean wraps() {
        return computedStyle().get(Properties.WHITE_SPACE) == Keywords.WhiteSpace.NORMAL;
    }

    private int widestWord() {
        if (widestWord < 0) widestWord = FontLine.widestWord(font(), text);
        return widestWord;
    }

    private List<FontLine> layoutLines(float width) {
        float limit = wraps() ? width : Float.POSITIVE_INFINITY;
        for (Wrapped kept : wrapped) {
            if (kept.limit() == limit) return kept.lines();
        }
        List<FontLine> lines = FontLine.wrap(font(), text, limit);
        if (wrapped.size() == WIDTHS) wrapped.remove(WIDTHS - 1);
        wrapped.add(0, new Wrapped(limit, lines));
        return lines;
    }

    private static Font font() {
        return Minecraft.getInstance().font;
    }
}
