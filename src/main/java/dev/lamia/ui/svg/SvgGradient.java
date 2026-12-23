package dev.lamia.ui.svg;

import java.awt.Color;
import java.awt.LinearGradientPaint;
import java.awt.MultipleGradientPaint.ColorSpaceType;
import java.awt.MultipleGradientPaint.CycleMethod;
import java.awt.Paint;
import java.awt.RadialGradientPaint;
import java.awt.Shape;
import java.awt.geom.AffineTransform;
import java.awt.geom.Point2D;
import java.awt.geom.Rectangle2D;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import org.jspecify.annotations.Nullable;

/** A linear or radial gradient element, with the stops and attributes of the gradients it refers to. */
record SvgGradient(SvgImage image, SvgNode node) {

    /** The paint for {@code outline}: a plain colour where SVG says so, null for no stops at all. */
    @Nullable Paint paint(Shape outline, double opacity) {
        List<SvgNode> stops = stops();
        if (stops.isEmpty()) return null;
        float[] at = new float[stops.size()];
        Color[] colours = new Color[at.length];
        int count = 0;
        for (SvgNode stop : stops) {
            Integer argb = SvgColors.parse(stop.values.getOrDefault("stop-color", "black"));
            float place = (float) Math.max(0, Math.min(1, SvgImage.unit(stop.get("offset"), 0)));
            // Java wants each stop past the last; two in one place are a hard edge.
            if (count > 0 && place <= at[count - 1]) place = Math.nextUp(at[count - 1]);
            if (place > 1F) {
                at[count - 1] = Math.nextDown(1F);
                place = 1F;
            }
            at[count] = place;
            double alpha = opacity * SvgImage.unit(stop.get("stop-opacity"), 1);
            colours[count++] = SvgImage.faded(argb == null ? 0xFF000000 : argb, alpha);
            if (place == 1F && count > 1 && at[count - 2] == Math.nextDown(1F)) break;
        }
        Color last = colours[count - 1];
        if (count == 1) return last;
        at = Arrays.copyOf(at, count);
        colours = Arrays.copyOf(colours, count);

        boolean user = "userSpaceOnUse".equals(value("gradientUnits"));
        Rectangle2D bounds = outline.getBounds2D();
        if (!user && (bounds.getWidth() == 0 || bounds.getHeight() == 0)) return last;
        AffineTransform place = user ? new AffineTransform() : box(outline);
        String transform = value("gradientTransform");
        if (transform != null) place.concatenate(SvgPath.transform(transform));
        if (place.getDeterminant() == 0) return last;
        CycleMethod cycle = switch (String.valueOf(value("spreadMethod"))) {
            case "reflect" -> CycleMethod.REFLECT;
            case "repeat" -> CycleMethod.REPEAT;
            default -> CycleMethod.NO_CYCLE;
        };
        double w = user ? image.viewWidth : 1, h = user ? image.viewHeight : 1, d = user ? image.diagonal() : 1;
        if (node.tag.equals("linearGradient")) {
            Point2D from = new Point2D.Double(length("x1", w, 0), length("y1", h, 0));
            Point2D to = new Point2D.Double(length("x2", w, w), length("y2", h, 0));
            return from.equals(to) ? last : new LinearGradientPaint(from, to, at, colours, cycle, ColorSpaceType.SRGB, place);
        }
        double radius = length("r", d, d / 2);
        if (!(radius > 0)) return last;
        Point2D centre = new Point2D.Double(length("cx", w, w / 2), length("cy", h, h / 2));
        Point2D focus = new Point2D.Double(length("fx", w, centre.getX()), length("fy", h, centre.getY()));
        return new RadialGradientPaint(centre, (float) radius, focus, at, colours, cycle, ColorSpaceType.SRGB, place);
    }

    private List<SvgNode> stops() {
        List<SvgNode> out = new ArrayList<>();
        SvgNode source = node;
        for (int i = 0; source != null && out.isEmpty() && i < SvgImage.DEEPEST_LINK; i++, source = image.href(source)) {
            for (SvgNode child : source.children) if (child.tag.equals("stop")) out.add(child);
        }
        return out;
    }

    private double length(String name, double whole, double fallback) {
        return SvgImage.length(value(name), whole, fallback);
    }

    private @Nullable String value(String name) {
        SvgNode source = node;
        for (int i = 0; source != null && i < SvgImage.DEEPEST_LINK; i++, source = image.href(source)) {
            if (source.get(name) != null) return source.get(name);
        }
        return null;
    }

    /** From the unit square to the shape's bounds. */
    static AffineTransform box(Shape outline) {
        Rectangle2D bounds = outline.getBounds2D();
        return new AffineTransform(bounds.getWidth(), 0, 0, bounds.getHeight(), bounds.getX(), bounds.getY());
    }
}
