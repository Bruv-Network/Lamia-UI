package dev.lamia.ui.host;

import dev.golem.core.gui.CharInput;
import dev.golem.core.gui.CompatContainerScreen;
import dev.golem.core.gui.GuiDraw;
import dev.golem.core.gui.KeyInput;
import dev.golem.core.gui.MouseInput;
import dev.golem.core.viewer.ViewerScreen;
import dev.golem.core.gui.Slots;
import dev.lamia.ui.element.ItemSlot;
import dev.lamia.ui.engine.Element;
import dev.lamia.ui.engine.Ui;
import dev.lamia.ui.menu.LamiaMenu;
import dev.lamia.ui.style.Keywords;
import dev.lamia.ui.style.Properties;
import dev.lamia.ui.style.Transform;
import java.util.HashSet;
import java.util.Set;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.Slot;

/**
 * A container screen drawn by a Lamia tree. Each frame, before vanilla draws, the tree is laid out, vanilla's
 * container box ({@code leftPos}, {@code imageWidth}, ...) is fitted around the root's children so recipe viewers
 * and outside-click drops see the real panel, and every menu slot is moved under its {@link ItemSlot}. Slots without
 * an element go off screen. Vanilla's own labels are not drawn; the tree draws its text. Any menu works; a
 * {@link LamiaMenu} adds synced values and actions.
 */
public class LamiaContainerScreen<M extends AbstractContainerMenu> extends CompatContainerScreen<M> implements ViewerScreen {

    /** Far outside any screen, where vanilla neither draws nor hits an unplaced slot. */
    private static final int HIDDEN = -10_000;

    protected final Ui ui;
    private boolean laidOut;

    public LamiaContainerScreen(M menu, Inventory inventory, Component title, Element root) {
        super(menu, inventory, title);
        this.ui = new Ui(root);
    }

