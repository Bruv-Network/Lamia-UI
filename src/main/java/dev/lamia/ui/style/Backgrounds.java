package dev.lamia.ui.style;

import dev.lamia.ui.paint.Background;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.regex.Pattern;

/**
 * Parses {@code background} values. Layers are separated by top-level commas, first on top:
 * a colour, {@code gradient(top, bottom)}, {@code outline(color, width)},
 * {@code sprite(texture, texW, texH[, u, v, w, h][, tint])} or
 * {@code nine-slice(texture, texW, texH[, u, v, w, h], border)} where border is one to four numbers.
 */
final class Backgrounds {

    /** The characters Minecraft's id parser accepts on every node; anything else would throw at draw time. */
    private static final Pattern TEXTURE_ID = Pattern.compile("[a-z0-9_.-]+:[a-z0-9/._-]+");

    private Backgrounds() {}

    static Background parse(List<Token> tokens) {
        if (tokens.size() == 1 && tokens.get(0).isIdent("none")) return Background.NONE;
        List<Background> layers = new ArrayList<>();
        List<Token> current = new ArrayList<>();
        for (Token token : tokens) {
            if (token.kind() == Token.Kind.COMMA) {
                layers.add(layer(current));
                current = new ArrayList<>();
            } else {
                current.add(token);
            }
        }
        layers.add(layer(current));
        return layers.size() == 1 ? layers.get(0) : new Background.Layers(List.copyOf(layers));
    }

    private static Background layer(List<Token> tokens) {
        if (tokens.size() != 1) throw new IllegalArgumentException("one background per layer, got " + tokens);
        Token token = tokens.get(0);
        if (token.kind() != Token.Kind.FUNCTION) return new Background.Fill(Values.color(tokens));
        List<List<Token>> args = token.args();
        return switch (token.text().toLowerCase(Locale.ROOT)) {
            case "rgb", "rgba" -> new Background.Fill(Values.color(tokens));
            case "gradient" -> {
                expect(args, 2, 2, "gradient(top, bottom)");
                yield new Background.Gradient(Values.color(args.get(0)), Values.color(args.get(1)));
            }
            case "sdf" -> sdf(args);
            case "outline" -> {
                expect(args, 1, 2, "outline(color[, width])");
                yield new Background.Outline(Values.color(args.get(0)), args.size() > 1 ? integer(args.get(1)) : 1);
            }
            case "sprite" -> {
                int n = args.size();
                if (n != 3 && n != 4 && n != 7 && n != 8)
                    throw new IllegalArgumentException("sprite(texture, texW, texH[, u, v, w, h][, tint])");
                boolean region = args.size() >= 7;
                int tint = args.size() == 4 || args.size() == 8 ? Values.color(args.get(args.size() - 1)) : 0xFFFFFFFF;
                yield sprite(args, region, tint);
            }
            case "nine-slice" -> {
                if (args.size() != 4 && args.size() != 8)
                    throw new IllegalArgumentException("nine-slice(texture, texW, texH[, u, v, w, h], border)");
                List<Token> border = args.get(args.size() - 1);
                int[] b = new int[border.size()];
                for (int i = 0; i < b.length; i++) b[i] = integer(List.of(border.get(i)));
                int top, right, bottom, left;
                switch (b.length) {
                    case 1 -> top = right = bottom = left = b[0];
                    case 2 -> { top = bottom = b[0]; right = left = b[1]; }
                    case 3 -> { top = b[0]; right = left = b[1]; bottom = b[2]; }
                    case 4 -> { top = b[0]; right = b[1]; bottom = b[2]; left = b[3]; }
                    default -> throw new IllegalArgumentException("border takes one to four numbers");
                }
                yield new Background.NineSlice(sprite(args, args.size() == 8, 0xFFFFFFFF), top, right, bottom, left);
            }
            default -> throw new IllegalArgumentException("unknown background '" + token.text() + "'");
        };
    }

    /** {@code sdf(fill, radius[, stroke-width, stroke-color])}: fill is a colour or {@code gradient(top, bottom)}. */
    private static Background sdf(List<List<Token>> args) {
        if (args.size() != 2 && args.size() != 4)
            throw new IllegalArgumentException("sdf(fill, radius[, stroke-width, stroke-color])");
        int top, bottom;
        Token fill = Values.single(args.get(0));
        if (fill.kind() == Token.Kind.FUNCTION && fill.text().equalsIgnoreCase("gradient")) {
            expect(fill.args(), 2, 2, "gradient(top, bottom)");
            top = Values.color(fill.args().get(0));
            bottom = Values.color(fill.args().get(1));
        } else {
            top = bottom = Values.color(args.get(0));
        }
        float[] r = corners(args.get(1));
        float stroke = args.size() == 4 ? nonNegative(args.get(2), "stroke width") : 0F;
        int strokeColor = args.size() == 4 ? Values.color(args.get(3)) : Colors.TRANSPARENT;
        return new Background.Sdf(top, bottom, r[0], r[1], r[2], r[3], stroke, strokeColor);
    }

