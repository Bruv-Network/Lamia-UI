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
import java.util.List;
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
    private List<Element> animating = new ArrayList<>();
    private List<Element> animatingWork = new ArrayList<>();
    private final List<Layer> layers = new ArrayList<>();
    private final List<Runnable> endings = new ArrayList<>();
    private final List<StyleAnimator.Ended> endedScratch = new ArrayList<>();
    /** Elements the placement pass placed, parents first, for their {@code onPlaced}. */
    private List<Element> placed = new ArrayList<>();
    private List<Element> placedWork = new ArrayList<>();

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
        for (int i = 0, n = animating.size(); i < n; i++) animating.get(i).clearQueuedAnimating();
        animating.clear();
        endings.clear();
    }

    /**
     * A popup above the whole tree, such as a dropdown's list: laid out against the viewport, drawn after the tree
     * and hit first. A press outside both the layer and {@code owner} runs {@code onOutsidePress}, typically closing
     * it. Position the content with {@code position: absolute} and {@code left}/{@code top}.
     */
    public Layer openLayer(Element content, Element owner, Runnable onOutsidePress) {
        return open(content, owner, onOutsidePress, Layer.POPUP);
    }

    /**
     * A {@code layer.modal} above everything: the tree and older layers get no pointer input, Tab cycles inside it,
     * and keys go to its content while nothing in it has focus. Style the layer to centre or dim.
     */
    public Layer openModal(Element content) {
        Layer layer = open(content, null, null, Layer.MODAL);
        layer.root.addClass("modal");
        return layer;
    }

    /** A {@code layer.overlay} drawn above everything that the pointer passes through, for ghosts and toasts. */
    public Layer openOverlay(Element content) {
        Layer layer = open(content, null, null, Layer.OVERLAY);
        layer.root.addClass("overlay");
        return layer;
    }

    private Layer open(Element content, Element owner, Runnable onOutsidePress, int kind) {
        Element layerRoot = new Element("layer");
        layerRoot.style(Properties.WIDTH, Length.percent(100F));
        layerRoot.style(Properties.HEIGHT, Length.percent(100F));
        layerRoot.add(content);
        Layer layer = new Layer(layerRoot, owner, onOutsidePress, kind);
        layers.add(layer);
        layerRoot.attach(this);
        return layer;
    }

    public List<Layer> layers() {
        return List.copyOf(layers);
    }

    /** An open popup layer; {@link #close()} removes it and detaches its content. */
    public final class Layer {
        private static final int POPUP = 0, MODAL = 1, OVERLAY = 2;

        private final Element root;
        private final Element owner;
        private final Runnable onOutsidePress;
        private final int kind;

        private Layer(Element root, Element owner, Runnable onOutsidePress, int kind) {
            this.root = root;
            this.owner = owner;
            this.onOutsidePress = onOutsidePress;
            this.kind = kind;
        }

        public boolean isModal() {
            return kind == MODAL;
        }

        /** Whether the pointer passes through it. */
        public boolean isOverlay() {
            return kind == OVERLAY;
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

    /** The root of the topmost modal layer, or null: what Tab and keys stay inside of. */
    Element modalRoot() {
        for (int i = layers.size() - 1; i >= 0; i--) if (layers.get(i).kind == Layer.MODAL) return layers.get(i).root;
        return null;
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
            List<Element> due = animating;
            animating = animatingWork;
            animatingWork = due;
            for (int i = 0, n = due.size(); i < n; i++) {
                Element element = due.get(i);
                element.clearQueuedAnimating();
                if (element.ui() == this) element.markAnimationDirty();
            }
            due.clear();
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
                if (!layers.isEmpty()) {
                    for (Layer layer : List.copyOf(layers)) layer.root.restyle(cascade, null, force);
                }
                force = false;
                if (!endings.isEmpty()) runEndings();
            }
            if (layoutDirty) {
                layout.compute(root.node(), width, height);
                for (int i = 0, n = layers.size(); i < n; i++) layout.compute(layers.get(i).root.node(), width, height);
                layoutDirty = false;
                placementDirty = true;
                layoutPasses++;
            }
            if (!placementDirty) {
                if (!styleDirty) return;
                continue;
            }
            root.place(0, 0);
            for (int i = 0, n = layers.size(); i < n; i++) layers.get(i).root.place(0, 0);
            placementDirty = false;
            if (!placed.isEmpty()) {
                List<Element> due = placed;
                placed = placedWork;
                placedWork = due;
                for (int i = 0, n = due.size(); i < n; i++) {
                    Element element = due.get(i);
                    if (element.ui() == this) element.onPlaced();
                }
                due.clear();
            }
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
        if (element.markQueuedAnimating()) animating.add(element);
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

    List<StyleAnimator.Ended> endedScratch() {
        endedScratch.clear();
        return endedScratch;
    }

    void placed(Element element) {
        placed.add(element);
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
        if (!isOpen()) return;
        root.paint(painter, true, 0F, 0F, width, height);
        painter.flush();
    }

    public void paintLayers(Painter painter) {
        if (!isOpen()) return;
        if (!layers.isEmpty()) {
            for (Layer layer : List.copyOf(layers)) layer.root.paint(painter, true, 0F, 0F, width, height);
        }
        input.paintGhost(painter);
        painter.flush();
    }

    /**
     * The topmost element under the point: a layer's content first, then the tree. A popup layer's own root is clear;
     * a modal one's stops the search, and an overlay is never hit.
     */
    public Element elementAt(float x, float y) {
        for (int i = layers.size() - 1; i >= 0; i--) {
            Layer layer = layers.get(i);
            if (layer.kind == Layer.OVERLAY) continue;
            Element hit = layer.root.elementAt(x, y);
            if (layer.kind == Layer.MODAL) return hit != null ? hit : layer.root;
            if (hit != null && hit != layer.root) return hit;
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
