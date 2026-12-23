package dev.lamia.ui.svg;

import java.awt.AlphaComposite;
import java.awt.BasicStroke;
import java.awt.Color;
import java.awt.Graphics2D;
import java.awt.Paint;
import java.awt.RenderingHints;
import java.awt.Shape;
import java.awt.geom.AffineTransform;
import java.awt.geom.Area;
import java.awt.geom.Ellipse2D;
import java.awt.geom.Line2D;
import java.awt.geom.Path2D;
import java.awt.geom.RoundRectangle2D;
import java.awt.image.BufferedImage;
import java.io.IOException;
import java.io.InputStream;
import java.util.HashMap;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;
import org.jspecify.annotations.Nullable;

/**
 * An SVG picture turned into pixels with Java's own 2D renderer: shapes and paths, fills, strokes, gradients, groups,
 * {@code use}, clip paths and simple style sheets. Text, pictures, filters, masks and patterns are left out and named
 * in {@link #skipped}. Safe on any thread once read.
 */
public final class SvgImage {

    private static final Set<String> INHERITED = Set.of("fill", "fill-opacity", "fill-rule", "stroke", "stroke-opacity",
            "stroke-width", "stroke-linecap", "stroke-linejoin", "stroke-miterlimit", "stroke-dasharray",
            "stroke-dashoffset", "color", "visibility", "clip-rule");
    /** Elements that draw nothing where they stand. */
    private static final Set<String> SILENT = Set.of("defs", "symbol", "clipPath", "linearGradient", "radialGradient",
            "style", "title", "desc", "metadata");
    private static final Set<String> GROUPS = Set.of("svg", "g", "a", "switch");
    /** How far {@code use} and gradients may refer on, which ends a loop of references. */
    static final int DEEPEST_LINK = 16;

    private final SvgNode root;
    private final Map<String, SvgNode> ids = new HashMap<>();
    private final Set<String> skipped = new TreeSet<>();
    final double viewX, viewY, viewWidth, viewHeight;

    /** An element as it is drawn: what it does not say itself comes from the one it is drawn in. */
    private record Drawn(SvgNode node, @Nullable Drawn parent) {
        @Nullable String value(String name) {
            for (Drawn at = this; at != null; at = at.parent) {
                String value = at.node.get(name);
                if (value != null && !value.equals("inherit")) return value;
                if (!INHERITED.contains(name)) return null;
            }
            return null;
        }
    }

    private SvgImage(InputStream in) throws IOException {
        root = SvgNode.read(in, ids);
        double[] box = SvgPath.numbers(root.values.getOrDefault("viewBox", ""));
        boolean boxed = box.length == 4 && box[2] > 0 && box[3] > 0;
        viewX = boxed ? box[0] : 0;
        viewY = boxed ? box[1] : 0;
        viewWidth = boxed ? box[2] : length(root.get("width"), 0, 100);
        viewHeight = boxed ? box[3] : length(root.get("height"), 0, 100);
        if (!(viewWidth > 0) || !(viewHeight > 0)) throw new IOException("no size");
        find(root);
    }

    public static SvgImage read(InputStream in) throws IOException {
        return new SvgImage(in);
    }

    public double width() {
        return viewWidth;
    }

    public double height() {
        return viewHeight;
    }

    /** The kinds of element in the file that are not drawn, sorted. */
    public Set<String> skipped() {
        return skipped;
    }

    private void find(SvgNode node) {
        if (node.tag.endsWith("Gradient")) return;
        boolean known = SILENT.contains(node.tag) || GROUPS.contains(node.tag) || node.tag.equals("use");
        if (!known && outline(node) == null) skipped.add(node.tag);
        if (node.get("filter") != null) skipped.add("filter");
        if (node.get("mask") != null) skipped.add("mask");
        for (SvgNode child : node.children) find(child);
    }

