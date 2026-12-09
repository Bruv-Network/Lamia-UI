package dev.lamia.ui.gametest;

import dev.lamia.ui.element.Button;
import dev.lamia.ui.element.ContextMenu;
import dev.lamia.ui.element.Dialog;
import dev.lamia.ui.element.Label;
import dev.lamia.ui.element.Toasts;
import dev.lamia.ui.engine.DragDrop;
import dev.lamia.ui.engine.Element;
import dev.lamia.ui.engine.Observable;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.network.chat.Component;

/**
 * The gallery's sixth page: fruit cards dragged into two bins, a right-click menu with a submenu, the four dialogs and
 * a toast. Every outcome lands in one {@code result} label. Release jars drop this package.
 */
final class GalleryActions {

    private GalleryActions() {}

    static Element actions() {
        Observable<Component> result = Observable.of(Component.literal("Did nothing"));
        Element cards = new Element().addClass("cards");
        for (String fruit : List.of("Apple", "Banana", "Cherry")) {
            cards.add(DragDrop.source(new Element().addClass("card").add(new Label(fruit)), () -> fruit));
        }
        Element bins = new Element().addClass("bins").add(bin("Basket", result), bin("Bin", result));

        Element menuTarget = new Element().addClass("card", "menu-target").add(new Label("Right-click me"));
        ContextMenu.onRightClick(menuTarget, () -> new ContextMenu()
                .item(Component.literal("Say hi"), () -> result.set(Component.literal("Said hi")))
                .submenu(Component.literal("Colour"), new ContextMenu()
                        .item(Component.literal("Red"), () -> result.set(Component.literal("Colour Red")))
                        .item(Component.literal("Blue"), () -> result.set(Component.literal("Colour Blue"))))
                .separator()
                .item(Component.literal("Unavailable"), () -> result.set(Component.literal("Ran the unavailable item")), false));

        Element page = new Element().addClass("panel", "actions-page");
        Element dialogs = new Element().addClass("dialogs").add(
                new Button("Message", () -> Dialog.message(page.ui(), Component.literal("Message"),
                        Component.literal("Dialogs dim and block the screen until closed."))),
                new Button("Confirm", () -> Dialog.confirm(page.ui(), Component.literal("Confirm"),
                        Component.literal("Really?"), () -> result.set(Component.literal("Confirmed")))
                        .onCancel(() -> result.set(Component.literal("Cancelled")))),
                new Button("Rename", () -> Dialog.prompt(page.ui(), Component.literal("Rename"), "Steve",
                        name -> result.set(Component.literal("Named " + name)))),
                new Button("Choose", () -> Dialog.choose(page.ui(), Component.literal("Choose a fruit"),
                        GalleryTools.FRUIT, Component::literal, fruit -> result.set(Component.literal("Chose " + fruit)))),
                new Button("Toast", () -> Toasts.show(page.ui(), Component.literal("Saved"), "success", Toasts.SECONDS)));
        return page.add(cards, bins, menuTarget, dialogs, new Label("").bindText(result).id("result"));
    }

    /** A target for fruit; its label lists what was dropped in. */
    private static Element bin(String name, Observable<Component> result) {
        List<String> held = new ArrayList<>();
        Label label = new Label(name);
        Element bin = new Element().addClass("bin").add(label);
        return DragDrop.target(bin, String.class, fruit -> {
            held.add(fruit);
            label.text(Component.literal(name + ": " + String.join(", ", held)));
            result.set(Component.literal("Dropped " + fruit + " in " + name));
        });
    }
}
