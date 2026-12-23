package dev.lamia.ui;

import dev.lamia.ui.paint.Painter;
import dev.lamia.ui.paint.TextLine;
import java.util.ArrayList;
import java.util.List;

/** Records painter calls as readable strings. */
public final class RecordingPainter implements Painter {

    public final List<String> calls = new ArrayList<>();
    /** Counted apart from {@link #calls}, which tests compare whole. */
    public int flushes;

    @Override
    public void fill(int x0, int y0, int x1, int y1, int argb) {
        calls.add("fill " + x0 + "," + y0 + "," + x1 + "," + y1 + " " + Integer.toHexString(argb));
    }

    @Override
    public void gradient(int x0, int y0, int x1, int y1, int top, int bottom) {
        calls.add("gradient " + x0 + "," + y0 + "," + x1 + "," + y1);
    }

    @Override
    public void roundedRect(float x0, float y0, float x1, float y1, float[] radii, int top, int bottom, float strokeWidth,
                            int strokeColor) {
        calls.add("rounded " + (int) x0 + "," + (int) y0 + "," + (int) x1 + "," + (int) y1 + " r" + radii[0]
                + " " + Integer.toHexString(top) + " stroke " + strokeWidth);
    }

    @Override
    public void line(float x0, float y0, float x1, float y1, float width, boolean round, int argb) {
        calls.add("line " + x0 + "," + y0 + "," + x1 + "," + y1 + " w" + width + (round ? " round " : " ")
                + Integer.toHexString(argb));
    }

    @Override
    public void arc(float cx, float cy, float outer, float inner, float start, float sweep, int argb) {
        calls.add("arc " + cx + "," + cy + " r" + inner + "-" + outer + " from " + start + " by " + sweep + " "
                + Integer.toHexString(argb));
    }

    @Override
    public void quad(float x0, float y0, float x1, float y1, float x2, float y2, float x3, float y3, int argb) {
        calls.add("quad " + x0 + "," + y0 + " " + x1 + "," + y1 + " " + x2 + "," + y2 + " " + x3 + "," + y3 + " "
                + Integer.toHexString(argb));
    }

    @Override
    public void svg(String image, int x, int y, int width, int height, int tint) {
        calls.add("svg " + image + " " + x + "," + y + " " + width + "x" + height);
    }

    @Override
    public void pushMask(float x0, float y0, float x1, float y1, float[] radii) {
        calls.add("mask " + x0 + "," + y0 + "," + x1 + "," + y1 + " r" + radii[0]);
    }

    @Override
    public void popMask() {
        calls.add("unmask");
    }

    @Override
    public void texture(String texture, int x, int y, int width, int height, float u, float v, float uw, float vh,
                        int texWidth, int texHeight, int tint) {
        calls.add("texture " + x + "," + y + " " + width + "x" + height + " uv " + (int) u + "," + (int) v + " "
                + (int) uw + "x" + (int) vh);
    }

    @Override
    public void text(TextLine line, int x, int y, int argb, boolean shadow) {
        calls.add("text " + line + " " + x + "," + y);
    }

    @Override
    public void pushClip(int x0, int y0, int x1, int y1) {
        calls.add("clip " + x0 + "," + y0 + "," + x1 + "," + y1);
    }

    @Override
    public void popClip() {
        calls.add("unclip");
    }

    @Override
    public void pushTransform(float translateX, float translateY, float scale, float rotation, float pivotX, float pivotY) {
        calls.add("transform");
    }

    @Override
    public void popTransform() {
        calls.add("untransform");
    }

    @Override
    public void pushOpacity(float opacity) {
        calls.add("opacity " + opacity);
    }

    @Override
    public void popOpacity() {
        calls.add("unopacity");
    }

    @Override
    public void flush() {
        flushes++;
    }
}
