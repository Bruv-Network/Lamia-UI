package dev.lamia.ui.gametest;

import dev.lamia.ui.element.Button;
import dev.lamia.ui.element.FluidSlot;
import dev.lamia.ui.element.ItemSlot;
import dev.lamia.ui.element.Label;
import dev.lamia.ui.engine.Element;
import dev.lamia.ui.engine.Observable;
import dev.lamia.ui.host.UiScreens;
import dev.lamia.ui.menu.Fields;
import dev.lamia.ui.menu.UiMenu;
import dev.lamia.ui.sync.ValueCodec;
import net.minecraft.network.chat.Component;

/** The client half of {@link DemoUis}: each UI's tree. Release jars drop this package. */
final class DemoUiScreens {

    private DemoUiScreens() {}

    static void register() {
        UiScreens.register(DemoUis.BLOCK.id(), DemoUiScreens::block, "lamiaui:demo_machine");
        UiScreens.register(DemoUis.ENTITY.id(), DemoUiScreens::entity, "lamiaui:demo_machine");
        UiScreens.register(DemoUis.ITEM.id(), DemoUiScreens::simple, "lamiaui:demo_machine");
        UiScreens.register(DemoUis.PLAYER.id(), DemoUiScreens::simple, "lamiaui:demo_machine");
    }

    private static Element block(UiMenu menu, Component title) {
        DemoUis.Block block = menu.state();
        Observable<Component> answer = Observable.of(Component.literal("No answer"));
        Label charge = new Label("").bindText(Fields.observe(block.machine().charge).map(c -> Component.literal("Charge " + c)));
        Button ask = new Button("Twice 21", () -> block.twice().send(21).thenAccept(r -> answer.set(Component.literal("Answer " + r))));
        Button reset = new Button("Reset charge", () -> block.resetCharge().send(ValueCodec.Unit.UNIT));
        Element slots = new Element().addClass("machine").add(new ItemSlot(block.machineSlots().get(0)),
                new FluidSlot(block.tank()).id("tank"), new ItemSlot(block.machineSlots().get(1)));
        Element panel = new Element().addClass("panel", "demo").add(new Label(title).addClass("title"),
                charge.id("charge"), new Element().addClass("controls").add(ask.id("ask"), reset.id("reset")),
                new Label("").bindText(answer).id("answer"), slots, ItemSlot.grid(menu.playerInventory(), 9));
        return new Element().addClass("demo-root").add(panel);
    }

    private static Element entity(UiMenu menu, Component title) {
        DemoUis.Pet pet = menu.state();
        Observable<Integer> pets = pet.pets() == null ? Observable.of(0) : Fields.observe(pet.pets());
        Label count = new Label("").bindText(pets.map(n -> Component.literal("Pets " + n)));
        Button button = new Button("Pet", () -> pet.pet().send(ValueCodec.Unit.UNIT));
        Element panel = new Element().addClass("panel", "demo").add(new Label(title).addClass("title"), count.id("pets"),
                button.id("pet"));
        return new Element().addClass("demo-root").add(panel);
    }

    private static Element simple(UiMenu menu, Component title) {
        DemoUis.Simple simple = menu.state();
        Observable<Component> answer = Observable.of(Component.literal("No answer"));
        Button describe = new Button("Describe", () -> simple.describe().send(ValueCodec.Unit.UNIT)
                .thenAccept(text -> answer.set(Component.literal(text))));
        Element panel = new Element().addClass("panel", "demo").add(new Label(title).addClass("title"), describe.id("describe"),
                new Label("").bindText(answer).id("answer"));
        return new Element().addClass("demo-root").add(panel);
    }
}
