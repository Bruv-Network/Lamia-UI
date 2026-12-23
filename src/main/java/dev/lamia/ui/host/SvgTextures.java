package dev.lamia.ui.host;

import dev.golem.core.Ids;
import dev.golem.core.client.DynamicTextures;
import dev.lamia.ui.LamiaUI;
import dev.lamia.ui.svg.SvgImage;
import java.io.IOException;
import java.io.InputStream;
import java.util.HashMap;
import java.util.Map;
import java.util.concurrent.CompletableFuture;
import net.minecraft.client.Minecraft;
import org.jspecify.annotations.Nullable;

/**
 * SVG resources as textures of the size they are drawn at, so a picture costs one sprite a frame. The first size is
 * drawn at once; another is drawn on a worker thread while the nearest one stands in, so a picture that grows or shrinks
 * does not hold frames up. Render thread only.
 */
final class SvgTextures {

    /** Sizes kept of each picture; past that the longest unused is replaced. */
    private static final int KEPT = 8;
    private static final int LARGEST = 2048;
    private static final Map<String, Picture> PICTURES = new HashMap<>();
    private static int names;
    private static long drawn;

    /** A texture with a clear border of one pixel, which keeps filtering from wrapping round. */
    record Raster(String texture, int width, int height) {

        /** The border as a share of the texture, across or down. */
        float inset(boolean down) {
            return 1F / (down ? height : width);
        }

        boolean holds(int w, int h) {
            return width == w + 2 && height == h + 2;
        }
    }

    private static final class Picture {
        final int name = names++;
        final @Nullable SvgImage image;
        final @Nullable Raster[] rasters = new Raster[KEPT];
        final long[] used = new long[KEPT];
        long uses;
        @Nullable Raster last;
        boolean busy;

        Picture(@Nullable SvgImage image) {
            this.image = image;
        }

        /** The raster of this size, or else the one nearest in area; null while there is none. */
        @Nullable Raster find(int width, int height) {
            int best = -1;
            double nearest = Double.POSITIVE_INFINITY;
            for (int i = 0; i < KEPT; i++) {
                Raster raster = rasters[i];
                if (raster == null) continue;
                double off = raster.holds(width, height) ? -1D
                        : Math.abs(Math.log((double) raster.width() * raster.height() / width / height));
                if (off < nearest) {
                    nearest = off;
                    best = i;
                }
            }
            if (best < 0) return null;
            used[best] = ++uses;
            return rasters[best];
        }

        Raster keep(int width, int height, int[] argb) {
            int slot = 0;
            for (int i = 1; i < KEPT; i++) if (used[i] < used[slot]) slot = i;
            Raster raster = new Raster(LamiaUI.MOD_ID + ":svg/" + name + "_" + slot, width + 2, height + 2);
            DynamicTextures.register(Ids.parse(raster.texture()), width + 2, height + 2, argb);
            drawn++;
            used[slot] = ++uses;
            rasters[slot] = raster;
            return raster;
        }
    }

    private SvgTextures() {}

    /** {@code id} drawn {@code width} by {@code height} pixels or, for now, near it; null for one that cannot be read. */
    static @Nullable Raster get(String id, int width, int height) {
        int w = Math.max(1, Math.min(LARGEST, width)), h = Math.max(1, Math.min(LARGEST, height));
        Picture picture = PICTURES.get(id);
        if (picture == null) {
            picture = new Picture(read(id));
            PICTURES.put(id, picture);
        }
        Raster last = picture.last;
        if (last != null && last.holds(w, h)) return last;
        SvgImage image = picture.image;
        if (image == null) return null;
        Raster raster = picture.find(w, h);
        if (raster == null) raster = picture.keep(w, h, image.pixels(w, h, 1));
        picture.last = raster;
        if (!raster.holds(w, h) && !picture.busy) redraw(id, picture, image, w, h);
        return raster;
    }

    private static void redraw(String id, Picture picture, SvgImage image, int width, int height) {
        picture.busy = true;
        CompletableFuture.supplyAsync(() -> image.pixels(width, height, 1)).whenCompleteAsync((argb, error) -> {
            if (error != null) {
                // Still busy, so the nearest size stays rather than the same failure every frame.
                LamiaUI.LOG.error("Could not draw {} at {} x {}", id, width, height, error);
                return;
            }
            picture.busy = false;
            if (PICTURES.get(id) == picture) picture.keep(width, height, argb);
        }, Minecraft.getInstance());
    }

    private static @Nullable SvgImage read(String id) {
        try (InputStream in = Minecraft.getInstance().getResourceManager().open(Ids.parse(id))) {
            SvgImage image = SvgImage.read(in);
            if (!image.skipped().isEmpty()) LamiaUI.LOG.warn("{} has parts Lamia does not draw: {}", id, image.skipped());
            return image;
        } catch (IOException e) {
            LamiaUI.LOG.error("Could not read {}: {}", id, e.toString());
            return null;
        }
    }

    /** Rasters drawn so far, for tests: it stands still while sizes do. */
    static long drawn() {
        return drawn;
    }

    /** Forgets every picture; the textures are replaced as their names come round again. */
    static void reload() {
        PICTURES.clear();
        names = 0;
    }
}
