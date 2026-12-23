package dev.lamia.ui.host;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import dev.golem.core.gui.GuiDraw;
import dev.golem.core.render.GuiShapes;
import dev.golem.core.render.PanelQuads;
import dev.golem.core.render.SubmitSink;
import dev.golem.core.render.TextQuads;
import dev.lamia.ui.element.Canvas;
import dev.lamia.ui.paint.TextLine;
import dev.lamia.ui.style.Colors;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Deque;
import java.util.List;
import net.minecraft.client.gui.Font;
import net.minecraft.world.item.ItemStack;
import org.joml.Matrix3x2f;
import org.joml.Matrix4f;

/**
 * Paints a tree as geometry on a panel in the world, in panel pixels (+X right, +Y down, +Z into the panel) under the
 * panel's pose. It draws what {@link GuiPainter} draws, in the same order: every quad is depth-tested against the world
 * but never writes depth, and each run of one render type is a later {@link SubmitSink#order}, so later layers cover
 * earlier ones as on a screen. Clips are cut on the CPU, quad by quad with their texture coordinates, so they stay
 * exact at any angle. Items, canvases and scenes are drawn by the game's GUI into textures ({@link #gui}), so they look
 * as on a screen. {@link #seal} closes the panel.
 */
public final class WorldPainter implements ClientPainter {

    static final String WHITE = "lamiaui:textures/gui/white.png";
    /**
     * How far behind the plane the seal sits, in panel pixels. It draws with the opaque features, before the panel
     * whatever its order, so on the plane it would fight the panel's own quads.
     */
    private static final float SEAL_DEPTH = 0.02F;
    private static final Matrix3x2f IDENTITY = new Matrix3x2f();
    /** Straight pieces to a quarter turn of a mask's corner. */
    private static final int CORNER_PIECES = 8;
    /** Raster pixels to a panel pixel for SVG images, which a player may walk up to. */
    private static final int SVG_PIXELS = 8;

    private interface Write {
        void write(PoseStack.Pose pose, VertexConsumer buffer);
    }

    private interface ShapeWrite {
        void write(PoseStack.Pose pose, VertexConsumer buffer, float[] clip);
    }

    /** Flat vertex storage for sprite or glyph runs: x, y, u, v per vertex plus ARGB. */
    private static final class QuadBuf implements SubmitSink.CustomGeometry {
        final boolean glyph;
        float[] xyuv;
        int[] argb;
        int vertices;

        QuadBuf(boolean glyph) {
            this.glyph = glyph;
            int cap = glyph ? 64 : 4;
            this.xyuv = new float[cap * 4];
            this.argb = new int[cap];
        }

        void add(float x, float y, float u, float v, int color) {
            if (vertices == argb.length) {
                argb = Arrays.copyOf(argb, vertices * 2);
                xyuv = Arrays.copyOf(xyuv, vertices * 8);
            }
            int i = vertices++;
            int b = i * 4;
            xyuv[b] = x;
            xyuv[b + 1] = y;
            xyuv[b + 2] = u;
            xyuv[b + 3] = v;
            argb[i] = color;
        }

        @Override
        public void render(PoseStack.Pose pose, VertexConsumer buffer) {
            for (int i = 0; i < vertices; i++) {
                int b = i * 4;
                if (glyph) PanelQuads.glyph(buffer, pose, xyuv[b], xyuv[b + 1], xyuv[b + 2], xyuv[b + 3], argb[i]);
                else PanelQuads.sprite(buffer, pose, xyuv[b], xyuv[b + 1], xyuv[b + 2], xyuv[b + 3], argb[i]);
            }
        }
    }

    /** One layer under one transform and depth; sprites and glyphs are pre-transformed, so theirs is identity. */
    private record Run(PanelQuads.Layer layer, Matrix3x2f transform, QuadBuf quads, List<Write> writes, float z) {}

    private final SubmitSink sink;
    private final PoseStack pose;
    private final Font font;
    private final GuiTextures guiTextures;
    private final List<Run> runs = new ArrayList<>();
    private final Deque<float[]> clips = new ArrayDeque<>();
    private float[] transforms = new float[8 * 6];
    private int transformDepth;
    private float m00 = 1F, m01, m10, m11 = 1F, m20, m21;
    private float[] opacities = new float[8];
    private int opacityDepth;
    /** x0, y0, x1, y1 and, under a mask, its outline clockwise on screen. */
    private float[] clip;
    private float opacity = 1F;

