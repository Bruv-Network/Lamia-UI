package dev.lamia.ui.element;

import dev.lamia.ui.engine.Element;
import dev.lamia.ui.layout.Measure;
import dev.lamia.ui.paint.Background;
import dev.lamia.ui.paint.Painter;

/**
 * A picture stretched over the content box. Without a size from style it takes its texture region's pixel size,
 * keeping that aspect ratio when only one side is set.
 */
public class Image extends Element {

    private Background.Sprite sprite;
    private String svg;

    public Image(Background.Sprite sprite) {
        super("image");
        this.sprite = sprite;
    }

    /** The whole texture. */
    public Image(String texture, int texWidth, int texHeight) {
        this(new Background.Sprite(texture, texWidth, texHeight, 0, 0, texWidth, texHeight, 0xFFFFFFFF));
    }

    /** An SVG resource ({@code namespace:path.svg}), with the size it takes when style sets none. */
    public static Image svg(String image, int width, int height) {
        Image out = new Image(image, width, height);
        out.svg = image;
        return out;
    }

    public Image sprite(Background.Sprite sprite) {
        this.sprite = sprite;
        svg = null;
        invalidateMeasure();
        return this;
    }

    @Override
    protected Measure measure() {
        return (knownWidth, knownHeight, availableWidth, availableHeight) -> {
            float w = sprite.regionWidth(), h = sprite.regionHeight();
            if (!Float.isNaN(knownWidth) && Float.isNaN(knownHeight)) return new Measure.Size(knownWidth, knownWidth * h / w);
            if (Float.isNaN(knownWidth) && !Float.isNaN(knownHeight)) return new Measure.Size(knownHeight * w / h, knownHeight);
            return new Measure.Size(Float.isNaN(knownWidth) ? w : knownWidth, Float.isNaN(knownHeight) ? h : knownHeight);
        };
    }

    @Override
    protected void paintContent(Painter painter, int x, int y, int width, int height) {
        if (svg != null) painter.svg(svg, x, y, width, height, 0xFFFFFFFF);
        else sprite.paint(painter, x, y, width, height);
    }
}
