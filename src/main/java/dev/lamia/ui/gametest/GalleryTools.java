package dev.lamia.ui.gametest;

import dev.lamia.ui.element.CodeEditor;
import dev.lamia.ui.element.ColorPicker;
import dev.lamia.ui.element.Label;
import dev.lamia.ui.element.NbtEditor;
import dev.lamia.ui.element.PropertyInspector;
import dev.lamia.ui.element.SearchBox;
import dev.lamia.ui.element.SplitView;
import dev.lamia.ui.element.TagField;
import dev.lamia.ui.element.ToggleGroup;
import dev.lamia.ui.element.TreeList;
import dev.lamia.ui.engine.Element;
import dev.lamia.ui.engine.Observable;
import java.util.List;
import java.util.Map;
import java.util.Set;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.IntTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.StringTag;
import net.minecraft.network.chat.Component;

/** The gallery's fourth and fifth pages: choosing and finding things, then editors. Release jars drop this package. */
final class GalleryTools {

    static final List<String> FRUIT = List.of("Apple", "Apricot", "Banana", "Blueberry", "Cherry", "Grape", "Lemon",
            "Lime", "Mango", "Melon", "Orange", "Peach", "Pear", "Plum");
    private static final Map<String, List<String>> TREE = Map.of(
            "Blocks", List.of("Stone", "Dirt", "Ores"),
            "Ores", List.of("Iron ore", "Gold ore"),
            "Items", List.of("Diamond", "Stick"));

    private GalleryTools() {}

    static Element tools() {
        Observable<Component> picked = Observable.of(Component.literal("Found nothing"));
        ToggleGroup<String> mode = new ToggleGroup<>(List.of("Left", "Middle", "Right"), "Left", Component::literal).id("mode");
        SearchBox<String> search = new SearchBox<String>(query -> FRUIT.stream()
                .filter(f -> f.toLowerCase().contains(query.toLowerCase())).toList(), Component::literal)
                .onPick(f -> picked.set(Component.literal("Found " + f)));
        search.id("fruit-search");
        TagField tags = new TagField().id("tags");
        TreeList<String> tree = new TreeList<>(10, node -> TREE.getOrDefault(node, List.of()), Component::literal).id("tree");
        tree.roots(List.of("Blocks", "Items"));
        Label shown = new Label("").bindText(tree.selection().map(s -> Component.literal(s == null ? "No node" : "Node " + s)));
        SplitView split = new SplitView(tree, new Element().addClass("split-side").add(shown), false, 0.6F).id("split");
        return new Element().addClass("panel", "tools-page").add(mode, search, new Label("").bindText(picked), tags, split);
    }

    static Element editors() {
        ColorPicker color = new ColorPicker(0xFF3C44AA).id("color");
        CodeEditor code = new CodeEditor("// a comment\nint x = 42;\nString s = \"text\";")
                .highlighter(CodeEditor.Highlighter.c(Set.of("int", "String", "return", "if", "else"))).id("code");
        CompoundTag sample = new CompoundTag();
        sample.put("name", StringTag.valueOf("demo"));
        sample.put("level", IntTag.valueOf(3));
        ListTag list = new ListTag();
        list.add(IntTag.valueOf(1));
        list.add(IntTag.valueOf(2));
        sample.put("list", list);
        NbtEditor nbt = new NbtEditor(sample).id("nbt");
        boolean[] flag = {true};
        double[] speed = {0.5};
        String[] name = {"Lamia"};
        int[] tint = {0xFFB02E26};
        PropertyInspector inspector = new PropertyInspector()
                .toggle("Enabled", () -> flag[0], v -> flag[0] = v)
                .number("Speed", 0D, 1D, 0.1D, "%.1f", () -> speed[0], v -> speed[0] = v)
                .text("Name", () -> name[0], v -> name[0] = v)
                .color("Tint", () -> tint[0], v -> tint[0] = v);
        inspector.id("inspector");
        return new Element().addClass("panel", "editors-page").add(new Element().addClass("editors-top").add(color, inspector), code, nbt);
    }
}
