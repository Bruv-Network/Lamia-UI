package dev.lamia.ui.paint;

/**
 * The drawing surface elements paint onto, in GUI pixels. The client host draws through Golem Core; tests
 * record the calls. Colours are ARGB and are multiplied by the current opacity.
 */
public interface Painter {

    void fill(int x0, int y0, int x1, int y1, int argb);

    /** Vertical gradient from {@code top} at {@code y0} to {@code bottom} at {@code y1}. */
    void gradient(int x0, int y0, int x1, int y1, int top, int bottom);

    /**
     * An anti-aliased rectangle with corner radii (top-left, top-right, bottom-right, bottom-left), a vertical fill
     * gradient and a stroke drawn inside the edge.
     */
    void roundedRect(float x0, float y0, float x1, float y1, float[] radii, int top, int bottom, float strokeWidth,
                     int strokeColor);

    /** An anti-aliased line; {@code round} ends reach half the width past each point, so one of no length is a dot. */
    void line(float x0, float y0, float x1, float y1, float width, boolean round, int argb);

    /** Round-jointed lines through {@code xy} (x, y pairs); translucent colours darken where lines overlap. */
    default void polyline(float[] xy, float width, boolean closed, int argb) {
        int points = xy.length / 2;
        int lines = closed && points > 2 ? points : points - 1;
        for (int i = 0; i < lines; i++) {
            int j = (i + 1) % points;
            line(xy[i * 2], xy[i * 2 + 1], xy[j * 2], xy[j * 2 + 1], width, true, argb);
        }
    }

    /**
     * The ring between radii {@code inner} (0 fills to the centre) and {@code outer}, from {@code start} through
     * {@code sweep} radians: 0 along +X, clockwise on screen, a full turn the whole ring or disc.
     */
    void arc(float cx, float cy, float outer, float inner, float start, float sweep, int argb);

    /**
     * A line in dashes of {@code dash} pixels, {@code gap} apart, square-ended. The pattern begins {@code offset}
     * pixels before the line, so a growing offset runs it towards the start.
     */
    default void dashed(float x0, float y0, float x1, float y1, float width, float dash, float gap, float offset,
                        int argb) {
        float length = (float) Math.sqrt((x1 - x0) * (x1 - x0) + (y1 - y0) * (y1 - y0));
        if (!(length > 0F) || !(dash > 0F)) return;
        if (!(gap > 0F)) {
            line(x0, y0, x1, y1, width, false, argb);
            return;
        }
        float step = dash + gap, dx = (x1 - x0) / length, dy = (y1 - y0) / length;
        float first = -(offset - (float) Math.floor(offset / step) * step);
        for (int i = 0, n = (int) Math.ceil((length - first) / step); i < n; i++) {
            float from = Math.max(0F, first + i * step), to = Math.min(length, first + i * step + dash);
            if (to > from) line(x0 + dx * from, y0 + dy * from, x0 + dx * to, y0 + dy * to, width, false, argb);
        }
    }

    /** A triangle with hard edges, as {@link #fill}'s are, its corners in any order. */
    default void triangle(float x0, float y0, float x1, float y1, float x2, float y2, int argb) {
        quad(x0, y0, x1, y1, x2, y2, x2, y2, argb);
    }

    /** A convex quad with hard edges, its corners in turn around it either way. */
    void quad(float x0, float y0, float x1, float y1, float x2, float y2, float x3, float y3, int argb);

    /**
     * Draws the SVG resource {@code image} ({@code namespace:path.svg}) inside the rectangle, sharp at any size, its
     * colours multiplied by {@code tint}. An image that cannot be read draws nothing.
     */
    void svg(String image, int x, int y, int width, int height, int tint);

    /** Draws texels {@code (u, v, uw, vh)} of a {@code texWidth x texHeight} texture into the rectangle. */
    void texture(String texture, int x, int y, int width, int height,
                 float u, float v, float uw, float vh, int texWidth, int texHeight, int tint);

    void text(TextLine line, int x, int y, int argb, boolean shadow);

    /** Clips later drawing to the rectangle, intersected with the clip in force. */
    void pushClip(int x0, int y0, int x1, int y1);

    void popClip();

    /**
     * Cuts later drawing to a rounded box, smooth along its edge on a screen, with radii as {@link #roundedRect} takes
     * them. Masks one after another still draw as one batch. A mask around this one cuts by its rectangle only, and so
     * does this one for items and free GUI drawing.
     */
    void pushMask(float x0, float y0, float x1, float y1, float[] radii);

    void popMask();

    /** Translates, then scales and rotates about {@code (pivotX, pivotY)}; radians, clockwise on screen. */
    void pushTransform(float translateX, float translateY, float scale, float rotation, float pivotX, float pivotY);

    void popTransform();

    void pushOpacity(float opacity);

    void popOpacity();

    /** Draws what the painter holds back to batch. {@code Ui} calls it at the end of each paint. */
    default void flush() {}
}
