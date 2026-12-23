package dev.lamia.ui.gametest;

import com.mojang.blaze3d.vertex.PoseStack;
import dev.golem.core.gui.GuiDraw;
import dev.golem.core.render.CameraInfo;
import dev.golem.core.render.CompatBER;
import dev.golem.core.render.CompatRenderState;
import dev.golem.core.render.SubmitSink;
import dev.lamia.ui.element.Button;
import dev.lamia.ui.element.Canvas;
import dev.lamia.ui.element.ItemView;
import dev.lamia.ui.element.Label;
import dev.lamia.ui.element.ListView;
import dev.lamia.ui.element.SceneView;
import dev.lamia.ui.engine.Element;
import dev.lamia.ui.engine.Observable;
import dev.lamia.ui.host.WorldPanel;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;

/**
 * A Lamia panel on the north face of every demo machine: a button and its count, an item, rounded shapes, a list
 * longer than its box, a canvas, a dial and a 3D scene, so world drawing, clipping and crosshair input can be checked.
 */
final class DemoPanel {

    static final int WIDTH = 160, HEIGHT = 126;
    static final float PIXELS_PER_BLOCK = 128F;
    private static final Map<BlockPos, DemoPanel> PANELS = new HashMap<>();

    final WorldPanel panel;
    final Observable<Integer> presses = Observable.of(0);
    final ListView<String> list;

    private DemoPanel(BlockPos pos) {
        Label count = new Label("").bindText(presses.map(n -> Component.literal("Pressed " + n)));
        Button press = new Button("Count", () -> presses.set(presses.get() + 1)).id("count");
        List<String> rows = new ArrayList<>();
        for (int i = 1; i <= 30; i++) rows.add("Row " + i);
        list = ListView.ofText(10, Component::literal);
        list.items(rows).id("rows");
        Canvas canvas = new Canvas((graphics, font, x, y, w, h) -> GuiDraw.fillGradient(graphics, x, y, x + w, y + h,
                0xFFB02E26, 0xFF3C44AA)).id("canvas");
        Element root = new Element().addClass("demo-panel-root").add(new Element().addClass("panel", "demo-panel").add(
                new Label("Demo panel").addClass("title"),
                new Element().addClass("row").add(press, count),
                new Element().addClass("row").add(new ItemView(new ItemStack(Items.DIAMOND)), new Element().addClass("pill"),
                        canvas, GalleryShapes.dial(() -> 0.6F).id("dial"), scene()),
                GalleryShapes.extras(6).id("extras"), list));
        panel = new WorldPanel(root, WIDTH, HEIGHT).stylesheet("lamiaui:demo_panel").onFace(pos, Direction.NORTH, PIXELS_PER_BLOCK);
    }

    private static SceneView scene() {
        Map<BlockPos, BlockState> blocks = new LinkedHashMap<>();
        for (int x = 0; x < 2; x++) for (int z = 0; z < 2; z++) blocks.put(new BlockPos(x, 0, z), Blocks.GRASS_BLOCK.defaultBlockState());
        blocks.put(new BlockPos(0, 1, 0), Blocks.FURNACE.defaultBlockState());
        return new SceneView(blocks).id("scene");
    }

    static DemoPanel at(BlockPos pos) {
        return PANELS.computeIfAbsent(pos.immutable(), DemoPanel::new);
    }

    static DemoPanel any() {
        return PANELS.values().stream().findFirst().orElse(null);
    }

    /** Draws the panel of the demo machine it renders. */
    static final class Renderer implements CompatBER<DemoMachineEntity, CompatRenderState> {

        @Override
        public CompatRenderState createRenderState() {
            return new CompatRenderState();
        }

        @Override
        public void submit(CompatRenderState state, PoseStack pose, SubmitSink sink, CameraInfo camera) {
            at(state.blockPos).panel.submit(pose, sink, state.blockPos);
        }
    }
}
