package dev.lamia.ui.gametest;

import com.google.gson.JsonObject;
import dev.golem.core.Ids;
import dev.golem.core.gui.CompatScreen;
import dev.golem.core.gui.GuiDraw;
import dev.golem.core.harness.HarnessQueryRegistry;
import dev.golem.core.render.TextQuads;
import dev.lamia.ui.host.FontLine;
import dev.lamia.ui.host.GuiPainter;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.network.chat.Component;
import net.minecraft.util.FormattedCharSequence;

/**
 * The same fills, gradients and text drawn twice, by vanilla on the left half and by Lamia's painter on the right, for
 * the {@code DrawParity} scenario to compare pixel for pixel. The query {@code lamiaui_parity} opens it, or with
 * {@code reload} reloads the client's resources, which {@code reloads} counts when done.
 */
final class ParityScreen extends CompatScreen {

    /** Accents, two symbols and CJK, which sit on other sheets than ASCII. */
    private static final String UNICODE = "Ünïcödé ✓ ★ 日本語";
    private static final String BUTTON = "lamiaui:textures/gui/button.png", SLIDER = "lamiaui:textures/gui/slider.png";
    private static final String CHECKBOX = "lamiaui:textures/gui/checkbox.png", SLOT = "lamiaui:textures/gui/slot.png";

    private static int reloads;

    private interface Target {
        void fill(int x0, int y0, int x1, int y1, int argb);

        void gradient(int x0, int y0, int x1, int y1, int top, int bottom);

        void text(FormattedCharSequence text, int x, int y, int argb, boolean shadow);

        /** A texel region of {@code texture}, as {@code Painter.texture} takes it. */
        void texture(String texture, int x, int y, int width, int height, float u, float v, float uw, float vh,
                     int texWidth, int texHeight, int tint);
    }

    private ParityScreen() {
        super(Component.literal("Lamia UI draw parity"));
    }

    static void register() {
        HarnessQueryRegistry.register("lamiaui_parity", (minecraft, params) -> {
            JsonObject out = new JsonObject();
            out.addProperty("reloads", reloads);
            if (params.has("reload")) {
                minecraft.reloadResourcePacks().thenRunAsync(() -> reloads++, minecraft);
                return out;
            }
            minecraft.setScreen(new ParityScreen());
            out.addProperty("gui_width", minecraft.getWindow().getGuiScaledWidth());
            out.addProperty("scale", minecraft.getWindow().getGuiScale());
            out.addProperty("unknown_sheets", unknownSheets(minecraft, UNICODE));
            out.addProperty("text_replayed", TextQuads.replayed());
            return out;
        });
    }

    /** The characters of {@code text} whose glyphs sit on a sheet no glyph render type named, which batches cannot draw. */
    private static String unknownSheets(Minecraft minecraft, String text) {
        StringBuilder out = new StringBuilder();
        text.codePoints().forEach(cp -> {
            boolean[] unknown = {false};
            TextQuads.visit(minecraft.font, Component.literal(Character.toString(cp)).getVisualOrderText(), 0, 0, -1,
                    true, true, (texture, intensity, x, y, z, u, v, argb) -> unknown[0] |= texture == null);
            if (unknown[0]) out.append(String.format("U+%04X ", cp));
        });
        return out.toString().trim();
    }

    @Override
    protected boolean menuBackground() {
        return false;
    }

    @Override
    protected void extractForegroundCompat(GuiGraphicsExtractor graphics, int mouseX, int mouseY, float partialTick) {
        int half = width / 2;
        GuiDraw.fill(graphics, 0, 0, width, height, 0xFF404040);
        draw(graphics, 0, new Target() {
            @Override
            public void fill(int x0, int y0, int x1, int y1, int argb) {
                GuiDraw.fill(graphics, x0, y0, x1, y1, argb);
            }

            @Override
            public void gradient(int x0, int y0, int x1, int y1, int top, int bottom) {
                GuiDraw.fillGradient(graphics, x0, y0, x1, y1, top, bottom);
            }

            @Override
            public void text(FormattedCharSequence text, int x, int y, int argb, boolean shadow) {
                GuiDraw.text(graphics, font, text, x, y, argb, shadow);
            }

            @Override
            public void texture(String texture, int x, int y, int width, int height, float u, float v, float uw, float vh,
                                int texWidth, int texHeight, int tint) {
                GuiDraw.blitUv(graphics, Ids.parse(texture), x, y, width, height, u / texWidth, v / texHeight,
                        (u + uw) / texWidth, (v + vh) / texHeight, texWidth, texHeight, false, tint);
            }
        });
        GuiPainter painter = new GuiPainter(graphics, font);
        draw(graphics, half, new Target() {
            @Override
            public void fill(int x0, int y0, int x1, int y1, int argb) {
                painter.fill(x0, y0, x1, y1, argb);
            }

            @Override
            public void gradient(int x0, int y0, int x1, int y1, int top, int bottom) {
                painter.gradient(x0, y0, x1, y1, top, bottom);
            }

            @Override
            public void text(FormattedCharSequence text, int x, int y, int argb, boolean shadow) {
                painter.text(new FontLine(text, font.width(text)), x, y, argb, shadow);
            }

            @Override
            public void texture(String texture, int x, int y, int width, int height, float u, float v, float uw, float vh,
                                int texWidth, int texHeight, int tint) {
                painter.texture(texture, x, y, width, height, u, v, uw, vh, texWidth, texHeight, tint);
            }
        });
        painter.flush();
    }

