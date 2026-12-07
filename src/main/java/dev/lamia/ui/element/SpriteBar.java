package dev.lamia.ui.element;

import dev.lamia.ui.engine.Element;
import dev.lamia.ui.engine.Observable;
import dev.lamia.ui.layout.Measure;
import dev.lamia.ui.paint.Background;
import dev.lamia.ui.paint.Painter;

/**
 * A texture region revealed from one edge by a whole number of pixels, as container textures draw gauges and
 * arrows: the shown part is drawn 1:1, never stretched. Sized to the full region unless styled otherwise.
 */
public class SpriteBar extends Element {

    /** The edge the bar grows from, named by where it grows to. */
    public enum Direction { RIGHT, LEFT, UP, DOWN }

    private Background.Sprite sprite;
    private final Direction direction;
    private int pixels;

    public SpriteBar(Background.Sprite sprite, Direction direction) {
        super("spritebar");
        this.sprite = sprite;
        this.direction = direction;
    }

    /** Another region of the same size, as when a machine's bar changes colour with its mode. */
    public SpriteBar sprite(Background.Sprite sprite) {
        this.sprite = sprite;
        return this;
    }

    public int pixels() {
        return pixels;
    }

    public SpriteBar pixels(int pixels) {
        int length = direction == Direction.RIGHT || direction == Direction.LEFT ? sprite.regionWidth() : sprite.regionHeight();
        this.pixels = Math.max(0, Math.min(length, pixels));
        return this;
    }

    public SpriteBar bindPixels(Observable<? extends Number> value) {
        bind(value, v -> pixels(v.intValue()));
        return this;
    }

    @Override
    protected Measure measure() {
        return (knownWidth, knownHeight, availableWidth, availableHeight) -> new Measure.Size(
                Float.isNaN(knownWidth) ? sprite.regionWidth() : knownWidth,
                Float.isNaN(knownHeight) ? sprite.regionHeight() : knownHeight);
    }

    @Override
    protected void paintContent(Painter painter, int x, int y, int width, int height) {
        if (pixels == 0) return;
        int w = sprite.regionWidth(), h = sprite.regionHeight(), p = pixels;
        switch (direction) {
            case RIGHT -> part(painter, x, y, 0, 0, p, h);
            case LEFT -> part(painter, x + w - p, y, w - p, 0, p, h);
            case UP -> part(painter, x, y + h - p, 0, h - p, w, p);
            case DOWN -> part(painter, x, y, 0, 0, w, p);
        }
    }

    private void part(Painter painter, int x, int y, int du, int dv, int w, int h) {
        painter.texture(sprite.texture(), x, y, w, h, sprite.u() + du, sprite.v() + dv, w, h,
                sprite.texWidth(), sprite.texHeight(), sprite.tint());
    }
}