    public Ui ui() {
        return ui;
    }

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
        layout();
    }

    /** Runs each frame before layout, for state the screen polls. */
    protected void beforeFrame() {}

    /**
     * Lays out once a frame at whichever comes first: {@code prepareFrame} up to 1.21.1, the background hook from
     * 1.21.11. Either way it is before the tree paints and before vanilla reads the slots. The tooltip pass, last in
     * every frame on every node, ends the frame.
     */
    @Override
    protected void prepareFrame(int mouseX, int mouseY) {
        startFrame(mouseX, mouseY);
    }

    private void startFrame(int mouseX, int mouseY) {
        if (laidOut) return;
        laidOut = true;
        beforeFrame();
        ui.input().pointerMove(mouseX, mouseY);
        layout();
    }

    /** Sends what the player did in this tick before the close packet, which ends the server's menu. */
    @Override
    public void onClose() {
        if (menu instanceof LamiaMenu lamia) lamia.flushInput();
        super.onClose();
    }

    /** Restyles and lays out the tree, then fits the container box and places the slots. */
    private void layout() {
        ui.update();
        fitContainerBox();
        placeSlots();
    }

    private void fitContainerBox() {
        int x0 = Integer.MAX_VALUE, y0 = Integer.MAX_VALUE, x1 = Integer.MIN_VALUE, y1 = Integer.MIN_VALUE;
        for (Element panel : ui.root().children()) {
            if (!panel.isShown() || panel.width() <= 0) continue;
            x0 = Math.min(x0, panel.x());
            y0 = Math.min(y0, panel.y());
            x1 = Math.max(x1, panel.x() + panel.width());
            y1 = Math.max(y1, panel.y() + panel.height());
        }
        if (x0 > x1) return;
        setContainerBox(x0, y0, x1 - x0, y1 - y0);
    }

    /**
     * The item sits one pixel inside the 18 px slot element, as vanilla's slot textures expect. Vanilla draws and hits
     * slots with no clip, so a slot is placed only where all of its item box shows: inside every
     * {@code overflow: hidden} ancestor and under translations alone, and not under an open popup layer or behind a
     * modal one. Overlays, which the pointer passes through, hide nothing. Elsewhere it goes off screen.
     */
    private void placeSlots() {
        Set<Slot> placed = new HashSet<>();
        placeSlots(ui.root(), placed, Integer.MIN_VALUE, Integer.MIN_VALUE, Integer.MAX_VALUE, Integer.MAX_VALUE, 0, 0);
        for (Slot slot : menu.slots) {
            if (!placed.contains(slot) || underLayer(slot)) Slots.move(slot, HIDDEN, HIDDEN);
        }
    }

    private boolean underLayer(Slot slot) {
        int x = slot.x + leftPos, y = slot.y + topPos;
        for (Ui.Layer layer : ui.layers()) {
            if (layer.isModal()) return true;
            Element content = layer.content();
            if (layer.isOverlay() || content == null || !content.isShown()) continue;
            if (x + 16 > content.x() && x < content.x() + content.width() && y + 16 > content.y() && y < content.y() + content.height())
                return true;
        }
        return false;
    }

    private void placeSlots(Element element, Set<Slot> placed, int clipX0, int clipY0, int clipX1, int clipY1,
                            int dx, int dy) {
        if (!element.isShown()) return;
        Transform transform = element.computedStyle().get(Properties.TRANSFORM);
        if (transform.scale() != 1F || transform.rotation() != 0F) return;
        dx += Math.round(transform.translateX());
        dy += Math.round(transform.translateY());
        int x = element.x() + dx, y = element.y() + dy;
        if (element instanceof ItemSlot item) {
            boolean inside = x + 1 >= clipX0 && y + 1 >= clipY0 && x + 17 <= clipX1 && y + 17 <= clipY1;
            if (inside && placed.add(item.slot())) Slots.move(item.slot(), x + 1 - leftPos, y + 1 - topPos);
        }
        if (element.computedStyle().get(Properties.OVERFLOW) == Keywords.Overflow.HIDDEN) {
            float[] border = element.box().border();
            clipX0 = Math.max(clipX0, x + Math.round(border[3]));
            clipY0 = Math.max(clipY0, y + Math.round(border[0]));
            clipX1 = Math.min(clipX1, x + element.width() - Math.round(border[1]));
            clipY1 = Math.min(clipY1, y + element.height() - Math.round(border[2]));
        }
        for (Element child : element.children()) placeSlots(child, placed, clipX0, clipY0, clipX1, clipY1, dx, dy);
    }

    @Override
    public void extractBackground(GuiGraphicsExtractor graphics, int mouseX, int mouseY, float partialTick) {
        startFrame(mouseX, mouseY);
        ui.paintTree(new GuiPainter(graphics, font));
    }

    @Override
    protected void extractLabels(GuiGraphicsExtractor graphics, int mouseX, int mouseY) {}

    /** Element tooltips; over a slot vanilla's item tooltip shows instead. */
    @Override
    protected void extractOwnTooltip(GuiGraphicsExtractor graphics, int mouseX, int mouseY) {
        laidOut = false;
        if (!ui.layers().isEmpty() || ui.input().dragged() != null) {
            GuiDraw.pushMatrix(graphics);
            GuiDraw.aboveSlots(graphics);
            ui.paintLayers(new GuiPainter(graphics, font));
            GuiDraw.popMatrix(graphics);
        }
        Inspector.draw(graphics, font, ui, mouseX, mouseY);
        Element hovered = ui.input().hovered();
        if (hovered != null && !hovered.passesToHost()) Tooltips.draw(graphics, font, hovered, mouseX, mouseY);
    }

    @Override
    protected boolean mouseClicked(MouseInput event, boolean doubleClick) {
        return HostInput.pressed(ui.input(), event, doubleClick);
    }

    @Override
    protected boolean mouseReleased(MouseInput event) {
        return HostInput.released(ui.input(), event);
    }

    @Override
    protected boolean mouseDragged(MouseInput event, double deltaX, double deltaY) {
        return HostInput.dragged(ui.input(), event, deltaX, deltaY);
    }

    @Override
    protected boolean mouseScrolledCompat(double mouseX, double mouseY, double scrollX, double scrollY) {
        return ui.input().scroll((float) mouseX, (float) mouseY, (float) scrollX, (float) scrollY);
    }

    @Override
    protected boolean keyPressed(KeyInput event) {
        return Inspector.keyPressed(event, ui) || HostInput.keyPressed(ui.input(), event);
    }

    @Override
    protected boolean keyReleased(KeyInput event) {
        return HostInput.keyReleased(ui.input(), event);
    }

    @Override
    protected boolean charTyped(CharInput event) {
        return HostInput.charTyped(ui.input(), event);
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
