package dev.lamia.ui.style;

import java.util.Locale;
import java.util.Map;

/** ARGB colour helpers. Stylesheets write CSS order ({@code #RRGGBBAA}); everything else holds ARGB ints. */
public final class Colors {

    public static final int TRANSPARENT = 0x00000000;

    private static final Map<String, Integer> NAMED = Map.of(
            "transparent", TRANSPARENT,
            "white", 0xFFFFFFFF,
            "black", 0xFF000000,
            "red", 0xFFFF0000,
            "green", 0xFF00FF00,
            "blue", 0xFF0000FF,
            "yellow", 0xFFFFFF00,
            "gray", 0xFF808080);

    private Colors() {}

    public static int alpha(int argb) {
        return argb >>> 24;
    }

    /** Scales the alpha channel by {@code factor} in 0..1. */
    public static int multiplyAlpha(int argb, float factor) {
        if (factor >= 1F) return argb;
        int a = Math.round(alpha(argb) * Math.max(0F, factor));
        return (a << 24) | (argb & 0x00FFFFFF);
    }

    /** Channel-wise blend from {@code from} to {@code to}, alpha included. */
    public static int lerp(int from, int to, float t) {
        int result = 0;
        for (int shift = 0; shift < 32; shift += 8) {
            int a = (from >>> shift) & 0xFF;
            int b = (to >>> shift) & 0xFF;
            result |= (Math.round(a + (b - a) * t) & 0xFF) << shift;
        }
        return result;
    }

    /**
     * Blends in premultiplied OKLab, as LDLib2 and CSS Color 4 do: a fade from transparent keeps its hue and a blend
     * between hues stays as bright as its ends, where a channel blend dips through grey.
     */
    public static int mix(int from, int to, float t) {
        if (from == to) return from;
        float fa = alpha(from) / 255F, ta = alpha(to) / 255F;
        float[] f = oklab(from), g = oklab(to);
        float a = fa + (ta - fa) * t;
        if (a <= 0F) return 0;
        float[] out = new float[3];
        for (int i = 0; i < 3; i++) out[i] = (f[i] * fa + (g[i] * ta - f[i] * fa) * t) / a;
        return (channel(a) << 24) | srgb(out);
    }

    private static float[] oklab(int argb) {
        double r = linear((argb >> 16) & 0xFF), g = linear((argb >> 8) & 0xFF), b = linear(argb & 0xFF);
        double l = Math.cbrt(0.4122214708 * r + 0.5363325363 * g + 0.0514459929 * b);
        double m = Math.cbrt(0.2119034982 * r + 0.6806995451 * g + 0.1073969566 * b);
        double s = Math.cbrt(0.0883024619 * r + 0.2817188376 * g + 0.6299787005 * b);
        return new float[] {
                (float) (0.2104542553 * l + 0.7936177850 * m - 0.0040720468 * s),
                (float) (1.9779984951 * l - 2.4285922050 * m + 0.4505937099 * s),
                (float) (0.0259040371 * l + 0.7827717662 * m - 0.8086757660 * s)};
    }

    private static int srgb(float[] lab) {
        double l = Math.pow(lab[0] + 0.3963377774 * lab[1] + 0.2158037573 * lab[2], 3);
        double m = Math.pow(lab[0] - 0.1055613458 * lab[1] - 0.0638541728 * lab[2], 3);
        double s = Math.pow(lab[0] - 0.0894841775 * lab[1] - 1.2914855480 * lab[2], 3);
        int r = encode(4.0767416621 * l - 3.3077115913 * m + 0.2309699292 * s);
        int g = encode(-1.2684380046 * l + 2.6097574011 * m - 0.3413193965 * s);
        int b = encode(-0.0041960863 * l - 0.7034186147 * m + 1.7076147010 * s);
        return (r << 16) | (g << 8) | b;
    }

    private static double linear(int channel) {
        double c = channel / 255.0;
        return c <= 0.04045 ? c / 12.92 : Math.pow((c + 0.055) / 1.055, 2.4);
    }

    private static int encode(double linear) {
        double c = Math.max(0, Math.min(1, linear));
        double s = c <= 0.0031308 ? c * 12.92 : 1.055 * Math.pow(c, 1 / 2.4) - 0.055;
        return (int) Math.round(s * 255);
    }

    /** {@code #RGB}, {@code #RGBA}, {@code #RRGGBB}, {@code #RRGGBBAA} or a name; null if neither. */
    public static Integer parse(String text) {
        String value = text.trim().toLowerCase(Locale.ROOT);
        if (!value.startsWith("#")) return NAMED.get(value);
        String hex = value.substring(1);
        if (!hex.chars().allMatch(c -> Character.digit(c, 16) >= 0)) return null;
        if (hex.length() == 3 || hex.length() == 4) {
            StringBuilder doubled = new StringBuilder();
            for (char c : hex.toCharArray()) doubled.append(c).append(c);
            hex = doubled.toString();
        }
        if (hex.length() == 6) return 0xFF000000 | Integer.parseUnsignedInt(hex, 16);
        if (hex.length() == 8) {
            int rgba = Integer.parseUnsignedInt(hex, 16);
            return (rgba >>> 8) | (rgba << 24);
        }
        return null;
    }

    public static Integer rgb(float r, float g, float b, float a) {
        return (channel(a) << 24) | (channel(r / 255F) << 16) | (channel(g / 255F) << 8) | channel(b / 255F);
    }

    private static int channel(float unit) {
        return Math.round(Math.max(0F, Math.min(1F, unit)) * 255F);
    }
}
