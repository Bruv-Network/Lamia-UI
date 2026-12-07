package dev.lamia.ui.gametest;

import dev.lamia.ui.element.Button;
import dev.lamia.ui.element.EnergyGauge;
import dev.lamia.ui.element.FluidGauge;
import dev.lamia.ui.element.ItemSlot;
import dev.lamia.ui.element.Label;
import dev.lamia.ui.element.ProgressBar;
import dev.lamia.ui.element.Slider;
import dev.lamia.ui.element.TextField;
import dev.lamia.ui.engine.Element;
import dev.lamia.ui.engine.Observable;
import dev.lamia.ui.host.LamiaContainerScreen;
import dev.lamia.ui.host.Tooltips;
import dev.lamia.ui.host.Viewers;
import dev.lamia.ui.sync.ValueCodec;
import java.util.List;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Inventory;

/**
 * The demo machine's screen: machine slots around a progress bar, the controls, a name field, a tank and an energy
 * gauge beside them, and the player inventory.
 */
public class DemoScreen extends LamiaContainerScreen<DemoMenu> {

    /** Slider position 0..1 to speed 1..10. */
    private static int speedOf(double position) {
        return DemoMachineEntity.MIN_SPEED
                + (int) Math.round(position * (DemoMachineEntity.MAX_SPEED - DemoMachineEntity.MIN_SPEED));
    }

    private static double positionOf(int speed) {
        return (speed - DemoMachineEntity.MIN_SPEED) / (double) (DemoMachineEntity.MAX_SPEED - DemoMachineEntity.MIN_SPEED);
    }

    public DemoScreen(DemoMenu menu, Inventory inventory, Component title) {
        super(menu, inventory, title, new Element().addClass("demo-root"));
        ui.stylesheet("lamiaui:demo_machine");

        ProgressBar progress = new ProgressBar();
        progress.bindFraction(menu.progress.observable().map(p -> p / (float) DemoMachineEntity.MAX_PROGRESS));
        Tooltips.set(progress, () -> List.of(Component.literal(menu.progress.get() + " / " + DemoMachineEntity.MAX_PROGRESS)));
        Viewers.recipes(progress, DemoViewer.MACHINE);

        Button toggle = new Button("Stop", () -> menu.toggle.send(ValueCodec.Unit.UNIT));
        toggle.bindText(menu.running.observable().map(on -> Component.literal(on ? "Stop" : "Start")));
        Button reset = new Button("Reset", () -> menu.reset.send(ValueCodec.Unit.UNIT));

        Slider speed = new Slider(positionOf(menu.speed.get()), v -> Component.literal("Speed: " + speedOf(v)));
        speed.step(1D / (DemoMachineEntity.MAX_SPEED - DemoMachineEntity.MIN_SPEED));
        speed.bind(speed.value(), v -> menu.speed.set(speedOf(v)));
        speed.bind(menu.speed.observable(), s -> {
            if (speedOf(speed.value().get()) != s) speed.value().set(positionOf(s));
        });

        Element machine = new Element().addClass("machine").add(
                new ItemSlot(menu.slots.get(DemoMachineEntity.INPUT)),
                progress,
                new ItemSlot(menu.slots.get(DemoMachineEntity.OUTPUT)));
        Element controls = new Element().addClass("controls").add(toggle, reset, speed);

        TextField name = new TextField(menu.name.get()).hint(Component.literal("Name"));
        name.maxLength(16);
        name.bind(name.value(), menu.name::set);
        name.bind(menu.name.observable(), v -> {
            if (!v.equals(name.value().get())) name.value().set(v);
        });
        FluidGauge tank = new FluidGauge(DemoMenu.TANK).bindAmount(menu.tank.observable());
        EnergyGauge energy = new EnergyGauge(DemoMenu.ENERGY).bindStored(menu.energy.observable());
        Element side = new Element().addClass("side").add(tank, energy);

        Observable<Component> filtered = Observable.of(Component.literal("Filter: none"));
        Element filter = Viewers.itemTarget(new Element().addClass("filter"),
                stack -> filtered.set(Component.literal("Filter: ").append(stack.getHoverName())));
        Element filterRow = new Element().addClass("filter-row").add(filter, new Label("").bindText(filtered));

        Element panel = new Element().addClass("panel", "demo").add(
                new Label(title).addClass("title"),
                new Element().addClass("top").add(new Element().addClass("main").add(machine, controls, name, filterRow), side),
                new Label(inventory.getDisplayName()).addClass("title"),
                ItemSlot.grid(menu.slots.subList(DemoMenu.MACHINE_SLOTS, DemoMenu.MACHINE_SLOTS + 27), 9),
                ItemSlot.grid(menu.slots.subList(DemoMenu.MACHINE_SLOTS + 27, DemoMenu.MACHINE_SLOTS + 36), 9)
                        .addClass("hotbar"));
        ui.root().add(panel);
    }
}