    private float[] polyA = new float[12 * 4], polyB = new float[12 * 4];
    private int[] colorA = new int[12], colorB = new int[12];
    private final float[] glyphBuf = new float[16];
    private final int[] glyphColors = new int[4];
    private int glyphCorner;

    WorldPainter(SubmitSink sink, PoseStack pose, Font font, float width, float height, GuiTextures guiTextures) {
        this.sink = sink;
        this.pose = pose;
        this.font = font;
        this.guiTextures = guiTextures;
        this.clip = new float[]{0F, 0F, width, height};
    }

    /** Submits everything painted, from {@code order} up; returns the next free order. */
    int submit(int order) {
        for (int i = 0, n = runs.size(); i < n; i++) {
            Run run = runs.get(i);
            SubmitSink at = sink.order(order++);
            pose.pushPose();
            if (run.transform() != IDENTITY) pose.last().pose().mul(affine(run.transform()));
            if (run.z() != 0F) pose.translate(0F, 0F, run.z());
            QuadBuf quads = run.quads();
            if (quads != null) {
                PanelQuads.submit(at, pose, run.layer(), quads);
            } else {
                List<Write> writes = run.writes();
                PanelQuads.submit(at, pose, run.layer(), (p, buffer) -> {
                    for (int j = 0, m = writes.size(); j < m; j++) writes.get(j).write(p, buffer);
                });
            }
            pose.popPose();
        }
        runs.clear();
        return order;
    }

    private static Matrix4f affine(Matrix3x2f m) {
        return new Matrix4f(m.m00, m.m01, 0F, 0F, m.m10, m.m11, 0F, 0F, 0F, 0F, 1F, 0F, m.m20, m.m21, 0F, 1F);
    }

    private QuadBuf quadRun(PanelQuads.Layer layer, boolean glyph) {
        Run last = runs.isEmpty() ? null : runs.get(runs.size() - 1);
        if (last != null && last.quads() != null && last.quads().glyph == glyph && last.layer() == layer && last.z() == 0F) {
            return last.quads();
        }
        QuadBuf buf = new QuadBuf(glyph);
        runs.add(new Run(layer, IDENTITY, buf, null, 0F));
        return buf;
    }

    private List<Write> shapeRun(PanelQuads.Layer layer, Matrix3x2f under) {
        Run last = runs.isEmpty() ? null : runs.get(runs.size() - 1);
        if (last != null && last.writes() != null && last.layer() == layer && last.z() == 0F && last.transform().equals(under)) {
            return last.writes();
        }
        List<Write> writes = new ArrayList<>();
        runs.add(new Run(layer, under, null, writes, 0F));
        return writes;
    }

    /**
     * Writes the panel's depth over {@code (x0, y0)}-{@code (x1, y1)} without colour, last, so translucent geometry
     * behind it that the world draws afterwards (glass, water) stays hidden as it would behind any surface.
     */
    void seal(float x0, float y0, float x1, float y1) {
        QuadBuf buf = new QuadBuf(false);
        buf.add(x0, y0, 0F, 0F, -1);
        buf.add(x0, y1, 0F, 1F, -1);
        buf.add(x1, y1, 1F, 1F, -1);
        buf.add(x1, y0, 1F, 0F, -1);
        runs.add(new Run(PanelQuads.seal(WHITE), IDENTITY, buf, null, SEAL_DEPTH));
    }

    @Override
    public void fill(int x0, int y0, int x1, int y1, int argb) {
        int color = Colors.multiplyAlpha(argb, opacity);
        if (Colors.alpha(color) == 0 || x1 <= x0 || y1 <= y0) return;
        quad(PanelQuads.sprites(WHITE), x0, y0, x1, y1, 0F, 0F, 1F, 1F, color, color);
    }

    @Override
    public void gradient(int x0, int y0, int x1, int y1, int top, int bottom) {
        if (x1 <= x0 || y1 <= y0) return;
        quad(PanelQuads.sprites(WHITE), x0, y0, x1, y1, 0F, 0F, 1F, 1F, Colors.multiplyAlpha(top, opacity),
                Colors.multiplyAlpha(bottom, opacity));
    }