    /**
     * ARGB pixels, row by row, {@code width * height} of them, inside a border of {@code border} clear pixels. Clear
     * pixels beside drawn ones take their colour, so filtering between them does not darken the edge.
     */
    public int[] pixels(int width, int height, int border) {
        int across = width + 2 * border, down = height + 2 * border;
        BufferedImage image = new BufferedImage(across, down, BufferedImage.TYPE_INT_ARGB_PRE);
        Graphics2D g = image.createGraphics();
        try {
            g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
            g.setRenderingHint(RenderingHints.KEY_STROKE_CONTROL, RenderingHints.VALUE_STROKE_PURE);
            g.setRenderingHint(RenderingHints.KEY_COLOR_RENDERING, RenderingHints.VALUE_COLOR_RENDER_QUALITY);
            g.clipRect(border, border, width, height);
            g.translate(border, border);
            place(g, width, height);
            for (SvgNode child : root.children) draw(g, image, new Drawn(child, new Drawn(root, null)), 0);
        } finally {
            g.dispose();
        }
        int[] argb = image.getRGB(0, 0, across, down, null, 0, across);
        spread(argb, across, down);
        return argb;
    }

    /** {@code preserveAspectRatio}: the picture whole, where it says, or stretched for {@code none}. */
    private void place(Graphics2D g, int width, int height) {
        String fit = root.values.getOrDefault("preserveAspectRatio", "xMidYMid").trim();
        double sx = width / viewWidth, sy = height / viewHeight;
        if (!fit.startsWith("none")) {
            sx = sy = fit.endsWith("slice") ? Math.max(sx, sy) : Math.min(sx, sy);
            double freeX = width - viewWidth * sx, freeY = height - viewHeight * sy;
            g.translate(fit.startsWith("xMin") ? 0 : fit.startsWith("xMax") ? freeX : freeX / 2,
                    fit.contains("YMin") ? 0 : fit.contains("YMax") ? freeY : freeY / 2);
        }
        g.scale(sx, sy);
        g.translate(-viewX, -viewY);
    }

    private void draw(Graphics2D g, BufferedImage canvas, Drawn drawn, int uses) {
        SvgNode node = drawn.node();
        if ("none".equals(node.get("display"))) return;
        Shape outline = outline(node);
        if (outline == null && !GROUPS.contains(node.tag) && !node.tag.equals("use")) return;
        double opacity = unit(node.get("opacity"), 1);
        if (opacity <= 0) return;
        AffineTransform before = g.getTransform();
        Shape clip = g.getClip();
        if (node.get("transform") != null) g.transform(SvgPath.transform(node.get("transform")));
        SvgNode cut = reference(node.get("clip-path"));
        if (cut != null) g.clip(clip(cut, drawn, outline));
        if (outline != null) {
            shape(g, drawn, outline, opacity);
        } else if (opacity < 1) {
            // Drawn apart first, so what overlaps inside the group does not show through itself.
            BufferedImage layer = new BufferedImage(canvas.getWidth(), canvas.getHeight(), BufferedImage.TYPE_INT_ARGB_PRE);
            Graphics2D inner = layer.createGraphics();
            inner.setRenderingHints(g.getRenderingHints());
            inner.setTransform(g.getTransform());
            inner.setClip(g.getClip());
            children(inner, layer, drawn, uses);
            inner.dispose();
            g.setTransform(new AffineTransform());
            g.setComposite(AlphaComposite.SrcOver.derive((float) opacity));
            g.drawImage(layer, 0, 0, null);
            g.setComposite(AlphaComposite.SrcOver);
        } else {
            children(g, canvas, drawn, uses);
        }
        g.setTransform(before);
        g.setClip(clip);
    }

    private void children(Graphics2D g, BufferedImage canvas, Drawn drawn, int uses) {
        SvgNode node = drawn.node();
        if (!node.tag.equals("use")) {
            for (SvgNode child : node.children) draw(g, canvas, new Drawn(child, drawn), uses);
            return;
        }
        SvgNode target = href(node);
        if (target == null || uses == DEEPEST_LINK) return;
        g.translate(x(node, "x"), y(node, "y"));
        if (target.tag.equals("symbol")) {
            for (SvgNode child : target.children) draw(g, canvas, new Drawn(child, new Drawn(target, drawn)), uses + 1);
        } else {
            draw(g, canvas, new Drawn(target, drawn), uses + 1);
        }
    }

