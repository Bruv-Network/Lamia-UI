package dev.lamia.ui.element;

import dev.golem.core.client.FluidSprites;
import dev.lamia.ui.engine.Element;
import dev.lamia.ui.engine.Observable;
import dev.lamia.ui.host.Tooltips;
import dev.lamia.ui.menu.FluidAmount;
import dev.lamia.ui.paint.Painter;
import java.text.NumberFormat;
import java.util.List;
import java.util.Locale;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.network.chat.Component;

/**
 * A tank: the fluid's still sprite, tiled and tinted, filling the content box from the bottom to the share of
 * {@code capacity} held (from the left with the {@code horizontal} class), as recipe viewers draw tanks. The tooltip
 * names the fluid and the amount in millibuckets.
 */
public class FluidGauge extends Element {

    private final Observable<FluidAmount> value = Observable.of(FluidAmount.EMPTY);
    private long capacity;

    public FluidGauge(long capacity) {
        super("fluid");
        this.capacity = capacity;
        Tooltips.set(this, this::tooltip);
    }

    public Observable<FluidAmount> value() {
        return value;
    }

    /** Follows a synced value. */
    public FluidGauge bindAmount(Observable<FluidAmount> amount) {
        bind(amount, value::set);
        return this;
    }

    public long capacity() {
        return capacity;
    }

    public FluidGauge capacity(long capacity) {
        this.capacity = capacity;
        return this;
    }

    public float fraction() {
        FluidAmount amount = value.get();
        return amount.isEmpty() || capacity <= 0 ? 0F : Math.min(1F, amount.mb() / (float) capacity);
    }

    private List<Component> tooltip() {
        FluidAmount amount = value.get();
        NumberFormat format = NumberFormat.getIntegerInstance(Locale.ROOT);
        Component level = Component.literal(format.format(amount.isEmpty() ? 0 : amount.mb()) + " / " + format.format(capacity) + " mB");
        return amount.isEmpty() ? List.of(Component.translatable("gui.lamiaui.empty"), level)
                : List.of(FluidSprites.name(amount.fluid()), level);
    }

    @Override
    protected void paintContent(Painter painter, int x, int y, int width, int height) {
        float fraction = fraction();
        if (fraction <= 0F || width <= 0 || height <= 0) return;
        FluidAmount amount = value.get();
        TextureAtlasSprite sprite = FluidSprites.still(amount.fluid());
        int tint = FluidSprites.tint(amount.fluid());
        boolean horizontal = hasStyleClass("horizontal");
        int filled = Math.max(1, Math.round((horizontal ? width : height) * fraction));
        int x0 = x, y0 = horizontal ? y : y + height - filled;
        int w = horizontal ? filled : width, h = horizontal ? height : filled;
        String atlas = sprite.atlasLocation().toString();
        int spriteW = sprite.contents().width(), spriteH = sprite.contents().height();
        int atlasW = Math.round(spriteW / (sprite.getU1() - sprite.getU0()));
        int atlasH = Math.round(spriteH / (sprite.getV1() - sprite.getV0()));
        float u0 = sprite.getU0() * atlasW, v0 = sprite.getV0() * atlasH;
        // Tiles run from the far end of the fill, so the partial tile sits where the level moves.
        for (int ty = 0; ty < h; ty += spriteH) {
            int th = Math.min(spriteH, h - ty);
            int dy = horizontal ? y0 + ty : y0 + h - ty - th;
            for (int tx = 0; tx < w; tx += spriteW) {
                int tw = Math.min(spriteW, w - tx);
                painter.texture(atlas, x0 + tx, dy, tw, th, u0, v0 + spriteH - th, tw, th, atlasW, atlasH, tint);
            }
        }
    }
}
