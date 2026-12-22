package dev.lamia.ui.style;

import java.util.ArrayList;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.function.Function;
import java.util.function.Predicate;

/**
 * One element's running transitions and keyframe animations, laid over its cascaded style. Transitions follow CSS:
 * they start when a covered property's cascaded value changes, run from the value on screen, and a reversal partway
 * takes as long as the part already run. Keyframe animations outrank every declaration except {@code !important}
 * ones; transitions outrank those too. Times are seconds on the UI's clock.
 */
public final class StyleAnimator {

    /** A transition or animation that finished this frame; {@code then} runs after the style pass. */
    public record Ended(String name, boolean transition, Runnable then) {}

    private final Map<Property<?>, Running> transitions = new LinkedHashMap<>();
    private final List<Playing> fromStyle = new ArrayList<>();
    private final List<Playing> scripted = new ArrayList<>();
    private final Overlay overlay = new Overlay();
    private List<AnimationSpec> lastSpecs = List.of();
    private Cascade lastCascade;

    /** An animation started from Java; {@link #cancel()} takes its values off at the next frame. */
    public static final class Playing {
        private AnimationSpec spec;
        private final Keyframes keyframes;
        private Keyframes resolved;
        private double start;
        private double pausedAt = Double.NaN;
        private boolean endReported;
        private boolean cancelled;
        /** No sheet defines its keyframes, so it shows and changes nothing. */
        private boolean missing;
        private final Runnable onEnd;
        private final Runnable wake;

        Playing(AnimationSpec spec, Keyframes keyframes, double start, Runnable onEnd, Runnable wake) {
            this.spec = spec;
            this.keyframes = keyframes;
            this.start = start;
            this.onEnd = onEnd;
            this.wake = wake;
        }

        public void cancel() {
            cancelled = true;
            if (wake != null) wake.run();
        }

        public boolean isCancelled() {
            return cancelled;
        }

        /** Whether the last iteration has ended; an infinite animation never does. */
        public boolean isFinished() {
            return endReported;
        }

        public AnimationSpec spec() {
            return spec;
        }

        private double elapsed(double now) {
            return (Double.isNaN(pausedAt) ? now : pausedAt) - start - spec.delay();
        }

        private double activeDuration() {
            return spec.duration() <= 0F ? 0 : spec.duration() * (double) spec.iterations();
        }
    }

    private record Running(Property<?> property, Object from, Object to, double start, float duration, Easing easing,
                           Object reversingStart, float shortening) {
        float progress(double now) {
            if (duration <= 0F) return 1F;
            return (float) Math.max(0, Math.min(1, (now - start) / duration));
        }
    }

    /**
     * Starts a Java animation; it applies from the next style pass. A NaN {@code now} starts it at that pass.
     * {@code wake} asks for a style pass, as a cancel needs one.
     */
    public Playing play(Keyframes keyframes, AnimationSpec spec, double now, Runnable onEnd, Runnable wake) {
        Playing playing = new Playing(spec, keyframes, now, onEnd, wake);
        scripted.add(playing);
        return playing;
    }

    /** Drops every transition and animation, as when the element leaves the tree. */
    public void clear() {
        transitions.clear();
        fromStyle.clear();
        lastSpecs = List.of();
        lastCascade = null;
        for (Playing playing : scripted) playing.cancel();
        scripted.clear();
    }

    /** Whether values change with time, so the element must restyle next frame. */
    public boolean isRunning(double now) {
        if (!transitions.isEmpty()) return true;
        for (Playing playing : fromStyle) if (live(playing, now)) return true;
        for (Playing playing : scripted) if (live(playing, now) || playing.cancelled) return true;
        return false;
    }

    private static boolean live(Playing playing, double now) {
        return !playing.endReported && !playing.missing && Double.isNaN(playing.pausedAt);
    }

    /**
     * The style to show at {@code now}: {@code base} is the cascaded style without animation and {@code previousBase}
     * the one before it (null at first), {@code shown} what was on screen until now, which transitions start from.
     * Animations that end add to {@code ended}. A property {@code followsParent} accepts tracks the parent's value,
     * animation included, and starts no transition of its own.
     */
    public ComputedStyle apply(ComputedStyle previousBase, ComputedStyle base, ComputedStyle shown, double now,
                               Cascade cascade, boolean hasParent, List<Ended> ended) {
        if (cascade != lastCascade) {
            lastCascade = cascade;
            for (int i = 0, n = fromStyle.size(); i < n; i++) {
                Playing playing = fromStyle.get(i);
                playing.resolved = null;
                playing.missing = false;
            }
        }
        return applyInternal(previousBase, base, shown, now, cascade, null, hasParent, null, ended);
    }

