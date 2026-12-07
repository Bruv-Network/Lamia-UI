package dev.lamia.ui.host;

import dev.golem.core.viewer.ViewerScreen;
import dev.golem.core.viewer.ViewerType;
import dev.lamia.ui.element.TextArea;
import dev.lamia.ui.element.TextField;
import dev.lamia.ui.engine.Attribute;
import dev.lamia.ui.engine.Element;
import dev.lamia.ui.engine.Ui;
import dev.lamia.ui.style.Keywords;
import dev.lamia.ui.style.Properties;
import dev.lamia.ui.style.Transform;
import java.util.function.Consumer;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.material.Fluid;

/**
 * What a Lamia screen tells recipe viewers (JEI, REI, EMI), through Golem Core's {@link ViewerScreen}: every panel
 * (a child of the root) and open popup is kept clear of the viewer's overlay, elements marked here take dragged
 * ingredients or open recipes on a click, and a focused text field or area keeps the viewer's hotkeys quiet.
 */
public final class Viewers {

    private static final Attribute<Consumer<ItemStack>> ITEM_TARGET = new Attribute<>("viewer-item-target");
    private static final Attribute<Consumer<Fluid>> FLUID_TARGET = new Attribute<>("viewer-fluid-target");
    private static final Attribute<ViewerType<?>[]> RECIPES = new Attribute<>("viewer-recipes");

    private Viewers() {}

    /** The element takes an item stack dragged from a viewer, such as a filter slot. */
    public static <E extends Element> E itemTarget(E element, Consumer<ItemStack> accept) {
        element.attribute(ITEM_TARGET, accept);
        return element;
    }

    public static <E extends Element> E fluidTarget(E element, Consumer<Fluid> accept) {
        element.attribute(FLUID_TARGET, accept);
        return element;
    }

    /** A click on the element opens these recipe types, as a machine's progress arrow does. */
    public static <E extends Element> E recipes(E element, ViewerType<?>... types) {
        element.attribute(RECIPES, types.clone());
        return element;
    }

    static void exclusionAreas(Ui ui, ViewerScreen.Areas out) {
        for (Element panel : ui.root().children()) area(panel, out);
        for (Ui.Layer layer : ui.layers()) if (layer.content() != null) area(layer.content(), out);
    }

    static void dropTargets(Ui ui, ViewerScreen.DropTargets out) {
        visible(ui, (element, x, y, w, h) -> {
            Consumer<ItemStack> item = element.attribute(ITEM_TARGET);
            if (item != null) out.item(x, y, w, h, item);
            Consumer<Fluid> fluid = element.attribute(FLUID_TARGET);
            if (fluid != null) out.fluid(x, y, w, h, fluid);
        });
    }

    static void recipeAreas(Ui ui, ViewerScreen.RecipeAreas out) {
        visible(ui, (element, x, y, w, h) -> {
            ViewerType<?>[] types = element.attribute(RECIPES);
            if (types != null) out.add(x, y, w, h, types);
        });
    }

    static boolean textFocused(Ui ui) {
        Element focused = ui.input().focused();
        return focused instanceof TextField || focused instanceof TextArea;
    }

    private static void area(Element element, ViewerScreen.Areas out) {
        if (element.isShown() && element.width() > 0 && element.height() > 0)
            out.add(element.x(), element.y(), element.width(), element.height());
    }

    @FunctionalInterface
    private interface Visit {
        void accept(Element element, int x, int y, int width, int height);
    }

    /** Popups first, then the tree, each element as much of it as shows: popups come first so they win a hit. */
    private static void visible(Ui ui, Visit visit) {
        for (Ui.Layer layer : ui.layers()) {
            if (layer.content() != null) walk(ui, layer.content(), false, visit, MIN, MIN, MAX, MAX, 0, 0);
        }
        walk(ui, ui.root(), true, visit, MIN, MIN, MAX, MAX, 0, 0);
    }

    private static final int MIN = Integer.MIN_VALUE, MAX = Integer.MAX_VALUE;

    /**
     * Shown elements inside every {@code overflow: hidden} ancestor, moved by translations; under a turn or scale, or
     * under an open popup, nothing is offered, as {@code LamiaContainerScreen} treats slots.
     */
    private static void walk(Ui ui, Element element, boolean tree, Visit visit, int cx0, int cy0, int cx1, int cy1,
                             int dx, int dy) {
        if (!element.isShown()) return;
        Transform transform = element.computedStyle().get(Properties.TRANSFORM);
        if (transform.scale() != 1F || transform.rotation() != 0F) return;
        dx += Math.round(transform.translateX());
        dy += Math.round(transform.translateY());
        int x0 = Math.max(cx0, element.x() + dx), y0 = Math.max(cy0, element.y() + dy);
        int x1 = Math.min(cx1, element.x() + dx + element.width()), y1 = Math.min(cy1, element.y() + dy + element.height());
        if (x1 > x0 && y1 > y0 && !(tree && underLayer(ui, x0, y0, x1, y1))) visit.accept(element, x0, y0, x1 - x0, y1 - y0);
        if (element.computedStyle().get(Properties.OVERFLOW) == Keywords.Overflow.HIDDEN) {
            float[] border = element.box().border();
            cx0 = Math.max(cx0, element.x() + dx + Math.round(border[3]));
            cy0 = Math.max(cy0, element.y() + dy + Math.round(border[0]));
            cx1 = Math.min(cx1, element.x() + dx + element.width() - Math.round(border[1]));
            cy1 = Math.min(cy1, element.y() + dy + element.height() - Math.round(border[2]));
        }
        for (Element child : element.children()) walk(ui, child, tree, visit, cx0, cy0, cx1, cy1, dx, dy);
    }

    private static boolean underLayer(Ui ui, int x0, int y0, int x1, int y1) {
        for (Ui.Layer layer : ui.layers()) {
            Element c = layer.content();
            if (c != null && c.isShown() && x1 > c.x() && x0 < c.x() + c.width() && y1 > c.y() && y0 < c.y() + c.height())
                return true;
        }
        return false;
    }
}