    @Override
    public void texture(String texture, int x, int y, int width, int height, float u, float v, float uw, float vh,
                        int texWidth, int texHeight, int tint) {
        if (width <= 0 || height <= 0) return;
        int color = Colors.multiplyAlpha(tint, opacity);
        quad(PanelQuads.sprites(texture), x, y, x + width, y + height, u / texWidth, v / texHeight, (u + uw) / texWidth,
                (v + vh) / texHeight, color, color);
    }

    @Override
    public void quad(float x0, float y0, float x1, float y1, float x2, float y2, float x3, float y3, int argb) {
        int color = Colors.multiplyAlpha(argb, opacity);
        if (Colors.alpha(color) == 0) return;
        emitClippedQuad(PanelQuads.sprites(WHITE), false,
                m00 * x0 + m10 * y0 + m20, m01 * x0 + m11 * y0 + m21, 0F, 0F, color,
                m00 * x1 + m10 * y1 + m20, m01 * x1 + m11 * y1 + m21, 0F, 0F, color,
                m00 * x2 + m10 * y2 + m20, m01 * x2 + m11 * y2 + m21, 0F, 0F, color,
                m00 * x3 + m10 * y3 + m20, m01 * x3 + m11 * y3 + m21, 0F, 0F, color);
    }

    @Override
    public void svg(String image, int x, int y, int width, int height, int tint) {
        int color = Colors.multiplyAlpha(tint, opacity);
        if (width <= 0 || height <= 0 || Colors.alpha(color) == 0) return;
        SvgTextures.Raster raster = SvgTextures.get(image, width * SVG_PIXELS, height * SVG_PIXELS);
        if (raster == null) return;
        float u = raster.inset(false), v = raster.inset(true);
        quad(PanelQuads.sprites(raster.texture()), x, y, x + width, y + height, u, v, 1F - u, 1F - v, color, color);
    }

    private void quad(PanelQuads.Layer layer, float x0, float y0, float x1, float y1, float u0, float v0, float u1,
                      float v1, int top, int bottom) {
        float ax = m00 * x0 + m10 * y0 + m20, ay = m01 * x0 + m11 * y0 + m21;
        float bx = m00 * x0 + m10 * y1 + m20, by = m01 * x0 + m11 * y1 + m21;
        float cx = m00 * x1 + m10 * y1 + m20, cy = m01 * x1 + m11 * y1 + m21;
        float dx = m00 * x1 + m10 * y0 + m20, dy = m01 * x1 + m11 * y0 + m21;
        emitClippedQuad(layer, false, ax, ay, u0, v0, top, bx, by, u0, v1, bottom,
                cx, cy, u1, v1, bottom, dx, dy, u1, v0, top);
    }