    /** One to four radii in CSS order: top-left, top-right, bottom-right, bottom-left. */
    private static float[] corners(List<Token> tokens) {
        float[] v = new float[tokens.size()];
        for (int i = 0; i < v.length; i++) v[i] = nonNegative(List.of(tokens.get(i)), "radius");
        return switch (v.length) {
            case 1 -> new float[] {v[0], v[0], v[0], v[0]};
            case 2 -> new float[] {v[0], v[1], v[0], v[1]};
            case 3 -> new float[] {v[0], v[1], v[2], v[1]};
            case 4 -> v;
            default -> throw new IllegalArgumentException("radius takes one to four numbers");
        };
    }

    private static float nonNegative(List<Token> arg, String what) {
        Token token = Values.single(arg);
        if (token.kind() != Token.Kind.NUMBER || !(token.unit().isEmpty() || token.unit().equals("px")) || token.number() < 0F)
            throw new IllegalArgumentException("expected a " + what + " of zero or more pixels");
        return token.number();
    }

    /**
     * Blends two backgrounds for a transition: colours, gradients and rounded rectangles turn into one another,
     * layer by layer when both have the same layer count. Textures only switch, halfway.
     */
    static Background blend(Background from, Background to, float t) {
        if (from.equals(to)) return from;
        if (from instanceof Background.Layers a && to instanceof Background.Layers b && a.layers().size() == b.layers().size()) {
            List<Background> out = new ArrayList<>(a.layers().size());
            for (int i = 0; i < a.layers().size(); i++) out.add(blend(a.layers().get(i), b.layers().get(i), t));
            return new Background.Layers(List.copyOf(out));
        }
        if (from instanceof Background.Fill a && to instanceof Background.Fill b) return new Background.Fill(Colors.mix(a.argb(), b.argb(), t));
        Background.Sdf a = asSdf(from), b = asSdf(to);
        if (a == null || b == null) return t < 0.5F ? from : to;
        return new Background.Sdf(Colors.mix(a.top(), b.top(), t), Colors.mix(a.bottom(), b.bottom(), t),
                lerp(a.topLeft(), b.topLeft(), t), lerp(a.topRight(), b.topRight(), t),
                lerp(a.bottomRight(), b.bottomRight(), t), lerp(a.bottomLeft(), b.bottomLeft(), t),
                lerp(a.strokeWidth(), b.strokeWidth(), t), Colors.mix(a.strokeColor(), b.strokeColor(), t));
    }

    /** A flat fill or gradient is a rounded rectangle with square corners and no stroke; NONE is a transparent one. */
    private static Background.Sdf asSdf(Background background) {
        if (background instanceof Background.Sdf sdf) return sdf;
        if (background instanceof Background.Fill fill) return flat(fill.argb(), fill.argb());
        if (background instanceof Background.Gradient g) return flat(g.top(), g.bottom());
        if (background instanceof Background.Layers layers && layers.layers().isEmpty()) return flat(Colors.TRANSPARENT, Colors.TRANSPARENT);
        return null;
    }

    private static Background.Sdf flat(int top, int bottom) {
        return new Background.Sdf(top, bottom, 0F, 0F, 0F, 0F, 0F, Colors.TRANSPARENT);
    }

    private static float lerp(float a, float b, float t) {
        return a + (b - a) * t;
    }

    private static Background.Sprite sprite(List<List<Token>> args, boolean region, int tint) {
        String texture = texture(args.get(0));
        int texW = integer(args.get(1)), texH = integer(args.get(2));
        if (texW <= 0 || texH <= 0) throw new IllegalArgumentException("texture size must be positive");
        if (!region) return new Background.Sprite(texture, texW, texH, 0, 0, texW, texH, tint);
        return new Background.Sprite(texture, texW, texH, integer(args.get(3)), integer(args.get(4)),
                integer(args.get(5)), integer(args.get(6)), tint);
    }

    private static String texture(List<Token> arg) {
        if (arg.size() != 1 || (arg.get(0).kind() != Token.Kind.IDENT && arg.get(0).kind() != Token.Kind.STRING))
            throw new IllegalArgumentException("expected a texture id");
        String id = arg.get(0).text();
        String full = id.contains(":") ? id : "minecraft:" + id;
        if (!TEXTURE_ID.matcher(full).matches())
            throw new IllegalArgumentException("'" + id + "' is not a valid id: lower-case a-z, 0-9 and _ - . (and / in the path)");
        return full;
    }

    private static int integer(List<Token> arg) {
        if (arg.size() != 1 || arg.get(0).kind() != Token.Kind.NUMBER) throw new IllegalArgumentException("expected a number");
        return Math.round(arg.get(0).number());
    }

    private static void expect(List<List<Token>> args, int min, int max, String usage) {
        if (args.size() < min || args.size() > max) throw new IllegalArgumentException(usage);
    }
}
