package dev.lamia.ui.host;

import dev.golem.core.gui.CharInput;
import dev.golem.core.gui.CompatScreen;
import dev.golem.core.gui.GuiDraw;
import dev.golem.core.gui.KeyInput;
import dev.golem.core.gui.MouseInput;
import dev.golem.core.viewer.ViewerScreen;
import dev.lamia.ui.engine.Element;
import dev.lamia.ui.engine.Ui;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.network.chat.Component;

/**
 * A plain screen whose whole content is a Lamia element tree. The tree fills the screen and is drawn after the
 * menu background, so the background blur never softens it. Input goes to the tree first; what it leaves unused
 * (Escape, for one) reaches vanilla.
 */
public class LamiaScreen extends CompatScreen implements ViewerScreen {

    protected final Ui ui;

    public LamiaScreen(Component title, Element root) {
        super(title);
        this.ui = new Ui(root);
    }

    public Ui ui() {
        return ui;
    }

    /** Reopens the tree when the same screen instance is shown again, for example on returning from a child screen. */
    @Override
    public void added() {
        super.added();
        ui.open();
    }

    @Override
    public void removed() {
        super.removed();
        ui.close();
    }

    @Override
    protected void init() {
        super.init();
        ui.resize(width, height);
    }

    /** Runs each frame before layout, for state the screen polls, such as results arriving from another thread. */
    protected void beforeFrame() {}

    @Override
    protected void extractForegroundCompat(GuiGraphicsExtractor graphics, int mouseX, int mouseY, float partialTick) {
        beforeFrame();
        ui.input().pointerMove(mouseX, mouseY);
        ui.update();
        GuiPainter painter = new GuiPainter(graphics, font);
        ui.paintTree(painter);
        if (!ui.layers().isEmpty() || ui.input().dragged() != null) {
            // Up to 1.21.1 the GUI orders by depth, and text sits a little above its own plane.
            GuiDraw.pushMatrix(graphics);
            GuiDraw.nextStratum(graphics);
            ui.paintLayers(painter);
            GuiDraw.popMatrix(graphics);
        }
        Inspector.draw(graphics, font, ui, mouseX, mouseY);
        Tooltips.draw(graphics, font, ui.input().hovered(), mouseX, mouseY);
    }

    @Override
    protected boolean mouseClickedCompat(MouseInput event, boolean doubleClick) {
        return HostInput.pressed(ui.input(), event, doubleClick);
    }

    @Override
    protected boolean mouseReleasedCompat(MouseInput event) {
        return HostInput.released(ui.input(), event);
    }

    @Override
    protected boolean mouseDraggedCompat(MouseInput event, double deltaX, double deltaY) {
        return HostInput.dragged(ui.input(), event, deltaX, deltaY);
    }

    @Override
    protected boolean mouseScrolledCompat(double mouseX, double mouseY, double scrollX, double scrollY) {
        return ui.input().scroll((float) mouseX, (float) mouseY, (float) scrollX, (float) scrollY);
    }

    @Override
    protected boolean keyPressedCompat(KeyInput event) {
        return Inspector.keyPressed(event, ui) || HostInput.keyPressed(ui.input(), event);
    }

    @Override
    protected boolean keyReleasedCompat(KeyInput event) {
        return HostInput.keyReleased(ui.input(), event);
    }

    @Override
    protected boolean charTypedCompat(CharInput event) {
        return HostInput.charTyped(ui.input(), event);
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }

    @Override
    public void exclusionAreas(Areas out) {
        Viewers.exclusionAreas(ui, out);
    }

    @Override
    public void dropTargets(DropTargets out) {
        Viewers.dropTargets(ui, out);
    }

    @Override
    public void recipeAreas(RecipeAreas out) {
        Viewers.recipeAreas(ui, out);
    }

    @Override
    public boolean textFocused() {
        return Viewers.textFocused(ui);
    }

    @Override
    public void releaseTextFocus() {
        if (Viewers.textFocused(ui)) ui.input().focus(null);
    }
}
