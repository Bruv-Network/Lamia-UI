package dev.lamia.ui.host;

import com.mojang.blaze3d.platform.InputConstants;
import dev.golem.core.client.KeyMappings;
import dev.golem.core.gui.GuiDraw;
import dev.golem.core.gui.KeyInput;
import dev.golem.core.platform.Platform;
import dev.lamia.ui.LamiaUI;
import dev.lamia.ui.engine.Element;
import dev.lamia.ui.engine.Ui;
import dev.lamia.ui.layout.Box;
import dev.lamia.ui.style.Cascade;
import dev.lamia.ui.style.ComputedStyle;
import dev.lamia.ui.style.Properties;
import dev.lamia.ui.style.Property;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;

/**
 * A debug overlay for Lamia screens: the hovered element's margin, border, padding and content boxes, its
 * selector, the rules that matched it and its non-default computed values. Its key is F7 in a development client
 * and unbound otherwise.
 */
public final class Inspector {

    private static final int MARGIN = 0x40F0A030, BORDER = 0x60F0E040, PADDING = 0x4040D060, CONTENT = 0x404080F0;
    private static final int PANEL = 0xE0101018, TITLE = 0xFFFFFFFF, TEXT = 0xFFC0C0C0, RULE = 0xFF80C0FF;
    private static final int MAX_LINES = 24;

    private static KeyMappings.Mapping key;
    private static boolean enabled;

    private Inspector() {}

    public static void register() {
        int bound = Platform.isDevelopment() ? InputConstants.KEY_F7 : InputConstants.UNKNOWN.getValue();
        key = KeyMappings.register(LamiaUI.MOD_ID, "key.lamiaui.inspector", bound, "debug");
    }

    public static boolean enabled() {
        return enabled;
    }

    static boolean keyPressed(KeyInput event, Ui ui) {
        if (key == null || key.isUnbound() || !event.matches(key)) return false;
        enabled = !enabled;
        ui.setInspecting(enabled);
        return true;
    }

    static void draw(GuiGraphicsExtractor graphics, Font font, Ui ui, int mouseX, int mouseY) {
        if (!enabled) return;
        if (!ui.inspecting()) ui.setInspecting(true);
        Element target = ui.input().hovered();
        if (target == null) return;
        GuiDraw.pushMatrix(graphics);
        GuiDraw.tooltipStratum(graphics);
        boxes(graphics, target);
        panel(graphics, font, target, mouseX);
        GuiDraw.popMatrix(graphics);
    }

    private static void boxes(GuiGraphicsExtractor graphics, Element e) {
        Box box = e.box();
        int x0 = e.x(), y0 = e.y(), x1 = x0 + e.width(), y1 = y0 + e.height();
        ring(graphics, x0, y0, x1, y1, box.margin(), MARGIN, true);
        ring(graphics, x0, y0, x1, y1, box.border(), BORDER, false);
        int[] inner = inset(x0, y0, x1, y1, box.border());
        ring(graphics, inner[0], inner[1], inner[2], inner[3], box.padding(), PADDING, false);
        int[] content = inset(inner[0], inner[1], inner[2], inner[3], box.padding());
        GuiDraw.fill(graphics, content[0], content[1], content[2], content[3], CONTENT);
    }

    /** Fills the band between a rectangle and its inset (or outset) by the four widths, top, right, bottom, left. */
    private static void ring(GuiGraphicsExtractor g, int x0, int y0, int x1, int y1, float[] w, int color, boolean outward) {
        int t = Math.round(w[0]), r = Math.round(w[1]), b = Math.round(w[2]), l = Math.round(w[3]);
        if (outward) {
            x0 -= l;
            y0 -= t;
            x1 += r;
            y1 += b;
        }
        GuiDraw.fill(g, x0, y0, x1, y0 + t, color);
        GuiDraw.fill(g, x0, y1 - b, x1, y1, color);
        GuiDraw.fill(g, x0, y0 + t, x0 + l, y1 - b, color);
        GuiDraw.fill(g, x1 - r, y0 + t, x1, y1 - b, color);
    }

    private static int[] inset(int x0, int y0, int x1, int y1, float[] w) {
        return new int[] {x0 + Math.round(w[3]), y0 + Math.round(w[0]), x1 - Math.round(w[1]), y1 - Math.round(w[2])};
    }

    private record Line(String text, int color) {}

    private static void panel(GuiGraphicsExtractor graphics, Font font, Element e, int mouseX) {
        List<Line> lines = new ArrayList<>();
        lines.add(new Line(e.toString(), TITLE));
        lines.add(new Line(e.x() + "," + e.y() + "  " + e.width() + " x " + e.height(), TEXT));
        for (Cascade.Match match : e.matchedRules()) {
            lines.add(new Line(match.sheet().name() + ":" + match.rule().line() + "  " + match.rule().selector().text(), RULE));
        }
        ComputedStyle style = e.computedStyle();
        for (Property<?> property : Properties.all()) {
            Object value = style.get(property);
            if (!value.equals(property.initial())) lines.add(new Line(property.name() + ": " + value, TEXT));
        }
        if (lines.size() > MAX_LINES) {
            int hidden = lines.size() - MAX_LINES + 1;
            lines = new ArrayList<>(lines.subList(0, MAX_LINES - 1));
            lines.add(new Line("... " + hidden + " more", TEXT));
        }
        int maxWidth = graphics.guiWidth() / 2 - 8;
        int width = 0;
        for (Line line : lines) width = Math.min(maxWidth, Math.max(width, font.width(line.text())));
        int rowHeight = font.lineHeight + 1;
        int x = mouseX < graphics.guiWidth() / 2 ? graphics.guiWidth() - width - 10 : 4;
        int y = 4;
        GuiDraw.fill(graphics, x, y, x + width + 6, y + lines.size() * rowHeight + 6, PANEL);
        for (int i = 0; i < lines.size(); i++) {
            Line line = lines.get(i);
            GuiDraw.text(graphics, font, font.plainSubstrByWidth(line.text(), width), x + 3, y + 3 + i * rowHeight,
                    line.color(), false);
        }
    }
}
