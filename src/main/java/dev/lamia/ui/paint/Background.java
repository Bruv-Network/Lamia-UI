package dev.lamia.ui.paint;

import java.util.List;

/** What fills an element's border box: the {@code background} style property. */
public sealed interface Background {

    Background NONE = new Layers(List.of());

    void paint(Painter painter, int x, int y, int width, int height);

    record Fill(int argb) implements Background {
        @Override
        public void paint(Painter painter, int x, int y, int width, int height) {
            painter.fill(x, y, x + width, y + height, argb);
        }
    }

    record Gradient(int top, int bottom) implements Background {
        @Override
        public void paint(Painter painter, int x, int y, int width, int height) {
            painter.gradient(x, y, x + width, y + height, top, bottom);
        }
    }

    /**
     * An anti-aliased rounded rectangle drawn by a distance-field shader: a vertical fill from {@code top} to
     * {@code bottom}, corner radii top-left, top-right, bottom-right, bottom-left, and a stroke inside the edge.
     */
    final class Sdf implements Background {
        private final int top, bottom, strokeColor;
        private final float topLeft, topRight, bottomRight, bottomLeft, strokeWidth;
        private final float[] radii;

        public Sdf(int top, int bottom, float topLeft, float topRight, float bottomRight, float bottomLeft,
                   float strokeWidth, int strokeColor) {
            this.top = top;
            this.bottom = bottom;
            this.topLeft = topLeft;
            this.topRight = topRight;
            this.bottomRight = bottomRight;
            this.bottomLeft = bottomLeft;
            this.strokeWidth = strokeWidth;
            this.strokeColor = strokeColor;
            this.radii = new float[] {topLeft, topRight, bottomRight, bottomLeft};
        }

        public int top() {
            return top;
        }

        public int bottom() {
            return bottom;
        }

        public float topLeft() {
            return topLeft;
        }

        public float topRight() {
            return topRight;
        }

        public float bottomRight() {
            return bottomRight;
        }

        public float bottomLeft() {
            return bottomLeft;
        }

        public float strokeWidth() {
            return strokeWidth;
        }

        public int strokeColor() {
            return strokeColor;
        }

        @Override
        public void paint(Painter painter, int x, int y, int width, int height) {
            painter.roundedRect(x, y, x + width, y + height, radii, top, bottom, strokeWidth, strokeColor);
        }

        @Override
        public boolean equals(Object other) {
            return other instanceof Sdf s && top == s.top && bottom == s.bottom && strokeColor == s.strokeColor
                    && Float.compare(topLeft, s.topLeft) == 0 && Float.compare(topRight, s.topRight) == 0
                    && Float.compare(bottomRight, s.bottomRight) == 0 && Float.compare(bottomLeft, s.bottomLeft) == 0
                    && Float.compare(strokeWidth, s.strokeWidth) == 0;
        }

        @Override
        public int hashCode() {
            int h = Integer.hashCode(top);
            h = 31 * h + Integer.hashCode(bottom);
            h = 31 * h + Float.hashCode(topLeft);
            h = 31 * h + Float.hashCode(topRight);
            h = 31 * h + Float.hashCode(bottomRight);
            h = 31 * h + Float.hashCode(bottomLeft);
            h = 31 * h + Float.hashCode(strokeWidth);
            return 31 * h + Integer.hashCode(strokeColor);
        }

        @Override
        public String toString() {
            return "Sdf[top=" + top + ", bottom=" + bottom + ", radii=" + topLeft + "," + topRight + ","
                    + bottomRight + "," + bottomLeft + ", strokeWidth=" + strokeWidth + ", strokeColor=" + strokeColor + "]";
        }
    }

    /** A frame of {@code thickness} pixels just inside the box. */
    record Outline(int argb, int thickness) implements Background {
        @Override
        public void paint(Painter painter, int x, int y, int width, int height) {
            int t = Math.min(thickness, Math.min(width, height) / 2);
            if (t <= 0) return;
            painter.fill(x, y, x + width, y + t, argb);
            painter.fill(x, y + height - t, x + width, y + height, argb);
            painter.fill(x, y + t, x + t, y + height - t, argb);
            painter.fill(x + width - t, y + t, x + width, y + height - t, argb);
        }
    }

    /** A texture region stretched over the box. */
    record Sprite(String texture, int texWidth, int texHeight, int u, int v, int regionWidth, int regionHeight, int tint)
            implements Background {
        @Override
        public void paint(Painter painter, int x, int y, int width, int height) {
            painter.texture(texture, x, y, width, height, u, v, regionWidth, regionHeight, texWidth, texHeight, tint);
        }
    }

    /** A texture region cut into nine parts: fixed corners, edges stretched along one axis, centre stretched. */
    record NineSlice(Sprite sprite, int top, int right, int bottom, int left) implements Background {
        @Override
        public void paint(Painter painter, int x, int y, int width, int height) {
            Sprite s = sprite;
            int l = Math.min(left, width / 2), r = Math.min(right, width - l);
            int t = Math.min(top, height / 2), b = Math.min(bottom, height - t);
            int midW = width - l - r, midH = height - t - b;
            int srcMidW = s.regionWidth - left - right, srcMidH = s.regionHeight - top - bottom;
            int x1 = x + l, x2 = x + width - r;
            int u1 = s.u + left, u2 = s.u + s.regionWidth - right;
            paintRow(painter, s, x, x1, x2, l, midW, r, s.u, u1, u2, left, srcMidW, right, y, t, s.v, top);
            paintRow(painter, s, x, x1, x2, l, midW, r, s.u, u1, u2, left, srcMidW, right, y + t, midH, s.v + top, srcMidH);
            paintRow(painter, s, x, x1, x2, l, midW, r, s.u, u1, u2, left, srcMidW, right, y + height - b, b, s.v + s.regionHeight - bottom, bottom);
        }

        private static void paintRow(Painter painter, Sprite s, int x0, int x1, int x2, int w0, int w1, int w2,
                                     int u0, int u1, int u2, int sw0, int sw1, int sw2,
                                     int dy, int dh, int sv, int sh) {
            if (dh <= 0 || sh <= 0) return;
            if (w0 > 0 && sw0 > 0) painter.texture(s.texture, x0, dy, w0, dh, u0, sv, sw0, sh, s.texWidth, s.texHeight, s.tint);
            if (w1 > 0 && sw1 > 0) painter.texture(s.texture, x1, dy, w1, dh, u1, sv, sw1, sh, s.texWidth, s.texHeight, s.tint);
            if (w2 > 0 && sw2 > 0) painter.texture(s.texture, x2, dy, w2, dh, u2, sv, sw2, sh, s.texWidth, s.texHeight, s.tint);
        }
    }

    /** Several backgrounds; as in CSS the first one listed is drawn on top. */
    record Layers(List<Background> layers) implements Background {
        @Override
        public void paint(Painter painter, int x, int y, int width, int height) {
            for (int i = layers.size() - 1; i >= 0; i--) layers.get(i).paint(painter, x, y, width, height);
        }
    }
}
