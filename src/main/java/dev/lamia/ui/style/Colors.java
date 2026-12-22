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

    private static final double[] LINEAR = new double[256];

    static {
        for (int i = 0; i < 256; i++) {
            double c = i / 255.0;
            LINEAR[i] = c <= 0.04045 ? c / 12.92 : Math.pow((c + 0.055) / 1.055, 2.4);
        }
    }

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
        float a = fa + (ta - fa) * t;
        if (a <= 0F) return 0;

        double fr = LINEAR[(from >> 16) & 0xFF], fg = LINEAR[(from >> 8) & 0xFF], fb = LINEAR[from & 0xFF];
        double fl = Math.cbrt(0.4122214708 * fr + 0.5363325363 * fg + 0.0514459929 * fb);
        double fm = Math.cbrt(0.2119034982 * fr + 0.6806995451 * fg + 0.1073969566 * fb);
        double fs = Math.cbrt(0.0883024619 * fr + 0.2817188376 * fg + 0.6299787005 * fb);
        float fL = (float) (0.2104542553 * fl + 0.7936177850 * fm - 0.0040720468 * fs);
        float fA = (float) (1.9779984951 * fl - 2.4285922050 * fm + 0.4505937099 * fs);
        float fB = (float) (0.0259040371 * fl + 0.7827717662 * fm - 0.8086757660 * fs);

        double tr = LINEAR[(to >> 16) & 0xFF], tg = LINEAR[(to >> 8) & 0xFF], tb = LINEAR[to & 0xFF];
        double tl = Math.cbrt(0.4122214708 * tr + 0.5363325363 * tg + 0.0514459929 * tb);
        double tm = Math.cbrt(0.2119034982 * tr + 0.6806995451 * tg + 0.1073969566 * tb);
        double ts = Math.cbrt(0.0883024619 * tr + 0.2817188376 * tg + 0.6299787005 * tb);
        float tL = (float) (0.2104542553 * tl + 0.7936177850 * tm - 0.0040720468 * ts);
        float tA = (float) (1.9779984951 * tl - 2.4285922050 * tm + 0.4505937099 * ts);
        float tB = (float) (0.0259040371 * tl + 0.7827717662 * tm - 0.8086757660 * ts);

        float oL = (fL * fa + (tL * ta - fL * fa) * t) / a;
        float oA = (fA * fa + (tA * ta - fA * fa) * t) / a;
        float oB = (fB * fa + (tB * ta - fB * fa) * t) / a;
        return (channel(a) << 24) | srgb(oL, oA, oB);
    }

    private static int srgb(float labL, float labA, float labB) {
        double lc = labL + 0.3963377774 * labA + 0.2158037573 * labB;
        double mc = labL - 0.1055613458 * labA - 0.0638541728 * labB;
        double sc = labL - 0.0894841775 * labA - 1.2914855480 * labB;
        double l = lc * lc * lc, m = mc * mc * mc, s = sc * sc * sc;
        int r = encode(4.0767416621 * l - 3.3077115913 * m + 0.2309699292 * s);
        int g = encode(-1.2684380046 * l + 2.6097574011 * m - 0.3413193965 * s);
        int b = encode(-0.0041960863 * l - 0.7034186147 * m + 1.7076147010 * s);
        return (r << 16) | (g << 8) | b;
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
