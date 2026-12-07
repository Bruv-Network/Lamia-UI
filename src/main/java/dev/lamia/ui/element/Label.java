package dev.lamia.ui.element;

import dev.lamia.ui.engine.Element;
import dev.lamia.ui.engine.Observable;
import dev.lamia.ui.host.FontLine;
import dev.lamia.ui.layout.Measure;
import dev.lamia.ui.paint.Painter;
import dev.lamia.ui.style.Keywords;
import dev.lamia.ui.style.Properties;
import java.util.List;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.network.chat.Component;

/** Text that wraps to its width unless {@code white-space: nowrap}. Colour, shadow and alignment come from style. */
public class Label extends Element {

    private Component text;
    private List<FontLine> lines = List.of();
    private float linesWidth = Float.NaN;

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
        linesWidth = Float.NaN;
        invalidateMeasure();
        return this;
    }

    public Label bindText(Observable<Component> value) {
        bind(value, this::text);
        return this;
    }

    @Override
    protected void onResourcesReloaded() {
        linesWidth = Float.NaN;
    }

    @Override
    protected Measure measure() {
        return (knownWidth, knownHeight, availableWidth, availableHeight) -> {
            float width = Float.isNaN(knownWidth) ? availableWidth : knownWidth;
            if (width == 0F && wraps()) width = FontLine.widestWord(font(), text);
            List<FontLine> measured = layoutLines(width);
            int widest = 0;
            for (FontLine line : measured) widest = Math.max(widest, line.width());
            return new Measure.Size(Float.isNaN(knownWidth) ? widest : knownWidth, measured.size() * font().lineHeight);
        };
    }

    @Override
    protected void paintContent(Painter painter, int x, int y, int width, int height) {
        List<FontLine> shown = layoutLines(width);
        int color = computedStyle().get(Properties.COLOR);
        boolean shadow = computedStyle().get(Properties.TEXT_SHADOW);
        Keywords.TextAlign align = computedStyle().get(Properties.TEXT_ALIGN);
        int lineHeight = font().lineHeight;
        for (int i = 0; i < shown.size(); i++) {
            FontLine line = shown.get(i);
            int lineX = switch (align) {
                case LEFT -> x;
                // As vanilla's centred strings: the half width rounds down, so an odd line sits a pixel right.
                case CENTER -> x + width / 2 - line.width() / 2;
                case RIGHT -> x + width - line.width();
            };
            painter.text(line, lineX, y + i * lineHeight, color, shadow);
        }
    }

    private boolean wraps() {
        return computedStyle().get(Properties.WHITE_SPACE) == Keywords.WhiteSpace.NORMAL;
    }

    private List<FontLine> layoutLines(float width) {
        float limit = wraps() ? width : Float.POSITIVE_INFINITY;
        if (limit != linesWidth) {
            lines = FontLine.wrap(font(), text, limit);
            linesWidth = limit;
        }
        return lines;
    }

    private static Font font() {
        return Minecraft.getInstance().font;
    }
}