    /** Clips a four-corner polygon to {@link #clip} and writes it into the run buffer as quads. */
    private void emitClippedQuad(PanelQuads.Layer layer, boolean glyph,
                                 float ax, float ay, float au, float av, int ac,
                                 float bx, float by, float bu, float bv, int bc,
                                 float cx, float cy, float cu, float cv, int cc,
                                 float dx, float dy, float du, float dv, int dc) {
        float c0 = clip[0], c1 = clip[1], c2 = clip[2], c3 = clip[3];
        if (Math.max(Math.max(ax, bx), Math.max(cx, dx)) <= c0 || Math.min(Math.min(ax, bx), Math.min(cx, dx)) >= c2
                || Math.max(Math.max(ay, by), Math.max(cy, dy)) <= c1 || Math.min(Math.min(ay, by), Math.min(cy, dy)) >= c3) {
            return;
        }
        if (ax >= c0 && bx >= c0 && cx >= c0 && dx >= c0 && ax <= c2 && bx <= c2 && cx <= c2 && dx <= c2
                && ay >= c1 && by >= c1 && cy >= c1 && dy >= c1 && ay <= c3 && by <= c3 && cy <= c3 && dy <= c3
                && clip.length == 4) {
            QuadBuf buf = quadRun(layer, glyph);
            buf.add(ax, ay, au, av, ac);
            buf.add(bx, by, bu, bv, bc);
            buf.add(cx, cy, cu, cv, cc);
            buf.add(dx, dy, du, dv, dc);
            return;
        }
        polyA[0] = ax; polyA[1] = ay; polyA[2] = au; polyA[3] = av; colorA[0] = ac;
        polyA[4] = bx; polyA[5] = by; polyA[6] = bu; polyA[7] = bv; colorA[1] = bc;
        polyA[8] = cx; polyA[9] = cy; polyA[10] = cu; polyA[11] = cv; colorA[2] = cc;
        polyA[12] = dx; polyA[13] = dy; polyA[14] = du; polyA[15] = dv; colorA[3] = dc;
        float[] src = polyA, dst = polyB;
        int[] srcC = colorA, dstC = colorB;
        int count = 4;
        for (int edge = 0, edges = 2 + clip.length / 2; edge < edges && count >= 3; edge++) {
            int out = 0;
            for (int i = 0; i < count; i++) {
                int j = (i + 1) % count;
                int ia = i * 4, ib = j * 4;
                float da = inside(src[ia], src[ia + 1], edge, clip);
                float db = inside(src[ib], src[ib + 1], edge, clip);
                if (da >= 0F) {
                    int ob = out * 4;
                    dst[ob] = src[ia];
                    dst[ob + 1] = src[ia + 1];
                    dst[ob + 2] = src[ia + 2];
                    dst[ob + 3] = src[ia + 3];
                    dstC[out++] = srcC[i];
                }
                if ((da >= 0F) != (db >= 0F)) {
                    float t = da / (da - db);
                    int ob = out * 4;
                    dst[ob] = src[ia] + (src[ib] - src[ia]) * t;
                    dst[ob + 1] = src[ia + 1] + (src[ib + 1] - src[ia + 1]) * t;
                    dst[ob + 2] = src[ia + 2] + (src[ib + 2] - src[ia + 2]) * t;
                    dst[ob + 3] = src[ia + 3] + (src[ib + 3] - src[ia + 3]) * t;
                    dstC[out++] = Colors.lerp(srcC[i], srcC[j], t);
                }
            }
            float[] tmp = src; src = dst; dst = tmp;
            int[] tmpC = srcC; srcC = dstC; dstC = tmpC;
            count = out;
        }
        if (count < 3) return;
        QuadBuf buf = quadRun(layer, glyph);
        for (int i = 1; i + 1 < count; i += 2) {
            int d = Math.min(i + 2, count - 1);
            buf.add(src[0], src[1], src[2], src[3], srcC[0]);
            buf.add(src[i * 4], src[i * 4 + 1], src[i * 4 + 2], src[i * 4 + 3], srcC[i]);
            buf.add(src[(i + 1) * 4], src[(i + 1) * 4 + 1], src[(i + 1) * 4 + 2], src[(i + 1) * 4 + 3], srcC[i + 1]);
            buf.add(src[d * 4], src[d * 4 + 1], src[d * 4 + 2], src[d * 4 + 3], srcC[d]);
        }
    }

    @Override
    public void roundedRect(float x0, float y0, float x1, float y1, float[] radii, int top, int bottom, float strokeWidth,
                            int strokeColor) {
        int t = Colors.multiplyAlpha(top, opacity), b = Colors.multiplyAlpha(bottom, opacity);
        int s = Colors.multiplyAlpha(strokeColor, opacity);
        shape((p, buffer, local) -> GuiShapes.world(buffer, p, x0, y0, x1, y1, radii, t, b, strokeWidth, s, local));
    }

    @Override
    public void line(float x0, float y0, float x1, float y1, float width, boolean round, int argb) {
        int color = Colors.multiplyAlpha(argb, opacity);
        shape((p, buffer, local) -> GuiShapes.worldLine(buffer, p, x0, y0, x1, y1, width, round, color, local));
    }

    @Override
    public void arc(float cx, float cy, float outer, float inner, float start, float sweep, int argb) {
        int color = Colors.multiplyAlpha(argb, opacity);
        shape((p, buffer, local) -> GuiShapes.worldArc(buffer, p, cx, cy, outer, inner, start, sweep, color, local));
    }

    /** Queues a distance-field shape under the current transform, given the clip in that transform's space. */
    private void shape(ShapeWrite write) {
        boolean id = m00 == 1F && m11 == 1F && m01 == 0F && m10 == 0F && m20 == 0F && m21 == 0F;
        Matrix3x2f under = id ? IDENTITY : new Matrix3x2f(m00, m01, m10, m11, m20, m21);
        float[] local = id ? clip : inverse(clip, under);
        shapeRun(PanelQuads.shapes(), under).add((p, buffer) -> write.write(p, buffer, local));
    }

