package dev.lamia.ui.host;

import dev.golem.core.client.Hud;
import dev.lamia.ui.engine.Element;
import dev.lamia.ui.engine.Ui;
import java.util.ArrayList;
import java.util.List;
import java.util.function.BooleanSupplier;
import java.util.function.Supplier;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;

/**
 * A Lamia tree drawn on the in-game HUD above vanilla's layers, laid out against the GUI-scaled window. The tree is
 * built at its first draw, when stylesheets and sprites are ready, and is open only while shown, so its bindings stop
 * while it is hidden (F1, no world, or {@link #shownWhen} false). The crosshair is its pointer: a clickable element at
 * the centre of the screen takes the use key, a scrollable one the wheel. Register while the mod constructs.
 */
public final class LamiaHud implements Crosshair.Target {

    private final Supplier<Element> root;
    private final List<String> stylesheets = new ArrayList<>();
    private BooleanSupplier shown = () -> true;
    private Ui ui;
    private float width, height;

    private LamiaHud(Supplier<Element> root) {
        this.root = root;
    }

    public static LamiaHud add(String namespace, String path, Supplier<Element> root) {
        LamiaHud hud = new LamiaHud(root);
        Hud.addLast(namespace, path, hud::draw);
        return hud;
    }

    public LamiaHud stylesheet(String id) {
        stylesheets.add(id);
        if (ui != null) ui.stylesheet(id);
        return this;
    }

    public LamiaHud shownWhen(BooleanSupplier shown) {
        this.shown = shown;
        return this;
    }

    /** The tree, or null before it was first shown. */
    @Override
    public Ui ui() {
        return ui;
    }

    public boolean isShown() {
        return ui != null && ui.isOpen();
    }

    @Override
    public Crosshair.Hit hit(Minecraft minecraft) {
        return isShown() ? new Crosshair.Hit(width / 2F, height / 2F, 0D) : null;
    }

    private void draw(GuiGraphicsExtractor graphics) {
        Minecraft minecraft = Minecraft.getInstance();
        if (Hud.isHidden() || minecraft.player == null || !shown.getAsBoolean()) {
            if (ui != null) ui.close();
            return;
        }
        if (ui == null) {
            ui = new Ui(root.get());
            stylesheets.forEach(ui::stylesheet);
        } else {
            ui.open();
        }
        if (width == 0F) Crosshair.add(this);
        width = graphics.guiWidth();
        height = graphics.guiHeight();
        ui.resize(width, height);
        ui.update();
        GuiPainter painter = new GuiPainter(graphics, minecraft.font);
        ui.paintTree(painter);
        ui.paintLayers(painter);
    }
}