    private void draw(GuiGraphicsExtractor graphics, int left, Target target) {
        GuiDraw.pushMatrix(graphics);
        GuiDraw.translate(graphics, left, 0);
        target.fill(10, 10, 60, 30, 0xFF3366CC);
        target.fill(40, 20, 90, 40, 0x80FF0000);
        target.gradient(100, 10, 150, 40, 0xFFFFFF00, 0x8000FFFF);
        target.text(Component.literal("Hello, Lamia! 0123 gjpqy").getVisualOrderText(), 10, 50, 0xFFFFFFFF, true);
        target.text(Component.literal("No shadow, green").getVisualOrderText(), 10, 62, 0xFF55FF55, false);
        Component styled = Component.literal("Bold ").withStyle(ChatFormatting.BOLD)
                .append(Component.literal("italic ").withStyle(ChatFormatting.ITALIC))
                .append(Component.literal("under").withStyle(ChatFormatting.UNDERLINE))
                .append(Component.literal(" strike").withStyle(ChatFormatting.STRIKETHROUGH))
                .append(Component.literal(" red").withStyle(ChatFormatting.RED));
        target.text(styled.getVisualOrderText(), 10, 74, 0xFFFFFFFF, true);
        target.text(Component.literal("Half transparent").getVisualOrderText(), 10, 86, 0x80FFFFFF, true);
        target.fill(10, 98, 120, 110, 0xFF202020);
        target.text(Component.literal("On a fill").getVisualOrderText(), 12, 100, 0xFFFFDD55, true);
        // Up to 1.21.1 text sits 0.03 above its plane, so this later fill stays under the text it covers.
        target.text(Component.literal("Under").getVisualOrderText(), 130, 98, 0xFFFFFFFF, true);
        target.fill(128, 96, 170, 110, 0x80FFFFFF);
        GuiDraw.pushMatrix(graphics);
        GuiDraw.translate(graphics, 10.5F, 120.25F);
        GuiDraw.scale(graphics, 1.37F, 1.37F);
        target.fill(0, 0, 30, 10, 0xFFCC6633);
        target.text(Component.literal("Scaled 1.37").getVisualOrderText(), 0, 12, 0xFFFFFFFF, true);
        GuiDraw.popMatrix(graphics);
        target.text(Component.literal(UNICODE).getVisualOrderText(), 10, 160, 0xFFFFFFFF, true);
        // Theme textures: whole, a region, tinted and translucent, stretched, at a fractional texel, between text.
        target.texture(BUTTON, 180, 10, 120, 20, 0, 0, 16, 16, 16, 16, 0xFFFFFFFF);
        target.texture(SLIDER, 180, 34, 40, 20, 4, 4, 8, 8, 16, 16, 0xFFFFFFFF);
        target.texture(CHECKBOX, 225, 34, 16, 16, 0, 0, 16, 16, 16, 16, 0x80FF8080);
        target.text(Component.literal("Over a texture").getVisualOrderText(), 184, 16, 0xFFFFFFFF, true);
        target.texture(SLOT, 245, 34, 36, 36, 0, 0, 18, 18, 18, 18, 0xFFFFFFFF);
        target.texture(BUTTON, 180, 74, 100, 10, 2.5F, 3.25F, 9.5F, 7.5F, 16, 16, 0xFFFFFFFF);
        target.fill(180, 90, 220, 100, 0xFF3366CC);
        target.texture(CHECKBOX, 200, 86, 16, 16, 0, 0, 16, 16, 16, 16, 0xFFFFFFFF);
        // Slanted glyphs between upright ones, then everything turned: quads that are not upright rectangles.
        Component slanted = Component.literal("Upright ")
                .append(Component.literal("slanted ").withStyle(ChatFormatting.ITALIC))
                .append(Component.literal("both").withStyle(ChatFormatting.BOLD, ChatFormatting.ITALIC));
        target.text(slanted.getVisualOrderText(), 10, 180, 0xFFFFFFFF, true);
        target.fill(10, 192, 60, 200, 0xFF33CC66);
        GuiDraw.pushMatrix(graphics);
        GuiDraw.translate(graphics, 40F, 215F);
        GuiDraw.rotate(graphics, 0.35F);
        target.fill(0, 0, 80, 14, 0xFF663399);
        target.gradient(0, 14, 80, 24, 0xFFFFFF00, 0xFF00FFFF);
        target.text(Component.literal("Turned text").getVisualOrderText(), 4, 3, 0xFFFFFFFF, true);
        target.texture(CHECKBOX, 84, 0, 16, 16, 0, 0, 16, 16, 16, 16, 0xFFFFFFFF);
        GuiDraw.popMatrix(graphics);
        target.text(Component.literal("Upright again").getVisualOrderText(), 180, 180, 0xFFFFFFFF, true);
        GuiDraw.popMatrix(graphics);
    }

    @Override
    public boolean isPauseScreen() {
        return Minecraft.getInstance().level == null;
    }
}