    /** Below alpha 4 vanilla's legacy text rule would draw the text opaque, so faded-out text is skipped instead. */
    @Override
    public void text(TextLine line, int x, int y, int argb, boolean shadow) {
        int color = Colors.multiplyAlpha(argb, opacity);
        if (Colors.alpha(color) < 4) return;
        glyphCorner = 0;
        TextQuads.visit(font, ((FontLine) line).text(), x, y, color, shadow, false,
                (texture, intensity, px, py, pz, pu, pv, c) -> {
                    int k = glyphCorner++;
                    int b = k * 4;
                    glyphBuf[b] = m00 * px + m10 * py + m20;
                    glyphBuf[b + 1] = m01 * px + m11 * py + m21;
                    glyphBuf[b + 2] = pu;
                    glyphBuf[b + 3] = pv;
                    glyphColors[k] = c;
                    if (glyphCorner < 4) return;
                    glyphCorner = 0;
                    if (texture == null) return;
                    emitClippedQuad(PanelQuads.glyphs(texture, intensity), true,
                            glyphBuf[0], glyphBuf[1], glyphBuf[2], glyphBuf[3], glyphColors[0],
                            glyphBuf[4], glyphBuf[5], glyphBuf[6], glyphBuf[7], glyphColors[1],
                            glyphBuf[8], glyphBuf[9], glyphBuf[10], glyphBuf[11], glyphColors[2],
                            glyphBuf[12], glyphBuf[13], glyphBuf[14], glyphBuf[15], glyphColors[3]);
                });
    }

    @Override
    public void item(ItemStack stack, int x, int y, boolean decorations) {
        gui(x, y, 16, 16, (graphics, font, gx, gy, w, h) -> {
            GuiDraw.item(graphics, stack, gx, gy);
            if (decorations) GuiDraw.itemDecorations(graphics, font, stack, gx, gy);
        });
    }

    @Override
    public void gui(int x, int y, int width, int height, Canvas.Drawing drawing) {
        if (width <= 0 || height <= 0) return;
        String texture = guiTextures.draw(width, height, drawing);
        // A render target's rows run bottom to top.
        if (texture != null) {
            quad(PanelQuads.sprites(texture), x, y, x + width, y + height, 0F, 1F, 1F, 0F, 0xFFFFFFFF, 0xFFFFFFFF);
        }
    }

    @Override
    public void pushClip(int x0, int y0, int x1, int y1) {
        clips.push(clip);
        float ax = m00 * x0 + m10 * y0 + m20, ay = m01 * x0 + m11 * y0 + m21;
        float bx = m00 * x1 + m10 * y1 + m20, by = m01 * x1 + m11 * y1 + m21;
        float[] outer = clip;
        clip = outer.clone();
        clip[0] = Math.max(outer[0], Math.min(ax, bx));
        clip[1] = Math.max(outer[1], Math.min(ay, by));
        clip[2] = Math.min(outer[2], Math.max(ax, bx));
        clip[3] = Math.min(outer[3], Math.max(ay, by));
    }

    @Override
    public void pushMask(float x0, float y0, float x1, float y1, float[] radii) {
        if (x1 <= x0 || y1 <= y0) {
            pushClip(0, 0, 0, 0);
            return;
        }
        clips.push(clip);
        float[] masked = new float[4 + 8 * (CORNER_PIECES + 1)];
        float left = Float.POSITIVE_INFINITY, top = left, right = Float.NEGATIVE_INFINITY, bottom = right;
        float most = Math.min(x1 - x0, y1 - y0) / 2F;
        int at = 4;
        for (int corner = 0; corner < 4; corner++) {
            float r = Math.max(0F, Math.min(most, radii[corner]));
            float cx = corner == 0 || corner == 3 ? x0 + r : x1 - r, cy = corner < 2 ? y0 + r : y1 - r;
            for (int i = 0; i <= CORNER_PIECES; i++) {
                double a = Math.PI * (1D + (corner + (double) i / CORNER_PIECES) / 2D);
                float x = cx + (float) Math.cos(a) * r, y = cy + (float) Math.sin(a) * r;
                float px = m00 * x + m10 * y + m20, py = m01 * x + m11 * y + m21;
                masked[at++] = px;
                masked[at++] = py;
                left = Math.min(left, px);
                top = Math.min(top, py);
                right = Math.max(right, px);
                bottom = Math.max(bottom, py);
            }
        }
        masked[0] = Math.max(clip[0], left);
        masked[1] = Math.max(clip[1], top);
        masked[2] = Math.min(clip[2], right);
        masked[3] = Math.min(clip[3], bottom);
        clip = masked;
        int corners = 8 + masked.length / 2;
        if (colorA.length < corners) {
            polyA = new float[corners * 4];
            polyB = new float[corners * 4];
            colorA = new int[corners];
            colorB = new int[corners];
        }
    }