    public ComputedStyle apply(ComputedStyle previousBase, ComputedStyle base, ComputedStyle shown, double now,
                               Cascade cascade, Predicate<Property<?>> followsParent, List<Ended> ended) {
        if (cascade != lastCascade) {
            lastCascade = cascade;
            for (int i = 0, n = fromStyle.size(); i < n; i++) {
                Playing playing = fromStyle.get(i);
                playing.resolved = null;
                playing.missing = false;
            }
        }
        return applyInternal(previousBase, base, shown, now, cascade, null, false, followsParent, ended);
    }

    public ComputedStyle apply(ComputedStyle previousBase, ComputedStyle base, ComputedStyle shown, double now,
                               Function<String, Keyframes> lookup, Predicate<Property<?>> followsParent,
                               List<Ended> ended) {
        return applyInternal(previousBase, base, shown, now, null, lookup, false, followsParent, ended);
    }

    private ComputedStyle applyInternal(ComputedStyle previousBase, ComputedStyle base, ComputedStyle shown, double now,
                                        Cascade cascade, Function<String, Keyframes> lookup, boolean hasParent,
                                        Predicate<Property<?>> followsParent, List<Ended> ended) {
        List<AnimationSpec> specs = base.get(Properties.ANIMATION);
        if (specs != lastSpecs && !specs.equals(lastSpecs)) {
            reconcile(specs, now);
            lastSpecs = specs;
        }
        if (previousBase != null && previousBase != base) {
            startTransitions(previousBase, base, shown == null ? previousBase : shown, now, hasParent, followsParent);
        }
        if (fromStyle.isEmpty() && scripted.isEmpty() && transitions.isEmpty()) return base;
        overlay.reset(base);
        for (int i = 0, n = fromStyle.size(); i < n; i++) {
            Playing playing = fromStyle.get(i);
            Keyframes keyframes = playing.resolved;
            if (keyframes == null && !playing.missing) {
                keyframes = cascade != null ? cascade.keyframes(playing.spec.name()) : lookup.apply(playing.spec.name());
                playing.resolved = keyframes;
                playing.missing = keyframes == null;
            }
            if (keyframes != null) animate(playing, keyframes, base, overlay, now, ended);
        }
        for (Iterator<Playing> it = scripted.iterator(); it.hasNext(); ) {
            Playing playing = it.next();
            if (playing.cancelled) {
                it.remove();
                continue;
            }
            animate(playing, playing.keyframes, base, overlay, now, ended);
            if (playing.endReported && !playing.spec.fill().forwards()) it.remove();
        }
        if (!transitions.isEmpty()) {
            for (Iterator<Running> it = transitions.values().iterator(); it.hasNext(); ) {
                Running running = it.next();
                int i = running.property.index();
                if (now >= running.start + running.duration) {
                    overlay.set(i, running.to);
                    it.remove();
                    ended.add(new Ended(running.property.name(), true, null));
                } else if (now >= running.start) {
                    overlay.set(i, running.property.interpolate(running.from, running.to, running.easing.apply(running.progress(now))));
                } else {
                    overlay.set(i, running.from);
                }
            }
        }
        return overlay.finish();
    }

    /** Collects animated property writes, avoiding an array clone when at most two properties are written. */
    private static final class Overlay {
        private ComputedStyle base;
        private int idx0 = -1, idx1 = -1;
        private Object val0, val1;
        private Object[] full;

        void reset(ComputedStyle base) {
            this.base = base;
            idx0 = -1;
            idx1 = -1;
            val0 = null;
            val1 = null;
            full = null;
        }

        Object get(int index) {
            if (full != null) return full[index];
            if (index == idx0) return val0;
            if (index == idx1) return val1;
            return base.valueAt(index);
        }

        void set(int index, Object value) {
            if (full != null) {
                full[index] = value;
                return;
            }
            if (idx0 < 0 || idx0 == index) {
                idx0 = index;
                val0 = value;
                return;
            }
            if (idx1 < 0 || idx1 == index) {
                idx1 = index;
                val1 = value;
                return;
            }
            full = base.copyValues();
            full[idx0] = val0;
            full[idx1] = val1;
            full[index] = value;
        }

        ComputedStyle finish() {
            ComputedStyle result;
            if (full != null) result = base.withValues(full);
            else if (idx0 < 0) result = base;
            else if (idx1 < 0) result = base.withOverride(idx0, val0);
            else result = base.withOverrides(idx0, val0, idx1, val1);
            base = null;
            val0 = null;
            val1 = null;
            full = null;
            return result;
        }
    }

