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
    record Sdf(int top, int bottom, float topLeft, float topRight, float bottomRight, float bottomLeft,
               float strokeWidth, int strokeColor) implements Background {
        @Override
        public void paint(Painter painter, int x, int y, int width, int height) {
            painter.roundedRect(x, y, x + width, y + height, new float[] {topLeft, topRight, bottomRight, bottomLeft},
                    top, bottom, strokeWidth, strokeColor);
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
            int[] dx = {x, x + l, x + width - r};
            int[] dw = {l, midW, r};
            int[] su = {s.u, s.u + left, s.u + s.regionWidth - right};
            int[] sw = {left, srcMidW, right};
            int[] dy = {y, y + t, y + height - b};
            int[] dh = {t, midH, b};
            int[] sv = {s.v, s.v + top, s.v + s.regionHeight - bottom};
            int[] sh = {top, srcMidH, bottom};
            for (int row = 0; row < 3; row++) {
                for (int col = 0; col < 3; col++) {
                    if (dw[col] <= 0 || dh[row] <= 0 || sw[col] <= 0 || sh[row] <= 0) continue;
                    painter.texture(s.texture, dx[col], dy[row], dw[col], dh[row],
                            su[col], sv[row], sw[col], sh[row], s.texWidth, s.texHeight, s.tint);
                }
            }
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
