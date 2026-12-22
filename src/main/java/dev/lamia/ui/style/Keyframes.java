package dev.lamia.ui.style;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;

/**
 * A named keyframe animation, the {@code @keyframes} block of a stylesheet or one built in Java. Each frame sits at an
 * offset 0..1 and sets some properties; a property missing from the first or last frame starts or ends at the
 * element's own value. A frame's easing, if any, times the stretch to the next frame that sets the same property.
 */
public final class Keyframes {

    public record Frame(float offset, Map<Property<?>, Object> values, Easing easing) {}

    static final class Track {
        final Property<?> property;
        final float[] offsets;
        final Object[] values;
        final Easing[] easings;

        Track(Property<?> property, float[] offsets, Object[] values, Easing[] easings) {
            this.property = property;
            this.offsets = offsets;
            this.values = values;
            this.easings = easings;
        }

        Object sample(float p, Object base, Easing easing) {
            float fromOffset = 0F, toOffset = 1F;
            Object from = base, to = base;
            Easing segment = easing;
            for (int i = 0; i < offsets.length; i++) {
                float offset = offsets[i];
                if (offset <= p) {
                    fromOffset = offset;
                    from = values[i];
                    segment = easings[i] != null ? easings[i] : easing;
                } else {
                    toOffset = offset;
                    to = values[i];
                    break;
                }
            }
            if (toOffset <= fromOffset) return from;
            float local = (p - fromOffset) / (toOffset - fromOffset);
            return property.interpolate(from, to, segment.apply(local));
        }
    }

    private final String name;
    private final List<Frame> frames;
    private final List<Property<?>> properties;
    private final Track[] tracks;

    public Keyframes(String name, List<Frame> frames) {
        this.name = name;
        List<Frame> sorted = new ArrayList<>(frames);
        sorted.sort(Comparator.comparingDouble(Frame::offset));
        this.frames = List.copyOf(sorted);
        Map<Property<?>, List<Frame>> byProperty = new LinkedHashMap<>();
        for (Frame frame : this.frames) {
            for (Property<?> property : frame.values().keySet()) {
                byProperty.computeIfAbsent(property, k -> new ArrayList<>()).add(frame);
            }
        }
        this.properties = List.copyOf(byProperty.keySet());
        this.tracks = new Track[this.properties.size()];
        int idx = 0;
        for (Map.Entry<Property<?>, List<Frame>> entry : byProperty.entrySet()) {
            Property<?> property = entry.getKey();
            List<Frame> list = entry.getValue();
            int n = list.size();
            float[] offsets = new float[n];
            Object[] values = new Object[n];
            Easing[] easings = new Easing[n];
            for (int i = 0; i < n; i++) {
                Frame frame = list.get(i);
                offsets[i] = frame.offset();
                values[i] = frame.values().get(property);
                easings[i] = frame.easing();
            }
            this.tracks[idx++] = new Track(property, offsets, values, easings);
        }
    }

    public String name() {
        return name;
    }

    public List<Frame> frames() {
        return frames;
    }

    Track[] tracks() {
        return tracks;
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
        return properties;
    }

    /**
     * The value of {@code property} at progress {@code p} through one iteration, between the frames that set it, with
     * {@code base} standing in at 0 and 1 when no frame does. {@code easing} applies where the earlier frame has none.
     */
    public Object sample(Property<?> property, float p, Object base, Easing easing) {
        for (Track track : tracks) {
            if (track.property == property) return track.sample(p, base, easing);
        }
        return property.interpolate(base, base, easing.apply(p));
    }

    @Override
    public boolean equals(Object other) {
        return other instanceof Keyframes k && Objects.equals(name, k.name) && frames.equals(k.frames);
    }

    @Override
    public int hashCode() {
        return Objects.hash(name, frames);
    }

    @Override
    public String toString() {
        return "Keyframes[name=" + name + ", frames=" + frames + "]";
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
