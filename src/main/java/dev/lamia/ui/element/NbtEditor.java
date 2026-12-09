package dev.lamia.ui.element;

import dev.golem.core.data.Tags;
import dev.lamia.ui.engine.Element;
import dev.lamia.ui.engine.Observable;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.network.chat.Component;

/**
 * A compound tag as a tree of its entries, and a field that edits the selected one as SNBT, the {@code /data}
 * command's notation: Enter writes the typed value over it. Add puts the typed value into the selected compound under
 * the typed key, or at the end of the selected list; Delete removes the selection. Every edit makes a new tag.
 */
public class NbtEditor extends Element {

    /** An entry, equal to another at the same path so a branch stays open when the tag changes. */
    private static final class Entry {
        final List<Object> path;
        final String label;
        final Tag tag;

        Entry(List<Object> path, String label, Tag tag) {
            this.path = path;
            this.label = label;
            this.tag = tag;
        }

        @Override
        public boolean equals(Object other) {
            return other instanceof Entry entry && entry.path.equals(path);
        }

        @Override
        public int hashCode() {
            return path.hashCode();
        }
    }

    private static final int PREVIEW = 32;

    private final Observable<CompoundTag> value;
    private final TreeList<Entry> tree;
    private final TextField key = new TextField();
    private final TextField edit = new TextField();
    private final Label error = new Label("");

    public NbtEditor(CompoundTag initial) {
        super("nbteditor");
        this.value = Observable.of(initial.copy());
        tree = new TreeList<>(10, NbtEditor::children, entry -> Component.literal(entry.label));
        key.hint(Component.translatable("gui.lamiaui.nbt.key")).maxLength(64);
        edit.hint(Component.translatable("gui.lamiaui.nbt.value")).maxLength(Short.MAX_VALUE).style("flex-grow: 1");
        edit.onSubmit(text -> apply(entry -> replace(entry, Tags.parse(text))));
        Button add = new Button(Component.translatable("gui.lamiaui.nbt.add"), () -> apply(this::add));
        Button delete = new Button(Component.translatable("gui.lamiaui.nbt.delete"), () -> apply(this::delete));
        error.addClass("error");
        add(tree, new Element().addClass("nbt-edit").add(key, edit), new Element().addClass("nbt-actions").add(add, delete), error);
        bind(value, tag -> tree.roots(List.of(new Entry(List.of(), "{" + Tags.keys(tag).size() + "}", tag))));
        bind(tree.selection(), entry -> edit.value().set(entry == null ? "" : entry.tag.toString()));
    }

    public Observable<CompoundTag> value() {
        return value;
    }

    private interface Edit {
        CompoundTag apply(Entry selected);
    }

    /** Runs an edit on a copy, showing the parser's complaint instead when the typed value is not SNBT. */
    private void apply(Edit edit) {
        Entry selected = tree.selection().get();
        if (selected == null) return;
        try {
            CompoundTag next = edit.apply(selected);
            if (next != null) value.set(next);
            error.text(Component.empty());
        } catch (IllegalArgumentException | ClassCastException | IndexOutOfBoundsException | UnsupportedOperationException e) {
            error.text(Component.literal(String.valueOf(e.getMessage())));
        }
    }

    private CompoundTag replace(Entry entry, Tag tag) {
        if (entry.path.isEmpty()) {
            if (!(tag instanceof CompoundTag compound)) throw new IllegalArgumentException("the root must stay a compound");
            return compound;
        }
        CompoundTag root = value.get().copy();
        Tag parent = at(root, entry.path.subList(0, entry.path.size() - 1));
        Object last = entry.path.get(entry.path.size() - 1);
        if (parent instanceof CompoundTag compound) compound.put((String) last, tag);
        else ((ListTag) parent).set((Integer) last, tag);
        return root;
    }

    private CompoundTag add(Entry entry) {
        CompoundTag root = value.get().copy();
        Tag target = at(root, entry.path);
        Tag tag = Tags.parse(edit.value().get());
        if (target instanceof CompoundTag compound) {
            String name = key.value().get().strip();
            if (name.isEmpty()) throw new IllegalArgumentException("type a key for the new entry");
            compound.put(name, tag);
        } else if (target instanceof ListTag list) {
            list.add(tag);
        } else {
            throw new IllegalArgumentException("select a compound or a list to add to");
        }
        return root;
    }

    private CompoundTag delete(Entry entry) {
        if (entry.path.isEmpty()) return null;
        CompoundTag root = value.get().copy();
        Tag parent = at(root, entry.path.subList(0, entry.path.size() - 1));
        Object last = entry.path.get(entry.path.size() - 1);
        if (parent instanceof CompoundTag compound) compound.remove((String) last);
        else ((ListTag) parent).remove((int) (Integer) last);
        return root;
    }

    private static Tag at(Tag root, List<Object> path) {
        Tag tag = root;
        for (Object step : path) {
            tag = step instanceof String name ? ((CompoundTag) tag).get(name) : ((ListTag) tag).get((Integer) step);
            if (tag == null) throw new IllegalArgumentException("no entry at " + path);
        }
        return tag;
    }

    private static List<Entry> children(Entry entry) {
        List<Entry> out = new ArrayList<>();
        if (entry.tag instanceof CompoundTag compound) {
            List<String> names = new ArrayList<>(Tags.keys(compound));
            names.sort(null);
            for (String name : names) out.add(child(entry, name, name, compound.get(name)));
        } else if (entry.tag instanceof ListTag list) {
            for (int i = 0; i < list.size(); i++) out.add(child(entry, i, "[" + i + "]", list.get(i)));
        }
        return out;
    }

    private static Entry child(Entry parent, Object step, String name, Tag tag) {
        List<Object> path = new ArrayList<>(parent.path);
        path.add(step);
        String label;
        if (tag instanceof CompoundTag compound) label = name + " {" + Tags.keys(compound).size() + "}";
        else if (tag instanceof ListTag list) label = name + " [" + list.size() + "]";
        else {
            String shown = tag.toString();
            label = name + ": " + (shown.length() > PREVIEW ? shown.substring(0, PREVIEW) + "..." : shown);
        }
        return new Entry(List.copyOf(path), label, tag);
    }
}
