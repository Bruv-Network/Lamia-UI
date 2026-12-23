package dev.lamia.ui.svg;

import java.awt.geom.AffineTransform;
import java.awt.geom.Arc2D;
import java.awt.geom.Path2D;
import java.awt.geom.Point2D;
import java.util.Arrays;

/** Reads SVG's number lists: path data, points and transforms. What follows an error is left out, as SVG asks. */
final class SvgPath {

    private final String text;
    private int at;

    SvgPath(String text) {
        this.text = text;
    }

    /** Path data ({@code d}) as a shape. */
    static Path2D path(String data) {
        Path2D.Double out = new Path2D.Double();
        try {
            new SvgPath(data).commands(out);
        } catch (NumberFormatException stop) {
            // The path up to the bad segment stands.
        }
        return out;
    }

    private void commands(Path2D.Double out) {
        double x = 0, y = 0, startX = 0, startY = 0, controlX = 0, controlY = 0;
        char command = 0, before = 0;
        while (skip()) {
            if (Character.isLetter(text.charAt(at))) command = text.charAt(at++);
            else if (command == 'M') command = 'L';
            else if (command == 'm') command = 'l';
            char upper = Character.toUpperCase(command);
            boolean relative = command != upper;
            if (before == 0 && upper != 'M') return;
            if (before == 'Z' && upper != 'M' && upper != 'Z') out.moveTo(startX, startY);
            double ox = relative ? x : 0, oy = relative ? y : 0;
            switch (upper) {
                case 'M' -> {
                    startX = x = ox + number();
                    startY = y = oy + number();
                    out.moveTo(x, y);
                }
                case 'L' -> out.lineTo(x = ox + number(), y = oy + number());
                case 'H' -> out.lineTo(x = ox + number(), y);
                case 'V' -> out.lineTo(x, y = oy + number());
                case 'C', 'S' -> {
                    boolean smooth = upper == 'S', joins = before == 'C' || before == 'S';
                    double ax = !smooth ? ox + number() : joins ? 2 * x - controlX : x;
                    double ay = !smooth ? oy + number() : joins ? 2 * y - controlY : y;
                    controlX = ox + number();
                    controlY = oy + number();
                    out.curveTo(ax, ay, controlX, controlY, x = ox + number(), y = oy + number());
                }
                case 'Q', 'T' -> {
                    boolean smooth = upper == 'T', joins = before == 'Q' || before == 'T';
                    controlX = !smooth ? ox + number() : joins ? 2 * x - controlX : x;
                    controlY = !smooth ? oy + number() : joins ? 2 * y - controlY : y;
                    out.quadTo(controlX, controlY, x = ox + number(), y = oy + number());
                }
                case 'A' -> {
                    double rx = Math.abs(number()), ry = Math.abs(number()), turn = Math.toRadians(number());
                    boolean large = flag(), sweep = flag();
                    double tx = ox + number(), ty = oy + number();
                    arc(out, x, y, rx, ry, turn, large, sweep, tx, ty);
                    x = tx;
                    y = ty;
                }
                case 'Z' -> {
                    out.closePath();
                    x = startX;
                    y = startY;
                    // A number may not follow; without this it would repeat Z for ever.
                    if (skip() && !Character.isLetter(text.charAt(at))) return;
                }
                default -> {
                    return;
                }
            }
            before = upper;
        }
    }

    /** SVG's arc by its end points (specification, appendix B.2.4) as Java's by its centre. */
    private static void arc(Path2D.Double out, double x0, double y0, double rx, double ry, double turn, boolean large,
                            boolean sweep, double x1, double y1) {
        if (x0 == x1 && y0 == y1) return;
        if (rx == 0 || ry == 0) {
            out.lineTo(x1, y1);
            return;
        }
        double cos = Math.cos(turn), sin = Math.sin(turn), dx = (x0 - x1) / 2, dy = (y0 - y1) / 2;
        double px = cos * dx + sin * dy, py = cos * dy - sin * dx;
        double over = px * px / (rx * rx) + py * py / (ry * ry);
        if (over > 1) {
            rx *= Math.sqrt(over);
            ry *= Math.sqrt(over);
        }
        double span = rx * rx * py * py + ry * ry * px * px;
        double k = Math.sqrt(Math.max(0, (rx * rx * ry * ry - span) / span)) * (large == sweep ? -1 : 1);
        double mx = k * rx * py / ry, my = -k * ry * px / rx;
        double from = Math.atan2((py - my) / ry, (px - mx) / rx), to = Math.atan2((-py - my) / ry, (-px - mx) / rx);
        double extent = to - from;
        if (sweep && extent < 0) extent += 2 * Math.PI;
        if (!sweep && extent > 0) extent -= 2 * Math.PI;
        AffineTransform place = AffineTransform.getTranslateInstance((x0 + x1) / 2, (y0 + y1) / 2);
        place.rotate(turn);
        // Java measures angles the other way round.
        Arc2D arc = new Arc2D.Double(mx - rx, my - ry, 2 * rx, 2 * ry, -Math.toDegrees(from), -Math.toDegrees(extent), Arc2D.OPEN);
        out.append(arc.getPathIterator(place), true);
        Point2D end = out.getCurrentPoint();
        if (end.getX() != x1 || end.getY() != y1) out.lineTo(x1, y1);
    }

