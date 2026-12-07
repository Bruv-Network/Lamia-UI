package dev.lamia.ui.host;

import com.mojang.blaze3d.vertex.PoseStack;
import dev.golem.core.render.CameraInfo;
import dev.golem.core.render.OffscreenGui;
import dev.golem.core.render.SubmitSink;
import dev.lamia.ui.engine.Element;
import dev.lamia.ui.engine.Ui;
import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix4f;

/**
 * A Lamia tree on a flat panel in the world, such as a machine's front: drawn by {@link WorldPainter} from a block
 * entity's renderer, crisp at any distance, and pointed at with the crosshair (the use key clicks, the wheel scrolls).
 * Canvases and scenes draw into textures through Golem Core's {@code OffscreenGui}, a frame behind the rest.
 * Place it once, submit it every frame the block renders, and close it when its block entity goes. The whole
 * rectangle hides what is behind it, transparent parts included.
 */
public final class WorldPanel implements Crosshair.Target {

    /** How far in front of the surface it was placed on the panel floats, in blocks. */
    private static final double LIFT = 1D / 512D;
    /** Farthest the crosshair reaches a panel, in blocks. */
    private static final double REACH = 8D;

    private final Ui ui;
    private final int width, height;
    private final String key = "lamiaui/" + Integer.toHexString(System.identityHashCode(this));
    /** Canvas and scene drawings this frame, in paint order: their texture's key. */
    private int guiDrawings;
    private final GuiTextures guiTextures = (w, h, drawing) -> OffscreenGui.draw(key + "/" + guiDrawings++, w, h,
            graphics -> drawing.draw(graphics, Minecraft.getInstance().font, 0, 0, w, h));
    private Vec3 origin = Vec3.ZERO, right = new Vec3(1, 0, 0), down = new Vec3(0, -1, 0);
    private long lastSubmit;

    public WorldPanel(Element root, int width, int height) {
        this.ui = new Ui(root);
        this.width = width;
        this.height = height;
        ui.resize(width, height);
        Crosshair.add(this);
    }

    public WorldPanel stylesheet(String id) {
        ui.stylesheet(id);
        return this;
    }

    @Override
    public Ui ui() {
        return ui;
    }

    /**
     * Puts the panel's top-left corner at {@code origin}, its +X along {@code right} and its +Y along {@code down},
     * each a vector one panel pixel long in the world.
     */
    public WorldPanel place(Vec3 origin, Vec3 right, Vec3 down) {
        this.origin = origin;
        this.right = right;
        this.down = down;
        return this;
    }

    /** Centres the panel on {@code face} of the block at {@code pos}, {@code pixelsPerBlock} to a block, upright. */
    public WorldPanel onFace(BlockPos pos, Direction face, float pixelsPerBlock) {
        double px = 1D / pixelsPerBlock;
        Direction across = face.getAxis() == Direction.Axis.Y ? Direction.EAST : face.getCounterClockWise();
        Vec3 r = step(across).scale(px);
        Vec3 d = face.getAxis() == Direction.Axis.Y ? new Vec3(0, 0, face == Direction.UP ? 1 : -1).scale(px)
                : new Vec3(0, -px, 0);
        Vec3 normal = step(face);
        Vec3 centre = Vec3.atCenterOf(pos).add(normal.scale(0.5D + LIFT));
        return place(centre.subtract(r.scale(width / 2D)).subtract(d.scale(height / 2D)), r, d);
    }

    private static Vec3 step(Direction direction) {
        return new Vec3(direction.getStepX(), direction.getStepY(), direction.getStepZ());
    }

    /** Draws the panel from a renderer whose {@code pose} is at {@code blockPos}; once per frame. */
    public void submit(PoseStack pose, SubmitSink sink, BlockPos blockPos) {
        if (!ui.isOpen()) return;
        lastSubmit = System.nanoTime();
        guiDrawings = 0;
        ui.update();
        Vec3 at = origin.subtract(Vec3.atLowerCornerOf(blockPos));
        pose.pushPose();
        pose.last().pose().mul(new Matrix4f(
                (float) right.x, (float) right.y, (float) right.z, 0F,
                (float) down.x, (float) down.y, (float) down.z, 0F,
                (float) normal().x, (float) normal().y, (float) normal().z, 0F,
                (float) at.x, (float) at.y, (float) at.z, 1F));
        WorldPainter painter = new WorldPainter(sink, pose, Minecraft.getInstance().font, width, height, guiTextures);
        ui.paintTree(painter);
        ui.paintLayers(painter);
        painter.seal(0F, 0F, width, height);
        painter.submit(order());
        pose.popPose();
    }

    /** One panel pixel along +Z, into the panel: away from the side it is read from. */
    private Vec3 normal() {
        return right.cross(down).normalize().scale(right.length());
    }

    /** Farther panels draw first, so a nearer one covers them; 4096 runs each before ranges meet. */
    private int order() {
        Vec3 eye = CameraInfo.current().pos;
        double distance = Math.min(64D, eye.distanceTo(origin));
        return 1 + (int) ((64D - distance) * 16D) * 4096;
    }

    /** Where the panel pixel {@code (x, y)} is in the world. */
    public Vec3 worldPoint(float x, float y) {
        return origin.add(right.scale(x)).add(down.scale(y));
    }

    public void close() {
        ui.close();
        Crosshair.remove(this);
    }

    @Override
    public Crosshair.Hit hit(Minecraft minecraft) {
        if (System.nanoTime() - lastSubmit > 200_000_000L || minecraft.player == null) return null;
        Vec3 eye = minecraft.player.getEyePosition(1F), look = minecraft.player.getViewVector(1F);
        Vec3 normal = right.cross(down);
        double facing = look.dot(normal);
        if (facing <= 0D) return null;
        double t = origin.subtract(eye).dot(normal) / facing;
        if (t < 0D || t > REACH) return null;
        HitResult blocked = minecraft.hitResult;
        if (blocked != null && blocked.getType() != HitResult.Type.MISS && blocked.getLocation().distanceTo(eye) < t - 1.0E-3) {
            return null;
        }
        Vec3 offset = eye.add(look.scale(t)).subtract(origin);
        double x = offset.dot(right) / right.lengthSqr(), y = offset.dot(down) / down.lengthSqr();
        if (x < 0D || y < 0D || x >= width || y >= height) return null;
        return new Crosshair.Hit((float) x, (float) y, t);
    }
}
