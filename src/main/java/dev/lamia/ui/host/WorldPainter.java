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
import java.util.Deque;
import java.util.List;
import net.minecraft.client.gui.Font;
import net.minecraft.world.item.ItemStack;
import org.joml.Matrix3x2f;
import org.joml.Matrix4f;
import org.joml.Vector2f;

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

    record Vertex(float x, float y, float u, float v, int argb) {}

    private interface Write {
        void write(PoseStack.Pose pose, VertexConsumer buffer);
    }

    private interface ShapeWrite {
        void write(PoseStack.Pose pose, VertexConsumer buffer, float[] clip);
    }

    /** One layer under one transform and depth; sprites and glyphs are pre-transformed, so theirs is identity. */
    private record Run(PanelQuads.Layer layer, Matrix3x2f transform, List<Write> writes, float z) {}

    private final SubmitSink sink;
    private final PoseStack pose;
    private final Font font;
    private final GuiTextures guiTextures;
    private final List<Run> runs = new ArrayList<>();
    private final Deque<Matrix3x2f> transforms = new ArrayDeque<>();
    private final Deque<float[]> clips = new ArrayDeque<>();
    private final Deque<Float> opacities = new ArrayDeque<>();
    private Matrix3x2f transform = new Matrix3x2f();
    private float[] clip;
    private float opacity = 1F;

    WorldPainter(SubmitSink sink, PoseStack pose, Font font, float width, float height, GuiTextures guiTextures) {
        this.sink = sink;
        this.pose = pose;
        this.font = font;
        this.guiTextures = guiTextures;
        this.clip = new float[]{0F, 0F, width, height};
    }

    /** Submits everything painted, from {@code order} up; returns the next free order. */
    int submit(int order) {
        for (Run run : runs) {
            SubmitSink at = sink.order(order++);
            pose.pushPose();
            pose.last().pose().mul(affine(run.transform()));
            if (run.z() != 0F) pose.translate(0F, 0F, run.z());
            List<Write> writes = run.writes();
            PanelQuads.submit(at, pose, run.layer(), (p, buffer) -> {
                for (Write write : writes) write.write(p, buffer);
            });
            pose.popPose();
        }
        runs.clear();
        return order;
    }

    private static Matrix4f affine(Matrix3x2f m) {
        return new Matrix4f(m.m00, m.m01, 0F, 0F, m.m10, m.m11, 0F, 0F, 0F, 0F, 1F, 0F, m.m20, m.m21, 0F, 1F);
    }

    private List<Write> run(PanelQuads.Layer layer, Matrix3x2f under) {
        Run last = runs.isEmpty() ? null : runs.get(runs.size() - 1);
        if (last != null && last.layer() == layer && last.z() == 0F && last.transform().equals(under)) return last.writes();
        Run run = new Run(layer, under, new ArrayList<>(), 0F);
        runs.add(run);
        return run.writes();
    }

    /**
     * Writes the panel's depth over {@code (x0, y0)}-{@code (x1, y1)} without colour, last, so translucent geometry
     * behind it that the world draws afterwards (glass, water) stays hidden as it would behind any surface.
     */
    void seal(float x0, float y0, float x1, float y1) {
        List<Vertex> corners = List.of(new Vertex(x0, y0, 0F, 0F, -1), new Vertex(x0, y1, 0F, 1F, -1),
                new Vertex(x1, y1, 1F, 1F, -1), new Vertex(x1, y0, 1F, 0F, -1));
        runs.add(new Run(PanelQuads.seal(WHITE), IDENTITY, new ArrayList<>(), SEAL_DEPTH));
        runs.get(runs.size() - 1).writes().add((p, buffer) -> {
            for (Vertex v : corners) PanelQuads.sprite(buffer, p, v.x(), v.y(), v.u(), v.v(), v.argb());
        });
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

    private void quad(PanelQuads.Layer layer, float x0, float y0, float x1, float y1, float u0, float v0, float u1,
                      float v1, int top, int bottom) {
        polygon(layer, false, List.of(at(x0, y0, u0, v0, top), at(x0, y1, u0, v1, bottom), at(x1, y1, u1, v1, bottom),
                at(x1, y0, u1, v0, top)));
    }

    private Vertex at(float x, float y, float u, float v, int argb) {
        Vector2f p = transform.transformPosition(x, y, new Vector2f());
        return new Vertex(p.x, p.y, u, v, argb);
    }

    /** Cuts the polygon to the clip and writes it as quads: four corners as they are, more as a fan. */
    private void polygon(PanelQuads.Layer layer, boolean glyph, List<Vertex> corners) {
        List<Vertex> cut = cut(corners, clip);
        if (cut.size() < 3) return;
        run(layer, IDENTITY).add((p, buffer) -> {
            for (int i = 1; i + 1 < cut.size(); i += 2) {
                Vertex d = cut.get(Math.min(i + 2, cut.size() - 1));
                for (Vertex v : new Vertex[]{cut.get(0), cut.get(i), cut.get(i + 1), d}) {
                    if (glyph) PanelQuads.glyph(buffer, p, v.x(), v.y(), v.u(), v.v(), v.argb());
                    else PanelQuads.sprite(buffer, p, v.x(), v.y(), v.u(), v.v(), v.argb());
                }
            }
        });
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
        Matrix3x2f under = new Matrix3x2f(transform);
        float[] local = inverse(clip, under);
        run(PanelQuads.shapes(), under).add((p, buffer) -> write.write(p, buffer, local));
    }

    /** Below alpha 4 vanilla's legacy text rule would draw the text opaque, so faded-out text is skipped instead. */
    @Override
    public void text(TextLine line, int x, int y, int argb, boolean shadow) {
        int color = Colors.multiplyAlpha(argb, opacity);
        if (Colors.alpha(color) < 4) return;
        for (TextQuads.Quad q : TextQuads.of(font, ((FontLine) line).text(), x, y, color, shadow)) {
            List<Vertex> corners = new ArrayList<>(4);
            for (int i = 0; i < 4; i++) corners.add(at(q.x()[i], q.y()[i], q.u()[i], q.v()[i], q.argb()[i]));
            polygon(PanelQuads.glyphs(q.texture(), q.intensity()), true, corners);
        }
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
        Vector2f a = transform.transformPosition(x0, y0, new Vector2f());
        Vector2f b = transform.transformPosition(x1, y1, new Vector2f());
        clip = new float[]{Math.max(clip[0], Math.min(a.x, b.x)), Math.max(clip[1], Math.min(a.y, b.y)),
                Math.min(clip[2], Math.max(a.x, b.x)), Math.min(clip[3], Math.max(a.y, b.y))};
    }

    @Override
    public void popClip() {
        clip = clips.pop();
    }

    @Override
    public void pushTransform(float translateX, float translateY, float scale, float rotation, float pivotX, float pivotY) {
        transforms.push(transform);
        transform = new Matrix3x2f(transform).translate(translateX + pivotX, translateY + pivotY).rotate(rotation)
                .scale(scale).translate(-pivotX, -pivotY);
    }

    @Override
    public void popTransform() {
        transform = transforms.pop();
    }

    @Override
    public void pushOpacity(float factor) {
        opacities.push(opacity);
        opacity *= factor;
    }

    @Override
    public void popOpacity() {
        opacity = opacities.pop();
    }

    /** Sutherland-Hodgman against the four edges of {@code clip} (x0, y0, x1, y1), interpolating every attribute. */
    static List<Vertex> cut(List<Vertex> polygon, float[] clip) {
        List<Vertex> out = polygon;
        for (int edge = 0; edge < 4 && out.size() >= 3; edge++) {
            List<Vertex> next = new ArrayList<>(out.size() + 2);
            for (int i = 0; i < out.size(); i++) {
                Vertex a = out.get(i), b = out.get((i + 1) % out.size());
                float da = inside(a, edge, clip), db = inside(b, edge, clip);
                if (da >= 0F) next.add(a);
                if ((da >= 0F) != (db >= 0F)) next.add(lerp(a, b, da / (da - db)));
            }
            out = next;
        }
        return out;
    }

    /** Signed distance inside one clip edge: 0 left, 1 top, 2 right, 3 bottom. */
    private static float inside(Vertex v, int edge, float[] clip) {
        return switch (edge) {
            case 0 -> v.x() - clip[0];
            case 1 -> v.y() - clip[1];
            case 2 -> clip[2] - v.x();
            default -> clip[3] - v.y();
        };
    }

    private static Vertex lerp(Vertex a, Vertex b, float t) {
        return new Vertex(a.x() + (b.x() - a.x()) * t, a.y() + (b.y() - a.y()) * t, a.u() + (b.u() - a.u()) * t,
                a.v() + (b.v() - a.v()) * t, Colors.lerp(a.argb(), b.argb(), t));
    }

    /** The clip as a rectangle in the space under {@code m}: exact without rotation, its bounds with it. */
    private static float[] inverse(float[] clip, Matrix3x2f m) {
        Matrix3x2f inverse = new Matrix3x2f(m).invert();
        float x0 = Float.POSITIVE_INFINITY, y0 = Float.POSITIVE_INFINITY, x1 = Float.NEGATIVE_INFINITY, y1 = Float.NEGATIVE_INFINITY;
        for (int corner = 0; corner < 4; corner++) {
            Vector2f p = inverse.transformPosition(corner % 2 == 0 ? clip[0] : clip[2], corner < 2 ? clip[1] : clip[3], new Vector2f());
            x0 = Math.min(x0, p.x);
            y0 = Math.min(y0, p.y);
            x1 = Math.max(x1, p.x);
            y1 = Math.max(y1, p.y);
        }
        return new float[]{x0, y0, x1, y1};
    }
}