    /** {@code points} of a polyline or polygon. */
    static Path2D points(String list, boolean closed) {
        double[] xy = numbers(list);
        Path2D.Double out = new Path2D.Double();
        for (int i = 0; i + 1 < xy.length; i += 2) {
            if (i == 0) out.moveTo(xy[0], xy[1]);
            else out.lineTo(xy[i], xy[i + 1]);
        }
        if (closed && xy.length > 2) out.closePath();
        return out;
    }

    /** A {@code transform} list; an entry it does not know ends it. */
    static AffineTransform transform(String list) {
        AffineTransform out = new AffineTransform();
        for (int from = 0, open; (open = list.indexOf('(', from)) >= 0; ) {
            int close = list.indexOf(')', open);
            if (close < 0) return out;
            double[] n = numbers(list.substring(open + 1, close));
            String name = list.substring(from, open).replace(',', ' ').trim();
            from = close + 1;
            if (n.length == 0) return out;
            switch (name) {
                case "matrix" -> {
                    if (n.length < 6) return out;
                    out.concatenate(new AffineTransform(n));
                }
                case "translate" -> out.translate(n[0], n.length > 1 ? n[1] : 0);
                case "scale" -> out.scale(n[0], n.length > 1 ? n[1] : n[0]);
                case "rotate" -> {
                    if (n.length > 2) out.rotate(Math.toRadians(n[0]), n[1], n[2]);
                    else out.rotate(Math.toRadians(n[0]));
                }
                case "skewX" -> out.shear(Math.tan(Math.toRadians(n[0])), 0);
                case "skewY" -> out.shear(0, Math.tan(Math.toRadians(n[0])));
                default -> {
                    return out;
                }
            }
        }
        return out;
    }

    static double[] numbers(String list) {
        SvgPath in = new SvgPath(list);
        double[] out = new double[8];
        int count = 0;
        try {
            while (in.skip()) {
                if (count == out.length) out = Arrays.copyOf(out, count * 2);
                out[count++] = in.number();
            }
        } catch (NumberFormatException stop) {
            // The numbers up to the bad one stand.
        }
        return Arrays.copyOf(out, count);
    }

    private boolean skip() {
        while (at < text.length() && (text.charAt(at) == ',' || Character.isWhitespace(text.charAt(at)))) at++;
        return at < text.length();
    }

    /** Arc flags are one digit each and may run together with what follows. */
    private boolean flag() {
        if (!skip()) throw new NumberFormatException();
        char c = text.charAt(at++);
        if (c != '0' && c != '1') throw new NumberFormatException();
        return c == '1';
    }

    private double number() {
        skip();
        int from = at;
        boolean point = false, digits = false;
        for (; at < text.length(); at++) {
            char c = text.charAt(at);
            if (c >= '0' && c <= '9') {
                digits = true;
            } else if (c == '.' && !point) {
                point = true;
            } else if ((c == 'e' || c == 'E') && digits && exponent()) {
                at++;
                while (at + 1 < text.length() && Character.isDigit(text.charAt(at + 1))) at++;
                at++;
                break;
            } else if ((c != '-' && c != '+') || at > from) {
                break;
            }
        }
        return Double.parseDouble(text.substring(from, at));
    }

    /** Whether the e at the cursor starts an exponent; "em" does not. */
    private boolean exponent() {
        int next = at + 1;
        if (next < text.length() && (text.charAt(next) == '-' || text.charAt(next) == '+')) next++;
        return next < text.length() && Character.isDigit(text.charAt(next));
    }
}
