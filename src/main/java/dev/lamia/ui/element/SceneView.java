package dev.lamia.ui.element;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import dev.golem.core.gui.GuiScenes;
import dev.golem.core.render.CompatBlockEntityRenderState;
import dev.golem.core.render.Jars;
import dev.golem.core.render.Poses;
import dev.golem.core.render.WorldInAJar;
import dev.lamia.ui.engine.Element;
import dev.lamia.ui.engine.EventType;
import dev.lamia.ui.engine.Observable;
import dev.lamia.ui.engine.PointerEvent;
import dev.lamia.ui.host.ClientPainter;
import dev.lamia.ui.host.Tooltips;
import dev.lamia.ui.paint.Painter;
import dev.lamia.ui.style.PseudoState;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Consumer;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;
import net.minecraft.world.level.EmptyBlockGetter;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix4f;
import org.joml.Vector3f;

/**
 * An orbitable 3D view of a few blocks: dragging turns the camera (yaw and pitch, in degrees), the wheel zooms, and
 * the block under the pointer is {@link #hovered()}, named in the tooltip; a click reports it to {@link #onPick}.
 * Blocks draw through Golem Core's world in a jar, so neighbouring faces cull and tints come from its biome colours;
 * live block entities from the client level draw with their own renderers.
 *
 * <p>At most four scenes show per frame on 1.21.11 and later. The scene is drawn at the element's place on screen,
 * clipped to the clip in force; an ancestor's transform does not move it.
 */
public class SceneView extends Element {

    /** The block under the pointer and the face it entered by. */
    public record Pick(BlockPos pos, Direction face) {}

    /** Plains grass, foliage and water, for a scene not cut from a level. */
    private static final int GRASS = 0x91BD59, FOLIAGE = 0x77AB2F, WATER = 0x3F76E4;
    private static final float DEGREES_PER_PIXEL = 0.8F, ZOOM_STEP = 1.1F;

    private final WorldInAJar jar;
    private final BlockPos origin;
    private final Map<BlockPos, BlockState> blocks;
    private final Map<BlockPos, BlockEntity> blockEntities = new LinkedHashMap<>();
    private final Observable<Pick> hovered = Observable.of(null);
    private Consumer<Pick> onPick = pick -> {};
    private float yaw = -135F, pitch = 25F, zoom = 1F;
    private boolean dragged;

    /** A fixed set of block states, positions in any frame; they are centred in the view. */
    public SceneView(Map<BlockPos, BlockState> states) {
        super("scene");
        BlockPos min = null, max = null;
        for (BlockPos pos : states.keySet()) {
            min = min == null ? pos : new BlockPos(Math.min(min.getX(), pos.getX()), Math.min(min.getY(), pos.getY()), Math.min(min.getZ(), pos.getZ()));
            max = max == null ? pos : new BlockPos(Math.max(max.getX(), pos.getX()), Math.max(max.getY(), pos.getY()), Math.max(max.getZ(), pos.getZ()));
        }
        if (min == null) min = max = BlockPos.ZERO;
        origin = min;
        blocks = Map.copyOf(states);
        jar = new WorldInAJar(max.getX() - min.getX() + 1, max.getY() - min.getY() + 1, max.getZ() - min.getZ() + 1);
        jar.tint(GRASS, FOLIAGE, WATER);
        jar.setLight(15, 15);
        for (Map.Entry<BlockPos, BlockState> entry : states.entrySet()) {
            BlockPos at = entry.getKey().subtract(origin);
            jar.setBlock(at.getX(), at.getY(), at.getZ(), entry.getValue());
        }
        Tooltips.set(this, () -> {
            Pick pick = hovered.get();
            return pick == null ? List.of() : List.of(blocks.get(pick.pos()).getBlock().getName());
        });
        on(EventType.POINTER_DOWN, (PointerEvent e) -> {
            dragged = false;
            e.consume();
        });
        on(EventType.DRAG, (PointerEvent e) -> {
            if (e.button() != 0) return;
            dragged = true;
            yaw += e.dx() * DEGREES_PER_PIXEL;
            pitch = Math.max(-90F, Math.min(90F, pitch + e.dy() * DEGREES_PER_PIXEL));
            e.consume();
        });
        onClick(() -> {
            if (!dragged && hovered.get() != null) onPick.accept(hovered.get());
        });
        on(EventType.SCROLL, e -> {
            zoom = Math.max(0.25F, Math.min(4F, zoom * (float) Math.pow(ZOOM_STEP, e.dy())));
            e.consume();
        });
        on(EventType.LEAVE, e -> hovered.set(null));
    }

    /** The blocks between two corners of the client level, with their block entities, light and biome tint. */
    public static SceneView of(ClientLevel level, BlockPos from, BlockPos to) {
        Map<BlockPos, BlockState> states = new HashMap<>();
        for (BlockPos pos : BlockPos.betweenClosed(from, to)) {
            BlockState state = level.getBlockState(pos);
            if (!state.isAir()) states.put(pos.immutable(), state);
        }
        SceneView view = new SceneView(states);
        view.jar.sampleFrom(level, from);
        // The corner is often inside a solid block, whose light is 0; the view stays lit, keeping the biome tints.
        view.jar.setLight(15, 15);
        for (BlockPos pos : states.keySet()) {
            BlockEntity entity = level.getBlockEntity(pos);
            if (entity != null) view.blockEntities.put(pos, entity);
        }
        return view;
    }

