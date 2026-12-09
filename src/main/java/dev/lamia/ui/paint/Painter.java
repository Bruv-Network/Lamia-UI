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

    /** Draws texels {@code (u, v, uw, vh)} of a {@code texWidth x texHeight} texture into the rectangle. */
    void texture(String texture, int x, int y, int width, int height,
                 float u, float v, float uw, float vh, int texWidth, int texHeight, int tint);

    void text(TextLine line, int x, int y, int argb, boolean shadow);

    /** Clips later drawing to the rectangle, intersected with the clip in force. */
    void pushClip(int x0, int y0, int x1, int y1);

    void popClip();

    /** Translates, then scales and rotates about {@code (pivotX, pivotY)}; radians, clockwise on screen. */
    void pushTransform(float translateX, float translateY, float scale, float rotation, float pivotX, float pivotY);

    void popTransform();

    void pushOpacity(float opacity);

    void popOpacity();

    /** Draws what the painter holds back to batch. {@code Ui} calls it at the end of each paint. */
    default void flush() {}
}
