package dev.lamia.ui.element;

import dev.lamia.ui.engine.Element;
import dev.lamia.ui.engine.EventType;
import dev.lamia.ui.engine.Key;
import dev.lamia.ui.engine.Ui;
import java.util.List;
import java.util.Locale;
import java.util.function.Consumer;
import java.util.function.Function;
import net.minecraft.network.chat.CommonComponents;
import net.minecraft.network.chat.Component;

/**
 * A modal {@code dialog}: a title, content and a row of buttons in a {@code layer.modal} that dims and blocks the
 * screen. A button closes it before running its action; Escape cancels. Focus starts on the first focusable element
 * and returns to where it was on close. The static helpers cover a message, a confirmation, a text prompt and a
 * searchable choice.
 */
public class Dialog extends Element {

    private final Element body = new Element().addClass("dialog-body");
    private final Element buttons = new Element().addClass("dialog-buttons");
    private Runnable onCancel = () -> {};
    private Ui.Layer layer;
    private Element restoreFocus;

    public Dialog(Component title) {
        super("dialog");
        add(new Label(title).addClass("dialog-title"), body, buttons);
        on(EventType.KEY_DOWN, e -> {
            if (e.key() != Key.ESCAPE) return;
            cancel();
            e.consume();
        });
    }

    public Dialog content(Element... content) {
        body.add(content);
        return this;
    }

    public Dialog button(Component text, Runnable action) {
        buttons.add(new Button(text, () -> {
            close();
            action.run();
        }));
        return this;
    }

    /** Runs when Escape or a cancel button closes the dialog. */
    public Dialog onCancel(Runnable onCancel) {
        this.onCancel = onCancel;
        return this;
    }

    public Dialog open(Ui ui) {
        if (isOpen()) return this;
        restoreFocus = ui.input().focused();
        layer = ui.openModal(this);
        ui.input().moveFocus(true);
        return this;
    }

    public boolean isOpen() {
        return layer != null && layer.isOpen();
    }

    public void close() {
        if (layer != null) layer.close();
        layer = null;
        if (restoreFocus != null && restoreFocus.ui() != null) restoreFocus.focus();
        restoreFocus = null;
    }

    public void cancel() {
        close();
        onCancel.run();
    }

    public static Dialog message(Ui ui, Component title, Component text) {
        return new Dialog(title).content(new Label(text)).button(CommonComponents.GUI_OK, () -> {}).open(ui);
    }

    public static Dialog confirm(Ui ui, Component title, Component text, Runnable onConfirm) {
        Dialog dialog = new Dialog(title).content(new Label(text)).button(CommonComponents.GUI_OK, onConfirm);
        dialog.buttons.add(new Button(CommonComponents.GUI_CANCEL, dialog::cancel));
        return dialog.open(ui);
    }

    /** A line of text; Enter or OK submits it. */
    public static Dialog prompt(Ui ui, Component title, String initial, Consumer<String> onSubmit) {
        TextField field = new TextField(initial);
        Dialog dialog = new Dialog(title).content(field)
                .button(CommonComponents.GUI_OK, () -> onSubmit.accept(field.value().get()));
        dialog.buttons.add(new Button(CommonComponents.GUI_CANCEL, dialog::cancel));
        field.onSubmit(text -> {
            dialog.close();
            onSubmit.accept(text);
        });
        return dialog.open(ui);
    }

    /** One of {@code options}, narrowed by a filter field as it is typed; picking a row closes the dialog. */
    public static <T> Dialog choose(Ui ui, Component title, List<T> options, Function<T, Component> text,
                                    Consumer<T> onPick) {
        TextField filter = new TextField();
        ListView<T> list = ListView.ofText(12, text);
        list.items(options).addClass("dialog-list");
        Dialog dialog = new Dialog(title).content(filter, list);
        dialog.buttons.add(new Button(CommonComponents.GUI_CANCEL, dialog::cancel));
        list.onPick(item -> {
            dialog.close();
            onPick.accept(item);
        });
        dialog.bind(filter.value(), typed -> {
            String needle = typed.toLowerCase(Locale.ROOT);
            list.items(options.stream()
                    .filter(o -> text.apply(o).getString().toLowerCase(Locale.ROOT).contains(needle)).toList());
        });
        return dialog.open(ui);
    }
}
