package dev.lamia.ui.element;

import dev.lamia.ui.engine.Element;
import dev.lamia.ui.engine.EventType;
import dev.lamia.ui.engine.Key;
import dev.lamia.ui.engine.Observable;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Predicate;
import net.minecraft.network.chat.Component;

/**
 * A list of short tags as {@code chip}s, each with a {@code remove} cross, and a field to add more: Enter or a comma
 * adds the typed tag if {@link #accept} allows it and it is new, Backspace in the empty field removes the last.
 */
public class TagField extends Element {

    private final Observable<List<String>> tags = Observable.of(List.of());
    private final Element chips = new Element().addClass("chips");
    private final TextField input = new TextField();
    private Predicate<String> accept = tag -> !tag.isBlank();

    public TagField() {
        super("tagfield");
        input.hint(Component.translatable("gui.lamiaui.add_tag")).addClass("tag-input");
        input.filter(text -> text.indexOf(',') < 0);
        input.onSubmit(this::commit);
        add(chips, input);
        input.onCapture(EventType.CHAR, e -> {
            if (e.codePoint() != ',') return;
            commit(input.value().get());
            e.consume();
        });
        input.onCapture(EventType.KEY_DOWN, e -> {
            if (e.key() != Key.BACKSPACE || !input.value().get().isEmpty() || tags.get().isEmpty()) return;
            remove(tags.get().get(tags.get().size() - 1));
            e.consume();
        });
        bind(tags, this::showChips);
    }

    public Observable<List<String>> tags() {
        return tags;
    }

    public TagField accept(Predicate<String> accept) {
        this.accept = accept;
        return this;
    }

    public TextField input() {
        return input;
    }

    private void commit(String text) {
        String tag = text.strip();
        if (accept.test(tag) && !tags.get().contains(tag)) {
            List<String> next = new ArrayList<>(tags.get());
            next.add(tag);
            tags.set(List.copyOf(next));
        }
        input.value().set("");
    }

    private void remove(String tag) {
        List<String> next = new ArrayList<>(tags.get());
        next.remove(tag);
        tags.set(List.copyOf(next));
    }

    private void showChips(List<String> list) {
        chips.clear();
        for (String tag : list) {
            Element remove = new Label("x").addClass("remove");
            remove.onClick(() -> remove(tag));
            chips.add(new Element("chip").add(new Label(tag), remove));
        }
    }
}
