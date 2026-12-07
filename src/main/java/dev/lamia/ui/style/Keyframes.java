package dev.lamia.ui.style;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * A named keyframe animation, the {@code @keyframes} block of a stylesheet or one built in Java. Each frame sits at an
 * offset 0..1 and sets some properties; a property missing from the first or last frame starts or ends at the
 * element's own value. A frame's easing, if any, times the stretch to the next frame that sets the same property.
 */
public record Keyframes(String name, List<Frame> frames) {

    public record Frame(float offset, Map<Property<?>, Object> values, Easing easing) {}

    public Keyframes {
        List<Frame> sorted = new ArrayList<>(frames);
        sorted.sort(Comparator.comparingDouble(Frame::offset));
        frames = List.copyOf(sorted);
    }

    public static Keyframes of(String name) {
        return new Keyframes(name, List.of());
    }

    /** A copy with {@code property} set to {@code value} at {@code offset}, merged into a frame already there. */
    public <T> Keyframes at(float offset, Property<T> property, T value) {
        if (offset < 0F || offset > 1F) throw new IllegalArgumentException("a keyframe offset is between 0 and 1");
        List<Frame> out = new ArrayList<>();
        boolean merged = false;
        for (Frame frame : frames) {
            if (frame.offset() == offset && !merged) {
                Map<Property<?>, Object> values = new LinkedHashMap<>(frame.values());
                values.put(property, value);
                out.add(new Frame(offset, Map.copyOf(values), frame.easing()));
                merged = true;
            } else {
                out.add(frame);
            }
        }
        if (!merged) out.add(new Frame(offset, Map.of(property, value), null));
        return new Keyframes(name, out);
    }

    /** Every property some frame sets. */
    public List<Property<?>> properties() {
        Map<Property<?>, Boolean> seen = new LinkedHashMap<>();
        for (Frame frame : frames) for (Property<?> property : frame.values().keySet()) seen.put(property, true);
        return List.copyOf(seen.keySet());
    }

    /**
     * The value of {@code property} at progress {@code p} through one iteration, between the frames that set it, with
     * {@code base} standing in at 0 and 1 when no frame does. {@code easing} applies where the earlier frame has none.
     */
    public Object sample(Property<?> property, float p, Object base, Easing easing) {
        float fromOffset = 0F, toOffset = 1F;
        Object from = base, to = base;
        Easing segment = easing;
        boolean haveTo = false;
        for (Frame frame : frames) {
            if (!frame.values().containsKey(property)) continue;
            if (frame.offset() <= p) {
                fromOffset = frame.offset();
                from = frame.values().get(property);
                segment = frame.easing() != null ? frame.easing() : easing;
            } else if (!haveTo) {
                toOffset = frame.offset();
                to = frame.values().get(property);
                haveTo = true;
            }
        }
        if (toOffset <= fromOffset) return from;
        float local = (p - fromOffset) / (toOffset - fromOffset);
        return property.interpolate(from, to, segment.apply(local));
    }

    /** Parses the inside of {@code @keyframes name { ... }}: blocks headed {@code from}, {@code to} or percentages. */
    static Keyframes parse(String name, String body, String source, int firstLine, List<Stylesheet.Problem> problems) {
        Map<Float, Frame> byOffset = new HashMap<>();
        int pos = 0;
        while (true) {
            int open = body.indexOf('{', pos);
            if (open < 0) break;
            int close = body.indexOf('}', open);
            if (close < 0) {
                problems.add(new Stylesheet.Problem(source, firstLine, "keyframe block is not closed"));
                break;
            }
            int line = firstLine + count(body, 0, open);
            List<Float> offsets;
            try {
                offsets = offsets(body.substring(pos, open));
            } catch (IllegalArgumentException e) {
                problems.add(new Stylesheet.Problem(source, line, e.getMessage()));
                pos = close + 1;
                continue;
            }
            Map<Property<?>, Object> values = new LinkedHashMap<>();
            Easing easing = null;
            for (String part : body.substring(open + 1, close).split(";")) {
                String text = part.trim();
                if (text.isEmpty()) continue;
                int colon = text.indexOf(':');
                try {
                    if (colon <= 0) throw new IllegalArgumentException("expected 'name: value' but found '" + text + "'");
                    String key = text.substring(0, colon).trim();
                    String value = text.substring(colon + 1).trim();
                    if (key.equalsIgnoreCase("animation-timing-function")) {
                        easing = Easing.parse(Token.tokenize(value));
                        continue;
                    }
                    for (Declaration d : Properties.declarations(key, value, false)) values.put(d.property(), d.value());
                } catch (IllegalArgumentException e) {
                    problems.add(new Stylesheet.Problem(source, line, e.getMessage()));
                }
            }
            for (float offset : offsets) {
                Frame previous = byOffset.get(offset);
                Map<Property<?>, Object> merged = new LinkedHashMap<>(previous == null ? Map.of() : previous.values());
                merged.putAll(values);
                Easing frameEasing = easing != null ? easing : previous == null ? null : previous.easing();
                byOffset.put(offset, new Frame(offset, Map.copyOf(merged), frameEasing));
            }
            pos = close + 1;
        }
        return new Keyframes(name, new ArrayList<>(byOffset.values()));
    }

    private static List<Float> offsets(String selector) {
        List<Float> out = new ArrayList<>();
        for (String part : selector.split(",")) {
            String s = part.trim().toLowerCase(Locale.ROOT);
            if (s.equals("from")) out.add(0F);
            else if (s.equals("to")) out.add(1F);
            else if (s.endsWith("%")) {
                float value;
                try {
                    value = Float.parseFloat(s.substring(0, s.length() - 1)) / 100F;
                } catch (NumberFormatException e) {
                    throw new IllegalArgumentException("bad keyframe offset '" + part.trim() + "'");
                }
                if (value < 0F || value > 1F) throw new IllegalArgumentException("keyframe offsets run from 0% to 100%");
                out.add(value);
            } else {
                throw new IllegalArgumentException("a keyframe is from, to or a percentage, not '" + part.trim() + "'");
            }
        }
        return out;
    }

    private static int count(String text, int from, int to) {
        int lines = 0;
        for (int i = from; i < to; i++) if (text.charAt(i) == '\n') lines++;
        return lines;
    }
}