    /** Keeps an animation's start time while its name stays in the list, as CSS does; a new name starts now. */
    private void reconcile(List<AnimationSpec> specs, double now) {
        if (specs.isEmpty()) {
            fromStyle.clear();
            return;
        }
        List<Playing> next = new ArrayList<>(specs.size());
        List<Playing> old = new ArrayList<>(fromStyle);
        for (int i = 0, n = specs.size(); i < n; i++) {
            AnimationSpec spec = specs.get(i);
            Playing match = null;
            for (Iterator<Playing> it = old.iterator(); it.hasNext(); ) {
                Playing candidate = it.next();
                if (candidate.spec.name().equals(spec.name())) {
                    match = candidate;
                    it.remove();
                    break;
                }
            }
            if (match == null) match = new Playing(spec, null, now, null, null);
            if (spec.paused() && Double.isNaN(match.pausedAt)) match.pausedAt = now;
            if (!spec.paused() && !Double.isNaN(match.pausedAt)) {
                match.start += now - match.pausedAt;
                match.pausedAt = Double.NaN;
            }
            match.spec = spec;
            next.add(match);
        }
        fromStyle.clear();
        fromStyle.addAll(next);
    }

    private void startTransitions(ComputedStyle previousBase, ComputedStyle base, ComputedStyle shown, double now,
                                  boolean hasParent, Predicate<Property<?>> followsParent) {
        List<Transition> list = base.get(Properties.TRANSITION);
        if (list.isEmpty() && transitions.isEmpty()) return;
        for (Property<?> property : Properties.ANIMATABLE) {
            Object before = previousBase.get(property), after = base.get(property);
            if (before == after || Objects.equals(before, after)) continue;
            boolean follows = followsParent != null
                    ? followsParent.test(property)
                    : (hasParent && property.inherited() && !base.isDeclared(property));
            if (follows) {
                transitions.remove(property);
                continue;
            }
            Running running = transitions.remove(property);
            Transition transition = null;
            for (int i = 0, n = list.size(); i < n; i++) {
                Transition candidate = list.get(i);
                if (candidate.covers(property)) transition = candidate;
            }
            if (transition == null || transition.duration() <= 0F) continue;
            Object from = shown.get(property);
            if (from == after || Objects.equals(from, after) || switches(property, from, after)) continue;
            float duration = transition.duration(), delay = transition.delay(), shortening = 1F;
            Object reversingStart = from;
            if (running != null && Objects.equals(after, running.reversingStart)) {
                float done = running.easing.apply(running.progress(now));
                shortening = Math.max(0F, Math.min(1F, Math.abs(done * running.shortening + 1F - running.shortening)));
                duration *= shortening;
                if (delay < 0F) delay *= shortening;
                reversingStart = running.to;
            }
            transitions.put(property, new Running(property, from, after, now + delay, duration, transition.easing(),
                    reversingStart, shortening));
        }
    }

    /** A pair the property cannot blend (px to auto, a texture to a colour) only switches, so it does not transition. */
    private static boolean switches(Property<?> property, Object from, Object to) {
        return Objects.equals(property.interpolate(from, to, 0.25F), from)
                && Objects.equals(property.interpolate(from, to, 0.75F), to);
    }

    private static void animate(Playing playing, Keyframes keyframes, ComputedStyle base, Overlay overlay, double now,
                                List<Ended> ended) {
        AnimationSpec spec = playing.spec;
        if (Double.isNaN(playing.start)) playing.start = now;
        double elapsed = playing.elapsed(now), active = playing.activeDuration();
        float progress;
        if (elapsed < 0) {
            if (!spec.fill().backwards()) return;
            progress = directed(spec, 0, 0F);
        } else if (elapsed >= active) {
            if (!playing.endReported) {
                playing.endReported = true;
                ended.add(new Ended(spec.name(), false, playing.onEnd));
            }
            if (!spec.fill().forwards()) return;
            double overall = Float.isInfinite(spec.iterations()) ? 1 : spec.iterations();
            long iteration = overall == 0 ? 0 : (long) Math.ceil(overall) - 1;
            progress = directed(spec, iteration, overall == 0 ? 0F : (float) (overall - iteration));
        } else {
            double overall = elapsed / spec.duration();
            long iteration = (long) Math.floor(overall);
            progress = directed(spec, iteration, (float) (overall - iteration));
        }
        for (Keyframes.Track track : keyframes.tracks()) {
            Property<?> property = track.property;
            if (base.isImportant(property)) continue;
            int i = property.index();
            overlay.set(i, track.sample(progress, overlay.get(i), spec.easing()));
        }
    }

    private static float directed(AnimationSpec spec, long iteration, float fraction) {
        boolean even = iteration % 2 == 0;
        return switch (spec.direction()) {
            case NORMAL -> fraction;
            case REVERSE -> 1F - fraction;
            case ALTERNATE -> even ? fraction : 1F - fraction;
            case ALTERNATE_REVERSE -> even ? 1F - fraction : fraction;
        };
    }
}
