package dev.lamia.ui.engine;

import dev.lamia.ui.layout.LayoutTree;
import dev.lamia.ui.paint.Painter;
import dev.lamia.ui.style.Cascade;
import dev.lamia.ui.style.Length;
import dev.lamia.ui.style.Origin;
import dev.lamia.ui.style.Properties;
import dev.lamia.ui.style.Stylesheet;
import dev.lamia.ui.style.StylesheetRegistry;
import dev.lamia.ui.style.StyleAnimator;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import java.util.function.DoubleSupplier;

/**
 * The document an element tree lives in: its stylesheets, viewport, layout engine and animation clock. A host calls
 * {@link #resize}, then {@link #update()} and {@link #paint} once per frame.
 *
 * <p>Sheets apply in this order, later winning at equal specificity: the built-in theme, registry sheets added by
 * id, then sheets passed as objects.
 */
public final class Ui {

    private static final int MAX_PASSES = 3;

    private final Element root;
    private final LayoutTree layout = new LayoutTree();
    private final List<String> sheetIds = new ArrayList<>();
    private final List<Stylesheet> sheets = new ArrayList<>();
    private Cascade cascade;
    private int registryVersion = -1;
    private final Input input = new Input(this);
    private boolean layoutDirty = true;
    private boolean placementDirty;
    private boolean styleDirty = true;
    private boolean inspecting;
    private float width, height;
    private int layoutPasses;
    private DoubleSupplier clock = () -> System.nanoTime() / 1e9;
    private double now = Double.NaN;
    private final Set<Element> animating = new LinkedHashSet<>();
    private final List<Layer> layers = new ArrayList<>();
    private final List<Runnable> endings = new ArrayList<>();

    /** The root fills the viewport unless its own inline style says otherwise. The UI starts open. */
    public Ui(Element root) {
        if (root.parent() != null || root.ui() != null) throw new IllegalArgumentException(root + " is already in a tree");
        this.root = root;
        if (root.inlineValue(Properties.WIDTH) == null) root.style(Properties.WIDTH, Length.percent(100F));
        if (root.inlineValue(Properties.HEIGHT) == null) root.style(Properties.HEIGHT, Length.percent(100F));
        open();
    }

    /** Attaches the tree: layout nodes are created and bindings subscribe. Does nothing when already open. */
    public void open() {
        if (root.ui() == this) return;
        root.attach(this);
    }

    /** Detaches the tree and closes every layer, ending every binding, until {@link #open()}. */
    public void close() {
        if (root.ui() != this) return;
        for (Layer layer : List.copyOf(layers)) layer.close();
        root.detach();
        animating.clear();
        endings.clear();
    }

    /**
     * A popup above the whole tree, such as a dropdown's list: laid out against the viewport, drawn after the tree
     * and hit first. A press outside both the layer and {@code owner} runs {@code onOutsidePress}, typically closing
     * it. Position the content with {@code position: absolute} and {@code left}/{@code top}.
     */
    public Layer openLayer(Element content, Element owner, Runnable onOutsidePress) {
        Element layerRoot = new Element("layer");
        layerRoot.style(Properties.WIDTH, Length.percent(100F));
        layerRoot.style(Properties.HEIGHT, Length.percent(100F));
        layerRoot.add(content);
        Layer layer = new Layer(layerRoot, owner, onOutsidePress);
        layers.add(layer);
        layerRoot.attach(this);
        return layer;
    }

    public List<Layer> layers() {
        return List.copyOf(layers);
    }

    /** An open popup layer; {@link #close()} removes it and detaches its content. */
    public final class Layer {
        private final Element root;
        private final Element owner;
        private final Runnable onOutsidePress;

        private Layer(Element root, Element owner, Runnable onOutsidePress) {
            this.root = root;
            this.owner = owner;
            this.onOutsidePress = onOutsidePress;
        }

        public Element content() {
            return root.children().isEmpty() ? null : root.children().get(0);
        }

        public boolean isOpen() {
            return layers.contains(this);
        }

        public void close() {
            if (!layers.remove(this)) return;
            if (root.ui() == Ui.this) root.detach();
            root.clear();
        }

        boolean contains(Element element) {
            for (Element e = element; e != null; e = e.parent()) if (e == root || e == owner) return true;
            return false;
        }
    }

    boolean inLayer(Element element) {
        Element top = element;
        while (top.parent() != null) top = top.parent();
        for (Layer layer : layers) if (layer.root == top) return true;
        return false;
    }

    /** Before a press reaches {@code target}, layers it falls outside of are told, topmost first. */
    void pressing(Element target) {
        for (int i = layers.size() - 1; i >= 0; i--) {
            if (i >= layers.size()) continue;
            Layer layer = layers.get(i);
            if (!layer.contains(target) && layer.onOutsidePress != null) layer.onOutsidePress.run();
        }
    }

    public boolean isOpen() {
        return root.ui() == this;
    }

    public Element root() {
        return root;
    }

    /** Applies a loaded stylesheet by id, such as {@code mymod:machine}. */
    public Ui stylesheet(String id) {
        sheetIds.add(id);
        cascade = null;
        return this;
    }

    public Ui stylesheet(Stylesheet sheet) {
        sheets.add(sheet);
        cascade = null;
        return this;
    }

    public void resize(float width, float height) {
        if (width == this.width && height == this.height) return;
        this.width = width;
        this.height = height;
        layoutDirty = true;
    }

