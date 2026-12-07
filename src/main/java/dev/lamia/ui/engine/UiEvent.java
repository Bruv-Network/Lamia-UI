package dev.lamia.ui.engine;

/**
 * An event travelling the tree: down from the root to the target (capture), at the target, then back up (bubble)
 * if its type bubbles. {@link #stopPropagation()} ends the journey; {@link #consume()} also tells the host the input
 * was handled, so vanilla does not act on it.
 */
public class UiEvent {

    public enum Phase { CAPTURE, TARGET, BUBBLE }

    private final EventType<?> type;
    private Element target;
    private Element currentTarget;
    private Phase phase = Phase.TARGET;
    private boolean stopped;
    private boolean consumed;

    protected UiEvent(EventType<?> type) {
        this.type = type;
    }

    public EventType<?> type() {
        return type;
    }

    public Element target() {
        return target;
    }

    /** The element whose listener is running. */
    public Element currentTarget() {
        return currentTarget;
    }

    public Phase phase() {
        return phase;
    }

    public void stopPropagation() {
        stopped = true;
    }

    /** Marks the input handled and stops propagation. */
    public void consume() {
        consumed = true;
        stopped = true;
    }

    public boolean isConsumed() {
        return consumed;
    }

    boolean isStopped() {
        return stopped;
    }

    void route(Element target, Element current, Phase phase) {
        this.target = target;
        this.currentTarget = current;
        this.phase = phase;
    }
}