    @Override
    public void popMask() {
        popClip();
    }

    @Override
    public void popClip() {
        clip = clips.pop();
    }

    @Override
    public void pushTransform(float translateX, float translateY, float scale, float rotation, float pivotX, float pivotY) {
        int base = transformDepth * 6;
        if (base + 6 > transforms.length) transforms = Arrays.copyOf(transforms, transforms.length * 2);
        transforms[base] = m00;
        transforms[base + 1] = m01;
        transforms[base + 2] = m10;
        transforms[base + 3] = m11;
        transforms[base + 4] = m20;
        transforms[base + 5] = m21;
        transformDepth++;
        float tx = translateX + pivotX, ty = translateY + pivotY;
        float c = (float) Math.cos(rotation) * scale, s = (float) Math.sin(rotation) * scale;
        float pm20 = m00 * tx + m10 * ty + m20;
        float pm21 = m01 * tx + m11 * ty + m21;
        float n00 = m00 * c + m10 * s;
        float n01 = m01 * c + m11 * s;
        float n10 = m10 * c - m00 * s;
        float n11 = m11 * c - m01 * s;
        m00 = n00;
        m01 = n01;
        m10 = n10;
        m11 = n11;
        m20 = pm20 - n00 * pivotX - n10 * pivotY;
        m21 = pm21 - n01 * pivotX - n11 * pivotY;
    }

    @Override
    public void popTransform() {
        int base = --transformDepth * 6;
        m00 = transforms[base];
        m01 = transforms[base + 1];
        m10 = transforms[base + 2];
        m11 = transforms[base + 3];
        m20 = transforms[base + 4];
        m21 = transforms[base + 5];
    }

    @Override
    public void pushOpacity(float factor) {
        if (opacityDepth == opacities.length) opacities = Arrays.copyOf(opacities, opacityDepth * 2);
        opacities[opacityDepth++] = opacity;
        opacity *= factor;
    }

    @Override
    public void popOpacity() {
        opacity = opacities[--opacityDepth];
    }

    /** Signed distance inside one clip edge: 0 left, 1 top, 2 right, 3 bottom, then the mask's outline. */
    private static float inside(float x, float y, int edge, float[] clip) {
        return switch (edge) {
            case 0 -> x - clip[0];
            case 1 -> y - clip[1];
            case 2 -> clip[2] - x;
            case 3 -> clip[3] - y;
            default -> {
                int a = edge * 2 - 4, b = a + 2 == clip.length ? 4 : a + 2;
                yield (clip[b] - clip[a]) * (y - clip[a + 1]) - (clip[b + 1] - clip[a + 1]) * (x - clip[a]);
            }
        };
    }

    /** The clip as a rectangle in the space under {@code m}: exact without rotation, its bounds with it. */
    private static float[] inverse(float[] clip, Matrix3x2f m) {
        Matrix3x2f inv = new Matrix3x2f(m).invert();
        float x0 = Float.POSITIVE_INFINITY, y0 = Float.POSITIVE_INFINITY, x1 = Float.NEGATIVE_INFINITY, y1 = Float.NEGATIVE_INFINITY;
        for (int corner = 0; corner < 4; corner++) {
            float cx = corner % 2 == 0 ? clip[0] : clip[2], cy = corner < 2 ? clip[1] : clip[3];
            float px = inv.m00 * cx + inv.m10 * cy + inv.m20;
            float py = inv.m01 * cx + inv.m11 * cy + inv.m21;
            if (px < x0) x0 = px;
            if (py < y0) y0 = py;
            if (px > x1) x1 = px;
            if (py > y1) y1 = py;
        }
        float[] out = clip.clone();
        out[0] = x0;
        out[1] = y0;
        out[2] = x1;
        out[3] = y1;
        for (int i = 4; i < clip.length; i += 2) {
            out[i] = inv.m00 * clip[i] + inv.m10 * clip[i + 1] + inv.m20;
            out[i + 1] = inv.m01 * clip[i] + inv.m11 * clip[i + 1] + inv.m21;
        }
        return out;
    }
}