    private void shape(Graphics2D g, Drawn drawn, Shape outline, double opacity) {
        String visibility = drawn.value("visibility");
        if (visibility != null && !visibility.equals("visible")) return;
        Paint fill = paint(drawn, "fill", "black", outline, opacity * unit(drawn.value("fill-opacity"), 1));
        if (fill != null) {
            g.setPaint(fill);
            g.fill(wound(outline, drawn.value("fill-rule")));
        }
        double width = length(drawn.value("stroke-width"), diagonal(), 1);
        if (!(width > 0)) return;
        Paint stroke = paint(drawn, "stroke", "none", outline, opacity * unit(drawn.value("stroke-opacity"), 1));
        if (stroke == null) return;
        g.setPaint(stroke);
        g.fill(stroke(drawn, width).createStrokedShape(outline));
    }

    private BasicStroke stroke(Drawn drawn, double width) {
        int cap = switch (String.valueOf(drawn.value("stroke-linecap"))) {
            case "round" -> BasicStroke.CAP_ROUND;
            case "square" -> BasicStroke.CAP_SQUARE;
            default -> BasicStroke.CAP_BUTT;
        };
        int join = switch (String.valueOf(drawn.value("stroke-linejoin"))) {
            case "round" -> BasicStroke.JOIN_ROUND;
            case "bevel" -> BasicStroke.JOIN_BEVEL;
            default -> BasicStroke.JOIN_MITER;
        };
        float miter = (float) Math.max(1, length(drawn.value("stroke-miterlimit"), 0, 4));
        String list = drawn.value("stroke-dasharray");
        double[] dashes = list == null || list.equals("none") ? new double[0] : SvgPath.numbers(list);
        double sum = 0;
        for (double dash : dashes) sum = dash < 0 ? Double.NaN : sum + dash;
        if (!(sum > 0)) return new BasicStroke((float) width, cap, join, miter);
        // An odd list runs twice, so that dashes and gaps alternate.
        float[] dash = new float[dashes.length % 2 == 0 ? dashes.length : dashes.length * 2];
        for (int i = 0; i < dash.length; i++) dash[i] = (float) dashes[i % dashes.length];
        double period = dash.length == dashes.length ? sum : sum * 2;
        double phase = length(drawn.value("stroke-dashoffset"), diagonal(), 0);
        return new BasicStroke((float) width, cap, join, miter, dash, (float) (phase - Math.floor(phase / period) * period));
    }

    private static Shape wound(Shape shape, @Nullable String rule) {
        Path2D path = shape instanceof Path2D known ? known : new Path2D.Double(shape);
        path.setWindingRule("evenodd".equals(rule) ? Path2D.WIND_EVEN_ODD : Path2D.WIND_NON_ZERO);
        return path;
    }

    private Shape clip(SvgNode cut, Drawn drawn, @Nullable Shape outline) {
        Area out = new Area();
        for (SvgNode child : cut.children) {
            SvgNode shaped = child.tag.equals("use") ? href(child) : child;
            Shape shape = shaped == null ? null : outline(shaped);
            if (shape == null) continue;
            Area area = new Area(wound(shape, new Drawn(shaped, new Drawn(cut, drawn)).value("clip-rule")));
            if (child != shaped) area.transform(AffineTransform.getTranslateInstance(x(child, "x"), y(child, "y")));
            if (child.get("transform") != null) area.transform(SvgPath.transform(child.get("transform")));
            out.add(area);
        }
        if (cut.get("transform") != null) out.transform(SvgPath.transform(cut.get("transform")));
        if ("objectBoundingBox".equals(cut.get("clipPathUnits")) && outline != null) out.transform(SvgGradient.box(outline));
        return out;
    }

    /** The element's shape in its own units, a new one each time, or null when it has none. */
    private @Nullable Shape outline(SvgNode node) {
        return switch (node.tag) {
            case "path" -> SvgPath.path(node.values.getOrDefault("d", ""));
            case "polygon" -> SvgPath.points(node.values.getOrDefault("points", ""), true);
            case "polyline" -> SvgPath.points(node.values.getOrDefault("points", ""), false);
            case "line" -> new Line2D.Double(x(node, "x1"), y(node, "y1"), x(node, "x2"), y(node, "y2"));
            case "circle" -> ellipse(node, length(node.get("r"), diagonal(), 0), length(node.get("r"), diagonal(), 0));
            case "ellipse" -> ellipse(node, x(node, "rx"), y(node, "ry"));
            case "rect" -> {
                double w = Math.max(0, x(node, "width")), h = Math.max(0, y(node, "height"));
                double rx = length(node.get("rx"), viewWidth, -1), ry = length(node.get("ry"), viewHeight, -1);
                if (rx < 0) rx = Math.max(0, ry);
                if (ry < 0) ry = rx;
                yield new RoundRectangle2D.Double(x(node, "x"), y(node, "y"), w, h, Math.min(2 * rx, w), Math.min(2 * ry, h));
            }
            default -> null;
        };
    }

