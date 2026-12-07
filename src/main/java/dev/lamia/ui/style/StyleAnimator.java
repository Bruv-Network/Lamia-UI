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

    /** An animation started from Java; {@link #cancel()} takes its values off at the next frame. */
    public static final class Playing {
        private AnimationSpec spec;
        private final Keyframes keyframes;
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
                               Function<String, Keyframes> lookup, Predicate<Property<?>> followsParent,
                               List<Ended> ended) {
        reconcile(base.get(Properties.ANIMATION), now);
        if (previousBase != null && previousBase != base) {
            startTransitions(previousBase, base, shown == null ? previousBase : shown, now, followsParent);
        }
        if (fromStyle.isEmpty() && scripted.isEmpty() && transitions.isEmpty()) return base;
        Object[] values = base.copyValues();
        for (Playing playing : fromStyle) {
            Keyframes keyframes = lookup.apply(playing.spec.name());
            playing.missing = keyframes == null;
            if (keyframes != null) animate(playing, keyframes, base, values, now, ended);
        }
        for (Iterator<Playing> it = scripted.iterator(); it.hasNext(); ) {
            Playing playing = it.next();
            if (playing.cancelled) {
                it.remove();
                continue;
            }
            animate(playing, playing.keyframes, base, values, now, ended);
            if (playing.endReported && !playing.spec.fill().forwards()) it.remove();
        }
        for (Iterator<Running> it = transitions.values().iterator(); it.hasNext(); ) {
            Running running = it.next();
            int i = running.property.index();
            if (now >= running.start + running.duration) {
                values[i] = running.to;
                it.remove();
                ended.add(new Ended(running.property.name(), true, null));
            } else if (now >= running.start) {
                values[i] = running.property.interpolate(running.from, running.to, running.easing.apply(running.progress(now)));
            } else {
                values[i] = running.from;
            }
        }
        return base.withValues(values);
    }

    /** Keeps an animation's start time while its name stays in the list, as CSS does; a new name starts now. */
    private void reconcile(List<AnimationSpec> specs, double now) {
        List<Playing> next = new ArrayList<>(specs.size());
        List<Playing> old = new ArrayList<>(fromStyle);
        for (AnimationSpec spec : specs) {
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
                                  Predicate<Property<?>> followsParent) {
        List<Transition> list = base.get(Properties.TRANSITION);
        for (Property<?> property : Properties.all()) {
            if (!property.animatable()) continue;
            Object before = previousBase.get(property), after = base.get(property);
            if (Objects.equals(before, after)) continue;
            if (followsParent.test(property)) {
                transitions.remove(property);
                continue;
            }
            Running running = transitions.remove(property);
            Transition transition = null;
            for (Transition candidate : list) if (candidate.covers(property)) transition = candidate;
            if (transition == null || transition.duration() <= 0F) continue;
            Object from = shown.get(property);
            if (Objects.equals(from, after) || switches(property, from, after)) continue;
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

    private static void animate(Playing playing, Keyframes keyframes, ComputedStyle base, Object[] values, double now,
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
        for (Property<?> property : keyframes.properties()) {
            if (base.isImportant(property)) continue;
            int i = property.index();
            values[i] = keyframes.sample(property, progress, values[i], spec.easing());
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
