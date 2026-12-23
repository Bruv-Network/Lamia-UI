package dev.lamia.ui.gametest;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import com.mojang.blaze3d.platform.InputConstants;
import dev.golem.core.client.ClientRegistrations;
import dev.golem.core.client.ClientTicks;
import dev.golem.core.client.FluidSprites;
import dev.golem.core.client.KeyMappings;
import dev.golem.core.harness.HarnessQueryRegistry;
import dev.golem.core.platform.Platform;
import dev.golem.core.render.GuiShapes;
import dev.golem.core.viewer.ViewerPlugins;
import dev.golem.core.viewer.ViewerScreen;
import dev.lamia.ui.LamiaUI;
import dev.lamia.ui.element.Button;
import dev.lamia.ui.element.ColorPicker;
import dev.lamia.ui.element.Dropdown;
import dev.lamia.ui.element.EnergyGauge;
import dev.lamia.ui.element.FluidGauge;
import dev.lamia.ui.element.Image;
import dev.lamia.ui.element.Label;
import dev.lamia.ui.element.ListView;
import dev.lamia.ui.element.NbtEditor;
import dev.lamia.ui.element.ProgressBar;
import dev.lamia.ui.element.SceneView;
import dev.lamia.ui.element.ScrollView;
import dev.lamia.ui.element.SearchBox;
import dev.lamia.ui.element.Slider;
import dev.lamia.ui.element.SplitView;
import dev.lamia.ui.element.TabView;
import dev.lamia.ui.element.TagField;
import dev.lamia.ui.element.TextArea;
import dev.lamia.ui.element.TextField;
import dev.lamia.ui.element.Toggle;
import dev.lamia.ui.element.ToggleGroup;
import dev.lamia.ui.element.TreeList;
import dev.lamia.ui.engine.Element;
import dev.lamia.ui.engine.Observable;
import dev.lamia.ui.engine.Ui;
import dev.lamia.ui.host.LamiaContainerScreen;
import dev.lamia.ui.host.LamiaScreen;
import dev.lamia.ui.host.Tooltips;
import dev.lamia.ui.host.Viewers;
import dev.lamia.ui.menu.FluidAmount;
import dev.lamia.ui.style.Properties;
import dev.lamia.ui.style.PseudoState;
import dev.lamia.ui.style.StylesheetRegistry;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.StairBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.material.Fluids;

/**
 * Screens for development and harness runs: a gallery in three tabs, layout and painting features beside one of every
 * basic control, then text and choices, then gauges and a 3D scene. F8 opens it in a dev client. Release jars drop
 * this package.
 */
public final class Gallery {

    private static final Observable<Component> TICKS = Observable.of(Component.literal("tick 0"));
    private static final Observable<Long> LEVEL = Observable.of(0L);
    private static int ticks;

    private Gallery() {}

    public static void register() {
        KeyMappings.Mapping key = KeyMappings.register(LamiaUI.MOD_ID, "key.lamiaui.gallery", InputConstants.KEY_F8, "dev");
        ClientTicks.onEndTick(() -> {
            TICKS.set(Component.literal("tick " + ++ticks));
            LEVEL.set((long) (ticks * 25 % 4000));
            Minecraft minecraft = Minecraft.getInstance();
            while (key.consumeClick()) minecraft.setScreen(screen());
        });
        HarnessQueryRegistry.register("lamiaui", (minecraft, params) -> tree(minecraft));
        HarnessQueryRegistry.registerWidgets(HarnessWidgets::add);
        Bench.register();
        ParityScreen.register();
        Stress.register();
        ClientRegistrations.screens(s -> s.register(DemoRegistry.MENU.get(), DemoScreen::new));
        ViewerPlugins.register(DemoViewer.INSTANCE);
        DemoHud.register(TICKS);
        DemoUiScreens.register();
        LamiaUI.LOG.info("Gallery registered on F8");
    }