    public Observable<Pick> hovered() {
        return hovered;
    }

    public SceneView onPick(Consumer<Pick> onPick) {
        this.onPick = onPick;
        return this;
    }

    public SceneView camera(float yaw, float pitch, float zoom) {
        this.yaw = yaw;
        this.pitch = Math.max(-90F, Math.min(90F, pitch));
        this.zoom = zoom;
        return this;
    }

    public float yaw() {
        return yaw;
    }

    public float pitch() {
        return pitch;
    }

    public float zoom() {
        return zoom;
    }

    @Override
    protected void paintContent(Painter painter, int x, int y, int width, int height) {
        if (!(painter instanceof ClientPainter client) || width <= 0 || height <= 0) return;
        float scale = scale(width, height);
        hovered.set(pick(camera(scale), x, y, width, height));
        client.gui(x, y, width, height, (graphics, font, gx, gy, gw, gh) -> GuiScenes.draw(graphics, gx, gy, gx + gw, gy + gh, (pose, sink, view) -> {
            pose.pushPose();
            pose.scale(scale, -scale, scale);
            Poses.rotate(pose, Axis.XP.rotationDegrees(pitch));
            Poses.rotate(pose, Axis.YP.rotationDegrees(yaw));
            pose.translate(-jar.sizeX / 2F, -jar.sizeY / 2F, -jar.sizeZ / 2F);
            Jars.submit(jar, pose, sink);
            for (Map.Entry<BlockPos, BlockEntity> entry : blockEntities.entrySet()) {
                if (entry.getValue().isRemoved()) continue;
                CompatBlockEntityRenderState state = new CompatBlockEntityRenderState();
                state.extract(entry.getValue(), 1F);
                if (state.isEmpty()) continue;
                BlockPos at = entry.getKey().subtract(origin);
                pose.pushPose();
                pose.translate(at.getX(), at.getY(), at.getZ());
                sink.submitBlockEntity(pose, state);
                pose.popPose();
            }
            pose.popPose();
        }));
    }

    /**
     * Scales the scene to fit any turn of it in the box, flips world +Y up, turns it and centres it. The depth stays
     * within what every node's GUI scene can hold: 250 pixels, or 1000 over the GUI scale.
     */
    private float scale(int width, int height) {
        float radius = (float) Math.sqrt(jar.sizeX * jar.sizeX + jar.sizeY * jar.sizeY + jar.sizeZ * jar.sizeZ) / 2F;
        double guiScale = Minecraft.getInstance().getWindow().getGuiScale();
        float depth = (float) Math.min(250D, 1000D / Math.max(1D, guiScale));
        return Math.min(Math.min(width, height) / (2F * radius) * zoom, depth / radius);
    }

    /** The scene pose of {@link #paintContent} as one matrix, for picking. */
    private Matrix4f camera(float scale) {
        return new Matrix4f().scale(scale, -scale, scale)
                .rotate(Axis.XP.rotationDegrees(pitch)).rotate(Axis.YP.rotationDegrees(yaw))
                .translate(-jar.sizeX / 2F, -jar.sizeY / 2F, -jar.sizeZ / 2F);
    }

    /** An orthographic ray through the pointer, inverted through the camera, against each block's shape. */
    private Pick pick(Matrix4f camera, int x, int y, int width, int height) {
        if (!isHovered() || ui() == null) return null;
        float px = ui().input().pointerX() - (x + width / 2F), py = ui().input().pointerY() - (y + height / 2F);
        Matrix4f inverse = new Matrix4f(camera).invert();
        Vector3f near = inverse.transformPosition(px, py, 2000F, new Vector3f());
        Vector3f far = inverse.transformPosition(px, py, -2000F, new Vector3f());
        Vec3 from = new Vec3(near.x() + origin.getX(), near.y() + origin.getY(), near.z() + origin.getZ());
        Vec3 to = new Vec3(far.x() + origin.getX(), far.y() + origin.getY(), far.z() + origin.getZ());
        Pick best = null;
        double bestDistance = Double.MAX_VALUE;
        for (Map.Entry<BlockPos, BlockState> entry : blocks.entrySet()) {
            BlockHitResult hit = entry.getValue().getShape(EmptyBlockGetter.INSTANCE, entry.getKey()).clip(from, to, entry.getKey());
            if (hit == null || hit.getType() == HitResult.Type.MISS) continue;
            double distance = hit.getLocation().distanceToSqr(from);
            if (distance < bestDistance) {
                bestDistance = distance;
                best = new Pick(entry.getKey(), hit.getDirection());
            }
        }
        return best;
    }

    private boolean isHovered() {
        return hasState(PseudoState.HOVER);
    }
}
