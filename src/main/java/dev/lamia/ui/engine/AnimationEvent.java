package dev.lamia.ui.engine;

/** A transition ended ({@code name} is the property) or a keyframe animation's last iteration ended. */
public final class AnimationEvent extends UiEvent {

    private final String name;

    public AnimationEvent(EventType<AnimationEvent> type, String name) {
        super(type);
        this.name = name;
    }

    public String name() {
        return name;
    }
}