    /** The open Lamia screen's tree with absolute bounds and state, and what the stylesheet loader holds. */
    private static JsonObject tree(Minecraft minecraft) {
        JsonObject out = new JsonObject();
        out.addProperty("stylesheets", StylesheetRegistry.size());
        out.addProperty("rules", StylesheetRegistry.ruleCount());
        out.addProperty("default_theme", StylesheetRegistry.get(StylesheetRegistry.DEFAULT_THEME).isPresent());
        out.addProperty("tick_subscribers", TICKS.subscriberCount());
        out.addProperty("shape_draws", GuiShapes.draws());
        out.addProperty("shape_batches", GuiShapes.batches());
        out.addProperty("jei", Platform.isModLoaded("jei"));
        out.addProperty("rei", Platform.isModLoaded("roughlyenoughitems"));
        out.addProperty("emi", Platform.isModLoaded("emi"));
        if (minecraft.screen instanceof ViewerScreen viewer) {
            out.addProperty("viewer_text_focused", viewer.textFocused());
            Object focused = minecraft.screen.getFocused();
            out.addProperty("focused_listener", focused == null ? null : focused.getClass().getSimpleName());
        }
        Ui ui = minecraft.screen instanceof LamiaScreen screen ? screen.ui()
                : minecraft.screen instanceof LamiaContainerScreen<?> screen ? screen.ui() : null;
        out.addProperty("lamia_screen", ui != null);
        if (ui == null) return out;
        out.addProperty("elements", ui.elementCount());
        out.addProperty("layout_passes", ui.layoutPasses());
        out.addProperty("animating", ui.isAnimating());
        out.addProperty("layers", ui.layers().size());
        Element focused = ui.input().focused();
        out.addProperty("focused", focused == null ? null : focused.toString());
        JsonArray nodes = new JsonArray();
        dump(ui.root(), nodes);
        for (Ui.Layer layer : ui.layers()) if (layer.content() != null) dump(layer.content(), nodes);
        out.add("nodes", nodes);
        return out;
    }

    private static void dump(Element element, JsonArray out) {
        JsonObject node = new JsonObject();
        node.addProperty("element", element.toString());
        node.addProperty("x", element.x());
        node.addProperty("y", element.y());
        node.addProperty("w", element.width());
        node.addProperty("h", element.height());
        node.addProperty("checked", element.hasState(PseudoState.CHECKED));
        node.addProperty("drag_over", element.hasState(PseudoState.DRAG_OVER));
        node.addProperty("opacity", element.computedStyle().get(Properties.OPACITY));
        node.addProperty("scale", element.computedStyle().get(Properties.TRANSFORM).scale());
        if (element instanceof Label label) node.addProperty("text", label.text().getString());
        if (element instanceof TextField field) node.addProperty("value", field.value().get());
        if (element instanceof Slider slider) node.addProperty("value", slider.value().get());
        if (element instanceof ProgressBar bar) node.addProperty("value", bar.fraction());
        if (element instanceof FluidGauge gauge) node.addProperty("value", gauge.fraction());
        if (element instanceof TextArea area) node.addProperty("value", area.value().get());
        if (element instanceof TabView tabs) node.addProperty("selected", tabs.selected().get());
        if (element instanceof ToggleGroup<?> group) node.addProperty("value", String.valueOf(group.value().get()));
        if (element instanceof TagField tags) node.addProperty("value", String.join(",", tags.tags().get()));
        if (element instanceof ColorPicker color) node.addProperty("value", Integer.toHexString(color.value().get()));
        if (element instanceof NbtEditor nbt) node.addProperty("value", nbt.value().get().toString());
        if (element instanceof SearchBox<?> search) node.addProperty("open", search.isOpen());
        if (element instanceof SplitView split) node.addProperty("value", split.ratio().get());
        if (element instanceof TreeList<?> tree) node.addProperty("selected", String.valueOf(tree.selection().get()));
        if (element instanceof Dropdown<?> dropdown) {
            node.addProperty("value", String.valueOf(dropdown.value().get()));
            node.addProperty("open", dropdown.isOpen());
        }
        if (element instanceof SceneView scene) {
            node.addProperty("yaw", scene.yaw());
            SceneView.Pick pick = scene.hovered().get();
            node.addProperty("hovered", pick == null ? null : pick.pos().toShortString());
        }
        if (element instanceof ListView<?> list) {
            node.addProperty("items", list.items().size());
            node.addProperty("scroll", list.scroll());
            Object selected = list.selection().get();
            node.addProperty("selected", selected == null ? null : selected.toString());
        }
        out.add(node);
        for (Element child : element.children()) dump(child, out);
    }

