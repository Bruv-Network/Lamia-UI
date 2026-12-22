package dev.lamia.ui.element;

import dev.lamia.ui.engine.Element;
import dev.lamia.ui.engine.Observable;
import dev.lamia.ui.host.FontLine;
import dev.lamia.ui.layout.Measure;
import dev.lamia.ui.paint.Painter;
import dev.lamia.ui.style.Keywords;
import dev.lamia.ui.style.Properties;
import java.util.Arrays;
import java.util.List;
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
    private final float[] wrapLimits = new float[WIDTHS];
    @SuppressWarnings("unchecked")
    private final List<FontLine>[] wrapLines = new List[WIDTHS];
    private int wrapCount;
    private int widestWord = -1;

    private int[] answerKinds = new int[4];
    private float[] qKnownW = new float[4], qKnownH = new float[4];
    private float[] qAvailW = new float[4], qAvailH = new float[4];
    private float[] ansW = new float[4], ansH = new float[4];
    private int answerCount;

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
        wrapCount = 0;
        widestWord = -1;
        if (answersHold()) {
            refreshLeafReach();
        } else {
            answerCount = 0;
            invalidateMeasure();
        }
        return this;
    }

    public Label bindText(Observable<Component> value) {
        bind(value, this::text);
        return this;
    }

    @Override
    protected boolean observesPlacement() {
        return getClass() != Label.class;
    }

    @Override
    protected void onResourcesReloaded() {
        wrapCount = 0;
        widestWord = -1;
        answerCount = 0;
    }

    @Override
    protected Measure measure() {
        return (knownWidth, knownHeight, availableWidth, availableHeight) -> {
            float width = Float.isNaN(knownWidth) ? availableWidth : knownWidth;
            if (width == 0F && wraps()) width = widestWord();
            List<FontLine> measured = layoutLines(width);
            int widest = 0;
            for (int i = 0, n = measured.size(); i < n; i++) widest = Math.max(widest, measured.get(i).width());
            float outW = Float.isNaN(knownWidth) ? widest : knownWidth;
            float outH = measured.size() * font().lineHeight;
            recordAnswer(kindOf(knownWidth, knownHeight, availableWidth, availableHeight),
                    knownWidth, knownHeight, availableWidth, availableHeight, outW, outH);
            return new Measure.Size(outW, outH);
        };
    }

    private void recordAnswer(int kind, float kw, float kh, float aw, float ah, float outW, float outH) {
        for (int i = 0; i < answerCount; i++) {
            if (answerKinds[i] == kind) {
                qKnownW[i] = kw;
                qKnownH[i] = kh;
                qAvailW[i] = aw;
                qAvailH[i] = ah;
                ansW[i] = outW;
                ansH[i] = outH;
                return;
            }
        }
        if (answerCount == answerKinds.length) {
            int next = answerCount * 2;
            answerKinds = Arrays.copyOf(answerKinds, next);
            qKnownW = Arrays.copyOf(qKnownW, next);
            qKnownH = Arrays.copyOf(qKnownH, next);
            qAvailW = Arrays.copyOf(qAvailW, next);
            qAvailH = Arrays.copyOf(qAvailH, next);
            ansW = Arrays.copyOf(ansW, next);
            ansH = Arrays.copyOf(ansH, next);
        }
        int i = answerCount++;
        answerKinds[i] = kind;
        qKnownW[i] = kw;
        qKnownH[i] = kh;
        qAvailW[i] = aw;
        qAvailH[i] = ah;
        ansW[i] = outW;
        ansH[i] = outH;
    }

    private static int kindOf(float knownWidth, float knownHeight, float availableWidth, float availableHeight) {
        int kw = Float.isNaN(knownWidth) ? 0 : 1;
        int kh = Float.isNaN(knownHeight) ? 0 : 1;
        int aw = availableWidth == 0F ? 0 : Float.isInfinite(availableWidth) ? 1 : 2;
        int ah = availableHeight == 0F ? 0 : Float.isInfinite(availableHeight) ? 1 : 2;
        return ((kw * 2 + kh) * 3 + aw) * 3 + ah;
    }

    /** Whether the current text gives every remembered measure the size it gave before. */
    private boolean answersHold() {
        if (answerCount == 0) return false;
        int lineHeight = font().lineHeight;
        boolean wrap = wraps();
        for (int i = 0; i < answerCount; i++) {
            float kw = qKnownW[i];
            float width = Float.isNaN(kw) ? qAvailW[i] : kw;
            if (width == 0F && wrap) width = widestWord();
            List<FontLine> measured = layoutLines(width);
            int widest = 0;
            for (int j = 0, n = measured.size(); j < n; j++) widest = Math.max(widest, measured.get(j).width());
            float outW = Float.isNaN(kw) ? widest : kw;
            float outH = measured.size() * lineHeight;
            if (Float.compare(outW, ansW[i]) != 0 || Float.compare(outH, ansH[i]) != 0) return false;
        }
        return true;
    }

    @Override
    protected void paintContent(Painter painter, int x, int y, int width, int height) {
        List<FontLine> shown = layoutLines(width);
        int color = computedStyle().get(Properties.COLOR);
        boolean shadow = computedStyle().get(Properties.TEXT_SHADOW);
        int lineHeight = font().lineHeight;
        for (int i = 0, n = shown.size(); i < n; i++) {
            FontLine line = shown.get(i);
            painter.text(line, lineX(line, x, width), y + i * lineHeight, color, shadow);
        }
    }

    /** The lines as painted at the current box, which can run past it when they do not wrap. */
    @Override
    protected void expandContentReach(int x, int y, int width, int height) {
        List<FontLine> shown = layoutLines(width);
        if (shown.isEmpty()) return;
        float left = Float.POSITIVE_INFINITY, right = Float.NEGATIVE_INFINITY;
        for (int i = 0, n = shown.size(); i < n; i++) {
            FontLine line = shown.get(i);
            int lx = lineX(line, x, width);
            if (lx < left) left = lx;
            int rx = lx + line.width();
            if (rx > right) right = rx;
        }
        // A shadow falls one pixel right of and below the text.
        growReach(left, y, right + 1F, y + shown.size() * font().lineHeight + 1F);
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
        for (int i = 0; i < wrapCount; i++) {
            if (wrapLimits[i] == limit) return wrapLines[i];
        }
        List<FontLine> lines = FontLine.wrap(font(), text, limit);
        int shift = Math.min(wrapCount, WIDTHS - 1);
        for (int i = shift; i > 0; i--) {
            wrapLimits[i] = wrapLimits[i - 1];
            wrapLines[i] = wrapLines[i - 1];
        }
        wrapLimits[0] = limit;
        wrapLines[0] = lines;
        if (wrapCount < WIDTHS) wrapCount++;
        return lines;
    }

    private static Font font() {
        return Minecraft.getInstance().font;
    }
}