    private Shape ellipse(SvgNode node, double rx, double ry) {
        double across = Math.max(0, rx), down = Math.max(0, ry);
        return new Ellipse2D.Double(x(node, "cx") - across, y(node, "cy") - down, 2 * across, 2 * down);
    }

    private @Nullable Paint paint(Drawn drawn, String name, String fallback, Shape outline, double opacity) {
        String value = drawn.value(name);
        value = value == null ? fallback : value.trim();
        if (value.startsWith("url(")) {
            SvgNode target = reference(value);
            if (target != null && target.tag.endsWith("Gradient")) {
                return new SvgGradient(this, target).paint(outline, opacity);
            }
            value = value.substring(value.indexOf(')') + 1).trim();
        }
        if (value.isEmpty() || value.equals("none")) return null;
        if (value.equalsIgnoreCase("currentColor")) {
            // White where the file names no colour, which leaves it to the tint.
            value = drawn.value("color") == null ? "white" : drawn.value("color");
        }
        Integer argb = SvgColors.parse(value);
        return argb == null ? null : faded(argb, opacity);
    }

    static Color faded(int argb, double opacity) {
        int alpha = (int) Math.round((argb >>> 24) * Math.max(0, Math.min(1, opacity)));
        return new Color(argb & 0xFFFFFF | alpha << 24, true);
    }

    @Nullable SvgNode href(SvgNode node) {
        String link = node.get("href");
        return link != null && link.startsWith("#") ? ids.get(link.substring(1)) : null;
    }

    private @Nullable SvgNode reference(@Nullable String url) {
        if (url == null || !url.startsWith("url(")) return null;
        int close = url.indexOf(')');
        String link = close < 0 ? "" : url.substring(4, close).replaceAll("[\"'\\s]", "");
        return link.startsWith("#") ? ids.get(link.substring(1)) : null;
    }

    private double x(SvgNode node, String name) {
        return length(node.get(name), viewWidth, 0);
    }

    private double y(SvgNode node, String name) {
        return length(node.get(name), viewHeight, 0);
    }

    /** What a percentage of neither width nor height is taken of. */
    double diagonal() {
        return Math.sqrt((viewWidth * viewWidth + viewHeight * viewHeight) / 2);
    }

    static double unit(@Nullable String text, double fallback) {
        return length(text, 1, fallback);
    }

    /** A length in user units; a percentage is of {@code whole}. */
    static double length(@Nullable String text, double whole, double fallback) {
        if (text == null) return fallback;
        double[] value = SvgPath.numbers(text);
        if (value.length == 0) return fallback;
        String unit = text.trim().replaceFirst("^[-+0-9.]+([eE][-+]?[0-9]+)?", "");
        return value[0] * switch (unit) {
            case "%" -> whole / 100;
            case "pt" -> 4D / 3;
            case "pc" -> 16;
            case "mm" -> 96 / 25.4;
            case "cm" -> 96 / 2.54;
            case "in" -> 96;
            default -> 1;
        };
    }

    private static void spread(int[] argb, int width, int height) {
        int[] from = argb.clone();
        for (int y = 0; y < height; y++) {
            for (int x = 0; x < width; x++) {
                if (from[y * width + x] >>> 24 != 0) continue;
                int r = 0, g = 0, b = 0, count = 0;
                for (int j = Math.max(0, y - 1); j <= Math.min(height - 1, y + 1); j++) {
                    for (int i = Math.max(0, x - 1); i <= Math.min(width - 1, x + 1); i++) {
                        int c = from[j * width + i];
                        if (c >>> 24 == 0) continue;
                        r += c >> 16 & 0xFF;
                        g += c >> 8 & 0xFF;
                        b += c & 0xFF;
                        count++;
                    }
                }
                argb[y * width + x] = count == 0 ? 0 : r / count << 16 | g / count << 8 | b / count;
            }
        }
    }
}