    public static LamiaScreen screen() {
        TabView tabs = new TabView();
        tabs.addClass("gallery-tabs");
        tabs.tab(Component.literal("Basics"), new Element().addClass("basics").add(features(), controls()))
                .tab(Component.literal("Text & choice"), text())
                .tab(Component.literal("Gauges & 3D"), gauges())
                .tab(Component.literal("Canvas"), new Element().addClass("panel", "canvas-page").add(
                        new Label("Canvas").addClass("title"), GalleryShapes.extras(6).id("extras"),
                        Image.svg(GalleryShapes.PICTURE, 96, 96).id("picture")))
                .tab(Component.literal("Tools"), GalleryTools.tools())
                .tab(Component.literal("Editors"), GalleryTools.editors())
                .tab(Component.literal("Actions"), GalleryActions.actions());
        Element root = new Element().addClass("gallery-root").add(tabs);
        LamiaScreen screen = new LamiaScreen(Component.literal("Lamia UI gallery"), root);
        screen.ui().stylesheet("lamiaui:gallery");
        return screen;
    }

    private static Element features() {
        Element swatches = new Element().addClass("swatches").add(
                new Element().addClass("swatch").style("background: #b02e26"),
                new Element().addClass("swatch").style("background: #5e7c16"),
                new Element().addClass("swatch").style("background: #3c44aa"));

        Element grid = new Element().addClass("tiles");
        for (int i = 0; i < 7; i++) grid.add(new Image("minecraft:textures/block/stone.png", 16, 16));
        grid.add(new Element().addClass("wide-tile"));

        Element clipped = new Element().addClass("clipped").add(new Label("This line is wider than its box and is clipped")
                .style("white-space: nowrap"));

        Element effects = new Element().addClass("effects").add(
                new Element().addClass("spun"),
                new Element().addClass("faded"),
                new Element().addClass("framed"),
                new Element().addClass("fade-bar"));

        Element shapes = new Element().addClass("shapes").add(
                new Element().addClass("rounded"),
                new Element().addClass("pill"),
                new Element().addClass("ring"),
                new Element().addClass("tinted"),
                new Element().addClass("pulse"),
                new Element().addClass("spinner"),
                Tooltips.set(new Element().addClass("grows"), Component.literal("Hover to grow")));

        return new Element().addClass("panel", "gallery").add(
                new Label("Lamia UI gallery").addClass("title"),
                swatches,
                new Label("Wrapped text: this paragraph wraps to the panel width and is centred by text-align.")
                        .addClass("paragraph"),
                grid,
                clipped,
                effects,
                shapes,
                new Label("").bindText(TICKS).addClass("ticker"));
    }

    private static Element text() {
        TextArea area = new TextArea().hint(Component.literal("Write notes..."));
        Label lines = new Label("").bindText(area.value().map(t -> Component.literal(t.isEmpty() ? "0 lines" : t.split("\n", -1).length + " lines")));
        Dropdown<String> colour = new Dropdown<>(List.of("Red", "Green", "Blue", "Yellow", "Cyan", "Magenta", "White", "Black"),
                "Red", Component::literal);
        colour.addClass("colour");
        Label picked = new Label("").bindText(colour.value().map(c -> Component.literal("Picked " + c)));
        Dropdown<Integer> size = new Dropdown<>(List.of(8, 16, 32, 64), 16, n -> Component.literal(n + " px"));
        size.addClass("size");
        return new Element().addClass("panel", "text-page").add(
                new Label("Text & choice").addClass("title"), area, lines, colour, picked, size);
    }