    /** Records matched rules on every element at the next style pass, for the inspector. */
    public void setInspecting(boolean inspecting) {
        if (this.inspecting == inspecting) return;
        this.inspecting = inspecting;
        root.markStyleDirty();
    }

    public boolean inspecting() {
        return inspecting;
    }

    /** Seconds on a monotonic clock; tests and replays pass their own. */
    public Ui clock(DoubleSupplier seconds) {
        this.clock = seconds;
        return this;
    }

    /** The clock as of this frame's {@link #update()}. */
    public double now() {
        return Double.isNaN(now) ? clock.getAsDouble() : now;
    }

    /** Whether a transition or animation is running, so a host that skips idle frames should keep drawing. */
    public boolean isAnimating() {
        return !animating.isEmpty();
    }

    /** Restyles dirty elements, advances animations and lays out again when anything moved. */
    public void update() {
        if (!isOpen()) return;
        now = clock.getAsDouble();
        if (!animating.isEmpty()) {
            List<Element> due = List.copyOf(animating);
            animating.clear();
            for (Element element : due) if (element.ui() == this) element.markAnimationDirty();
        }
        boolean force = false;
        if (cascade == null || registryVersion != StylesheetRegistry.version()) {
            if (cascade != null) {
                root.resourcesReloaded();
                layoutDirty = true;
            }
            cascade = buildCascade();
            registryVersion = StylesheetRegistry.version();
            force = true;
        }
        // onPlaced may change content or scroll; settle within the frame, bounded so a feedback loop cannot hang.
        for (int pass = 0; pass < MAX_PASSES; pass++) {
            if (styleDirty || force) {
                styleDirty = false;
                root.restyle(cascade, null, force);
                for (Layer layer : List.copyOf(layers)) layer.root.restyle(cascade, null, force);
                force = false;
                runEndings();
            }
            if (layoutDirty) {
                layout.compute(root.node(), width, height);
                for (Layer layer : layers) layout.compute(layer.root.node(), width, height);
                layoutDirty = false;
                placementDirty = true;
                layoutPasses++;
            }
            if (!placementDirty) {
                if (!styleDirty) return;
                continue;
            }
            root.place(0, 0);
            for (Layer layer : layers) layer.root.place(0, 0);
            placementDirty = false;
            root.placed();
            for (Layer layer : List.copyOf(layers)) layer.root.placed();
            if (!layoutDirty && !placementDirty && !styleDirty) return;
        }
    }

    /** Pointer, focus and key routing for this tree. */
    public Input input() {
        return input;
    }

    void markStyleDirty() {
        styleDirty = true;
    }

    void keepAnimating(Element element) {
        animating.add(element);
    }

    /** Queued during the style pass and delivered after it, so listeners may restyle freely. */
    void ended(Element element, StyleAnimator.Ended end) {
        endings.add(() -> {
            if (element.ui() != this) return;
            EventType<AnimationEvent> type = end.transition() ? EventType.TRANSITION_END : EventType.ANIMATION_END;
            Input.dispatch(element, new AnimationEvent(type, end.name()));
            if (end.then() != null) end.then().run();
        });
    }

    private void runEndings() {
        while (!endings.isEmpty()) {
            List<Runnable> due = List.copyOf(endings);
            endings.clear();
            for (Runnable ending : due) ending.run();
        }
    }

    void markPlacementDirty() {
        placementDirty = true;
    }

    /** Paints the tree, then the layers. */
    public void paint(Painter painter) {
        paintTree(painter);
        paintLayers(painter);
    }

    /** The tree alone, for a host that draws layers later, above what it draws itself. */
    public void paintTree(Painter painter) {
        if (isOpen()) root.paint(painter);
    }

    public void paintLayers(Painter painter) {
        if (!isOpen()) return;
        for (Layer layer : List.copyOf(layers)) layer.root.paint(painter);
    }

    /** The topmost element under the point: a layer's content first, then the tree. A layer's own root is clear. */
    public Element elementAt(float x, float y) {
        for (int i = layers.size() - 1; i >= 0; i--) {
            Element hit = layers.get(i).root.elementAt(x, y);
            if (hit != null && hit != layers.get(i).root) return hit;
        }
        return root.elementAt(x, y);
    }

    public int elementCount() {
        return count(root);
    }

    /** How many times layout has run; a test or the inspector can tell a cached frame from a fresh one. */
    public int layoutPasses() {
        return layoutPasses;
    }

    public Cascade cascade() {
        return cascade;
    }

    LayoutTree layout() {
        return layout;
    }

    void markLayoutDirty() {
        layoutDirty = true;
    }

    private Cascade buildCascade() {
        List<Cascade.Sheet> list = new ArrayList<>();
        StylesheetRegistry.get(StylesheetRegistry.DEFAULT_THEME).ifPresent(s -> list.add(new Cascade.Sheet(s, Origin.DEFAULT)));
        for (String id : sheetIds) StylesheetRegistry.get(id).ifPresent(s -> list.add(new Cascade.Sheet(s, Origin.STYLESHEET)));
        for (Stylesheet sheet : sheets) list.add(new Cascade.Sheet(sheet, Origin.STYLESHEET));
        return new Cascade(list);
    }

    private static int count(Element element) {
        int total = 1;
        for (Element child : element.children()) total += count(child);
        return total;
    }
}