    private static Element gauges() {
        FluidGauge water = new FluidGauge(4000);
        water.bind(LEVEL, mb -> water.value().set(new FluidAmount(Fluids.WATER, mb)));
        FluidGauge lava = new FluidGauge(4000);
        lava.addClass("horizontal");
        lava.value().set(new FluidAmount(Fluids.LAVA, 2500));
        Observable<Component> filtered = Observable.of(Component.literal("Drop a fluid from a recipe viewer on the tank"));
        Viewers.fluidTarget(lava, fluid -> filtered.set(Component.literal("Dropped ").append(FluidSprites.name(fluid))));
        EnergyGauge energy = new EnergyGauge(100_000);
        energy.bindStored(LEVEL.map(mb -> mb * 25));
        return new Element().addClass("panel", "gauge-page").add(
                new Label("Gauges & 3D").addClass("title"),
                new Element().addClass("gauge-row").add(water, energy, lava),
                new Label("").bindText(filtered).addClass("hint"),
                GalleryShapes.row(LEVEL),
                new Element().addClass("scenes").add(scene()));
    }

    /** A small build: grass and stone, a furnace, glass and stairs, so culling, tints and transparency show. */
    private static SceneView scene() {
        Map<BlockPos, BlockState> blocks = new LinkedHashMap<>();
        for (int x = 0; x < 3; x++) for (int z = 0; z < 3; z++) blocks.put(new BlockPos(x, 0, z), Blocks.GRASS_BLOCK.defaultBlockState());
        blocks.put(new BlockPos(0, 1, 0), Blocks.FURNACE.defaultBlockState());
        blocks.put(new BlockPos(2, 1, 0), Blocks.GLASS.defaultBlockState());
        blocks.put(new BlockPos(1, 1, 2), Blocks.OAK_STAIRS.defaultBlockState().setValue(StairBlock.FACING, Direction.NORTH));
        blocks.put(new BlockPos(2, 1, 2), Blocks.STONE.defaultBlockState());
        blocks.put(new BlockPos(2, 2, 2), Blocks.OAK_LEAVES.defaultBlockState());
        return new SceneView(blocks);
    }

    private static Element controls() {
        Observable<Integer> presses = Observable.of(0);
        Button press = Tooltips.set(new Button("Press me", () -> presses.set(presses.get() + 1)),
                Component.literal("Counts presses"));
        Button disabled = new Button("Disabled", () -> presses.set(-1000));
        disabled.disabled(true);
        Label count = new Label("").bindText(presses.map(n -> Component.literal("Pressed " + n + " times")));

        Toggle toggle = new Toggle("Toggle me", false);
        Slider slider = new Slider(0.5D, v -> Component.literal("Volume: " + Math.round(v * 100) + "%"));
        TextField field = new TextField().hint(Component.literal("Type here..."));
        Label echo = new Label("").bindText(field.value().map(text -> Component.literal("Echo: " + text)));

        List<String> items = new ArrayList<>();
        for (int i = 1; i <= 1000; i++) items.add("Item " + i);
        ListView<String> list = ListView.ofText(12, Component::literal);
        list.items(items).addClass("items");

        ScrollView scroll = new ScrollView();
        scroll.addClass("notes");
        for (int i = 1; i <= 8; i++) scroll.content().add(new Label("Scrolled line " + i).addClass("light"));

        return new Element().addClass("panel", "controls").add(
                new Label("Controls").addClass("title"),
                new Element().addClass("buttons").add(press, disabled),
                count, toggle, slider, field, echo, list, scroll);
    }
}
